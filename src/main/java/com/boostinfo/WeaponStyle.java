package com.boostinfo;

import java.util.Collection;
import net.runelite.api.Skill;

/** The kind of combat your equipped weapon is for. */
enum WeaponStyle
{
	MELEE,
	RANGED,
	MAGIC;

	/**
	 * From the names of a weapon's attack styles. Any staff counts as magic, whichever style is picked,
	 * because you can cast spells by hand with it. Salamanders do all three and count as ranged.
	 */
	static WeaponStyle of(Collection<String> styleNames)
	{
		if (styleNames.contains("Ranging"))
		{
			return RANGED;
		}
		return styleNames.contains("Casting") ? MAGIC : MELEE;
	}

	/** Does a boost to this skill matter for this weapon? Defence goes with melee, as it's the super combat's boost. */
	boolean uses(Skill skill)
	{
		switch (skill)
		{
			case RANGED:
				return this == RANGED;
			case MAGIC:
				return this == MAGIC;
			default:
				return this == MELEE;
		}
	}
}
