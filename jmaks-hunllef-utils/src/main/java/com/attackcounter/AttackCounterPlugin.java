package com.attackcounter;

import com.google.inject.Provides;
import java.util.Set;
import javax.annotation.Nullable;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Prayer;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.HotkeyListener;

@Slf4j
@PluginDescriptor(
	name = "Jmaks Hunllef Utils",
	description = "Attack counter, tornado timer, and prayer switch helpers for Hunllef (Gauntlet/Corrupted Gauntlet).",
	tags = {"combat", "attack", "counter", "gauntlet", "hunllef", "cg"}
)
public class AttackCounterPlugin extends Plugin
{
	private static final int ANIMATION_IDLE = -1;
	// Hunllef NPC IDs: Crystalline (9021-9024), Corrupted (9035-9038)
	private static final Set<Integer> HUNLLEFF_NPC_IDS = Set.of(9021, 9022, 9023, 9024, 9035, 9036, 9037, 9038);
	// Tornado NPC IDs: Crystalline (9025), Corrupted (9039) - despawn after 20 ticks
	private static final Set<Integer> TORNADO_NPC_IDS = Set.of(9025, 9039);
	private static final int TORNADO_DURATION_TICKS = 20;
	// Non-combat animations to exclude when counting attack animations
	private static final Set<Integer> EXCLUDED_ANIMATIONS = Set.of(
		829,  // Consuming (eating, drinking)
		363,  // Herblore (potion making)
		733,  // Firemaking
		896, 897,  // Cooking
		621, 623, 619, 618, 620, 622, 5108, 7401, 7402, 8336,  // Fishing
		625, 626, 627, 628, 624, 629, 7139, 8347, 4482,  // Mining
		879, 877, 875, 873, 871, 869, 867, 2846,  // Woodcutting
		11075,  // Thieving
		// Block/hit reactions - when WE get hit by an enemy (not when we attack)
		4177,  // Block defender
		420,   // Block no shield
		1156,  // Block shield
		388,   // Block sword
		424,   // Block unarmed
		836    // Death
	);

	private int attackCount = 0;
	/** Last game tick when we counted an attack (used for debounce; tick = 0.6s) */
	private int lastAnimationCountTick = -99;
	@Nullable
	private HeadIcon lastWeaponStyleWhenCounted = null;
	private boolean flashActive = false;
	private boolean solidOverlayActive = false;
	private int solidOverlayStartTick = -1;
	@Nullable
	private HeadIcon hunllefPrayerWhenSolidStarted = null;
	@Nullable
	private HeadIcon hunllefPrayerBeforeSwitch = null;
	@Nullable
	private HeadIcon lastKnownHunllefPrayer = null;

	/** Ticks to wait before capturing Hunllef's new prayer (overhead updates after switch) */
	private static final int SOLID_OVERLAY_PRAYER_CAPTURE_DELAY = 3;
	/** Min game ticks between counting melee attacks (halberd fires multiple animation events per swing; 4 ticks = one attack cycle) */
	private static final int MIN_TICKS_BETWEEN_MELEE_COUNTS = 4;
	/** Min game ticks between counting magic/ranged attacks */
	private static final int MIN_TICKS_BETWEEN_OTHER_COUNTS = 3;

	private int tickCounter = 0;
	private int tornadoSpawnTick = -1;
	/** Persistent flag: true when Hunllef is alive and the fight is active */
	private boolean inHunllefFight = false;
	/** True when this plugin hid the chatbox (so we know to restore it) */
	private boolean chatboxHiddenByPlugin = false;

	@Inject
	private Client client;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private AttackCounterOverlay overlay;

	@Inject
	private FlashOverlay flashOverlay;

	@Inject
	private NoPrayerOverlay noPrayerOverlay;

	@Inject
	private TornadoTimerOverlay tornadoTimerOverlay;

	@Inject
	private AttackCounterConfig config;

	@Inject
	private ItemManager itemManager;

	@Inject
	private KeyManager keyManager;

	private final HotkeyListener resetHotkeyListener = new HotkeyListener(() -> config.resetKeybind())
	{
		@Override
		public void hotkeyPressed()
		{
			resetAttackCount();
		}
	};

