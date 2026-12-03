package com.boostinfo;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Decides, once a tick, whether to show the "Summon thrall!" reminder.
 */
@Singleton
class ThrallReminder
{
	private static final int ARCEUUS_SPELLBOOK = 3;
	/** Resurrect Lesser Thrall needs 38 Magic. */
	private static final int THRALL_MAGIC_LEVEL = 38;
	/**
	 * After you click a thrall spell, hide the reminder for up to this many ticks while the thrall
	 * rises (or the old one is replaced), so it doesn't flash up in between.
	 */
	private static final int CAST_GRACE_TICKS = 10;
	private static final Set<Integer> THRALL_SPELLS = ImmutableSet.of(
		InterfaceID.MagicSpellbook.RESURRECT_LESSER_GHOST,
		InterfaceID.MagicSpellbook.RESURRECT_LESSER_SKELETON,
		InterfaceID.MagicSpellbook.RESURRECT_LESSER_ZOMBIE,
		InterfaceID.MagicSpellbook.RESURRECT_SUPERIOR_GHOST,
		InterfaceID.MagicSpellbook.RESURRECT_SUPERIOR_SKELETON,
		InterfaceID.MagicSpellbook.RESURRECT_SUPERIOR_ZOMBIE,
		InterfaceID.MagicSpellbook.RESURRECT_GREATER_GHOST,
		InterfaceID.MagicSpellbook.RESURRECT_GREATER_SKELETON,
		InterfaceID.MagicSpellbook.RESURRECT_GREATER_ZOMBIE);

	private final Client client;
	private final BoostInfoConfig config;
	private final CombatTracker combatTracker;

	private boolean thrallUp;
	/** The game's own "thrall active" flag last tick. */
	private boolean varbitUp;
	/** Tick until which a just-clicked thrall spell counts as your thrall being up, or -1. */
	private int castGraceUntil = -1;
	/** When your last thrall ran out (epoch millis), or -1 if none has since you logged in. */
	private long expiredAt = -1;
	private volatile boolean show;
	/** When the reminder started showing this time (epoch millis), or -1 while it's not wanted. */
	private long shownSince = -1;

	@Inject
	ThrallReminder(Client client, BoostInfoConfig config, CombatTracker combatTracker)
	{
		this.client = client;
		this.config = config;
		this.combatTracker = combatTracker;
	}

	/** Should the reminder be on screen now? */
	boolean show()
	{
		return show;
	}

	void reset()
	{
		thrallUp = false;
		varbitUp = false;
		castGraceUntil = -1;
		expiredAt = -1;
		shownSince = -1;
		show = false;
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
	public void onMenuOptionClicked(MenuOptionClicked e)
	{
		if (THRALL_SPELLS.contains(e.getMenuEntry().getParam1()))
		{
			// Hide it right away instead of waiting for the thrall to appear
			castGraceUntil = client.getTickCount() + CAST_GRACE_TICKS;
			show = false;
		}
	}

	@Subscribe
	public void onGameTick(GameTick e)
	{
		boolean nowVarbitUp = client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE) != 0;
		if (castGraceUntil >= 0 && (client.getTickCount() > castGraceUntil || (nowVarbitUp && !varbitUp)))
		{
			// The new thrall is up (or the cast didn't happen): stop covering for it
			castGraceUntil = -1;
		}
		varbitUp = nowVarbitUp;
		// Counts as up while a cast you just clicked goes through, even if the old thrall drops first
		boolean up = nowVarbitUp || castGraceUntil >= 0;
		if (up)
		{
			expiredAt = -1;
		}
		else if (thrallUp)
		{
			// It just ran out (or was dismissed)
			expiredAt = System.currentTimeMillis();
		}
		thrallUp = up;

		boolean wanted = shouldShow();
		long now = System.currentTimeMillis();
		if (!wanted)
		{
			// Starts over next time (a new fight, or your next thrall running out)
			shownSince = -1;
		}
		else if (shownSince < 0)
		{
			shownSince = now;
		}
		boolean timedOut = config.thrallReminderStop()
			&& shownSince >= 0 && now - shownSince >= config.thrallReminderStopAfter() * 1000L;
		show = wanted && !timedOut;
	}

	private boolean shouldShow()
	{
		if (!config.thrallReminder() || thrallUp || !canCastThrall())
		{
			return false;
		}
		// Only once you've engaged: attacking something yourself, not just being hit
		if (!combatTracker.attacking())
		{
			return false;
		}
		if (config.thrallReminderMode() == ThrallReminderMode.ALWAYS)
		{
			return true;
		}
		return expiredAt >= 0 && System.currentTimeMillis() - expiredAt >= config.thrallReminderDelay() * 1000L;
	}

	/**
	 * Arceuus spellbook, a Book of the dead with you, and the Magic level for at least a lesser thrall.
	 */
	private boolean canCastThrall()
	{
		return client.getVarbitValue(VarbitID.SPELLBOOK) == ARCEUUS_SPELLBOOK
			&& client.getBoostedSkillLevel(Skill.MAGIC) >= THRALL_MAGIC_LEVEL
			&& (has(InventoryID.INV) || has(InventoryID.WORN));
	}

	private boolean has(int containerId)
	{
		ItemContainer c = client.getItemContainer(containerId);
		return c != null && c.contains(ItemID.BOOK_OF_THE_DEAD);
	}
}
