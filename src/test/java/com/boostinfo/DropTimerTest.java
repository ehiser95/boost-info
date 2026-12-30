package com.boostinfo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class DropTimerTest
{
	private static BoostInfoConfig config(boolean timer, boolean red, boolean fade)
	{
		return new BoostInfoConfig()
		{
			@Override
			public boolean dropTimer()
			{
				return timer;
			}

			@Override
			public boolean dropTimerRed()
			{
				return red;
			}

			@Override
			public boolean dropTimerFade()
			{
				return fade;
			}
		};
	}

	private static Entry entry(double seconds, BoostInfoConfig config)
	{
		Entry e = new Entry(null, "Atk", "+17", Colors.GOOD, false, -1);
		DropTimer.apply(e, seconds, 60, config);
		return e;
	}

	@Test
	public void redAndFadeStartTogetherAtTenSeconds()
	{
		BoostInfoConfig both = config(true, true, true);
		assertEquals(Colors.LOW, entry(10.1, both).dropColor);
		assertFalse(entry(10.1, both).dropFade);
		assertEquals(Colors.WARN, entry(10, both).dropColor);
		assertTrue(entry(10, both).dropFade);
	}

	@Test
	public void eachSettingTurnsOffOnItsOwn()
	{
		assertEquals(Colors.LOW, entry(5, config(true, false, true)).dropColor);
		assertFalse(entry(5, config(true, true, false)).dropFade);
		assertEquals(-1, entry(5, config(false, true, true)).drop, 0);
		assertEquals(-1, entry(-1, config(true, true, true)).drop, 0);
	}

	/** Writes a picture of the outline in each boxed layout to build/drop-timer.png, to look over. */
	@Test
	public void drawsEveryLayout() throws Exception
	{
		BufferedImage image = new BufferedImage(200, 80, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(70, 61, 50));
		g.fillRect(0, 0, 200, 80);
		BoostInfoConfig config = config(true, true, false);
		double[] seconds = {45, 8};
		for (int i = 0; i < seconds.length; i++)
		{
			Entry e = entry(seconds[i], config);
			int y = 5 + i * 40;
			Chip chip = new Chip(e, Chip.BG);
			chip.setPreferredLocation(new java.awt.Point(5, y));
			chip.render(g);
			Tile tile = new Tile(e, 40, Tile.BG);
			tile.setPreferredLocation(new java.awt.Point(55, y));
			tile.render(g);
			Badge badge = new Badge(e, Chip.BG);
			badge.setPreferredLocation(new java.awt.Point(105, y));
			badge.render(g);
			Strip strip = new Strip(Arrays.asList(e), false, Chip.BG);
			strip.setPreferredLocation(new java.awt.Point(140, y));
			strip.render(g);
		}
		g.dispose();
		BufferedImage big = new BufferedImage(800, 320, BufferedImage.TYPE_INT_ARGB);
		Graphics2D scaled = big.createGraphics();
		scaled.drawImage(image, 0, 0, 800, 320, null);
		scaled.dispose();
		new File("build").mkdirs();
		ImageIO.write(big, "png", new File("build/drop-timer.png"));
	}
}
