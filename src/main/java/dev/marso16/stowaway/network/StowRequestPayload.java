package dev.marso16.stowaway.network;

import dev.marso16.stowaway.Stowaway;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: "stow my items now", with the player's preferences.
 * The server clamps the range to its own maximum, so a modified client can't reach further.
 */
public record StowRequestPayload(int range, boolean includeHotbar, boolean chests, boolean barrels, boolean shulkerBoxes)
		implements CustomPacketPayload {

	public static final Type<StowRequestPayload> TYPE = new Type<>(Stowaway.id("stow"));

	public static final StreamCodec<RegistryFriendlyByteBuf, StowRequestPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StowRequestPayload::range,
			ByteBufCodecs.BOOL, StowRequestPayload::includeHotbar,
			ByteBufCodecs.BOOL, StowRequestPayload::chests,
			ByteBufCodecs.BOOL, StowRequestPayload::barrels,
			ByteBufCodecs.BOOL, StowRequestPayload::shulkerBoxes,
			StowRequestPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
