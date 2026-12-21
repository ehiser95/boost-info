package com.boostinfo;

import lombok.RequiredArgsConstructor;

/**
 * Where the potion timers are shown: their own list, or combined into another list.
 */
@RequiredArgsConstructor
public enum TimersPlacement
{
	OWN_LIST("Their own list", null),
	WITH_STAT_BOOSTS("With stat boosts", ListGroups.Kind.STATS),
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
