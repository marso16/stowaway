package dev.marso16.stowaway.config;

import java.util.function.Consumer;

import dev.marso16.stowaway.stow.Stower;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Settings screen: {@code /stowaway config} or the gear button in Mod Menu. Saved on close. */
public final class StowawayConfigScreen extends Screen {
	private static final int BUTTON_WIDTH = 150;
	private static final int BUTTON_HEIGHT = 20;
	private static final int COLUMN_GAP = 10;
	private static final int ROW_STEP = 24;
	private static final int TOP = 40;

	private final Screen parent;
	private final StowawayConfig config;
	private int index;

	public StowawayConfigScreen(Screen parent, StowawayConfig config) {
		super(Component.literal("Stowaway Settings"));
		this.parent = parent;
		this.config = config;
	}

	@Override
	protected void init() {
		index = 0;
		add(new RangeSlider());
		toggle("Include hotbar", config.includeHotbar, v -> config.includeHotbar = v);
		toggle("Chests", config.chests, v -> config.chests = v);
		toggle("Barrels", config.barrels, v -> config.barrels = v);
		toggle("Shulker boxes", config.shulkerBoxes, v -> config.shulkerBoxes = v);
		toggle("Ender chest", config.enderChest, v -> config.enderChest = v);
		toggle("Similar items", config.similarItems, v -> config.similarItems = v,
				"Also stow into containers with similar items: any log with logs, any ore with ores, enchanted books together...");
		toggle("Preview on hold", config.previewOnHold, v -> config.previewOnHold = v,
				"Hold the stow key to outline the containers first, release to stow. Sneak while releasing to cancel.");
		toggle("Stow here button", config.stowHereButton, v -> config.stowHereButton = v,
				"A button next to chest, barrel and shulker box screens");
		toggle("Particle trails", config.particles, v -> config.particles = v);
		add(Button.builder(lockedLabel(), b -> {
			config.lockedSlots.clear();
			b.setMessage(lockedLabel());
		}).size(BUTTON_WIDTH, BUTTON_HEIGHT)
				.tooltip(Component.literal("Lock a slot: open your inventory, point at the slot, press the lock key (K)"))
				.build());

		int rows = (index + 1) / 2;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - 100, Math.min(height - 28, TOP + rows * ROW_STEP + 10), 200, BUTTON_HEIGHT)
				.build());
	}

	/** Two columns, left to right, top to bottom. */
	private void add(AbstractWidget widget) {
		int left = width / 2 - BUTTON_WIDTH - COLUMN_GAP / 2;
		widget.setX(left + (index % 2) * (BUTTON_WIDTH + COLUMN_GAP));
		widget.setY(TOP + (index / 2) * ROW_STEP);
		addRenderableWidget(widget);
		index++;
	}

	private void toggle(String label, boolean value, Consumer<Boolean> setter) {
		toggle(label, value, setter, null);
	}

	private void toggle(String label, boolean value, Consumer<Boolean> setter, String tooltip) {
		CycleButton<Boolean> button = CycleButton.onOffBuilder(value)
				.create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.literal(label), (b, v) -> setter.accept(v));
		if (tooltip != null) button.setTooltip(Tooltip.create(Component.literal(tooltip)));
		add(button);
	}

	private Component lockedLabel() {
		int n = config.lockedSlots.size();
		return Component.literal(n == 0 ? "No locked slots" : "Unlock all " + n + " slot" + (n == 1 ? "" : "s"));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 15, 0xFFFFFFFF);
		graphics.centeredText(font, Component.literal("Stows into containers that already hold the same item"),
				width / 2, 26, 0xFFA0A0A0);
	}

	@Override
	public void onClose() {
		config.save();
		minecraft.gui.setScreen(parent);
	}

	/** Range 1..16 blocks. */
	private final class RangeSlider extends AbstractSliderButton {
		RangeSlider() {
			super(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.empty(), (config.range - 1) / (double) (Stower.MAX_RANGE - 1));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal("Range: " + config.range + " blocks"));
		}

		@Override
		protected void applyValue() {
			config.range = 1 + (int) Math.round(value * (Stower.MAX_RANGE - 1));
		}
	}
}
