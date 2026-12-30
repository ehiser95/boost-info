package com.boostinfo;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import com.google.common.collect.ImmutableSet;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Compact list of boosted (and drained) stats. Default spot: bottom right, above the chatbox, next to the inventory.
 */
@Singleton
public class StatBoostsOverlay extends OverlayPanel
{
	private static final Set<Skill> COMBAT = ImmutableSet.of(
		Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC, Skill.PRAYER);

	private static final Set<Skill> NON_COMBAT = ImmutableSet.of(
		Skill.MINING, Skill.AGILITY, Skill.SMITHING, Skill.HERBLORE, Skill.FISHING, Skill.THIEVING,
		Skill.COOKING, Skill.CRAFTING, Skill.FIREMAKING, Skill.FLETCHING, Skill.WOODCUTTING, Skill.RUNECRAFT,
		Skill.SLAYER, Skill.FARMING, Skill.CONSTRUCTION, Skill.HUNTER, Skill.SAILING);

	private final Client client;
	private final BoostInfoConfig config;
	private final SkillIconManager skillIconManager;
	private final StatDecayTracker decay;
	private final TimerTracker timers;
	private final PotionReminder reminder;
	private final TimerEntries timerEntries;
	private final CombatTracker combat;
	private final ListGroups groups;

	@Inject
	StatBoostsOverlay(Client client, BoostInfoConfig config, SkillIconManager skillIconManager,
		StatDecayTracker decay, TimerTracker timers, PotionReminder reminder, TimerEntries timerEntries,
		CombatTracker combat, ListGroups groups)
	{
		this.combat = combat;
		this.groups = groups;
		this.reminder = reminder;
		this.timerEntries = timerEntries;
		this.client = client;
		this.config = config;
		this.skillIconManager = skillIconManager;
		this.decay = decay;
		this.timers = timers;
		setPosition(OverlayPosition.ABOVE_CHATBOX_RIGHT);
	}

	private String skillName(Skill skill)
	{
		if (!config.shortNames())
		{
			return skill.getName();
		}
		switch (skill)
		{
			case ATTACK:
				return "Atk";
			case STRENGTH:
				return "Str";
			case DEFENCE:
				return "Def";
			case RANGED:
				return "Rng";
			case MAGIC:
				return "Mg";
			case PRAYER:
				return "Pray";
			default:
				return skill.getName();
		}
	}

