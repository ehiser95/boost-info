package com.boostinfo;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;

/** RuneScape profile preferences, independent for each skill a dose boosts. */
@Singleton
final class BoostChoice
{
	private static final String[] RANGED = {
		"divine bastion", "bastion potion", "divine ranging", "ranging potion", "overload", "smelling salts"};
	private static final String[] MAGIC = {
		"divine battlemage", "battlemage potion", "divine magic", "magic potion", "saturated heart",
		"imbued heart", "forgotten brew", "ancient brew", "overload", "smelling salts"};
	private static final String[] ATTACK = {
		"divine super combat", "super combat", "overload", "smelling salts", "divine super attack",
		"super attack", "combat potion", "attack potion"};
	private static final String[] STRENGTH = {
		"divine super combat", "super combat", "overload", "smelling salts", "divine super strength",
		"super strength", "combat potion", "strength potion"};
	private static final String[] DEFENCE = {
		"divine super combat", "super combat", "overload", "smelling salts", "divine super defence",
		"super defence", "defence potion", "bastion potion", "battlemage potion", "moonlight potion"};

	private static final Map<Skill, String[]> PRIORITY = Map.of(
		Skill.ATTACK, ATTACK, Skill.STRENGTH, STRENGTH, Skill.DEFENCE, DEFENCE,
		Skill.RANGED, RANGED, Skill.MAGIC, MAGIC);

	private final Client client;
	private final ItemManager items;
	private final ConfigManager config;
	private String profile;
	private final Map<Skill, String> preferred = new EnumMap<>(Skill.class);
	private final Map<Skill, Long> usedAt = new EnumMap<>(Skill.class);
	private final List<Attempt> pending = new ArrayList<>();

	private static final class Attempt
	{
		final String name;
		final int before;
		final int tick;

		Attempt(String name, int before, int tick)
		{
			this.name = name;
			this.before = before;
			this.tick = tick;
		}
	}

	@Inject
	BoostChoice(Client client, ItemManager items, ConfigManager config)
	{
		this.client = client;
		this.items = items;
		this.config = config;
	}

	void reset()
	{
		profile = null;
		pending.clear();
		preferred.clear();
		usedAt.clear();
	}

	private static String key(Skill skill)
	{
		return "lastBoost_" + skill.name();
	}

	// Re-read after a hop or login. Never carry a pending click into another profile.
	private void syncProfile()
	{
		String current = config.getRSProfileKey();
		if (Objects.equals(current, profile))
		{
			return;
		}
		reset();
		profile = current;
		if (profile != null)
		{
			for (Skill skill : PRIORITY.keySet())
			{
				String name = config.getRSProfileConfiguration(BoostInfoConfig.GROUP, key(skill));
				if (name != null && rank(name, skill) < Integer.MAX_VALUE)
				{
					preferred.put(skill, name);
				}
			}
		}
	}

	private static int rank(String name, Skill skill)
	{
		String[] order = PRIORITY.get(skill);
		for (int i = 0; i < order.length; i++)
		{
			if (name.contains(order[i]))
			{
				return i;
			}
		}
		return Integer.MAX_VALUE;
	}

	private String usableName(int id)
	{
		if (id <= 0)
		{
			return null;
		}
		ItemComposition comp = items.getItemComposition(id);
		return comp.getNote() == -1 ? comp.getName().toLowerCase(Locale.ROOT) : null;
	}

	void clicked(String action, int id)
	{
		if (!"Drink".equalsIgnoreCase(action) && !"Invigorate".equalsIgnoreCase(action)
			&& !"Smell".equalsIgnoreCase(action) && !"Sniff".equalsIgnoreCase(action))
		{
			return;
		}
		String raw = usableName(id);
		if (raw == null)
		{
			return;
		}
		String name = PotionReminder.cleanName(raw);
		if (PRIORITY.keySet().stream().noneMatch(skill -> rank(name, skill) < Integer.MAX_VALUE))
		{
			return;
		}
		syncProfile();
		int before = remaining(name);
		if (before > 0)
		{
			pending.removeIf(a -> a.name.equals(name));
			pending.add(new Attempt(name, before, client.getTickCount()));
		}
	}

	// A dose can be in any slot, including another bottle of the same potion.
	// Hearts keep their item ID, so confirm the transition to cooldown instead.
	private int remaining(String name)
	{
		if (name.endsWith("heart"))
		{
			return client.getVarbitValue(VarbitID.IMBUED_HEART_TIMER) == 0 ? 1 : 0;
		}
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return -1;
		}
		int doses = 0;
		for (Item item : inv.getItems())
		{
			String raw = usableName(item.getId());
			if (raw != null && name.equals(PotionReminder.cleanName(raw)))
			{
				doses += raw.equals(name) ? 1 : Character.digit(raw.charAt(raw.length() - 2), 10);
			}
		}
		return doses;
	}

	void confirm()
	{
		if (pending.isEmpty())
		{
			return;
		}
		syncProfile();
		for (Iterator<Attempt> it = pending.iterator(); it.hasNext();)
		{
			Attempt attempt = it.next();
			if (client.getTickCount() - attempt.tick > 5)
			{
				it.remove();
			}
			else if (remaining(attempt.name) == attempt.before - 1)
			{
				for (Skill skill : PRIORITY.keySet())
				{
					if (rank(attempt.name, skill) < Integer.MAX_VALUE)
					{
						String previous = preferred.put(skill, attempt.name);
						if (profile != null && !attempt.name.equals(previous))
						{
							config.setRSProfileConfiguration(BoostInfoConfig.GROUP, key(skill), attempt.name);
						}
						usedAt.put(skill, System.currentTimeMillis());
					}
				}
				it.remove();
			}
		}
	}

	Item select(Skill skill, boolean heartCooling)
	{
		syncProfile();
		return select(skill, Set.of(skill), heartCooling, null);
	}

	// A timed reminder needs one replacement that covers the expired boost.
	Item replacement(TimerType type, long endedAt, Set<TimerType> active)
	{
		syncProfile();
		Set<Skill> skills = type.getHeldSkills();
		if (type == TimerType.IMBUED_HEART || type == TimerType.MOONLIGHT_POTION)
		{
			skills = Set.of(type == TimerType.IMBUED_HEART ? Skill.MAGIC : Skill.DEFENCE);
		}
		for (Skill skill : skills)
		{
			if (usedAt.getOrDefault(skill, -1L) >= endedAt || PotionReminder.covered(skill, active))
			{
				return null;
			}
		}
		return select(skills.iterator().next(), skills, active.contains(TimerType.IMBUED_HEART), type);
	}

	private Item select(Skill skill, Set<Skill> required, boolean heartCooling, TimerType expired)
	{
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return null;
		}
		Item best = null;
		int bestRank = Integer.MAX_VALUE;
		for (Item item : inv.getItems())
		{
			String raw = usableName(item.getId());
			if (raw == null || (heartCooling && raw.endsWith("heart")))
			{
				continue;
			}
			String name = PotionReminder.cleanName(raw);
			if (required.size() > 1 && required.stream().anyMatch(s -> rank(name, s) == Integer.MAX_VALUE))
			{
				continue;
			}
			if (name.equals(preferred.get(skill)))
			{
				return item;
			}
			int rank = expired != null && TimedBoostReminder.gives(expired, name) ? -1 : rank(name, skill);
			if (rank < bestRank)
			{
				bestRank = rank;
				best = item;
			}
		}
		return best;
	}
}
