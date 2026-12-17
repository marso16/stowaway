package dev.marso16.stowaway.config;

import java.util.function.Consumer;

import dev.marso16.stowaway.stow.Stower;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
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
		toggle("Particle trails", config.particles, v -> config.particles = v);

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
		add(CycleButton.onOffBuilder(value)
				.create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.literal(label), (b, v) -> setter.accept(v)));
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