	@Provides
	AttackCounterConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AttackCounterConfig.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(overlay);
		overlayManager.add(flashOverlay);
		overlayManager.add(noPrayerOverlay);
		overlayManager.add(tornadoTimerOverlay);
		keyManager.registerKeyListener(resetHotkeyListener);
		attackCount = 0;
		lastAnimationCountTick = -99;
		lastWeaponStyleWhenCounted = null;
		tickCounter = 0;
		tornadoSpawnTick = -1;
		lastKnownHunllefPrayer = null;
		inHunllefFight = false;
		log.debug("Jmaks Hunllef Utils started!");
	}

	@Override
	protected void shutDown() throws Exception
	{
		restoreChatbox();
		keyManager.unregisterKeyListener(resetHotkeyListener);
		overlayManager.remove(overlay);
		overlayManager.remove(flashOverlay);
		overlayManager.remove(noPrayerOverlay);
		overlayManager.remove(tornadoTimerOverlay);
		log.debug("Jmaks Hunllef Utils stopped!");
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN && config.resetOnLogin())
		{
			resetAttackCount();
		}
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			tornadoSpawnTick = -1;
			inHunllefFight = false;
			chatboxHiddenByPlugin = false;
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		tickCounter++;
		if (tornadoSpawnTick >= 0 && (tickCounter - tornadoSpawnTick) >= TORNADO_DURATION_TICKS)
		{
			tornadoSpawnTick = -1;
		}

		// Fallback check: Activate fight state only when actively attacking Hunllef
		// This handles cases where plugin loads mid-fight
		if (!inHunllefFight && config.hunllefOnly())
		{
			var player = client.getLocalPlayer();
			if (player != null)
			{
				Actor interacting = player.getInteracting();
				if (interacting instanceof NPC && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
				{
					inHunllefFight = true;
					hideChatbox();
					log.debug("Fight activated: Player is attacking Hunllef");
				}
			}
		}
		// Clear fight state if Hunllef is no longer present
		else if (inHunllefFight && config.hunllefOnly())
		{
			boolean hunllefPresent = false;
			for (NPC npc : client.getNpcs())
			{
				if (HUNLLEFF_NPC_IDS.contains(npc.getId()))
				{
					hunllefPresent = true;
					break;
				}
			}
			if (!hunllefPresent)
			{
				inHunllefFight = false;
				restoreChatbox();
				log.debug("Fallback: Hunllef no longer present, deactivating fight state");
			}
		}

		// Hard check: Monitor Hunllef's prayer changes and activate solid overlay if player has on-prayer weapon
		if (config.solidOverlayAt6() && config.hunllefOnly())
		{
			var player = client.getLocalPlayer();
			if (player != null)
			{
				Actor interacting = player.getInteracting();
				if (interacting instanceof NPC && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
				{
					HeadIcon currentPrayer = getHunllefPrayer((NPC) interacting);
					if (currentPrayer != null && lastKnownHunllefPrayer != null && currentPrayer != lastKnownHunllefPrayer)
					{
					// Prayer has changed - check if player has on-prayer weapon
					HeadIcon playerStyle = getPlayerAttackStyle();
					if (playerStyle != null && !isOffPrayerAttack(playerStyle, currentPrayer))
					{
						// Player has on-prayer weapon - definitively at attack 6, activate overlay
						solidOverlayActive = true;
						solidOverlayStartTick = client.getGameCycle();
						hunllefPrayerWhenSolidStarted = currentPrayer;
						hunllefPrayerBeforeSwitch = lastKnownHunllefPrayer;
						flashActive = false; // Disable flash if it was active
						attackCount = 0; // Reset counter to 0 (we're at attack 6, start of new cycle)
						log.debug("Hard check: Hunllef prayer changed {} -> {}, player has on-prayer weapon ({}), activating solid overlay and resetting counter", 
							lastKnownHunllefPrayer, currentPrayer, playerStyle);
					}
					}
					lastKnownHunllefPrayer = currentPrayer;
				}
				else if (!(interacting instanceof NPC && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId())))
				{
					// Not attacking Hunllef anymore, reset tracking
					lastKnownHunllefPrayer = null;
				}
			}
		}

		maintainChatboxHidden();
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		int npcId = event.getNpc().getId();
		if (TORNADO_NPC_IDS.contains(npcId))
		{
			tornadoSpawnTick = tickCounter;
			log.debug("Tornado spawn detected, countdown started");
		}
		// Note: We don't activate fight state on spawn - only when player attacks
		// This prevents the alert from showing before the fight actually starts
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		int npcId = event.getNpc().getId();
		if (HUNLLEFF_NPC_IDS.contains(npcId))
		{
			inHunllefFight = false;
			restoreChatbox();
			log.debug("Hunllef despawned (ID: {}), fight state deactivated", npcId);
		}
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		Actor actor = event.getActor();
		int animId = actor.getAnimation();
		
		// Player attack animation counting (existing logic)
		if (actor != client.getLocalPlayer())
		{
			return;
		}
		// Must be in combat (interacting with an NPC)
		Actor interacting = actor.getInteracting();
		if (interacting == null || !(interacting instanceof NPC))
		{
			return;
		}
		// If Hunllef only: only count when attacking Hunllef (Gauntlet boss)
		if (config.hunllefOnly() && !HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
		{
			return;
		}
		if (animId == ANIMATION_IDLE || EXCLUDED_ANIMATIONS.contains(animId))
		{
			return;
		}
		// Debounce: minimum game ticks between counts to avoid double-counting.
		// Halberd fires multiple animation events per attack; use tick-based window so we count once per attack.
		HeadIcon playerStyle = getPlayerAttackStyle();
		int minTicks = (playerStyle == HeadIcon.MELEE) ? MIN_TICKS_BETWEEN_MELEE_COUNTS : MIN_TICKS_BETWEEN_OTHER_COUNTS;
		if (tickCounter - lastAnimationCountTick < minTicks)
		{
			return;
		}

		// When counting valid attacks only (Hunllef only): skip on-prayer attacks (e.g. magic when Hunllef prays magic)
		if (config.countValidAttacksOnly() && config.hunllefOnly() && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
		{
			HeadIcon hunllefPrayer = getHunllefPrayer((NPC) interacting);
			// Initialize lastKnownHunllefPrayer if not set
			if (lastKnownHunllefPrayer == null && hunllefPrayer != null)
			{
				lastKnownHunllefPrayer = hunllefPrayer;
			}
			if (!isOffPrayerAttack(playerStyle, hunllefPrayer))
			{
				log.debug("Skipping on-prayer attack (style={}, hunllefPrayer={})", playerStyle, hunllefPrayer);
				return;
			}
		}
		// Also initialize lastKnownHunllefPrayer when attacking Hunllef (even if not counting valid attacks only)
		else if (config.hunllefOnly() && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
		{
			HeadIcon hunllefPrayer = getHunllefPrayer((NPC) interacting);
			if (lastKnownHunllefPrayer == null && hunllefPrayer != null)
			{
				lastKnownHunllefPrayer = hunllefPrayer;
			}
		}

		// Self-correct: weapon swap + valid attack means we were at 6 in-game. Reset to 1.
		if (lastWeaponStyleWhenCounted != null && playerStyle != lastWeaponStyleWhenCounted)
		{
			attackCount = 1;
			flashActive = false; // Disable flash notification when counter resets to 1
			log.debug("Self-correct: weapon swap detected ({} -> {}), resetting count to 1", lastWeaponStyleWhenCounted, playerStyle);
		}
		else
		{
			attackCount++;
		}
		lastWeaponStyleWhenCounted = playerStyle;
		lastAnimationCountTick = tickCounter;
		log.debug("Attack count (animation): {}", attackCount);

		// Flash screen at 5 (one attack before prayer switch) - continues until next attack
		if (config.flashAt5() && attackCount == 5)
		{
			flashActive = true;
			hunllefPrayerBeforeSwitch = getHunllefPrayer((NPC) interacting);
		}

		// At 6: switch to solid overlay until player swaps to effective weapon
		if (attackCount >= 6)
		{
			flashActive = false;
			if (config.flashAt5() && config.solidOverlayAt6())
			{
				solidOverlayActive = true;
				solidOverlayStartTick = client.getGameCycle();
				hunllefPrayerWhenSolidStarted = null; // Capture after delay (Hunllef's overhead updates next tick)
			}
			attackCount = 0;
		}
	}

	int getAttackCount()
	{
		return attackCount;
	}

	/**
	 * Returns ticks until tornadoes despawn, or -1 if no active tornadoes.
	 */
	int getTornadoTicksRemaining()
	{
		if (tornadoSpawnTick < 0)
		{
			return -1;
		}
		int elapsed = tickCounter - tornadoSpawnTick;
		if (elapsed >= TORNADO_DURATION_TICKS)
		{
			return -1;
		}
		return TORNADO_DURATION_TICKS - elapsed;
	}

	boolean isFlashActive()
	{
		return flashActive;
	}

	/**
	 * Returns true if the solid overlay should be shown. Clears the overlay when the player
	 * has swapped to a weapon effective against Hunllef's current prayer.
	 */
	boolean shouldShowSolidOverlay()
	{
		if (!solidOverlayActive || !config.solidOverlayAt6())
		{
			return false;
		}
		// Note: We don't clear when "not attacking Hunllef" - movement/clicks during the fight
		// can briefly drop the interacting target and would incorrectly clear the overlay.
		int gameCycle = client.getGameCycle();
		// Delay capture: Hunllef's overhead updates a tick or two after the switch
		if (hunllefPrayerWhenSolidStarted == null)
		{
			if (solidOverlayStartTick >= 0 && (gameCycle - solidOverlayStartTick) >= SOLID_OVERLAY_PRAYER_CAPTURE_DELAY)
			{
				Actor interacting = client.getLocalPlayer() != null ? client.getLocalPlayer().getInteracting() : null;
				if (interacting instanceof NPC && HUNLLEFF_NPC_IDS.contains(((NPC) interacting).getId()))
				{
					HeadIcon newPrayer = getHunllefPrayer((NPC) interacting);
					// Double-check: only show overlay if Hunllef's prayer actually changed
					if (newPrayer != null && hunllefPrayerBeforeSwitch != null && newPrayer != hunllefPrayerBeforeSwitch)
					{
						hunllefPrayerWhenSolidStarted = newPrayer;
						log.debug("Solid overlay: prayer changed {} -> {}, weapon swap required", hunllefPrayerBeforeSwitch, newPrayer);
					}
					else
					{
						// Prayer didn't change - count desync or edge case, don't show overlay
						solidOverlayActive = false;
						solidOverlayStartTick = -1;
						hunllefPrayerWhenSolidStarted = null;
						hunllefPrayerBeforeSwitch = null;
						return false;
					}
				}
			}
			return true; // Keep showing while waiting to capture or if we couldn't get NPC
		}
		HeadIcon playerStyle = getPlayerAttackStyle();
		if (playerStyle == null)
		{
			return true; // Can't determine weapon, keep showing
		}
		// Clear when player has swapped to an effective (off-prayer) weapon (melee, magic, or ranged).
		if (isOffPrayerAttack(playerStyle, hunllefPrayerWhenSolidStarted))
		{
			solidOverlayActive = false;
			solidOverlayStartTick = -1;
			hunllefPrayerWhenSolidStarted = null;
			hunllefPrayerBeforeSwitch = null;
			return false;
		}
		return true;
	}

	boolean isAttackingHunllef()
	{
		if (!config.hunllefOnly())
		{
			return true; // Show overlay when Hunllef-only check doesn't apply
		}
		// Use persistent fight state instead of checking current interaction
		// This ensures the overlay remains active even when eating, moving, etc.
		return inHunllefFight;
	}

	void resetAttackCount()
	{
		attackCount = 0;
		lastAnimationCountTick = -99;
		lastWeaponStyleWhenCounted = null;
		flashActive = false;
		solidOverlayActive = false;
		solidOverlayStartTick = -1;
		hunllefPrayerWhenSolidStarted = null;
		hunllefPrayerBeforeSwitch = null;
		lastKnownHunllefPrayer = null;
		inHunllefFight = false;
		restoreChatbox();
	}

	/**
	 * Hides the chatbox if it isn't already hidden. Sets the flag so we know to restore it later.
	 */
	private void hideChatbox()
	{
		if (!config.autoMinimizeChat() || chatboxHiddenByPlugin)
		{
			return;
		}
		Widget chatboxParent = client.getWidget(WidgetInfo.CHATBOX_PARENT);
		if (chatboxParent != null && !chatboxParent.isSelfHidden())
		{
			chatboxParent.setHidden(true);
			chatboxHiddenByPlugin = true;
			log.debug("Chatbox hidden by plugin");
		}
		Widget chatboxButtons = client.getWidget(WidgetInfo.CHATBOX_BUTTONS);
		if (chatboxButtons != null && !chatboxButtons.isSelfHidden())
		{
			chatboxButtons.setHidden(true);
			chatboxHiddenByPlugin = true;
		}
	}

	/**
	 * Restores the chatbox if we were the ones who hid it.
	 */
	private void restoreChatbox()
	{
		if (!chatboxHiddenByPlugin)
		{
			return;
		}
		Widget chatboxParent = client.getWidget(WidgetInfo.CHATBOX_PARENT);
		if (chatboxParent != null)
		{
			chatboxParent.setHidden(false);
		}
		Widget chatboxButtons = client.getWidget(WidgetInfo.CHATBOX_BUTTONS);
		if (chatboxButtons != null)
		{
			chatboxButtons.setHidden(false);
		}
		chatboxHiddenByPlugin = false;
		log.debug("Chatbox restored by plugin");
	}

	/**
	 * Re-applies chatbox hidden state each tick (game can redraw widgets).
	 */
	private void maintainChatboxHidden()
	{
		if (!chatboxHiddenByPlugin)
		{
			return;
		}
		Widget chatboxParent = client.getWidget(WidgetInfo.CHATBOX_PARENT);
		if (chatboxParent != null && !chatboxParent.isSelfHidden())
		{
			chatboxParent.setHidden(true);
		}
		Widget chatboxButtons = client.getWidget(WidgetInfo.CHATBOX_BUTTONS);
		if (chatboxButtons != null && !chatboxButtons.isSelfHidden())
		{
			chatboxButtons.setHidden(true);
		}
	}

	/**
	 * Gets Hunllef's current protection prayer from overhead icon.
	 * Hunllef can pray MELEE, MAGIC, or RANGED (same conditions for all three).
	 */
	@Nullable
	private HeadIcon getHunllefPrayer(NPC npc)
	{
		if (npc == null)
		{
			return null;
		}
		short[] spriteIds = npc.getOverheadSpriteIds();
		if (spriteIds == null)
		{
			return null;
		}
		for (short sid : spriteIds)
		{
			if (sid >= 0 && sid <= 2)
			{
				// HeadIcon ordinal: MELEE=0, RANGED=1, MAGIC=2
				HeadIcon[] icons = HeadIcon.values();
				if (sid < icons.length)
				{
					return icons[sid];
				}
			}
		}
		return null;
	}

	/**
	 * Gets the local player's current overhead protection prayer from game state.
	 * Uses {@link Client#isPrayerActive(Prayer)} so detection matches what the game considers active
	 * (e.g. when you have 0 prayer points the overhead turns off and this returns null).
	 *
	 * @return MELEE, RANGED, or MAGIC if that protection prayer is active; null if none or unknown
	 */
	@Nullable
	HeadIcon getPlayerOverheadPrayer()
	{
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MELEE))
		{
			return HeadIcon.MELEE;
		}
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MISSILES))
		{
			return HeadIcon.RANGED;
		}
		if (client.isPrayerActive(Prayer.PROTECT_FROM_MAGIC))
		{
			return HeadIcon.MAGIC;
		}
		return null;
	}

	/**
	 * Gets the player's attack style from equipped weapon (Gauntlet: staff=magic, bow=ranged, blade/halberd=melee).
	 */
	@Nullable
	private HeadIcon getPlayerAttackStyle()
	{
		ItemContainer equipment = client.getItemContainer(InventoryID.EQUIPMENT.getId());
		if (equipment == null)
		{
			return null;
		}
		Item weapon = equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
		if (weapon == null || weapon.getId() <= 0)
		{
			return null;
		}
		String name = itemManager.getItemComposition(weapon.getId()).getName().toLowerCase();
		if (name.contains("staff"))
		{
			return HeadIcon.MAGIC;
		}
		if (name.contains("bow"))
		{
			return HeadIcon.RANGED;
		}
		if (name.contains("halberd") || name.contains("blade"))
		{
			return HeadIcon.MELEE;
		}
		return null;
	}

	/**
	 * Returns true if the attack is off-prayer (effective). Hunllef can pray melee, magic, or ranged.
	 * If we can't determine, count the attack to avoid undercounting.
	 */
	private boolean isOffPrayerAttack(@Nullable HeadIcon playerStyle, @Nullable HeadIcon hunllefPrayer)
	{
		if (hunllefPrayer == null || playerStyle == null)
		{
			return true; // Unknown: count to avoid undercounting
		}
		return playerStyle != hunllefPrayer;
	}
}