	private Color nameColour(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return config.attackColour();
			case STRENGTH:
				return config.strengthColour();
			case DEFENCE:
				return config.defenceColour();
			case RANGED:
				return config.rangedColour();
			case MAGIC:
				return config.magicColour();
			default:
				return null;
		}
	}

	/**
	 * Sample boosts for the preview, coloured exactly like real ones would be.
	 */
	private List<Entry> previewEntries()
	{
		List<Entry> entries = new ArrayList<>();
		// Values picked to show each colour level: healthy, level 1, level 2, level 3, and a reminder / drain
		int[][] samples = {
			{Skill.ATTACK.ordinal(), 17}, {Skill.STRENGTH.ordinal(), Math.max(1, config.tier1Boost())},
			{Skill.DEFENCE.ordinal(), Math.max(1, config.tier2Boost())}, {Skill.RANGED.ordinal(), Math.max(1, config.tier3Boost())},
		};
		for (int[] sample : samples)
		{
			Skill skill = Skill.values()[sample[0]];
			int boost = sample[1];
			Color color = Colors.GOOD;
			boolean flash = false;
			if (config.tier1Enabled() && boost <= config.tier1Boost())
			{
				color = config.tier1Colour();
				flash = config.tier1Flash();
			}
			if (config.tier2Enabled() && boost <= config.tier2Boost())
			{
				color = config.tier2Colour();
				flash = config.tier2Flash();
			}
			if (config.tier3Enabled() && boost <= config.tier3Boost())
			{
				color = config.tier3Colour();
				flash = config.tier3Flash();
			}
			entries.add(sampleEntry(skill, boost, color, flash));
		}
		// Magic: below your reminder minimum (red, flashing) if the reminder is on, otherwise a drained stat
		boolean reminder = config.reminderEnabled() && config.reminderMagic() > 0;
		if (reminder || config.showDrains())
		{
			entries.add(sampleEntry(Skill.MAGIC, reminder ? 0 : -4, Colors.WARN, reminder));
		}
		// A looping sample countdown, so you can see the drop timer and its last 10 seconds
		double seconds = 60 - (System.currentTimeMillis() % 60_000) / 1000.0;
		for (Entry e : entries)
		{
			if (e.value.startsWith("+") && !"+0".equals(e.value))
			{
				DropTimer.apply(e, seconds, 60, config);
			}
		}
		return entries;
	}

	/**
	 * The skill's icon in your chosen style. The game icons use the larger 25 px artwork so they
	 * shrink down cleanly.
	 */
	private BufferedImage skillIcon(Skill skill)
	{
		SkillIconStyle style = config.skillIconStyle();
		if (style != SkillIconStyle.GAME && HdSkillIcons.covers(skill))
		{
			return HdSkillIcons.get(style, skill);
		}
		return skillIconManager.getSkillImage(skill, false);
	}

	private Entry sampleEntry(Skill skill, int boost, Color color, boolean flash)
	{
		Entry e = new Entry(skillIcon(skill), skillName(skill),
			(boost >= 0 ? "+" : "") + boost, color, flash, -1);
		e.nameColor = nameColour(skill);
		return e;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.preview() && config.showMode() == ShowMode.IN_COMBAT && !combat.inCombat())
		{
			return null;
		}
		if (!groups.drawsOwnBox(ListGroups.Kind.STATS))
		{
			// Combined into another list, which draws these rows
			return null;
		}

		List<Entry> entries = new ArrayList<>();
		boolean anyTimers = false;
		entries.addAll(statEntries());
		if (groups.shownIn(ListGroups.Kind.POTIONS, ListGroups.Kind.STATS))
		{
			entries.addAll(timerEntries.potionTimers());
			anyTimers = true;
		}
		if (groups.shownIn(ListGroups.Kind.OTHER, ListGroups.Kind.STATS))
		{
			entries.addAll(timerEntries.otherTimers());
			anyTimers = true;
		}
		if (entries.isEmpty())
		{
			return null;
		}
		Layouts.fill(panelComponent, config, config.layout(), config.statsOrientation(), entries, anyTimers);
		return DropTimer.draw(graphics, config.layout(), entries, () -> super.render(graphics));
	}

	/**
	 * The stat boost rows (sample rows in Preview). Also used by whichever list these are combined into.
	 * Client thread.
	 */
	List<Entry> statEntries()
	{
		if (config.preview())
		{
			return previewEntries();
		}

		Map<TimerType, TimerTracker.ActiveTimer> active = timers.snapshot();
		List<Entry> entries = new ArrayList<>();

		for (Skill skill : Skill.values())
		{
			// Prayer only counts when boosted above its base level (low prayer points are not a drain)
			boolean combat = COMBAT.contains(skill);
			if (!combat && !(config.showNonCombat() && NON_COMBAT.contains(skill)))
			{
				continue;
			}

			int boost = client.getBoostedSkillLevel(skill) - client.getRealSkillLevel(skill);
			boolean needsPotion = reminder.below(skill, active.keySet());
			if ((boost == 0 && !needsPotion) || (skill == Skill.PRAYER && boost < 0))
			{
				continue;
			}

			Color color;
			boolean flash = false;
			// Whether this boost will drop by 1 when the drop timer runs out
			boolean decaying = false;
			if (boost < 0 && !needsPotion)
			{
				if (!config.showDrains())
				{
					continue;
				}
				color = Colors.WARN;
			}
			else if (boost <= 0)
			{
				// Below your minimum with no boost at all: red and flashing
				color = Colors.WARN;
				flash = true;
			}
			else
			{
				// Time until this boost is gone: held by an active potion timer, else natural decay
				TimerType holder = null;
				double held = -1;
				for (Map.Entry<TimerType, TimerTracker.ActiveTimer> e : active.entrySet())
				{
					if (e.getKey().getHeldSkills().contains(skill))
					{
						double s = timers.secondsLeft(e.getValue());
						if (s > held)
						{
							held = s;
							holder = e.getKey();
						}
					}
				}

				decaying = holder == null && skill != Skill.PRAYER;
				double secondsLeft = held;
				if (holder == null)
				{
					int decayTicks = decay.ticksUntilExpired(boost);
					secondsLeft = decayTicks < 0 ? -1 : decayTicks * 0.6;
				}

				if (config.showMode() == ShowMode.WHEN_LOW && !needsPotion
					&& (secondsLeft < 0 || secondsLeft > config.statsThreshold()))
				{
					continue;
				}

				color = secondsLeft >= 0 && secondsLeft <= config.statsThreshold()
					? Colors.LOW : Colors.GOOD;

				// Your colour levels: the lowest one the boost has reached wins
				if (config.tier1Enabled() && boost <= config.tier1Boost())
				{
					color = config.tier1Colour();
					flash = config.tier1Flash();
				}
				if (config.tier2Enabled() && boost <= config.tier2Boost())
				{
					color = config.tier2Colour();
					flash = config.tier2Flash();
				}
				if (config.tier3Enabled() && boost <= config.tier3Boost())
				{
					color = config.tier3Colour();
					flash = config.tier3Flash();
				}
				if (needsPotion)
				{
					color = Colors.WARN;
					flash = true;
				}

				if (holder != null && holder.isRefreshing() && config.refreshWarning() && config.refreshWarningOnStats())
				{
					int toRefresh = timers.ticksToRefresh(active.get(holder));
					if (toRefresh > 0 && toRefresh <= config.refreshWarningTicks())
					{
						color = Colors.WARN;
					}
				}
			}

			Entry entry = new Entry(skillIcon(skill), skillName(skill),
				(boost >= 0 ? "+" : "") + boost, color, flash, -1);
			entry.nameColor = nameColour(skill);
			if (decaying)
			{
				double seconds = decay.secondsToNextDrop();
				DropTimer.apply(entry, seconds, decay.dropInterval() * 0.6, config);
			}
			entries.add(entry);
		}

		return entries;
	}
}
