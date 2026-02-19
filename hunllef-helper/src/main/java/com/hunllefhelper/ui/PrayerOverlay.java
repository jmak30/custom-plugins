package com.hunllefhelper.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Prayer;
import net.runelite.api.SpriteID;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;
import com.hunllefhelper.HunllefHelperPlugin;
import com.hunllefhelper.config.HunllefHelperConfig;

public class PrayerOverlay extends Overlay
{
	private static final int PADDING = 4;
	private static final Color BG_COLOR = new Color(40, 40, 40, 200);

	private final HunllefHelperPlugin plugin;
	private final HunllefHelperConfig config;
	private final Client client;
	private final SpriteManager spriteManager;

	@Inject
	public PrayerOverlay(HunllefHelperPlugin plugin, HunllefHelperConfig config,
						 Client client, SpriteManager spriteManager)
	{
		super(plugin);
		setPosition(OverlayPosition.ABOVE_CHATBOX_RIGHT);
		setPriority(OverlayPriority.HIGH);
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		this.spriteManager = spriteManager;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		boolean testMode = config.prayerOverlayTest();
		if (!testMode && (!config.prayerOverlay() || !plugin.isStarted()))
		{
			return null;
		}

		boolean ranged = plugin.isRanged();
		Prayer correctPrayer = ranged ? Prayer.PROTECT_FROM_MISSILES : Prayer.PROTECT_FROM_MAGIC;

		if (!testMode && client.isPrayerActive(correctPrayer))
		{
			return null;
		}

		int spriteId = ranged ? SpriteID.PRAYER_PROTECT_FROM_MISSILES : SpriteID.PRAYER_PROTECT_FROM_MAGIC;
		BufferedImage icon = spriteManager.getSprite(spriteId, 0);
		if (icon == null)
		{
			return null;
		}

		int size = config.prayerOverlaySize();
		float opacity = config.prayerOverlayOpacity() / 100f;

		int totalWidth = size + PADDING * 2;
		int totalHeight = size + PADDING * 2;

		Composite original = graphics.getComposite();
		if (opacity < 1f)
		{
			graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
		}

		graphics.setColor(BG_COLOR);
		graphics.fillRoundRect(0, 0, totalWidth, totalHeight, 8, 8);
		graphics.drawImage(icon, PADDING, PADDING, size, size, null);

		if (opacity < 1f)
		{
			graphics.setComposite(original);
		}

		return new Dimension(totalWidth, totalHeight);
	}
}
