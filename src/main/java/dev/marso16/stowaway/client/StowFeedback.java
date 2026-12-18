package dev.marso16.stowaway.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import dev.marso16.stowaway.config.StowawayConfig;
import dev.marso16.stowaway.network.Mode;
import dev.marso16.stowaway.network.StowResultPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec3;

/**
 * Everything the player sees after a request: a short message above the hotbar, animated
 * trails to the containers involved, and the preview outlines while the stow key is held.
 *
 * <p>Particles are spawned as "always visible", so they show even with Particles set to Minimal.
 */
final class StowFeedback {
	/** Gold trail for stowing; blue for items coming back (undo, restock). */
	private static final ParticleOptions STOW_DUST = new DustParticleOptions(0xFFC23D, 1.2f);
	private static final ParticleOptions RETURN_DUST = new DustParticleOptions(0x4FC3F7, 1.2f);
	private static final ParticleOptions PREVIEW_DUST = new DustParticleOptions(0x55FF55, 0.9f);

	/** A trail: a line of dust plus a bright pulse that travels along it. */
	private static final int TRAIL_TICKS = 12;
	private static final double LINE_DENSITY = 3.0;
	/** Most outlines drawn at once while previewing (each one is ~20 particles every few ticks). */
	private static final int MAX_PREVIEW_OUTLINES = 24;
	private static final int PREVIEW_REDRAW_TICKS = 4;

	private record Trail(Vec3 from, Vec3 to, boolean returning) {
	}

	private final StowawayConfig config;
	private final List<Trail> trails = new ArrayList<>();
	private int trailAge;
	private List<BlockPos> previewPositions = List.of();
	private boolean previewing;
	private int previewClock;
	private StowHereButton stowHereButton;

	StowFeedback(StowawayConfig config) {
		this.config = config;
	}

	void setStowHereButton(StowHereButton button) {
		this.stowHereButton = button;
	}

	// ------------------------------------------------------------------ results

