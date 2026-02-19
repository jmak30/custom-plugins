package com.attackcounter;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;

@ConfigGroup("attackcounter")
public interface AttackCounterConfig extends Config
{
	@ConfigItem(
		keyName = "hunllefOnly",
		name = "Hunllef only",
		description = "Only count attacks when fighting Hunllef (Gauntlet/Corrupted Gauntlet boss)."
	)
	default boolean hunllefOnly()
	{
		return true;
	}

	@ConfigItem(
		keyName = "countValidAttacksOnly",
		name = "Count valid attacks only",
		description = "Only count off-prayer attacks (when Hunllef prays magic, your magic attacks don't count). Prevents desync with prayer switch."
	)
	default boolean countValidAttacksOnly()
	{
		return true;
	}

	@ConfigItem(
		keyName = "flashAt5",
		name = "Flash at 5",
		description = "Screen flash when count reaches 5 (one attack before Hunllef prayer switch)"
	)
	default boolean flashAt5()
	{
		return true;
	}

	@ConfigItem(
		keyName = "solidOverlayAt6",
		name = "Solid overlay at 6",
		description = "Solid screen overlay from attack 6 until you swap to a weapon effective against Hunllef's new prayer"
	)
	default boolean solidOverlayAt6()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "flashColor",
		name = "Flash color",
		description = "Color of the prayer switch flash at attack 5"
	)
	default Color flashColor()
	{
		return new Color(255, 0, 0, 70);
	}

	@Alpha
	@ConfigItem(
		keyName = "solidOverlayColor",
		name = "Solid overlay color",
		description = "Color of the solid overlay at attack 6 (weapon swap warning)"
	)
	default Color solidOverlayColor()
	{
		return new Color(255, 140, 0, 70);
	}

	@ConfigItem(
		keyName = "tornadoTimer",
		name = "Tornado timer",
		description = "Show countdown until tornadoes despawn (20 ticks). In a separate box you can reposition."
	)
	default boolean tornadoTimer()
	{
		return true;
	}

	@ConfigItem(
		keyName = "resetOnLogin",
		name = "Reset on login",
		description = "Reset the attack count when you log in"
	)
	default boolean resetOnLogin()
	{
		return false;
	}

	@ConfigItem(
		keyName = "resetKeybind",
		name = "Reset counter",
		description = "Press this key to manually reset the attack count to 0"
	)
	default Keybind resetKeybind()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(
		keyName = "noPrayerAlert",
		name = "No prayer alert",
		description = "Show a centered text alert when you have no protection prayer active during the Hunllef fight"
	)
	default boolean noPrayerAlert()
	{
		return true;
	}

	@ConfigItem(
		keyName = "noPrayerAlertMessage",
		name = "No prayer alert message",
		description = "Text shown when no protection prayer is active"
	)
	default String noPrayerAlertMessage()
	{
		return "No protection prayer!";
	}

	@ConfigItem(
		keyName = "noPrayerAlertTextColor",
		name = "No prayer alert text color",
		description = "Color of the no-prayer alert text"
	)
	default Color noPrayerAlertTextColor()
	{
		return Color.WHITE;
	}

	@Alpha
	@ConfigItem(
		keyName = "noPrayerAlertBackgroundColor",
		name = "No prayer alert background",
		description = "Background color of the no-prayer alert box"
	)
	default Color noPrayerAlertBackgroundColor()
	{
		return new Color(180, 0, 0, 180);
	}

	@ConfigItem(
		keyName = "noPrayerAlertBorderColor",
		name = "No prayer alert border",
		description = "Border color of the no-prayer alert box"
	)
	default Color noPrayerAlertBorderColor()
	{
		return Color.RED;
	}

	@ConfigItem(
		keyName = "noPrayerAlertTest",
		name = "Test no prayer alert",
		description = "Show the no-prayer alert on screen so you can see how it looks (ignores fight state and prayer). Turn off when done testing."
	)
	default boolean noPrayerAlertTest()
	{
		return false;
	}

	@ConfigItem(
		keyName = "autoMinimizeChat",
		name = "Auto-hide chatbox",
		description = "Automatically hide the chatbox when entering the Hunllef room and restore it when the fight ends or you leave."
	)
	default boolean autoMinimizeChat()
	{
		return true;
	}
}
