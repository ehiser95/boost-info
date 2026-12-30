package com.boostinfo;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * One stat boost or timer, ready to be drawn in any layout.
 */
class Entry
{
	final BufferedImage icon;
	final String name;
	final String value;
	final Color color;
	/** Fade the whole row (box, icon, name and number) in and out. */
	final boolean fading;
	/**
	 * Fraction of time left (0..1) for the tiles' time bar, or -1 for no bar.
	 */
	final double fraction;
	/** Colour of the name (compact list), or null for the default. */
	Color nameColor;
	/** Fraction of time (0..1) until this boost drops by 1, or -1 for no drop timer. */
	double drop = -1;
	/** Colour of the drop timer's outline. */
	Color dropColor;
	/** Fade the whole box because the drop is close. */
	boolean dropFade;

	Entry(BufferedImage icon, String name, String value, Color color, boolean fading, double fraction)
	{
		this.icon = icon;
		this.name = name;
		this.value = value;
		this.color = color;
		this.fading = fading;
		this.fraction = fraction;
	}
}
