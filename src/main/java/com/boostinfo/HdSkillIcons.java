package com.boostinfo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Hand-drawn, high-resolution Attack (sword), Strength (fist) and Defence (shield) icons.
 * Drawn once at a large size from shapes, then shrunk smoothly wherever they're shown.
 */
final class HdSkillIcons
{
	/** Drawn at this size; the overlays shrink it to 12-16 px (more on scaled-up screens). */
	private static final int SIZE = 64;
	private static final Color OUTLINE = new Color(28, 20, 12);

	private static final Map<SkillIconStyle, Map<Skill, BufferedImage>> CACHE = new EnumMap<>(SkillIconStyle.class);

	private HdSkillIcons()
	{
	}

	static synchronized void clearCache()
	{
		CACHE.clear();
	}

	/** True for the skills this draws (Attack, Strength, Defence). */
	static boolean covers(Skill skill)
	{
		return skill == Skill.ATTACK || skill == Skill.STRENGTH || skill == Skill.DEFENCE;
	}

	static synchronized BufferedImage get(SkillIconStyle style, Skill skill)
	{
		return CACHE.computeIfAbsent(style, k -> new EnumMap<>(Skill.class))
			.computeIfAbsent(skill, k -> render(style, skill));
	}

	private static BufferedImage render(SkillIconStyle style, Skill skill)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		// Shapes are laid out in a 24 x 24 box
		g.scale(SIZE / 24.0, SIZE / 24.0);
		switch (skill)
		{
			case ATTACK:
				sword(g, style);
				break;
			case STRENGTH:
				fist(g, style);
				break;
			default:
				shield(g, style);
				break;
		}
		g.dispose();
		return img;
	}

	// ---------------------------------------------------------------- shapes

	private static Shape blade()
	{
		Path2D p = new Path2D.Double();
		p.moveTo(12, -0.6);
		p.lineTo(14.4, 3.2);
		p.lineTo(14.4, 14.6);
		p.lineTo(9.6, 14.6);
		p.lineTo(9.6, 3.2);
		p.closePath();
		return p;
	}

	private static Shape guard()
	{
		return new RoundRectangle2D.Double(5.6, 14.2, 12.8, 3.2, 2, 2);
	}

	private static Shape grip()
	{
		return new RoundRectangle2D.Double(10.5, 17.2, 3, 4.4, 1, 1);
	}

	private static Shape pommel()
	{
		return new Ellipse2D.Double(9.9, 20.8, 4.2, 4.2);
	}

	private static Shape shieldShape()
	{
		Path2D p = new Path2D.Double();
		p.moveTo(3.5, 4.2);
		p.quadTo(12, 0.6, 20.5, 4.2);
		p.lineTo(20.5, 11);
		p.curveTo(20.5, 17.2, 15.6, 20.8, 12, 23.2);
		p.curveTo(8.4, 20.8, 3.5, 17.2, 3.5, 11);
		p.closePath();
		return p;
	}

	private static Shape shieldInner()
	{
		AffineTransform t = new AffineTransform();
		t.translate(12, 12);
		t.scale(0.7, 0.7);
		t.translate(-12, -12);
		return t.createTransformedShape(shieldShape());
	}

	private static Shape[] fingers()
	{
		return new Shape[]{
			new RoundRectangle2D.Double(5.6, 5.2, 3.6, 7.2, 3.4, 3.4),
			new RoundRectangle2D.Double(9.2, 4.2, 3.6, 8.2, 3.4, 3.4),
			new RoundRectangle2D.Double(12.8, 4.6, 3.6, 7.8, 3.4, 3.4),
			new RoundRectangle2D.Double(16.4, 5.8, 3.4, 6.8, 3.2, 3.2),
		};
	}

	private static Shape hand()
	{
		return new RoundRectangle2D.Double(5.6, 8.6, 14.2, 9.4, 4, 4);
	}

	private static Shape thumb()
	{
		AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(-12), 9, 14);
		return t.createTransformedShape(new RoundRectangle2D.Double(3.4, 11.8, 10.6, 3.8, 3.6, 3.6));
	}

	private static Shape wrist()
	{
		return new RoundRectangle2D.Double(8.2, 17, 9.4, 5.6, 1.4, 1.4);
	}

	// ---------------------------------------------------------------- drawing

	private static void fill(Graphics2D g, Shape s, Paint paint, SkillIconStyle style)
	{
		g.setPaint(paint);
		g.fill(s);
		if (style == SkillIconStyle.HD_CLASSIC)
		{
			g.setColor(OUTLINE);
			g.setStroke(new BasicStroke(1.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(s);
		}
	}

	private static void sword(Graphics2D g, SkillIconStyle style)
	{
		g.transform(AffineTransform.getRotateInstance(Math.toRadians(45), 12, 12));
		boolean classic = style == SkillIconStyle.HD_CLASSIC;
		Color red = new Color(235, 90, 75);
		Paint steel = classic ? new GradientPaint(9.6f, 0, new Color(240, 244, 250), 14.4f, 0, new Color(140, 150, 165)) : red;
		Paint gold = classic ? new GradientPaint(0, 14.2f, new Color(255, 220, 110), 0, 17.4f, new Color(190, 130, 30)) : red;
		Paint wood = classic ? new Color(120, 72, 36) : new Color(200, 70, 60);
		fill(g, grip(), wood, style);
		fill(g, pommel(), gold, style);
		fill(g, blade(), steel, style);
		fill(g, guard(), gold, style);
		if (classic)
		{
			g.setColor(new Color(255, 255, 255, 170));
			g.setStroke(new BasicStroke(0.7f));
			g.draw(new Line2D.Double(11.2, 3.8, 11.2, 13.8));
		}
		else
		{
			g.setColor(new Color(255, 255, 255, 120));
			g.fill(new Rectangle2D.Double(9.6, 3.2, 2.2, 11.4));
		}
	}

	private static void shield(Graphics2D g, SkillIconStyle style)
	{
		if (style == SkillIconStyle.HD_CLASSIC)
		{
			fill(g, shieldShape(), new GradientPaint(3.5f, 0, new Color(205, 212, 222), 20.5f, 0, new Color(110, 120, 135)), style);
			g.setPaint(new GradientPaint(6f, 0, new Color(90, 150, 230), 18f, 0, new Color(40, 80, 150)));
			g.fill(shieldInner());
			g.setColor(new Color(255, 215, 90));
			g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Line2D.Double(12, 6.4, 12, 17.6));
			g.draw(new Line2D.Double(7.6, 10.4, 16.4, 10.4));
		}
		else
		{
			g.setColor(new Color(90, 160, 255));
			g.fill(shieldShape());
			g.setColor(new Color(255, 255, 255, 110));
			Area left = new Area(shieldShape());
			left.intersect(new Area(new Rectangle2D.Double(0, 0, 12, 24)));
			g.fill(left);
		}
	}

	private static void fist(Graphics2D g, SkillIconStyle style)
	{
		boolean classic = style == SkillIconStyle.HD_CLASSIC;
		Color skin = new Color(222, 160, 102);
		Color light = new Color(240, 190, 135);
		fill(g, wrist(), classic ? new Color(150, 90, 45) : new Color(220, 130, 40), style);
		fill(g, hand(), classic ? new Color(176, 112, 62) : new Color(230, 135, 40), style);
		for (Shape f : fingers())
		{
			fill(g, f, classic ? new GradientPaint(0, 4, light, 0, 12, skin) : new Color(255, 160, 60), style);
		}
		fill(g, thumb(), classic ? new GradientPaint(0, 11, light, 0, 16, skin) : new Color(255, 185, 100), style);
	}
}
