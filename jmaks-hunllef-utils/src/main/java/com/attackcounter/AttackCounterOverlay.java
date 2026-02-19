package com.attackcounter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.TitleComponent;

class AttackCounterOverlay extends OverlayPanel
{
	private final AttackCounterPlugin plugin;
	private final AttackCounterConfig config;

	@Inject
	private AttackCounterOverlay(AttackCounterPlugin plugin, AttackCounterConfig config)
	{
		super(plugin);
		setPosition(OverlayPosition.TOP_LEFT);
		this.plugin = plugin;
		this.config = config;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// Hide overlay when Hunllef-only is enabled and we're not attacking Hunllef
		if (!plugin.isAttackingHunllef())
		{
			return null;
		}

		int count = plugin.getAttackCount();
		int untilSwitch = count == 0 ? 6 : (6 - count);
		String text = "Attacks: " + count + " (switch in " + untilSwitch + ")";

		panelComponent.getChildren().add(TitleComponent.builder()
			.text(text)
			.color(Color.WHITE)
			.build());

		panelComponent.setPreferredSize(new Dimension(
			graphics.getFontMetrics().stringWidth(text) + 10,
			0));

		return super.render(graphics);
	}
}
