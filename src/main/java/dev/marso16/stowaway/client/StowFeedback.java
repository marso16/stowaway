package dev.marso16.stowaway.client;

import dev.marso16.stowaway.config.StowawayConfig;
import dev.marso16.stowaway.network.StowResultPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec3;

/** Shows the result of a stow: a short message above the hotbar and particle trails to each container. */
final class StowFeedback {
	/** Particles per block of trail length. */
	private static final double TRAIL_DENSITY = 2.0;

	private StowFeedback() {
	}

	static void show(StowResultPayload result, StowawayConfig config) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) return;

		player.sendOverlayMessage(message(result));

		if (config.particles && mc.level != null) {
			Vec3 from = player.position().add(0, 1.0, 0);
			for (BlockPos pos : result.filled()) {
				trail(mc.level, from, Vec3.atCenterOf(pos));
			}
		}
	}

	static MutableComponent prefix() {
		return Component.literal("[Stowaway] ").withStyle(ChatFormatting.GOLD);
	}

	private static Component message(StowResultPayload result) {
		if (result.itemsMoved() > 0) {
			int containers = result.filled().size();
			return Component.literal("Stowed " + result.itemsMoved() + " item" + (result.itemsMoved() == 1 ? "" : "s")
					+ " into " + containers + " container" + (containers == 1 ? "" : "s")).withStyle(ChatFormatting.GREEN);
		}
		if (result.containersInRange() == 0) {
			return Component.literal("No containers nearby").withStyle(ChatFormatting.GRAY);
		}
		return Component.literal("Nothing to stow: no nearby container has those items").withStyle(ChatFormatting.GRAY);
	}

	/** A line of sparkles from the player to the container, plus a small burst at the container. */
	private static void trail(ClientLevel level, Vec3 from, Vec3 to) {
		Vec3 delta = to.subtract(from);
		int steps = Math.max(2, (int) (delta.length() * TRAIL_DENSITY));
		for (int i = 0; i <= steps; i++) {
			Vec3 p = from.add(delta.scale(i / (double) steps));
			level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0.01, 0);
		}
		for (int i = 0; i < 6; i++) {
			level.addParticle(ParticleTypes.HAPPY_VILLAGER,
					to.x + (Math.random() - 0.5) * 0.8, to.y + 0.4, to.z + (Math.random() - 0.5) * 0.8, 0, 0, 0);
		}
	}
}