	void show(StowResultPayload result) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) return;

		if (result.mode() == Mode.PREVIEW) {
			if (!previewing) return; // key already released
			previewPositions = result.status() == StowResultPayload.OK ? result.positions() : List.of();
			player.sendOverlayMessage(previewMessage(result));
			return;
		}

		Component message = message(result);
		if (message != null) player.sendOverlayMessage(message);
		if (result.mode() == Mode.STOW_HERE && stowHereButton != null && result.status() == StowResultPayload.OK) {
			stowHereButton.showResult(Component.literal(result.items() > 0 ? "Stowed " + result.items() : "Nothing")
					.withStyle(result.items() > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		}

		if (config.particles && result.status() == StowResultPayload.OK && !result.positions().isEmpty()) {
			boolean returning = result.mode() == Mode.UNDO || result.mode() == Mode.RESTOCK;
			Vec3 at = player.position().add(0, 1.0, 0);
			trails.clear();
			for (BlockPos pos : result.positions()) {
				Vec3 box = Vec3.atCenterOf(pos);
				trails.add(returning ? new Trail(box, at, true) : new Trail(at, box, false));
			}
			trailAge = 0;
			if (mc.level != null) {
				for (Trail trail : trails) line(mc.level, trail);
			}
		}
	}

	static MutableComponent prefix() {
		return Component.literal("[Stowaway] ").withStyle(ChatFormatting.GOLD);
	}

	private static Component message(StowResultPayload result) {
		switch (result.status()) {
			case StowResultPayload.DISABLED:
				return gray("That's turned off on this server");
			case StowResultPayload.COOLDOWN:
				return null; // pressed twice quickly: the first press already did it
			case StowResultPayload.NOTHING_TO_UNDO:
				return gray("Nothing to undo (undo works for a few seconds after a stow)");
			case StowResultPayload.NO_OPEN_CONTAINER:
				return gray("Open a chest first");
			default:
				break;
		}
		int items = result.items();
		int containers = result.positions().size();
		return switch (result.mode()) {
			case Mode.UNDO -> green("Undone: " + count(items, "item") + " back in your inventory");
			case Mode.RESTOCK -> items > 0
					? green("Restocked " + count(items, "item") + " from " + count(containers, "container"))
					: gray(result.containersInRange() == 0 ? "No containers nearby" : "Nothing to restock");
			case Mode.STOW_HERE -> items > 0
					? green("Stowed " + count(items, "item") + " here")
					: gray("Nothing in your inventory matches this container");
			default -> items > 0
					? green("Stowed " + count(items, "item") + " into " + count(containers, "container"))
					: gray(result.containersInRange() == 0 ? "No containers nearby"
							: "Nothing to stow: no nearby container has those items");
		};
	}

	private static Component previewMessage(StowResultPayload result) {
		if (result.status() == StowResultPayload.DISABLED) return gray("That's turned off on this server");
		if (result.items() == 0) {
			return gray(result.containersInRange() == 0 ? "No containers nearby" : "Nothing to stow here");
		}
		return Component.literal("Release to stow " + count(result.items(), "item") + " into "
						+ count(result.positions().size(), "container"))
				.withStyle(ChatFormatting.GREEN)
				.append(Component.literal(" · sneak to cancel").withStyle(ChatFormatting.GRAY));
	}

	private static String count(int n, String noun) {
		return n + " " + noun + (n == 1 ? "" : "s");
	}

	private static Component green(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GREEN);
	}

	private static Component gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	// ------------------------------------------------------------------ preview

	void startPreview() {
		previewing = true;
		previewPositions = List.of();
		previewClock = 0;
	}

	void stopPreview() {
		previewing = false;
		previewPositions = List.of();
	}

	// ------------------------------------------------------------------ particles, every client tick

	void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			trails.clear();
			return;
		}
		if (!trails.isEmpty()) {
			trailAge++;
			for (Iterator<Trail> it = trails.iterator(); it.hasNext(); ) {
				Trail trail = it.next();
				pulse(level, trail, trailAge / (double) TRAIL_TICKS);
				if (trailAge >= TRAIL_TICKS) {
					burst(level, trail.to(), trail.returning());
					it.remove();
				}
			}
		}
		if (previewing && previewClock++ % PREVIEW_REDRAW_TICKS == 0) {
			int n = 0;
			for (BlockPos pos : previewPositions) {
				if (n++ >= MAX_PREVIEW_OUTLINES) break;
				outline(level, pos);
			}
		}
	}

	/** The faint line, drawn once when the result arrives. */
	private static void line(ClientLevel level, Trail trail) {
		Vec3 delta = trail.to().subtract(trail.from());
		int steps = Math.max(2, (int) (delta.length() * LINE_DENSITY));
		ParticleOptions dust = trail.returning() ? RETURN_DUST : STOW_DUST;
		for (int i = 0; i <= steps; i++) {
			Vec3 p = trail.from().add(delta.scale(i / (double) steps));
			level.addAlwaysVisibleParticle(dust, p.x, p.y, p.z, 0, 0, 0);
		}
	}

	/** A small bright cluster at fraction {@code t} of the way, so the eye can follow the items. */
	private static void pulse(ClientLevel level, Trail trail, double t) {
		Vec3 delta = trail.to().subtract(trail.from());
		Vec3 p = trail.from().add(delta.scale(Math.min(1.0, t)));
		ParticleOptions dust = trail.returning() ? RETURN_DUST : STOW_DUST;
		for (int i = 0; i < 3; i++) {
			level.addAlwaysVisibleParticle(dust, p.x + jitter(0.15), p.y + jitter(0.15), p.z + jitter(0.15), 0, 0, 0);
		}
		level.addAlwaysVisibleParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0, 0);
	}

	private static void burst(ClientLevel level, Vec3 at, boolean returning) {
		for (int i = 0; i < 8; i++) {
			level.addAlwaysVisibleParticle(returning ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER,
					at.x + jitter(0.8), at.y + 0.3 + jitter(0.4), at.z + jitter(0.8), 0, 0.02, 0);
		}
	}

	/** Corners and edge midpoints of the block: enough to read as a box, cheap enough to redraw. */
	private static void outline(ClientLevel level, BlockPos pos) {
		double x0 = pos.getX() - 0.02, y0 = pos.getY() - 0.02, z0 = pos.getZ() - 0.02;
		double x1 = pos.getX() + 1.02, y1 = pos.getY() + 1.02, z1 = pos.getZ() + 1.02;
		double[] xs = {x0, (x0 + x1) / 2, x1};
		double[] ys = {y0, (y0 + y1) / 2, y1};
		double[] zs = {z0, (z0 + z1) / 2, z1};
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				for (int k = 0; k < 3; k++) {
					// Points on an edge have at least two coordinates on a face (index 0 or 2).
					int onFace = (i != 1 ? 1 : 0) + (j != 1 ? 1 : 0) + (k != 1 ? 1 : 0);
					if (onFace >= 2) {
						level.addAlwaysVisibleParticle(PREVIEW_DUST, xs[i], ys[j], zs[k], 0, 0, 0);
					}
				}
			}
		}
	}

	private static double jitter(double size) {
		return (Math.random() - 0.5) * size;
	}
}
