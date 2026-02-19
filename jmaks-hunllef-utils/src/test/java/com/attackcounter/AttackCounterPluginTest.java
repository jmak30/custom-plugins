package com.attackcounter;

import com.hunllefhelper.HunllefHelperPlugin;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class AttackCounterPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(AttackCounterPlugin.class, HunllefHelperPlugin.class);
		RuneLite.main(args);
	}
}
