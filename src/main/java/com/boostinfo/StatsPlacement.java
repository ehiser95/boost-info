package com.boostinfo;

import lombok.RequiredArgsConstructor;

/**
 * Where the stat boosts are shown: their own list, or combined into another list.
 */
@RequiredArgsConstructor
public enum StatsPlacement
{
	OWN_LIST("Their own list", null),
	WITH_POTION_TIMERS("With potion timers", ListGroups.Kind.POTIONS),
	WITH_OTHER_TIMERS("With other timers", ListGroups.Kind.OTHER);

	private final String name;
	/** The list this joins, or null for its own list. */
	final ListGroups.Kind target;

	@Override
	public String toString()
	{
		return name;
	}
}
