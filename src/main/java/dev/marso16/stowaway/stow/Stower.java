package dev.marso16.stowaway.stow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.marso16.stowaway.network.StowRequestPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side quick-stack: moves items from a player's inventory into nearby containers
 * that already hold the same item. Runs on the server thread.
 *
 * <p>Rules:
 * <ul>
 *   <li>Only chests, barrels and shulker boxes (each can be turned off).</li>
 *   <li>Only containers that already contain that exact item (same components, e.g. enchantments).</li>
 *   <li>Fills existing stacks first, then empty slots, nearest container first.</li>
 *   <li>Never touches armor or the offhand; the hotbar only if asked, and never the selected slot.</li>
 *   <li>Skips locked containers and unopened loot chests (reading them would generate their loot).</li>
 * </ul>
 */
public final class Stower {
	/** The server never searches further than this, whatever the client asks for. */
	public static final int MAX_RANGE = 16;

	/** Result: items moved, containers considered, and the containers that received items. */
	public record Result(int itemsMoved, int containersInRange, List<BlockPos> filled) {
	}

	private record Target(BlockPos pos, BaseContainerBlockEntity container, boolean shulkerBox, double distanceSq) {
	}

	private Stower() {
	}

	public static Result stow(ServerPlayer player, StowRequestPayload request) {
		if (player.isSpectator()) {
			return new Result(0, 0, List.of());
		}
		int range = Math.clamp(request.range(), 1, MAX_RANGE);
		List<Target> targets = findTargets(player, request, range);

		Inventory inventory = player.getInventory();
		Set<BlockPos> filled = new LinkedHashSet<>();
		int moved = 0;

		int firstSlot = request.includeHotbar() ? 0 : Inventory.SELECTION_SIZE;
		for (int slot = firstSlot; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (slot == inventory.getSelectedSlot()) continue; // never stow what you're holding
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) continue;

			int before = stack.getCount();
			for (Target target : targets) {
				if (target.shulkerBox() && !stack.getItem().canFitInsideContainerItems()) continue; // no shulkers in shulkers
				if (!containsSameItem(target.container(), stack)) continue;
				if (insert(target.container(), stack) > 0) {
					filled.add(target.pos());
					target.container().setChanged();
				}
				if (stack.isEmpty()) break;
			}
			int movedHere = before - stack.getCount();
			if (movedHere > 0) {
				moved += movedHere;
				inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			}
		}

		if (moved > 0) {
			inventory.setChanged();
		}
		return new Result(moved, targets.size(), List.copyOf(filled));
	}

	/** Allowed, openable containers within range, nearest first. */
	private static List<Target> findTargets(ServerPlayer player, StowRequestPayload request, int range) {
		ServerLevel level = player.level();
		Vec3 eyes = player.getEyePosition();
		BlockPos center = player.blockPosition();
		double maxDistanceSq = (double) range * range;
		List<Target> targets = new ArrayList<>();

		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
			if (!level.isLoaded(pos)) continue;
			BlockEntity blockEntity = level.getBlockEntity(pos);
			if (!(blockEntity instanceof BaseContainerBlockEntity container)) continue;

			boolean shulkerBox = container instanceof ShulkerBoxBlockEntity;
			boolean allowed = (request.chests() && container instanceof ChestBlockEntity)
					|| (request.barrels() && container instanceof BarrelBlockEntity)
					|| (request.shulkerBoxes() && shulkerBox);
			if (!allowed) continue;

			// Unopened loot chests: reading their contents would generate the loot. Leave them alone.
			if (container instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null) continue;
			// Respect vanilla container locks (and spectator rules), same as opening it by hand.
			if (!container.canOpen(player)) continue;

			double distanceSq = eyes.distanceToSqr(Vec3.atCenterOf(pos));
			if (distanceSq > maxDistanceSq) continue;

			targets.add(new Target(pos.immutable(), container, shulkerBox, distanceSq));
		}
		targets.sort(Comparator.comparingDouble(Target::distanceSq));
		return targets;
	}

	private static boolean containsSameItem(BaseContainerBlockEntity container, ItemStack stack) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			if (ItemStack.isSameItemSameComponents(container.getItem(i), stack)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Moves as much of {@code stack} as fits into the container: first topping up matching
	 * stacks, then using empty slots. Shrinks {@code stack} and returns how many items moved.
	 */
	private static int insert(BaseContainerBlockEntity container, ItemStack stack) {
		int start = stack.getCount();
		int max = Math.min(container.getMaxStackSize(stack), stack.getMaxStackSize());

		for (int i = 0; i < container.getContainerSize() && !stack.isEmpty(); i++) {
			ItemStack existing = container.getItem(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack) && existing.getCount() < max) {
				int add = Math.min(stack.getCount(), max - existing.getCount());
				existing.grow(add);
				stack.shrink(add);
			}
		}
		for (int i = 0; i < container.getContainerSize() && !stack.isEmpty(); i++) {
			if (container.getItem(i).isEmpty() && container.canPlaceItem(i, stack)) {
				container.setItem(i, stack.split(Math.min(stack.getCount(), max)));
			}
		}
		return start - stack.getCount();
	}
}
