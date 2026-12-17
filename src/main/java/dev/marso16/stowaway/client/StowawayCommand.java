package dev.marso16.stowaway.client;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import dev.marso16.stowaway.Stowaway;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** The client-side {@code /stowaway} command: help, stow now, settings. */
final class StowawayCommand {
	private final StowawayClient mod;

	StowawayCommand(StowawayClient mod) {
		this.mod = mod;
	}

	void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("stowaway")
				.executes(this::help)
				.then(literal("help").executes(this::help))
				.then(literal("now").executes(ctx -> {
					mod.requestStow(ctx.getSource().getPlayer());
					return 1;
				}))
				.then(literal("config").executes(ctx -> {
					mod.openSettingsNextTick(ctx.getSource().getClient());
					return 1;
				})));
	}

	/** Short enough to fit in the chat window with its title. */
	private int help(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource source = ctx.getSource();
		var config = StowawayClient.config();
		source.sendFeedback(Component.literal("── Stowaway " + Stowaway.version() + " ──")
				.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		source.sendFeedback(Component.literal(" Press [")
				.append(Component.keybind("key.stowaway.stow").withStyle(ChatFormatting.AQUA))
				.append("] to stow items into nearby chests")
				.withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(" that already contain the same item.").withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(" Range: " + config.range + " blocks · hotbar "
				+ (config.includeHotbar ? "included" : "kept")).withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(" Armor, offhand and held item are never moved.").withStyle(ChatFormatting.GRAY));
		source.sendFeedback(command("/stowaway now", "stow (same as the key)"));
		source.sendFeedback(command("/stowaway config", "settings"));
		source.sendFeedback(Component.literal(" Servers need Stowaway too (singleplayer: automatic)")
				.withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static Component command(String command, String description) {
		MutableComponent cmd = Component.literal(command).withStyle(style -> style
				.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.SuggestCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to put in chat"))));
		return Component.literal(" ").append(cmd)
				.append(Component.literal(" – " + description).withStyle(ChatFormatting.GRAY));
	}
}
