package com.attackcounter;

import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.TitleComponent;

/**
 * Separate overlay for tornado countdown. Can be repositioned independently via RuneLite overlay config.
 */
class TornadoTimerOverlay extends OverlayPanel
{
	private final AttackCounterPlugin plugin;
	private final AttackCounterConfig config;

	@Inject
	private TornadoTimerOverlay(AttackCounterPlugin plugin, AttackCounterConfig config)
	{
		super(plugin);
		setPosition(OverlayPosition.TOP_RIGHT);
		this.plugin = plugin;
		this.config = config;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.tornadoTimer())
		{
			return null;
		}

		int ticksLeft = plugin.getTornadoTicksRemaining();
		if (ticksLeft < 0)
		{
			return null;
		}

		String text = "Tornado: " + ticksLeft + "t";
		panelComponent.getChildren().add(TitleComponent.builder()
			.text(text)
			.build());

		panelComponent.setPreferredSize(new Dimension(
			graphics.getFontMetrics().stringWidth(text) + 10,
			0));

		return super.render(graphics);
	}
}
