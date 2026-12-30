package com.boostinfo;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import org.junit.Before;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class BoostMinimumTest
{
	private final Client client = mock(Client.class);
	private final BoostInfoConfig config = mock(BoostInfoConfig.class);
	private final TimerTracker timers = mock(TimerTracker.class);
	private final Map<TimerType, TimerTracker.ActiveTimer> active = new EnumMap<>(TimerType.class);
	private final ItemManager items = mock(ItemManager.class);
	private final BoostChoice choice = new BoostChoice(client, items, mock(ConfigManager.class));
	private final PotionReminder reminder = new PotionReminder(client, config, items, null, timers, choice);

	@Before
	public void setup()
	{
		when(config.reminderEnabled()).thenReturn(true);
		when(config.skillIconStyle()).thenReturn(SkillIconStyle.GAME);
		when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(22);
		when(timers.snapshot()).thenReturn(active);
		ItemComposition potion = mock(ItemComposition.class);
		ItemContainer inventory = mock(ItemContainer.class);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inventory);
		when(inventory.getItems()).thenReturn(new Item[]{new Item(ItemID.RAIDS_VIAL_OVERLOAD_STRONG_4, 1)});
		when(potion.getNote()).thenReturn(-1);
		when(potion.getName()).thenReturn("Overload (+)(4)");
		when(items.getItemComposition(anyInt())).thenReturn(potion);
	}

	private void checkCoverage(TimerType type, Skill... skills)
	{
		Set<Skill> expected = EnumSet.noneOf(Skill.class);
		java.util.Collections.addAll(expected, skills);
		for (Skill skill : Skill.values())
		{
			assertEquals(type + " " + skill, expected.contains(skill),
				PotionReminder.covered(skill, EnumSet.of(type)));
		}
	}

	@Test
	public void timedBoostsOnlyCoverTheirOwnStats()
	{
		checkCoverage(TimerType.DIVINE_COMBAT, Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
		checkCoverage(TimerType.DIVINE_BASTION, Skill.RANGED, Skill.DEFENCE);
		checkCoverage(TimerType.DIVINE_BATTLEMAGE, Skill.MAGIC, Skill.DEFENCE);
		checkCoverage(TimerType.DIVINE_ATTACK, Skill.ATTACK);
		checkCoverage(TimerType.DIVINE_STRENGTH, Skill.STRENGTH);
		checkCoverage(TimerType.DIVINE_DEFENCE, Skill.DEFENCE);
		checkCoverage(TimerType.DIVINE_RANGING, Skill.RANGED);
		checkCoverage(TimerType.DIVINE_MAGIC, Skill.MAGIC);
		checkCoverage(TimerType.IMBUED_HEART, Skill.MAGIC);
		checkCoverage(TimerType.MOONLIGHT_POTION, Skill.DEFENCE);
		checkCoverage(TimerType.STAMINA);
		for (TimerType type : EnumSet.of(TimerType.OVERLOAD, TimerType.OVERLOAD_RAID,
			TimerType.BLIGHTED_OVERLOAD, TimerType.SMELLING_SALTS))
		{
			checkCoverage(type, Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC);
		}
	}

	@Test
	public void divineRangingAtThirteenWithMinimumFifteen()
	{
		when(config.reminderRanged()).thenReturn(15);
		when(client.getBoostedSkillLevel(Skill.RANGED)).thenReturn(112);
		when(client.getRealSkillLevel(Skill.RANGED)).thenReturn(99);
		TimerTracker.ActiveTimer divine = new TimerTracker.ActiveTimer();
		divine.endTick = 220;
		active.put(TimerType.DIVINE_RANGING, divine);
		when(timers.secondsLeft(divine)).thenReturn(132.0);
		reminder.onGameTick(null);
		assertTrue(reminder.needs().isEmpty());
		StatBoostsOverlay overlay = new StatBoostsOverlay(client, config, mock(SkillIconManager.class),
			null, timers, reminder, null, null, null);
		Entry row = overlay.statEntries().get(0);
		assertEquals("+13", row.value);
		assertEquals(Colors.GOOD, row.color);
		assertFalse(row.fading);

		when(config.timedBoosts()).thenReturn(true);
		when(config.timedDivine()).thenReturn(true);
		when(config.timedBoostSeconds()).thenReturn(10);
		divine.endTick = 10;
		TimedBoostReminder timed = new TimedBoostReminder(client, config, items, timers, null, choice);
		timed.onGameTick(null);
		assertTrue(timed.flashing(TimerType.DIVINE_RANGING));
		assertEquals("Divine ranging ends in 6", timed.needs().get(0).label());
		active.clear();
		reminder.onGameTick(null);
		assertEquals(1, reminder.needs().size());
	}

	@Test
	public void heartCooldownSuppressesMagicThroughDecayAndOverlappingTimers()
	{
		when(config.reminderMagic()).thenReturn(20);
		active.put(TimerType.IMBUED_HEART, new TimerTracker.ActiveTimer());
		when(client.getBoostedSkillLevel(Skill.MAGIC)).thenReturn(13);
		reminder.onGameTick(null);
		when(client.getBoostedSkillLevel(Skill.MAGIC)).thenReturn(9);
		reminder.onGameTick(null);
		assertTrue(reminder.needs().isEmpty());
		active.put(TimerType.DIVINE_MAGIC, new TimerTracker.ActiveTimer());
		active.remove(TimerType.IMBUED_HEART);
		reminder.onGameTick(null);
		assertTrue(reminder.needs().isEmpty());
		active.clear();
		reminder.onGameTick(null);
		assertEquals(1, reminder.needs().size());
	}

	@Test
	public void freshOrdinaryDosesBelowMinimumWaitForFirstDropAndResetOnRedose()
	{
		when(config.reminderAttack()).thenReturn(20);
		when(config.reminderStrength()).thenReturn(20);
		when(config.reminderDefence()).thenReturn(20);
		when(config.reminderRanged()).thenReturn(15);
		when(config.reminderMagic()).thenReturn(20);
		Set<Skill> skills = EnumSet.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC);
		reminder.onGameTick(null);
		for (int boost : new int[]{13, 13, 12, 11, 13})
		{
			for (Skill skill : skills)
			{
				when(client.getBoostedSkillLevel(skill)).thenReturn(boost);
			}
			reminder.onGameTick(null);
			if (boost == 13)
			{
				assertTrue(reminder.needs().isEmpty());
			}
			else
			{
				assertEquals(skills, EnumSet.copyOf(reminder.needs().get(0).skills));
			}
		}
	}

	@Test
	public void ordinaryBoostAboveMinimumWaitsUntilStrictlyBelow()
	{
		when(config.reminderRanged()).thenReturn(11);
		for (int boost = 13; boost >= 10; boost--)
		{
			when(client.getBoostedSkillLevel(Skill.RANGED)).thenReturn(boost);
			reminder.onGameTick(null);
			assertEquals(boost >= 11, reminder.needs().isEmpty());
		}
	}
}
