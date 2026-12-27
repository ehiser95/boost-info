package com.boostinfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.ParamID;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;

/**
 * Works out which combat boosts are below your minimum and which potion to drink for them.
 * Methods that read the game must be called on the client thread (overlay rendering is).
 */
@Singleton
class PotionReminder
{
	private static final Pattern DOSE_SUFFIX = Pattern.compile("\\s*\\(\\d\\)$");
	/** How long a weapon must be out before it counts, so a special attack swap doesn't remind you. */
	private static final int WEAPON_TICKS = 5;
	/** Bladed staves: the one weapon type missing from the game's list of attack styles. */
	private static final int BLADED_STAFF = 22;

	static final class Need
	{
		final List<Skill> skills = new ArrayList<>();
		int potionItemId;
		String potionName;
		/** The whole alert text, or null for "Use [potionName]". */
		String text;

		String label()
		{
			return text != null ? text : "Use " + potionName;
		}
	}

	private final Client client;
	private final BoostInfoConfig config;
	private final ItemManager itemManager;
	private final CombatTracker combatTracker;
	private final TimerTracker timers;
	/** When each skill first dropped below its minimum (epoch millis), for the delay. */
	private final Map<Skill, Long> belowSince = new EnumMap<>(Skill.class);
	/** The kind of weapon you have out, and whether it's been out long enough to count. */
	private WeaponStyle weapon;
	private int weaponSince;
	private volatile boolean weaponSettled;
	private int weaponCategory = -1;
	/** Worked out once a game tick, so the overlay doesn't scan your inventory every frame. */
	private volatile List<Need> cachedNeeds = Collections.emptyList();

