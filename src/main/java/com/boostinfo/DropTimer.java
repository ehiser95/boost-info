package com.boostinfo;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.function.Supplier;

/**
 * The outline that unwinds until your boosts next drop by 1.
 */
final class DropTimer
{
	/** Seconds left at which the outline turns red and the box starts fading. */
	static final int WARNING_SECONDS = 10;
	private static final Color TRACK = new Color(106, 95, 78);

	private DropTimer()
	{
	}

	/** Give a boosted stat's row its drop timer, following the settings. */
	static void apply(Entry e, double secondsLeft, double interval, BoostInfoConfig config)
	{
		if (!config.dropTimer() || secondsLeft < 0 || interval <= 0)
		{
			return;
		}
		boolean close = secondsLeft <= WARNING_SECONDS;
		e.drop = Math.min(1, secondsLeft / interval);
		e.dropColor = close && config.dropTimerRed() ? Colors.WARN : Colors.LOW;
		e.dropFade = close && config.dropTimerFade();
	}

	/** Draw the outline just inside the given box, clockwise from the top. */
	static void outline(Graphics2D graphics, Entry e, int x, int y, int width, int height, int arc)
	{
		if (e.drop < 0)
		{
			return;
		}
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(new BasicStroke(2f));
		RoundRectangle2D box = new RoundRectangle2D.Double(x + 1, y + 1, width - 2, height - 2,
			Math.max(0, arc - 2), Math.max(0, arc - 2));
		g.setColor(TRACK);
		g.draw(box);
		double radius = width + height;
		g.clip(new Arc2D.Double(x + width / 2.0 - radius, y + height / 2.0 - radius, radius * 2, radius * 2,
			90, -360 * e.drop, Arc2D.PIE));
		g.setColor(e.dropColor);
		g.draw(box);
		g.dispose();
	}

	/** The first row with a drop timer, or null. All stats drop together, so any one stands for the box. */
	static Entry first(List<Entry> entries)
	{
		for (Entry e : entries)
		{
			if (e.drop >= 0)
			{
				return e;
			}
		}
		return null;
	}

	/**
	 * Draw an overlay's box, fading it when a drop is close. The compact list has no box per row,
	 * so its outline goes around the whole box.
	 */
	static Dimension draw(Graphics2D g, LayoutStyle style, List<Entry> entries, Supplier<Dimension> box)
	{
		Entry timer = first(entries);
		if (timer == null)
		{
			return box.get();
		}
		Composite old = g.getComposite();
		if (timer.dropFade)
		{
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Colors.pulse()));
		}
		Dimension d = box.get();
		if (style == LayoutStyle.LIST && d != null)
		{
			outline(g, timer, 0, 0, d.width, d.height, 0);
		}
		g.setComposite(old);
		return d;
	}
}
