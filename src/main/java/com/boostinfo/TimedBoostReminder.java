package com.boostinfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;

/**
 * Reminders for boosts that last a set time (divine potions, moonlight potion, overloads, smelling salts):
 * flash just before one ends, then say to use it again. Hearts remind you once their cooldown is over.
 */
@Singleton
class TimedBoostReminder
{
	/** A timer that vanishes with more than this left was cut short (death, leaving a raid), not finished. */
	private static final int EARLY_TICKS = 5;
	/** The heart's timer only counts in steps of 10 ticks, so allow for one step. */
	private static final int HEART_EARLY_TICKS = 12;
	/** A single-stat divine that was part of a combined potion this recently isn't its own reminder. */
	private static final int COVERED_TICKS = 3;

	private final Client client;
	private final BoostInfoConfig config;
	private final ItemManager itemManager;
	private final TimerTracker timers;
	private final CombatTracker combat;

	/** Ticks each boost had left when last seen. */
	private final Map<TimerType, Integer> lastLeft = new EnumMap<>(TimerType.class);
	/** Last tick each single-stat divine was part of a combined potion. */
	private final Map<TimerType, Integer> coveredAt = new EnumMap<>(TimerType.class);
	/** When each boost ran out (epoch millis), until it's used again. */
	private final Map<TimerType, Long> endedAt = new EnumMap<>(TimerType.class);

	private volatile Set<TimerType> flashing = Collections.emptySet();
	private volatile List<PotionReminder.Need> cachedNeeds = Collections.emptyList();

	@Inject
	TimedBoostReminder(Client client, BoostInfoConfig config, ItemManager itemManager, TimerTracker timers,
		CombatTracker combat)
	{
		this.client = client;
		this.config = config;
		this.itemManager = itemManager;
		this.timers = timers;
		this.combat = combat;
	}

	/** Is this boost about to end, so its row should flash? */
	boolean flashing(TimerType type)
	{
		return flashing.contains(type);
	}

	/** The alerts to show, as of the last game tick. */
	List<PotionReminder.Need> needs()
	{
		return cachedNeeds;
	}

