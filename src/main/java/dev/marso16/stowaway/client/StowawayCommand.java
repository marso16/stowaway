package dev.marso16.stowaway.client;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.network.Mode;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** The client-side {@code /stowaway} command: help, now, undo, restock, unlockall, config. */
final class StowawayCommand {
	private final StowawayClient mod;

	StowawayCommand(StowawayClient mod) {
		this.mod = mod;
	}

	void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("stowaway")
				.executes(this::help)
				.then(literal("help").executes(this::help))
				.then(action("now", Mode.STOW))
				.then(action("undo", Mode.UNDO))
				.then(action("restock", Mode.RESTOCK))
				.then(literal("unlockall").executes(ctx -> {
					var config = StowawayClient.config();
					int n = config.lockedSlots.size();
					config.lockedSlots.clear();
					config.save();
					ctx.getSource().sendFeedback(StowFeedback.prefix().append(Component.literal(
							"Unlocked " + n + " slot" + (n == 1 ? "" : "s")).withStyle(ChatFormatting.GRAY)));
					return 1;
				}))
				.then(literal("config").executes(ctx -> {
					mod.openSettingsNextTick(ctx.getSource().getClient());
					return 1;
				})));
	}

	private LiteralArgumentBuilder<FabricClientCommandSource> action(String name, int mode) {
		return literal(name).executes(ctx -> {
			mod.request(ctx.getSource().getPlayer(), mode);
			return 1;
		});
	}

	/** Short enough to fit in the chat window with its title. */
	private int help(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource source = ctx.getSource();
		var config = StowawayClient.config();
		source.sendFeedback(Component.literal("── Stowaway " + Stowaway.version() + " ──")
				.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		source.sendFeedback(Component.literal(" ")
				.append(key("key.stowaway.stow")).append(" stow into nearby chests that have the item")
				.withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal("   hold it to preview, sneak + release to cancel").withStyle(ChatFormatting.DARK_GRAY));
		source.sendFeedback(Component.literal(" ")
				.append(key("key.stowaway.undo")).append(" undo · ")
				.append(key("key.stowaway.restock")).append(" restock hotbar · ")
				.append(key("key.stowaway.lock")).append(" lock slot (in inventory)")
				.withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(" Range " + config.range + " · hotbar " + (config.includeHotbar ? "included" : "kept")
				+ " · similar items " + (config.similarItems ? "on" : "off") + " · " + config.lockedSlots.size() + " locked")
				.withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(" Armor, offhand and held item are never moved.").withStyle(ChatFormatting.GRAY));
		source.sendFeedback(command("/stowaway now", "stow (same as the key)"));
		source.sendFeedback(command("/stowaway undo", "put back the last stow"));
		source.sendFeedback(command("/stowaway restock", "top up hotbar from chests"));
		source.sendFeedback(command("/stowaway unlockall", "unlock every slot"));
		source.sendFeedback(command("/stowaway config", "settings"));
		source.sendFeedback(Component.literal(" Servers need Stowaway too (singleplayer: automatic)")
				.withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static Component key(String name) {
		return Component.literal("[").append(Component.keybind(name)).append("]").withStyle(ChatFormatting.AQUA);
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
