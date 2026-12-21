package com.boostinfo;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Works out which on-screen list shows which entries when lists are combined with the
 * "Show ... in" settings. Joins chain (potion timers into stat boosts, other timers into potion
 * timers: all three end up in the stat boosts list). If lists point at each other, the first of
 * them in the order stat boosts, potion timers, other timers hosts the combined list.
 */
@Singleton
class ListGroups
{
	enum Kind
	{
		STATS, POTIONS, OTHER
	}

	private final BoostInfoConfig config;

	@Inject
	ListGroups(BoostInfoConfig config)
	{
		this.config = config;
	}

	/** The list this one joins directly, or itself if it has its own list. */
	private Kind target(Kind kind)
	{
		Kind t;
		switch (kind)
		{
			case STATS:
				t = config.statsPlacement().target;
				break;
			case POTIONS:
				t = config.timersPlacement().target;
				break;
			default:
				switch (config.otherPlacement())
				{
					case WITH_POTION_TIMERS:
						t = Kind.POTIONS;
						break;
					case WITH_STAT_BOOSTS:
						t = Kind.STATS;
						break;
					default:
						t = null;
						break;
				}
				break;
		}
		// Joining "itself" can't happen from the menus, but treat it as its own list
		return t == null ? kind : t;
	}

	/** The list whose box shows this list's entries. */
	Kind host(Kind kind)
	{
		Kind cur = kind;
		boolean[] seen = new boolean[Kind.values().length];
		while (!seen[cur.ordinal()])
		{
			seen[cur.ordinal()] = true;
			Kind next = target(cur);
			if (next == cur)
			{
				return cur;
			}
			cur = next;
		}
		// A loop: the earliest list in the loop hosts it
		Kind start = cur;
		Kind best = cur;
		do
		{
			if (cur.ordinal() < best.ordinal())
			{
				best = cur;
			}
			cur = target(cur);
		}
		while (cur != start);
		return best;
	}

	/** Does this list draw its own box (it hosts itself, and maybe others)? */
	boolean drawsOwnBox(Kind kind)
	{
		return host(kind) == kind;
	}

	/** Is this list shown in the host's box? */
	boolean shownIn(Kind kind, Kind host)
	{
		return host(kind) == host;
	}
}
