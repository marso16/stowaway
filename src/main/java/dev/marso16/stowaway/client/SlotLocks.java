package dev.marso16.stowaway.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.marso16.stowaway.config.StowawayConfig;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Slot locking: in any inventory screen, point at one of your own slots and press the lock key.
 * Locked slots get a gold frame and are never stowed. Saved in the client settings.
 */
final class SlotLocks {
	private static final int FRAME = 0xFFFFB000;
	private static final int TINT = 0x40FFB000;

	private final KeyMapping lockKey;
	private final StowawayConfig config;

	SlotLocks(KeyMapping lockKey, StowawayConfig config) {
		this.lockKey = lockKey;
		this.config = config;
	}

	void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			// The creative inventory shows its tabs' own slots; locks are set from the survival inventory or chests.
			if (!(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!KeyMappingHelper.isActiveAndMatches(lockKey, event)) return true;
				if (s.getFocused() instanceof EditBox) return true; // typing (e.g. an anvil name), not locking
				toggleHovered(mc, s);
				return false; // handled: don't also let the screen use this key
			});
			ScreenEvents.afterExtract(screen).register(this::drawLocks);
		});
	}

	private void toggleHovered(Minecraft mc, Screen screen) {
		double mouseX = mc.mouseHandler.getScaledXPos(mc.getWindow());
		double mouseY = mc.mouseHandler.getScaledYPos(mc.getWindow());
		for (SlotWidget widget : slotWidgets(screen)) {
			int index = playerSlot(widget.slot());
			if (index < 0 || !widget.isMouseOver(mouseX, mouseY)) continue;
			if (!config.lockedSlots.remove(index)) config.lockedSlots.add(index);
			config.save();
			return;
		}
	}

	private void drawLocks(Screen screen, GuiGraphicsExtractor graphics) {
		if (config.lockedSlots.isEmpty()) return;
		for (SlotWidget widget : slotWidgets(screen)) {
			int index = playerSlot(widget.slot());
			if (index < 0 || !config.lockedSlots.contains(index)) continue;
			int x = widget.getX();
			int y = widget.getY();
			int w = widget.getWidth();
			int h = widget.getHeight();
			graphics.fill(x, y, x + w, y + h, TINT);
			graphics.outline(x, y, w, h, FRAME);
		}
	}

	/** The player inventory index (0-35) behind a slot, or -1 for armor, offhand and other containers. */
	private static int playerSlot(@Nullable Slot slot) {
		if (slot == null || !(slot.container instanceof Inventory)) return -1;
		int index = slot.getContainerSlot();
		return index >= 0 && index < Inventory.INVENTORY_SIZE ? index : -1;
	}

	/** In 26.4 slots are widgets, grouped per section (container, inventory, hotbar...). */
	private static List<SlotWidget> slotWidgets(Screen screen) {
		List<SlotWidget> widgets = new ArrayList<>();
		for (GuiEventListener child : screen.children()) {
			if (child instanceof SlotGroup group) {
				widgets.addAll(group.children());
			}
		}
		return widgets;
	}
}