	@Inject
	PotionReminder(Client client, BoostInfoConfig config, ItemManager itemManager, CombatTracker combatTracker,
		TimerTracker timers)
	{
		this.client = client;
		this.config = config;
		this.itemManager = itemManager;
		this.combatTracker = combatTracker;
		this.timers = timers;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		// Time spent logged out or hopping doesn't count towards the delay
		if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING)
		{
			reset();
		}
	}

	@Subscribe
	public void onGameTick(GameTick e)
	{
		trackWeapon(readWeapon(), client.getTickCount());
		cachedNeeds = computeNeeds();
	}

	void reset()
	{
		synchronized (belowSince)
		{
			belowSince.clear();
		}
		weapon = null;
		weaponSettled = false;
		weaponCategory = -1;
		cachedNeeds = Collections.emptyList();
	}

	/** The kind of weapon you have out, from the game's own list of attack styles for it. */
	private WeaponStyle readWeapon()
	{
		int category = client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);
		if (weapon != null && category == weaponCategory)
		{
			return weapon;
		}
		weaponCategory = category;
		if (category == BLADED_STAFF)
		{
			return WeaponStyle.MAGIC;
		}
		List<String> names = new ArrayList<>();
		int styles = client.getEnum(EnumID.WEAPON_STYLES).getIntValue(category);
		if (styles != -1)
		{
			for (int style : client.getEnum(styles).getIntVals())
			{
				names.add(client.getStructComposition(style).getStringValue(ParamID.ATTACK_STYLE_NAME));
			}
		}
		return WeaponStyle.of(names);
	}

	void trackWeapon(WeaponStyle now, int tick)
	{
		if (now != weapon)
		{
			weapon = now;
			weaponSince = tick;
		}
		weaponSettled = tick - weaponSince >= WEAPON_TICKS;
	}

	/** Is this skill's boost any use with the weapon you have out? */
	boolean matchesWeapon(Skill skill)
	{
		return !config.reminderMatchWeapon() || (weaponSettled && weapon.uses(skill));
	}

	private boolean inCombat()
	{
		return combatTracker.inCombat();
	}

	int minimum(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return config.reminderAttack();
			case STRENGTH:
				return config.reminderStrength();
			case DEFENCE:
				return config.reminderDefence();
			case RANGED:
				return config.reminderRanged();
			case MAGIC:
				return config.reminderMagic();
			default:
				return 0;
		}
	}

	/**
	 * Is this skill's boost below your minimum right now (and should we be reminding)?
	 */
	boolean below(Skill skill)
	{
		boolean belowNow = belowIgnoringDelay(skill);
		synchronized (belowSince)
		{
			if (!belowNow)
			{
				belowSince.remove(skill);
				return false;
			}
			long now = System.currentTimeMillis();
			long since = belowSince.computeIfAbsent(skill, k -> now);
			// Wait out the delay first (e.g. after a brew, while you restore). It keeps counting while you have
			// another kind of weapon out, so swapping back doesn't start it again.
			return now - since >= config.reminderDelay() * 1000L && matchesWeapon(skill);
		}
	}

	private boolean belowIgnoringDelay(Skill skill)
	{
		if (!config.reminderEnabled())
		{
			return false;
		}
		int min = minimum(skill);
		if (min <= 0 || (config.reminderOnlyInCombat() && !inCombat()))
		{
			return false;
		}
		int boost = client.getBoostedSkillLevel(skill) - client.getRealSkillLevel(skill);
		return boost < min;
	}

	/**
	 * Potions to drink, grouped (one per potion), for the skills that are below their minimum.
	 * As of the last game tick.
	 */
	List<Need> needs()
	{
		return cachedNeeds;
	}

	private List<Need> computeNeeds()
	{
		Map<String, Need> byPotion = new LinkedHashMap<>();
		for (Skill skill : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC})
		{
			if (!below(skill))
			{
				continue;
			}
			int[] potion = potionFor(skill);
			String name = cleanName(itemManager.getItemComposition(potion[0]).getName());
			Need need = byPotion.computeIfAbsent(name, k ->
			{
				Need n = new Need();
				n.potionItemId = potion[0];
				n.potionName = k;
				return n;
			});
			need.skills.add(skill);
		}
		return new ArrayList<>(byPotion.values());
	}

	/**
	 * The best potion in your inventory for this skill, else a standard one. Returns {itemId}.
	 */
	private int[] potionFor(Skill skill)
	{
		String[] wanted;
		int fallback;
		switch (skill)
		{
			case RANGED:
				wanted = new String[]{"divine bastion", "bastion potion", "divine ranging", "ranging potion", "overload", "smelling salts"};
				fallback = ItemID._4DOSERANGERSPOTION;
				break;
			case MAGIC:
				wanted = new String[]{"divine battlemage", "battlemage potion", "divine magic", "magic potion", "saturated heart",
					"imbued heart", "forgotten brew", "ancient brew", "overload", "smelling salts"};
				fallback = ItemID._4DOSE1MAGIC;
				break;
			case ATTACK:
				wanted = new String[]{"divine super combat", "super combat", "overload", "smelling salts", "divine super attack",
					"super attack", "combat potion", "attack potion"};
				fallback = ItemID._4DOSE2COMBAT;
				break;
			case STRENGTH:
				wanted = new String[]{"divine super combat", "super combat", "overload", "smelling salts", "divine super strength",
					"super strength", "combat potion", "strength potion"};
				fallback = ItemID._4DOSE2COMBAT;
				break;
			default:
				wanted = new String[]{"divine super combat", "super combat", "overload", "smelling salts", "divine super defence",
					"super defence", "defence potion"};
				fallback = ItemID._4DOSE2COMBAT;
				break;
		}

		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv != null)
		{
			// Names of the usable items you're carrying: not noted, and no heart while it's cooling down
			boolean heartCooling = timers.snapshot().containsKey(TimerType.IMBUED_HEART);
			List<Item> usable = new ArrayList<>();
			List<String> names = new ArrayList<>();
			for (Item item : inv.getItems())
			{
				if (item.getId() <= 0)
				{
					continue;
				}
				ItemComposition comp = itemManager.getItemComposition(item.getId());
				String name = comp.getName().toLowerCase();
				if (comp.getNote() != -1 || (heartCooling && name.contains("heart")))
				{
					continue;
				}
				usable.add(item);
				names.add(name);
			}
			for (String want : wanted)
			{
				for (int i = 0; i < usable.size(); i++)
				{
					if (names.get(i).contains(want))
					{
						return new int[]{usable.get(i).getId()};
					}
				}
			}
		}
		return new int[]{fallback};
	}

	/** "Ranging potion(4)" -> "Ranging potion" */
	static String cleanName(String name)
	{
		return DOSE_SUFFIX.matcher(name).replaceAll("");
	}
}