	void reset()
	{
		lastLeft.clear();
		coveredAt.clear();
		endedAt.clear();
		flashing = Collections.emptySet();
		cachedNeeds = Collections.emptyList();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING)
		{
			reset();
		}
	}

	@Subscribe
	public void onGameTick(GameTick e)
	{
		Map<TimerType, TimerTracker.ActiveTimer> active = timers.snapshot();
		int tick = client.getTickCount();
		long now = System.currentTimeMillis();
		track(active, tick, now);

		if (!config.reminderEnabled() || !config.timedBoosts() || (config.reminderOnlyInCombat() && !combat.inCombat()))
		{
			flashing = Collections.emptySet();
			cachedNeeds = Collections.emptyList();
			return;
		}

		Set<TimerType> ending = ending(active, tick);
		List<PotionReminder.Need> needs = new ArrayList<>();
		for (TimerType type : ending)
		{
			PotionReminder.Need n = new PotionReminder.Need();
			n.potionItemId = type.getItemId();
			n.text = type.getDisplayName() + " ends in " + (int) Math.ceil((active.get(type).endTick - tick) * 0.6);
			needs.add(n);
		}
		for (TimerType type : ended(now))
		{
			Item item = carried(type);
			if (item == null)
			{
				continue;
			}
			PotionReminder.Need n = new PotionReminder.Need();
			n.potionItemId = item.getId();
			n.potionName = PotionReminder.cleanName(itemManager.getItemComposition(item.getId()).getName());
			// The timer is called "Heart cooldown", so use the name of the heart you have
			n.text = "Use " + (type == TimerType.IMBUED_HEART ? n.potionName : type.getDisplayName());
			needs.add(n);
		}
		flashing = ending;
		cachedNeeds = needs;
	}

	/**
	 * Note which boosts are running and which have just run out.
	 */
	void track(Map<TimerType, TimerTracker.ActiveTimer> active, int tick, long now)
	{
		for (TimerType type : TimerType.TIMED_BOOSTS)
		{
			TimerTracker.ActiveTimer t = active.get(type);
			if (t != null)
			{
				lastLeft.put(type, t.endTick - tick);
				endedAt.remove(type);
				if (TimerEntries.coveredByCombinedDivine(type, active))
				{
					coveredAt.put(type, tick);
				}
				continue;
			}
			Integer left = lastLeft.remove(type);
			if (left == null || recentlyCovered(type, tick))
			{
				continue;
			}
			if (left <= (type == TimerType.IMBUED_HEART ? HEART_EARLY_TICKS : EARLY_TICKS))
			{
				endedAt.put(type, now);
			}
		}
	}

	/** Boosts that are on and about to end. */
	Set<TimerType> ending(Map<TimerType, TimerTracker.ActiveTimer> active, int tick)
	{
		Set<TimerType> out = EnumSet.noneOf(TimerType.class);
		for (TimerType type : TimerType.TIMED_BOOSTS)
		{
			TimerTracker.ActiveTimer t = active.get(type);
			// A heart can't be used until its cooldown is over, so it gets no early warning
			if (t != null && type != TimerType.IMBUED_HEART && enabled(type) && !recentlyCovered(type, tick)
				&& (t.endTick - tick) * 0.6 <= config.timedBoostSeconds())
			{
				out.add(type);
			}
		}
		return out;
	}

	/** Boosts that ran out a moment ago and haven't been used again. */
	Set<TimerType> ended(long now)
	{
		Set<TimerType> out = EnumSet.noneOf(TimerType.class);
		endedAt.forEach((type, at) ->
		{
			if (enabled(type) && now - at < config.timedBoostKeep() * 1000L)
			{
				out.add(type);
			}
		});
		return out;
	}

	private boolean recentlyCovered(TimerType type, int tick)
	{
		Integer at = coveredAt.get(type);
		return at != null && tick - at <= COVERED_TICKS;
	}

	private boolean enabled(TimerType type)
	{
		switch (type)
		{
			case IMBUED_HEART:
				return config.timedHeart();
			case MOONLIGHT_POTION:
				return config.timedMoonlight();
			default:
				return type.getGroup() == TimerType.Group.DIVINE ? config.timedDivine() : config.timedOverload();
		}
	}

	/** The item in your inventory that gives this boost (not noted), or null. */
	private Item carried(TimerType type)
	{
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return null;
		}
		for (Item item : inv.getItems())
		{
			if (item.getId() <= 0)
			{
				continue;
			}
			ItemComposition comp = itemManager.getItemComposition(item.getId());
			if (comp.getNote() == -1 && gives(type, comp.getName().toLowerCase()))
			{
				return item;
			}
		}
		return null;
	}

	static boolean gives(TimerType type, String itemName)
	{
		switch (type)
		{
			case DIVINE_COMBAT:
				return itemName.contains("divine super combat");
			case DIVINE_BASTION:
				return itemName.contains("divine bastion");
			case DIVINE_BATTLEMAGE:
				return itemName.contains("divine battlemage");
			case DIVINE_ATTACK:
				return itemName.contains("divine super attack");
			case DIVINE_STRENGTH:
				return itemName.contains("divine super strength");
			case DIVINE_DEFENCE:
				return itemName.contains("divine super defence");
			case DIVINE_RANGING:
				return itemName.contains("divine ranging");
			case DIVINE_MAGIC:
				return itemName.contains("divine magic");
			case MOONLIGHT_POTION:
				return itemName.contains("moonlight potion");
			case SMELLING_SALTS:
				return itemName.contains("smelling salts");
			case IMBUED_HEART:
				return itemName.contains("imbued heart") || itemName.contains("saturated heart");
			default:
				return itemName.contains("overload");
		}
	}
}
