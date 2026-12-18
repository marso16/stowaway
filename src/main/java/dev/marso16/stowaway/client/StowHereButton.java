package dev.marso16.stowaway.client;

import org.jspecify.annotations.Nullable;

import dev.marso16.stowaway.config.StowawayConfig;
import dev.marso16.stowaway.network.Mode;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.network.chat.Component;

/**
 * A small "Stow here" button next to chest, barrel, ender chest and shulker box screens:
 * moves every matching item from your inventory into the open container.
 */
final class StowHereButton {
	private static final Component LABEL = Component.literal("Stow here");
	private static final int WIDTH = 60;
	private static final int HEIGHT = 14;
	/** How long the button shows the result before going back to "Stow here". */
	private static final int RESULT_TICKS = 40;

	private final StowawayClient mod;
	private final StowawayConfig config;
	private @Nullable Button button;
	private int resetIn;

	StowHereButton(StowawayClient mod, StowawayConfig config) {
		this.mod = mod;
		this.config = config;
	}

	void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			button = null;
			if (!config.stowHereButton) return;
			// Chests, barrels and ender chests all use ContainerScreen.
			if (!(screen instanceof ContainerScreen) && !(screen instanceof ShulkerBoxScreen)) return;

			// Just right of the container window's top corner (the window is 176 wide; its height
			// depends on the number of chest rows), so it never covers a slot.
			int imageHeight = screen instanceof ContainerScreen chest ? 114 + chest.getMenu().getRowCount() * 18 : 166;
			int x = Math.min(width / 2 + 88 + 2, width - WIDTH);
			int y = (height - imageHeight) / 2;
			button = Button.builder(LABEL, b -> {
						if (mc.player != null) mod.request(mc.player, Mode.STOW_HERE);
					})
					.bounds(x, y, WIDTH, HEIGHT)
					.tooltip(Tooltip.create(Component.literal("Move items from your inventory that this container already has")))
					.build();
			Screens.getWidgets(screen).add(button);
			ScreenEvents.remove(screen).register(s -> button = null);
		});
	}

	/** Shows the outcome on the button for a moment. */
	void showResult(Component text) {
		if (button != null) {
			button.setMessage(text);
			resetIn = RESULT_TICKS;
		}
	}

	void tick() {
		if (resetIn > 0 && --resetIn == 0 && button != null) {
			button.setMessage(LABEL);
		}
	}
}
