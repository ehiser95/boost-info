package com.boostinfo;

import java.util.Arrays;
import net.runelite.api.Skill;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PotionReminderTest
{
	private final PotionReminder reminder = new PotionReminder(null, new BoostInfoConfig()
	{
	}, null, null, null, null);

	@Test
	public void readsTheWeaponFromItsAttackStyles()
	{
		assertEquals(WeaponStyle.RANGED, WeaponStyle.of(Arrays.asList("Ranging", "Ranging", "Other", "Longrange")));
		assertEquals(WeaponStyle.MAGIC, WeaponStyle.of(Arrays.asList("Casting", "Casting", "Other", "Defensive")));
		assertEquals(WeaponStyle.MAGIC,
			WeaponStyle.of(Arrays.asList("Accurate", "Aggressive", "Other", "Defensive", "Casting", "Defensive")));
		assertEquals(WeaponStyle.MELEE, WeaponStyle.of(Arrays.asList("Accurate", "Aggressive", "Controlled", "Defensive")));
	}

	@Test
	public void onlyMeleeWeaponsNeedMeleeBoosts()
	{
		for (Skill skill : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE})
		{
			assertTrue(WeaponStyle.MELEE.uses(skill));
			assertFalse(WeaponStyle.RANGED.uses(skill));
			assertFalse(WeaponStyle.MAGIC.uses(skill));
		}
		assertTrue(WeaponStyle.RANGED.uses(Skill.RANGED));
		assertTrue(WeaponStyle.MAGIC.uses(Skill.MAGIC));
		assertFalse(WeaponStyle.MELEE.uses(Skill.RANGED));
	}

	@Test
	public void aQuickSwapDoesNotRemind()
	{
		reminder.trackWeapon(WeaponStyle.RANGED, 100);
		reminder.trackWeapon(WeaponStyle.RANGED, 110);
		assertTrue(reminder.matchesWeapon(Skill.RANGED));
		assertFalse(reminder.matchesWeapon(Skill.ATTACK));

		// Out for a special attack and back
		reminder.trackWeapon(WeaponStyle.MELEE, 111);
		reminder.trackWeapon(WeaponStyle.MELEE, 113);
		assertFalse(reminder.matchesWeapon(Skill.ATTACK));
		reminder.trackWeapon(WeaponStyle.RANGED, 114);
		assertFalse(reminder.matchesWeapon(Skill.ATTACK));

		// Kept on
		reminder.trackWeapon(WeaponStyle.MELEE, 120);
		reminder.trackWeapon(WeaponStyle.MELEE, 125);
		assertTrue(reminder.matchesWeapon(Skill.ATTACK));
	}
}
