package com.boostinfo;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.runelite.client.util.AsyncBufferedImage;

final class Icons
{
	/** Smoothly scaled copies of each icon, by the pixel size they were made for. */
	private static final Map<BufferedImage, Map<Integer, BufferedImage>> SCALED = new WeakHashMap<>();
	/** Item images that load later: their scaled copies are thrown away once the real picture arrives. */
	private static final Set<BufferedImage> WATCHED = Collections.newSetFromMap(new WeakHashMap<>());

	private Icons()
	{
	}

	static void clearCache()
	{
		synchronized (SCALED)
		{
			SCALED.clear();
			WATCHED.clear();
		}
	}

	/**
	 * Draw an icon scaled to fit a size x size square, keeping its aspect ratio. The icon is shrunk
	 * smoothly (not pixel-skipping), at the screen's real pixel size, so it stays sharp.
	 */
	static void draw(Graphics2D g, BufferedImage icon, int x, int y, int size)
	{
		draw(g, icon, x, y, size, size);
	}

	/**
	 * Draw an icon scaled to fit a width x height box, keeping its aspect ratio and centred in it.
	 */
	static void draw(Graphics2D g, BufferedImage icon, int x, int y, int boxW, int boxH)
	{
		double fit = Math.min((double) boxW / icon.getWidth(), (double) boxH / icon.getHeight());
		double w = icon.getWidth() * fit;
		double h = icon.getHeight() * fit;
		double dx = x + (boxW - w) / 2;
		double dy = y + (boxH - h) / 2;

		// How many real screen pixels one overlay pixel is (RuneLite UI scaling / HiDPI)
		AffineTransform t = g.getTransform();
		double device = Math.max(1, Math.max(Math.abs(t.getScaleX()), Math.abs(t.getScaleY())));
		int pixelW = Math.max(1, (int) Math.round(w * device));
		int pixelH = Math.max(1, (int) Math.round(h * device));

		BufferedImage scaled = scaled(icon, pixelW, pixelH);
		AffineTransform old = g.getTransform();
		g.translate(dx, dy);
		g.scale(w / pixelW, h / pixelH);
		g.drawImage(scaled, 0, 0, null);
		g.setTransform(old);
	}

	private static BufferedImage scaled(BufferedImage src, int w, int h)
	{
		int key = w * 10000 + h;
		synchronized (SCALED)
		{
			if (src instanceof AsyncBufferedImage && WATCHED.add(src))
			{
				((AsyncBufferedImage) src).onLoaded(() ->
				{
					synchronized (SCALED)
					{
						SCALED.remove(src);
					}
				});
			}
			Map<Integer, BufferedImage> bySize = SCALED.computeIfAbsent(src, k -> new HashMap<>());
			BufferedImage cached = bySize.get(key);
			if (cached == null)
			{
				cached = shrink(src, w, h);
				bySize.put(key, cached);
			}
			return cached;
		}
	}

	/** Shrink in halves with bicubic smoothing, then a final bicubic step to the exact size. */
	private static BufferedImage shrink(BufferedImage src, int w, int h)
	{
		BufferedImage cur = src;
		int cw = src.getWidth();
		int ch = src.getHeight();
		while (cw / 2 >= w && ch / 2 >= h)
		{
			cw /= 2;
			ch /= 2;
			cur = step(cur, cw, ch);
		}
		return step(cur, w, h);
	}

	private static BufferedImage step(BufferedImage src, int w, int h)
	{
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}
}
