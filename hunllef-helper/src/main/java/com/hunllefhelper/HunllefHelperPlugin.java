package com.hunllefhelper;

import com.google.inject.Provides;
import com.hunllefhelper.config.AudioMode;
import com.hunllefhelper.config.HunllefHelperConfig;
import com.hunllefhelper.config.PanelVisibility;
import static com.hunllefhelper.PluginConstants.*;
import com.hunllefhelper.ui.HunllefHelperPluginPanel;
import com.hunllefhelper.ui.PrayerOverlay;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Actor;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Hunllef Helper"
)
public class HunllefHelperPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private HunllefHelperConfig config;

	@Inject
	private AudioManager audioManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private PrayerOverlay prayerOverlay;

	@Inject
	private KeyManager keyManager;

	private HunllefHelperPluginPanel panel;
	private ScheduledExecutorService executorService;
	private NavigationButton navigationButton;
	private final ArrayList<ConditionalHotkeyListener> keyListeners = new ArrayList<>();
	private final Set<String> processedProjectiles = new HashSet<>();

	private int counter;
	private boolean isRanged;
	private boolean isPanelAdded;
	private boolean started;
	private NPC hunllef;
	private ScheduledExecutorService delayExecutorService;
	private volatile ScheduledFuture<?> pendingStartFuture;

	private static final int AUTO_START_DELAY_MS = 1200;
	/** Minimum game ticks between auto-triggered trample updates (debounce) */
	private static final int MIN_TICKS_BETWEEN_TRAMPLE = 2;

	private int lastTrampleTick = -99;

	@Override
	protected void startUp() throws Exception
	{
		migrate();
		clearEncounterTracking();

		audioManager.setVolume(config.audioVolume());

		panel = injector.getInstance(HunllefHelperPluginPanel.class);
		panel.setCounterActiveState(false);

		navigationButton = NavigationButton
			.builder()
			.tooltip("Hunllef Helper")
			.icon(ImageUtil.loadImageResource(getClass(), "/nav-icon.png"))
			.priority(100)
			.panel(panel)
			.build();

		overlayManager.add(prayerOverlay);
		delayExecutorService = Executors.newSingleThreadScheduledExecutor();
		updatePanelVisibility(false);
		setKeyListeners(isPanelAdded);
	}

	@Override
	protected void shutDown() throws Exception
	{
		removeKeyListeners();
		overlayManager.remove(prayerOverlay);
		updateNavigationBar(false, false);
		shutdownExecutorService();
		cancelPendingStart();
		if (delayExecutorService != null)
		{
			delayExecutorService.shutdownNow();
			delayExecutorService = null;
		}
		clearEncounterTracking();
		panel = null;
		navigationButton = null;
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (!isInHunllefRoom())
		{
			return;
		}
		Actor actor = event.getActor();
		int animId = actor.getAnimation();
		if (animId == -1)
		{
			return;
		}
		if (actor == client.getLocalPlayer())
		{
			log.info("[Hunllef Helper] Player animation id: {}", animId);
			return;
		}
		if (actor instanceof NPC && isHunllef((NPC) actor))
		{
			if (animId == HUNLLEF_ANIMATION_ID_TRAMPLE && started)
			{
				int tick = client.getTickCount();
				if (tick - lastTrampleTick >= MIN_TICKS_BETWEEN_TRAMPLE)
				{
					lastTrampleTick = tick;
					trample();
				}
			}
			else
			{
				log.info("[Hunllef Helper] Hunllef animation id: {}", animId);
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		updatePanelVisibility(true);

		if (!isInHunllefRoom() && started)
		{
			reset();
			clearEncounterTracking();
			return;
		}

		if (!isInHunllefRoom() && hunllef != null)
		{
			clearEncounterTracking();
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		NPC npc = event.getNpc();
		if (!isHunllef(npc))
		{
			return;
		}

		hunllef = npc;
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		NPC npc = event.getNpc();
		if (!isHunllef(npc))
		{
			return;
		}

		hunllef = npc;
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();
		if (npc != hunllef)
		{
			return;
		}

		reset();
		clearEncounterTracking();
	}

	@Subscribe
	public void onProjectileMoved(ProjectileMoved event)
	{
		Projectile projectile = event.getProjectile();
		int projectileId = projectile.getId();
		if (!PROJECTILE_IDS_HUNLLEF_ATTACKS.contains(projectileId))
		{
			return;
		}

		Player localPlayer = client.getLocalPlayer();
		if (localPlayer == null || !isInHunllefRoom())
		{
			return;
		}

		Object target = projectile.getInteracting();
		if (target instanceof Player && target != localPlayer)
		{
			return;
		}

		String projectileKey = projectileId + ":" + System.identityHashCode(projectile);
		if (!processedProjectiles.add(projectileKey))
		{
			return;
		}

		boolean rangedAttack = PROJECTILE_IDS_HUNLLEF_RANGED.contains(projectileId);

		if (!started)
		{
			scheduleDelayedStart(rangedAttack);
			return;
		}

		if (rangedAttack != isRanged)
		{
			isRanged = rangedAttack;
			setStyleLabel(isRanged);
			counter = INITIAL_COUNTER;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
        if (!PluginConstants.CONFIG_GROUP.equals(event.getGroup())) {
            return;
        }

		switch (event.getKey())
		{
			case CONFIG_KEY_PANEL_VISIBILITY:
				updatePanelVisibility(false);
				break;
			case CONFIG_KEY_AUDIO_VOLUME:
				audioManager.setVolume(config.audioVolume());
				break;
			case CONFIG_KEY_HOTKEYS_ONLY_WITH_PANEL:
				setKeyListeners(isPanelAdded);
				break;
		}
	}

	public void start(boolean withRanged)
	{
		started = true;
		isRanged = withRanged;
		setStyleLabel(withRanged);
		panel.setCounterActiveState(started);
		counter = INITIAL_COUNTER;

		shutdownExecutorService();
		executorService = Executors.newSingleThreadScheduledExecutor();
		executorService.scheduleAtFixedRate(this::tickCounter, 0, COUNTER_INTERVAL, TimeUnit.MILLISECONDS);
	}

	public void trample()
	{
		counter += ATTACK_DURATION;
	}

	public void addTicks(int ticks)
	{
		counter += ticks * MILLIS_PER_TICK;
	}

	public void reset()
	{
		started = false;
		shutdownExecutorService();
		panel.setCounterActiveState(started);
		counter = 0;
	}

	public boolean isStarted()
	{
		return started;
	}

	public boolean isRanged()
	{
		return isRanged;
	}

	public void setKeyListeners(boolean isPanelVisible)
	{
		if (!config.hotkeysOnlyWithPanel() || isPanelVisible)
		{
			if (keyListeners.isEmpty())
			{
				addKeyListeners();
			}
		}
		else
		{
			removeKeyListeners();
		}
	}

	@Provides
	HunllefHelperConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(HunllefHelperConfig.class);
	}

	private void tickCounter()
	{
		counter -= COUNTER_INTERVAL;
		panel.setTime(counter);

		if (counter == 2000)
		{
			playSoundClip(SOUND_TWO);
			return;
		}

		if (counter == 1000)
		{
			playSoundClip(SOUND_ONE);
			return;
		}

		if (counter <= 0)
		{
			if (isRanged)
			{
				playSoundClip(SOUND_MAGE);
				isRanged = false;
			}
			else
			{
				playSoundClip(SOUND_RANGE);
				isRanged = true;
			}

			setStyleLabel(isRanged);
			counter += ROTATION_DURATION;
		}
	}

	private void playSoundClip(String soundFile)
	{
		if (config.audioMode() == AudioMode.Disabled)
		{
			return;
		}

		executorService.submit(() -> audioManager.playSoundClip(soundFile, config.audioMode()));
	}

	private void updatePanelVisibility(boolean selectPanel)
	{
		boolean panelShouldBeAdded = shouldShowPanel();

		if (panelShouldBeAdded != isPanelAdded)
		{
			updateNavigationBar(panelShouldBeAdded, selectPanel);
		}
	}

	private boolean shouldShowPanel()
	{
		switch (config.panelVisibility())
		{
			case Always: return true;
			case InsideGauntlet: return isInTheGauntlet();
			case AtHunllef: return isInHunllefRoom();
			case Never:
			default: return false;
		}
	}

	private boolean isInTheGauntlet()
	{
		Player player = client.getLocalPlayer();

		if (player == null)
		{
			return false;
		}

		int regionId = WorldPoint.fromLocalInstance(client, player.getLocalLocation()).getRegionID();
		return REGION_IDS_GAUNTLET.contains(regionId);
	}

	private boolean isInHunllefRoom()
	{
		Player player = client.getLocalPlayer();

		if (player == null)
		{
			return false;
		}

		WorldPoint playerLocation = WorldPoint.fromLocalInstance(client, player.getLocalLocation());
		int regionId = playerLocation.getRegionID();

		if (regionId != REGION_ID_GAUNTLET_NORMAL && regionId != REGION_ID_GAUNTLET_CORRUPTED)
		{
			return false;
		}

		int playerX = playerLocation.getRegionX();
		int playerY = playerLocation.getRegionY();

		return playerX >= HUNLLEF_ROOM_X_MIN && playerX <= HUNLLEF_ROOM_X_MAX
			&& playerY >= HUNLLEF_ROOM_Y_MIN && playerY <= HUNLLEF_ROOM_Y_MAX;
	}

	private void updateNavigationBar(boolean enable, boolean selectPanel)
	{
		if (enable)
		{
			clientToolbar.addNavigation(navigationButton);
            isPanelAdded = true;

			if (selectPanel)
			{
				SwingUtilities.invokeLater(() -> clientToolbar.openPanel(navigationButton));
			}
		}
		else
		{
			reset();
			clearEncounterTracking();
			clientToolbar.removeNavigation(navigationButton);
			isPanelAdded = false;
		}
	}

	private void shutdownExecutorService()
	{
		if (executorService != null)
		{
			executorService.shutdownNow();
			try
			{
				if (!executorService.awaitTermination(100, TimeUnit.MILLISECONDS))
				{
					log.warn("Executor service dit not shut down within the allocated timeout.");
				}
			}
			catch (InterruptedException ex)
			{
				Thread.currentThread().interrupt();
			}
			executorService = null;
		}
	}

	private void migrate()
	{
		// Migrate the old "autoHide" config to the new panel visibility enum.
		Boolean autoHide = configManager.getConfiguration(CONFIG_GROUP, "autoHide", Boolean.TYPE);
		if (autoHide != null)
		{
			if (!autoHide)
			{
				configManager.setConfiguration(CONFIG_GROUP, CONFIG_KEY_PANEL_VISIBILITY, PanelVisibility.Always);
			}
			configManager.unsetConfiguration(CONFIG_GROUP, "autoHide");
		}
	}

	private void addKeyListeners()
	{
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyStart(), () -> start(true), () -> !started));
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyStartMage(), () -> start(false), () -> !started));
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyMinusOneTick(), () -> addTicks(-1), () -> started));
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyPlusOneTick(), () -> addTicks(1), () -> started));
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyReset(), this::reset, () -> started));
		keyListeners.add(new ConditionalHotkeyListener(() -> config.hotkeyTrample(), this::trample, () -> started));

		for (KeyListener listener : keyListeners)
		{
			keyManager.registerKeyListener(listener);
		}
	}

	private void removeKeyListeners()
	{
		for (KeyListener listener : keyListeners)
		{
			keyManager.unregisterKeyListener(listener);
		}

		keyListeners.clear();
	}

	private void cancelPendingStart()
	{
		if (pendingStartFuture != null)
		{
			pendingStartFuture.cancel(false);
			pendingStartFuture = null;
		}
	}

	private void scheduleDelayedStart(boolean withRanged)
	{
		cancelPendingStart();
		if (delayExecutorService == null)
		{
			return;
		}
		pendingStartFuture = delayExecutorService.schedule(
			() -> SwingUtilities.invokeLater(() -> start(withRanged)),
			AUTO_START_DELAY_MS,
			TimeUnit.MILLISECONDS);
	}

	private void clearEncounterTracking()
	{
		cancelPendingStart();
		processedProjectiles.clear();
		hunllef = null;
		lastTrampleTick = -99;
	}

	private boolean isHunllef(NPC npc)
	{
		if (npc == null || npc.getName() == null)
		{
			return false;
		}

		String name = Text.removeTags(npc.getName());
		return NPC_NAME_CORRUPTED_HUNLLEF.equals(name) || NPC_NAME_CRYSTALLINE_HUNLLEF.equals(name);
	}

	private void setStyleLabel(boolean rangedStyle)
	{
		if (rangedStyle)
		{
			panel.setStyle("Ranged", Color.GREEN);
			return;
		}

		panel.setStyle("Mage", Color.CYAN);
	}
}
