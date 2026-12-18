package dev.marso16.stowaway;

import java.util.Map;
import java.util.WeakHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.marso16.stowaway.config.ServerConfig;
import dev.marso16.stowaway.network.Mode;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.network.StowResultPayload;
import dev.marso16.stowaway.stow.Stower;
import dev.marso16.stowaway.stow.UndoHistory;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Common entrypoint (runs on both the client and dedicated servers): registers the network
 * messages and handles requests on the server.
 *
 * <p>Packages:
 * <ul>
 *   <li>{@code network}: the client -> server request (with its {@code Mode}) and server -> client result</li>
 *   <li>{@code stow}: the server-side logic: stow, preview, restock, stow here, undo, similar items</li>
 *   <li>{@code client}: keys, feedback (messages, trails, preview outlines), slot locks, "Stow here" button, command</li>
 *   <li>{@code config}: client settings and screen, server settings, Mod Menu integration</li>
 * </ul>
 */
public class Stowaway implements ModInitializer {
	public static final String MOD_ID = "stowaway";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Last action tick per player; weak keys so disconnected players are forgotten. */
	private static final Map<ServerPlayer, Integer> LAST_ACTION = new WeakHashMap<>();
	private static final Map<ServerPlayer, Integer> LAST_PREVIEW = new WeakHashMap<>();
	/** Previews are read-only but still scan the area: at most one every 5 ticks per player. */
	private static final int PREVIEW_COOLDOWN_TICKS = 5;

	private static ServerConfig serverConfig;

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().register(StowRequestPayload.TYPE, StowRequestPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(StowResultPayload.TYPE, StowResultPayload.CODEC);

		// Re-read the server settings each time a world/server starts, so edits apply after a restart.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> serverConfig = ServerConfig.load());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> UndoHistory.forget(handler.player));

		// Fabric runs this on the server thread, so it's safe to touch the world here.
		ServerPlayNetworking.registerGlobalReceiver(StowRequestPayload.TYPE,
				(payload, context) -> ServerPlayNetworking.send(context.player(), handle(context.player(), payload)));
	}

	private static StowResultPayload handle(ServerPlayer player, StowRequestPayload request) {
		ServerConfig config = serverConfig != null ? serverConfig : (serverConfig = ServerConfig.load());
		int mode = request.mode();
		if (!config.allows(player)) {
			return StowResultPayload.status(mode, StowResultPayload.DISABLED);
		}
		// Previews have their own short cooldown, so previewing never delays the stow that follows.
		boolean preview = mode == Mode.PREVIEW;
		if (onCooldown(preview ? LAST_PREVIEW : LAST_ACTION, player, preview ? PREVIEW_COOLDOWN_TICKS : config.cooldownTicks)) {
			return StowResultPayload.status(mode, StowResultPayload.COOLDOWN);
		}

		Stower.Result result = switch (mode) {
			case Mode.STOW -> Stower.stow(player, request, config, false);
			case Mode.PREVIEW -> Stower.stow(player, request, config, true);
			case Mode.UNDO -> config.allowUndo ? UndoHistory.undo(player, config) : null;
			case Mode.RESTOCK -> config.allowRestock ? Stower.restock(player, request, config) : null;
			case Mode.STOW_HERE -> config.allowStowHere ? Stower.stowHere(player, request, config) : null;
			default -> null;
		};
		if (result == null) {
			return StowResultPayload.status(mode, StowResultPayload.DISABLED);
		}
		return new StowResultPayload(mode, result.status(), result.items(), result.containersInRange(),
				result.positions().stream().limit(StowResultPayload.MAX_POSITIONS).toList());
	}

	/** True if the player acted less than {@code ticks} ago; otherwise records this action. */
	private static boolean onCooldown(Map<ServerPlayer, Integer> lastTicks, ServerPlayer player, int ticks) {
		Integer last = lastTicks.get(player);
		if (last != null && player.tickCount >= last && player.tickCount - last < ticks) {
			return true;
		}
		lastTicks.put(player, player.tickCount);
		return false;
	}

	/** This mod's version, e.g. "1.0.0". */
	public static String version() {
		return FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
				.orElse("?");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
