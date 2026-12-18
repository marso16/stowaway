package dev.marso16.stowaway.network;

import java.util.List;

import dev.marso16.stowaway.Stowaway;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: the outcome of a request.
 *
 * @param mode              the request's {@link Mode}
 * @param status            {@link #OK} or why nothing happened
 * @param items             items moved (or, for a preview, items that would move)
 * @param containersInRange containers considered
 * @param positions         containers involved (trails, preview outlines), nearest first
 */
public record StowResultPayload(int mode, int status, int items, int containersInRange, List<BlockPos> positions)
		implements CustomPacketPayload {

	public static final int OK = 0;
	/** The server owner turned this feature (or the whole mod) off, or this player isn't allowed. */
	public static final int DISABLED = 1;
	/** Undo: nothing to undo, or it's too late. */
	public static final int NOTHING_TO_UNDO = 2;
	/** Stow here: no container screen is open. */
	public static final int NO_OPEN_CONTAINER = 3;
	/** Too many requests in a short time. */
	public static final int COOLDOWN = 4;

	/** Cap on positions sent back, to keep the packet small. */
	public static final int MAX_POSITIONS = 64;

	public static final Type<StowResultPayload> TYPE = new Type<>(Stowaway.id("stow_result"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StowResultPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StowResultPayload::mode,
			ByteBufCodecs.VAR_INT, StowResultPayload::status,
			ByteBufCodecs.VAR_INT, StowResultPayload::items,
			ByteBufCodecs.VAR_INT, StowResultPayload::containersInRange,
			BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_POSITIONS)), StowResultPayload::positions,
			StowResultPayload::new);

	public static StowResultPayload status(int mode, int status) {
		return new StowResultPayload(mode, status, 0, 0, List.of());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
