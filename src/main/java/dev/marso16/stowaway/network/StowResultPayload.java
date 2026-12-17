package dev.marso16.stowaway.network;

import java.util.List;

import dev.marso16.stowaway.Stowaway;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: how many items were stowed, how many containers were in range,
 * and which containers received items (for the particle trails).
 */
public record StowResultPayload(int itemsMoved, int containersInRange, List<BlockPos> filled)
		implements CustomPacketPayload {

	/** Cap on positions sent back, to keep the packet small. */
	public static final int MAX_POSITIONS = 64;

	public static final Type<StowResultPayload> TYPE = new Type<>(Stowaway.id("stow_result"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StowResultPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StowResultPayload::itemsMoved,
			ByteBufCodecs.VAR_INT, StowResultPayload::containersInRange,
			BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_POSITIONS)), StowResultPayload::filled,
			StowResultPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
