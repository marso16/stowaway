package dev.marso16.stowaway.stow;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import dev.marso16.stowaway.config.ServerConfig;
import dev.marso16.stowaway.network.StowResultPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Remembers each player's last stow for a few seconds so it can be undone.
 * Kept in memory only: a restart or relog forgets it.
 */
public final class UndoHistory {
	/**
	 * One stack's worth of items that went from an inventory slot into a container.
	 *
	 * @param blockEntity the block the container belongs to, or null (e.g. a double chest seen through a menu)
	 * @param item        what moved (count 1, used as a template)
	 */
	public record Move(Container container, @Nullable BlockEntity blockEntity, ItemStack item, int count, int fromSlot) {
	}

	private record Entry(List<Move> moves, long expiresAtMillis) {
	}

	private static final Map<UUID, Entry> LAST = new ConcurrentHashMap<>();

	private UndoHistory() {
	}

	static void record(ServerPlayer player, List<Move> moves, ServerConfig config) {
		if (!config.allowUndo || moves.isEmpty()) return;
		LAST.put(player.getUUID(), new Entry(List.copyOf(moves), System.currentTimeMillis() + config.undoSeconds * 1000L));
	}

	public static void forget(ServerPlayer player) {
		LAST.remove(player.getUUID());
	}

	/**
	 * Takes the items back from the containers and returns them to the player, preferably to
	 * the slot they came from. Items taken out of a container meanwhile stay gone; items that
	 * don't fit back in the inventory stay in the container.
	 */
	public static Stower.Result undo(ServerPlayer player, ServerConfig config) {
		Entry entry = LAST.remove(player.getUUID());
		if (entry == null || System.currentTimeMillis() > entry.expiresAtMillis()) {
			return new Stower.Result(StowResultPayload.NOTHING_TO_UNDO, 0, 0, List.of());
		}

		Inventory inventory = player.getInventory();
		Set<BlockPos> involved = new LinkedHashSet<>();
		double maxDistanceSq = Math.pow(config.maxRange + 4, 2);
		int returned = 0;

		List<Move> moves = entry.moves();
		for (int i = moves.size() - 1; i >= 0; i--) {
			Move move = moves.get(i);
			BlockEntity be = move.blockEntity();
			if (be != null) {
				if (be.isRemoved() || be.getLevel() != player.level()
						|| player.getEyePosition().distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > maxDistanceSq) {
					continue;
				}
			} else if (!move.container().stillValid(player)) {
				continue;
			}

			int taken = Stower.take(move.container(), move.item(), move.count());
			if (taken == 0) continue;
			ItemStack back = move.item().copyWithCount(taken);

			ItemStack inSlot = inventory.getItem(move.fromSlot());
			if (inSlot.isEmpty()) {
				inventory.setItem(move.fromSlot(), back.split(back.getCount()));
			} else if (ItemStack.isSameItemSameComponents(inSlot, back)) {
				int add = Math.min(back.getCount(), inSlot.getMaxStackSize() - inSlot.getCount());
				inSlot.grow(add);
				back.shrink(add);
			}
			if (!back.isEmpty()) inventory.add(back);
			if (!back.isEmpty()) Stower.insert(move.container(), back); // no room: leave the rest where it was

			move.container().setChanged();
			returned += taken - back.getCount();
			if (be != null) involved.add(be.getBlockPos());
		}
		if (returned > 0) {
			inventory.setChanged();
			player.containerMenu.broadcastChanges();
		}
		return new Stower.Result(StowResultPayload.OK, returned, involved.size(), List.copyOf(involved));
	}
}
