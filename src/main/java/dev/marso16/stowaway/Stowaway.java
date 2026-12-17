package dev.marso16.stowaway;

import java.util.Map;
import java.util.WeakHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.network.StowResultPayload;
import dev.marso16.stowaway.stow.Stower;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Common entrypoint (runs on both the client and dedicated servers): registers the network
 * messages and handles stow requests on the server.
 *
 * <p>Packages:
 * <ul>
 *   <li>{@code network}: the client -> server request and server -> client result</li>
 *   <li>{@code stow}: the server-side stowing logic</li>
 *   <li>{@code client}: key binding, feedback (chat + particles), client command</li>
 *   <li>{@code config}: client settings, settings screen, Mod Menu integration</li>
 * </ul>
 */
public class Stowaway implements ModInitializer {
	public static final String MOD_ID = "stowaway";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Minimum ticks between two stows by the same player (anti-spam): 10 ticks = 0.5 s. */
	private static final int COOLDOWN_TICKS = 10;

	/** Last stow tick per player; weak keys so disconnected players are forgotten. */
	private static final Map<ServerPlayer, Integer> LAST_STOW = new WeakHashMap<>();

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().register(StowRequestPayload.TYPE, StowRequestPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(StowResultPayload.TYPE, StowResultPayload.CODEC);

		// Fabric runs this on the server thread, so it's safe to touch the world here.
		ServerPlayNetworking.registerGlobalReceiver(StowRequestPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			Integer last = LAST_STOW.get(player);
			if (last != null && player.tickCount - last < COOLDOWN_TICKS && player.tickCount >= last) {
				return;
			}
			LAST_STOW.put(player, player.tickCount);

			Stower.Result result = Stower.stow(player, payload);
			ServerPlayNetworking.send(player, new StowResultPayload(result.itemsMoved(), result.containersInRange(),
					result.filled().stream().limit(StowResultPayload.MAX_POSITIONS).toList()));
		});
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
