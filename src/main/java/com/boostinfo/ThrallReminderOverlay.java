package com.boostinfo;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * A pulsing "Summon thrall!" reminder with the thrall spell icon. Hold Alt and drag it anywhere.
 */
public class ThrallReminderOverlay extends Overlay
{
	private static final Color BG = new Color(20, 16, 12, 200);
	private static final Color BORDER = new Color(140, 200, 255);
	private static final int ICON = 40;

	private final BoostInfoConfig config;
	private final ThrallReminder reminder;
	private final SpriteManager spriteManager;
	private BufferedImage icon;

	@Inject
	ThrallReminderOverlay(BoostInfoConfig config, ThrallReminder reminder, SpriteManager spriteManager)
	{
		this.config = config;
		this.reminder = reminder;
		this.spriteManager = spriteManager;
		setPosition(OverlayPosition.TOP_CENTER);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		if (!config.thrallReminder() || !(config.preview() || reminder.show()))
		{
			return null;
		}
		String text = config.thrallReminderText();
		if (text == null || text.trim().isEmpty())
		{
			text = "Summon thrall!";
		}
		if (icon == null)
		{
			icon = spriteManager.getSprite(SpriteID.MagicNecroOn.RESURRECT_SUPERIOR_SKELETON, 0);
		}

		float scale = config.thrallReminderScale() / 100f;
		int iconSize = Math.round(ICON * scale);
		int pad = Math.max(4, Math.round(12 * scale));
		int gap = Math.max(4, Math.round(10 * scale));

		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setFont(FontManager.getRunescapeBoldFont().deriveFont(22f * scale));
		FontMetrics fm = g.getFontMetrics();

		int iconWidth = icon == null ? 0 : iconSize * icon.getWidth() / Math.max(1, icon.getHeight());
		int width = pad * 2 + (icon == null ? 0 : iconWidth + gap) + fm.stringWidth(text);
		int height = Math.max(iconSize, fm.getHeight()) + Math.round(16 * scale);
		int arc = Math.round(14 * scale);

		// Fade in and out, the same as the potion reminder
		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.35f, Colors.pulse())));
		g.setColor(BG);
		g.fillRoundRect(0, 0, width, height, arc, arc);
		g.setColor(BORDER);
		g.setStroke(new BasicStroke(Math.max(1f, 2f * scale)));
		g.drawRoundRect(0, 0, width, height, arc, arc);

		int x = pad;
		if (icon != null)
		{
			g.drawImage(icon, x, (height - iconSize) / 2, iconWidth, iconSize, null);
			x += iconWidth + gap;
		}
		int textY = height / 2 + fm.getAscent() / 2 - Math.round(3 * scale);
		int shadow = Math.max(1, Math.round(2 * scale));
		g.setColor(Color.BLACK);
		g.drawString(text, x + shadow, textY + shadow);
		g.setColor(config.thrallReminderColour());
		g.drawString(text, x, textY);
		g.setComposite(old);
		return new Dimension(width + 1, height + 1);
	}
}
