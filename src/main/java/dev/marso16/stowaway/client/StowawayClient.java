package dev.marso16.stowaway.client;

import com.mojang.blaze3d.platform.InputConstants;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.config.StowawayConfig;
import dev.marso16.stowaway.config.StowawayConfigScreen;
import dev.marso16.stowaway.network.Mode;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.network.StowResultPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/**
 * Client entrypoint: the keys, the result feedback, slot locks, the "Stow here" button and
 * the {@code /stowaway} command.
 *
 * <p>The stow key: a tap stows. Held for a moment, it previews (outlines the containers that
 * would receive items) and stows on release; sneaking while releasing cancels.
 */
public class StowawayClient implements ClientModInitializer {
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Stowaway.id("main"));

	/** How long the stow key must be held before the preview starts (8 ticks = 0.4 s). */
	private static final int PREVIEW_DELAY_TICKS = 8;
	/** While previewing, ask the server again this often, so the outlines follow you. */
	private static final int PREVIEW_REFRESH_TICKS = 20;

	private static StowawayConfig config;

	private KeyMapping stowKey;
	private KeyMapping undoKey;
	private KeyMapping restockKey;
	private StowFeedback feedback;
	private StowHereButton stowHereButton;
	/** Ticks the stow key has been held; 0 when it's up. */
	private int heldTicks;
	/** Set when joining a world; handled on the next tick once the player exists. */
	private volatile boolean joinPending;
	/** A screen to open on the next tick (commands run while the chat screen is closing). */
	private Screen pendingScreen;

	@Override
	public void onInitializeClient() {
		config = StowawayConfig.load();

		stowKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.stowaway.stow", InputConstants.KEY_G, KEY_CATEGORY));
		undoKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.stowaway.undo", InputConstants.KEY_U, KEY_CATEGORY));
		restockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.stowaway.restock", InputConstants.KEY_R, KEY_CATEGORY));
		// Only active in inventory screens, so it doesn't clash with keys used while playing.
		KeyMapping lockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.stowaway.lock", InputConstants.KEY_K, KEY_CATEGORY),
				KeyMappingContext.forScreen(AbstractContainerScreen.class));

		feedback = new StowFeedback(config);
		stowHereButton = new StowHereButton(this, config);
		stowHereButton.register();
		feedback.setStowHereButton(stowHereButton);
		new SlotLocks(lockKey, config).register();

		ClientPlayNetworking.registerGlobalReceiver(StowResultPayload.TYPE,
				(payload, context) -> feedback.show(payload));

		StowawayCommand command = new StowawayCommand(this);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> command.register(dispatcher));

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> joinPending = true);
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
	}

	private void onEndTick(Minecraft mc) {
		if (pendingScreen != null) {
			mc.gui.setScreen(pendingScreen);
			pendingScreen = null;
		}
		stowHereButton.tick();
		feedback.tick(mc);
		LocalPlayer player = mc.player;
		if (player == null) {
			heldTicks = 0;
			return;
		}

		if (joinPending) {
			joinPending = false;
			if (!config.welcomeShown) showWelcome(player);
		}
		handleStowKey(player);
		while (undoKey.consumeClick()) request(player, Mode.UNDO);
		while (restockKey.consumeClick()) request(player, Mode.RESTOCK);
	}

	private void handleStowKey(LocalPlayer player) {
		boolean clicked = false;
		while (stowKey.consumeClick()) clicked = true;

		if (!config.previewOnHold) {
			if (clicked) request(player, Mode.STOW);
			return;
		}
		if (stowKey.isDown()) {
			heldTicks++;
			if (heldTicks == PREVIEW_DELAY_TICKS) {
				feedback.startPreview();
				request(player, Mode.PREVIEW);
			} else if (heldTicks > PREVIEW_DELAY_TICKS && (heldTicks - PREVIEW_DELAY_TICKS) % PREVIEW_REFRESH_TICKS == 0) {
				request(player, Mode.PREVIEW);
			}
			return;
		}
		if (heldTicks > 0 || clicked) { // released (or tapped faster than one tick)
			boolean previewed = heldTicks >= PREVIEW_DELAY_TICKS;
			heldTicks = 0;
			feedback.stopPreview();
			if (previewed && player.isShiftKeyDown()) {
				player.sendOverlayMessage(Component.literal("Stow cancelled").withStyle(ChatFormatting.GRAY));
			} else {
				request(player, Mode.STOW);
			}
		}
	}

	/** Sends a request to the server. Explains instead if the server doesn't have the mod. */
	void request(LocalPlayer player, int mode) {
		if (!ClientPlayNetworking.canSend(StowRequestPayload.TYPE)) {
			player.sendOverlayMessage(Component.literal("Stowaway isn't installed on this server")
					.withStyle(ChatFormatting.RED));
			return;
		}
		ClientPlayNetworking.send(config.toRequest(mode));
	}

	void openSettingsNextTick(Minecraft mc) {
		pendingScreen = new StowawayConfigScreen(mc.gui.screen(), config);
	}

	private void showWelcome(LocalPlayer player) {
		player.sendSystemMessage(StowFeedback.prefix()
				.append(Component.literal("Press [").withStyle(ChatFormatting.GRAY))
				.append(Component.keybind("key.stowaway.stow").withStyle(ChatFormatting.AQUA))
				.append(Component.literal("] near your chests to stow matching items. ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("/stowaway help").withStyle(style -> style
						.withColor(ChatFormatting.AQUA)
						.withClickEvent(new ClickEvent.SuggestCommand("/stowaway help"))))
				.append(Component.literal(" for more.").withStyle(ChatFormatting.GRAY)));
		config.welcomeShown = true;
		config.save();
	}

	public static StowawayConfig config() {
		return config;
	}
}
