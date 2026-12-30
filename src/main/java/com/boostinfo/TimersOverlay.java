package com.boostinfo;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Potion timers (plus the other timers, if you attach them here). Default spot: top right, under the minimap.
 */
public class TimersOverlay extends OverlayPanel
{
	private final TimerEntries entries;
	private final BoostInfoConfig config;
	private final CombatTracker combat;
	private final ListGroups groups;
	private final StatBoostsOverlay stats;

	@Inject
	TimersOverlay(TimerEntries entries, BoostInfoConfig config, CombatTracker combat, ListGroups groups,
		StatBoostsOverlay stats)
	{
		this.combat = combat;
		this.groups = groups;
		this.stats = stats;
		this.entries = entries;
		this.config = config;
		setPosition(OverlayPosition.TOP_RIGHT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.preview() && config.showMode() == ShowMode.IN_COMBAT && !combat.inCombat())
		{
			return null;
		}
		if (!groups.drawsOwnBox(ListGroups.Kind.POTIONS))
		{
			// Combined into another list, which draws these rows
			return null;
		}
		List<Entry> list = new ArrayList<>();
		if (groups.shownIn(ListGroups.Kind.STATS, ListGroups.Kind.POTIONS))
		{
			list.addAll(stats.statEntries());
		}
		list.addAll(entries.potionTimers());
		if (groups.shownIn(ListGroups.Kind.OTHER, ListGroups.Kind.POTIONS))
		{
			list.addAll(entries.otherTimers());
		}
		if (list.isEmpty())
		{
			return null;
		}
		Layouts.fill(panelComponent, config, config.layout(), config.timersOrientation(), list, true);
		return DropTimer.draw(graphics, config.layout(), list, () -> super.render(graphics));
	}
}
