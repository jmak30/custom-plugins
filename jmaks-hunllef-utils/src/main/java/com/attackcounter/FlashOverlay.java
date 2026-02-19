package com.attackcounter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

/**
 * Full-screen overlay for prayer switch warning.
 * At count 5: flashes until next attack.
 * At count 6: solid overlay until player swaps to a weapon effective against Hunllef's new prayer.
 */
class FlashOverlay extends Overlay
{
	private final AttackCounterPlugin plugin;
	private final AttackCounterConfig config;
	private final Client client;

	@Inject
	private FlashOverlay(AttackCounterPlugin plugin, AttackCounterConfig config, Client client)
	{
		super(plugin);
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(OverlayPriority.HIGHEST);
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

		boolean showSolid = plugin.shouldShowSolidOverlay();
		boolean showFlash = plugin.isFlashActive();

		if (showSolid)
		{
			// Solid overlay: weapon swap warning
			Color color = graphics.getColor();
			graphics.setColor(config.solidOverlayColor());
			graphics.fill(new Rectangle(client.getCanvas().getSize()));
			graphics.setColor(color);
			return null;
		}

		if (!showFlash)
		{
			return null;
		}

		// Flash: alternate visible every 20 game ticks (same timing as RuneLite)
		if (client.getGameCycle() % 40 >= 20)
		{
			return null;
		}

		Color color = graphics.getColor();
		graphics.setColor(config.flashColor());
		graphics.fill(new Rectangle(client.getCanvas().getSize()));
		graphics.setColor(color);

		return null;
	}
}
