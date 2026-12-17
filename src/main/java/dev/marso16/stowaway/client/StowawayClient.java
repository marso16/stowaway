package dev.marso16.stowaway.client;

import com.mojang.blaze3d.platform.InputConstants;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.config.StowawayConfig;
import dev.marso16.stowaway.config.StowawayConfigScreen;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.network.StowResultPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Client entrypoint: the stow key, the result feedback, the {@code /stowaway} command. */
public class StowawayClient implements ClientModInitializer {
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Stowaway.id("main"));

	private static StowawayConfig config;

	private KeyMapping stowKey;
	/** Set when joining a world; handled on the next tick once the player exists. */
	private volatile boolean joinPending;
	/** A screen to open on the next tick (commands run while the chat screen is closing). */
	private Screen pendingScreen;

	@Override
	public void onInitializeClient() {
		config = StowawayConfig.load();

		stowKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.stowaway.stow", InputConstants.KEY_G, KEY_CATEGORY));

		ClientPlayNetworking.registerGlobalReceiver(StowResultPayload.TYPE,
				(payload, context) -> StowFeedback.show(payload, config));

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
		LocalPlayer player = mc.player;
		if (player == null) return;

		if (joinPending) {
			joinPending = false;
			if (!config.welcomeShown) showWelcome(player);
		}
		while (stowKey.consumeClick()) {
			requestStow(player);
		}
	}

	/** Asks the server to stow. Explains instead if the server doesn't have the mod. */
	void requestStow(LocalPlayer player) {
		if (!ClientPlayNetworking.canSend(StowRequestPayload.TYPE)) {
			player.sendOverlayMessage(Component.literal("Stowaway isn't installed on this server")
					.withStyle(ChatFormatting.RED));
			return;
		}
		ClientPlayNetworking.send(config.toRequest());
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
