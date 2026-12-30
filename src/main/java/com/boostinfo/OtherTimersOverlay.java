package com.boostinfo;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The other Timers and Buffs timers (stamina, antifire, vengeance...) in their own list, unless attached elsewhere.
 */
public class OtherTimersOverlay extends OverlayPanel
{
	private final TimerEntries entries;
	private final BoostInfoConfig config;
	private final CombatTracker combat;
	private final ListGroups groups;
	private final StatBoostsOverlay stats;

	@Inject
	OtherTimersOverlay(TimerEntries entries, BoostInfoConfig config, CombatTracker combat, ListGroups groups,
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
		if (!groups.drawsOwnBox(ListGroups.Kind.OTHER))
		{
			// Combined into another list, which draws these rows
			return null;
		}
		if (!config.preview() && config.showMode() == ShowMode.IN_COMBAT && !combat.inCombat())
		{
			return null;
		}
		List<Entry> list = new ArrayList<>();
		if (groups.shownIn(ListGroups.Kind.STATS, ListGroups.Kind.OTHER))
		{
			list.addAll(stats.statEntries());
		}
		if (groups.shownIn(ListGroups.Kind.POTIONS, ListGroups.Kind.OTHER))
		{
			list.addAll(entries.potionTimers());
		}
		list.addAll(entries.otherTimers());
		if (list.isEmpty())
		{
			return null;
		}
		Layouts.fill(panelComponent, config, config.otherLayout().resolve(config.layout()),
			config.otherOrientation(), list, true);
		return DropTimer.draw(graphics, config.otherLayout().resolve(config.layout()), list,
			() -> super.render(graphics));
	}
}
