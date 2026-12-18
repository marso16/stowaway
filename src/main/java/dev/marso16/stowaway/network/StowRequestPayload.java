package dev.marso16.stowaway.network;

import java.util.List;

import dev.marso16.stowaway.Stowaway;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: "do this now" ({@link Mode}), with the player's preferences.
 * The server clamps everything to its own limits, so a modified client can't reach further.
 *
 * @param mode        one of the {@link Mode} constants
 * @param range       search radius in blocks
 * @param flags       {@link #HOTBAR}, {@link #CHESTS}, ... bit flags
 * @param lockedSlots player inventory indices that must never be moved
 */
public record StowRequestPayload(int mode, int range, int flags, List<Integer> lockedSlots)
		implements CustomPacketPayload {

	public static final int HOTBAR = 1;
	public static final int CHESTS = 1 << 1;
	public static final int BARRELS = 1 << 2;
	public static final int SHULKER_BOXES = 1 << 3;
	public static final int ENDER_CHEST = 1 << 4;
	public static final int SIMILAR_ITEMS = 1 << 5;

	/** Player inventory is 41 slots (36 main + 4 armor + offhand). */
	public static final int MAX_LOCKED = 41;

	public static final Type<StowRequestPayload> TYPE = new Type<>(Stowaway.id("stow"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StowRequestPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StowRequestPayload::mode,
			ByteBufCodecs.VAR_INT, StowRequestPayload::range,
			ByteBufCodecs.VAR_INT, StowRequestPayload::flags,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_LOCKED)), StowRequestPayload::lockedSlots,
			StowRequestPayload::new);

	public boolean has(int flag) {
		return (flags & flag) != 0;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
