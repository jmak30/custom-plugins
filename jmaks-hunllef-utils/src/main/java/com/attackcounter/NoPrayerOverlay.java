package com.attackcounter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

/**
 * Centered text alert when the player has no protection prayer active during the Hunllef fight.
 * Uses setPreferredLocation so the overlay manager positions us at center; we then draw at (0,0).
 */
class NoPrayerOverlay extends Overlay
{
	private final AttackCounterPlugin plugin;
	private final AttackCounterConfig config;
	private final Client client;

	@Inject
	private NoPrayerOverlay(AttackCounterPlugin plugin, AttackCounterConfig config, Client client)
	{
		super(plugin);
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(OverlayPriority.HIGH);
		this.plugin = plugin;
		this.config = config;
		this.client = client;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}

		boolean testMode = config.noPrayerAlertTest();
		if (!testMode && (!config.noPrayerAlert() || !plugin.isAttackingHunllef() || plugin.getPlayerOverheadPrayer() != null))
		{
			return null;
		}

		// Use real canvas dimensions (same as overlay manager uses for bounds)
		Dimension canvasSize = client.getRealDimensions();
		String text = config.noPrayerAlertMessage();
		Font font = graphics.getFont().deriveFont(Font.BOLD, 24);
		graphics.setFont(font);
		int textWidth = graphics.getFontMetrics().stringWidth(text);
		int textHeight = graphics.getFontMetrics().getHeight();
		int padding = 16;
		int boxWidth = textWidth + padding * 2;
		int boxHeight = textHeight + padding * 2;
		int x = (canvasSize.width - boxWidth) / 2;
		int y = (canvasSize.height - boxHeight) / 2;

		// Tell the overlay manager to place our (0,0) at the center; it translates by this point before calling render
		setPreferredLocation(new Point(x, y));
		setPreferredSize(new Dimension(boxWidth, boxHeight));

		// Draw at (0,0) — we are already translated to (x,y) by the manager
		graphics.setColor(config.noPrayerAlertBackgroundColor());
		graphics.fill(new Rectangle(0, 0, boxWidth, boxHeight));
		graphics.setColor(config.noPrayerAlertBorderColor());
		graphics.drawRect(0, 0, boxWidth, boxHeight);
		graphics.setColor(config.noPrayerAlertTextColor());
		graphics.drawString(text, padding, padding + graphics.getFontMetrics().getAscent());

		return new Dimension(boxWidth, boxHeight);
	}
}
