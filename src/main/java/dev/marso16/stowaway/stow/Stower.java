package dev.marso16.stowaway.stow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.marso16.stowaway.config.ServerConfig;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.network.StowResultPayload;
import eu.pb4.common.protection.api.CommonProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side logic for every Stowaway action. Runs on the server thread.
 *
 * <p>Stow rules:
 * <ul>
 *   <li>Chests, barrels, shulker boxes and your ender chest (each can be turned off).</li>
 *   <li>A container only receives an item it already contains (same item and components), or,
 *       with similar items on, an item from the same group (see {@link ItemGroups}). Exact matches win.</li>
 *   <li>Fills existing stacks first, then empty slots, nearest container first.</li>
 *   <li>Never touches armor, the offhand, the held item or locked slots; the hotbar only if asked.</li>
 *   <li>Skips vanilla-locked containers, unopened loot chests, and containers in claims the player
 *       can't use (when a protection mod supports Common Protection API).</li>
 * </ul>
 */
public final class Stower {
	/** The server never searches further than this, whatever the client or config asks for. */
	public static final int MAX_RANGE = 16;

	/** The outcome of an action, turned into a {@link StowResultPayload}. */
	public record Result(int status, int items, int containersInRange, List<BlockPos> positions) {
		static Result empty() {
			return new Result(StowResultPayload.OK, 0, 0, List.of());
		}
	}

	/**
	 * A container the player may use.
	 *
	 * @param pos         where it is (for trails and distance checks)
	 * @param container   what to read and write: the block entity, or the player's ender chest inventory
	 * @param blockEntity the block in the world, used later to check it still exists
	 */
	private record Target(BlockPos pos, Container container, BlockEntity blockEntity, boolean shulkerBox, double distanceSq) {
	}

	private Stower() {
	}

	// ------------------------------------------------------------------ stow / preview

	/** Stows into nearby containers, or with {@code dryRun} only reports which ones would receive items. */
	public static Result stow(ServerPlayer player, StowRequestPayload request, ServerConfig config, boolean dryRun) {
		if (player.isSpectator()) return Result.empty();
		List<Target> targets = findTargets(player, request, config);
		boolean similar = request.has(StowRequestPayload.SIMILAR_ITEMS) && config.allowSimilarItems;

		Inventory inventory = player.getInventory();
		Set<BlockPos> involved = new LinkedHashSet<>();
		List<UndoHistory.Move> moves = new ArrayList<>();
		int items = 0;

		for (int slot : stowableSlots(player, request)) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) continue;
			List<TagKey<Item>> groups = similar ? ItemGroups.groupsOf(stack) : List.of();

			if (dryRun) {
				boolean any = false;
				for (Target target : targets) {
					if (accepts(target, stack) && hasRoomFor(target.container(), stack)
							&& (containsSameItem(target.container(), stack)
									|| (similar && containsSimilar(target.container(), stack, groups)))) {
						involved.add(target.pos());
						any = true;
					}
				}
				if (any) items += stack.getCount();
				continue;
			}

			int before = stack.getCount();
			// Exact matches first, then (optionally) similar items.
			for (int pass = 0; pass < (similar ? 2 : 1) && !stack.isEmpty(); pass++) {
				for (Target target : targets) {
					if (!accepts(target, stack)) continue;
					boolean match = pass == 0
							? containsSameItem(target.container(), stack)
							: containsSimilar(target.container(), stack, groups);
					if (!match) continue;
					ItemStack template = stack.copyWithCount(1);
					int moved = insert(target.container(), stack);
					if (moved > 0) {
						involved.add(target.pos());
						target.container().setChanged();
						moves.add(new UndoHistory.Move(target.container(), target.blockEntity(), template, moved, slot));
					}
					if (stack.isEmpty()) break;
				}
			}
			if (stack.getCount() != before) {
				items += before - stack.getCount();
				inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			}
		}

		if (!dryRun && items > 0) {
			inventory.setChanged();
			UndoHistory.record(player, moves, config);
		}
		return new Result(StowResultPayload.OK, items, targets.size(), List.copyOf(involved));
	}

	/** Stows matching items into the container the player has open (chest, barrel, shulker box...). */
	public static Result stowHere(ServerPlayer player, StowRequestPayload request, ServerConfig config) {
		Container container = openContainer(player);
		if (container == null) return new Result(StowResultPayload.NO_OPEN_CONTAINER, 0, 0, List.of());
		boolean similar = request.has(StowRequestPayload.SIMILAR_ITEMS) && config.allowSimilarItems;
		boolean shulkerBox = container instanceof ShulkerBoxBlockEntity;
		BlockEntity blockEntity = container instanceof BlockEntity be ? be : null;

		Inventory inventory = player.getInventory();
		List<UndoHistory.Move> moves = new ArrayList<>();
		int items = 0;
		for (int slot : stowableSlots(player, request)) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) continue;
			if (shulkerBox && !stack.getItem().canFitInsideContainerItems()) continue;
			boolean match = containsSameItem(container, stack)
					|| (similar && containsSimilar(container, stack, ItemGroups.groupsOf(stack)));
			if (!match) continue;
			ItemStack template = stack.copyWithCount(1);
			int moved = insert(container, stack);
			if (moved > 0) {
				items += moved;
				moves.add(new UndoHistory.Move(container, blockEntity, template, moved, slot));
				inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			}
		}
		if (items > 0) {
			container.setChanged();
			inventory.setChanged();
			player.containerMenu.broadcastChanges();
			UndoHistory.record(player, moves, config);
		}
		return new Result(StowResultPayload.OK, items, 1, List.of());
	}

	/** The non-player container behind the open screen, if the player may still use it. */
	private static @Nullable Container openContainer(ServerPlayer player) {
		AbstractContainerMenu menu = player.containerMenu;
		if (menu == player.inventoryMenu || !menu.stillValid(player)) return null;
		for (Slot slot : menu.slots) {
			if (!(slot.container instanceof Inventory)) {
				return slot.container;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ restock

	/** Tops up partial hotbar and offhand stacks from nearby containers (exact matches only). */
	public static Result restock(ServerPlayer player, StowRequestPayload request, ServerConfig config) {
		if (player.isSpectator()) return Result.empty();
		List<Target> targets = findTargets(player, request, config);
		Inventory inventory = player.getInventory();
		Set<BlockPos> involved = new LinkedHashSet<>();
		int items = 0;

		int[] slots = new int[Inventory.SELECTION_SIZE + 1];
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) slots[i] = i;
		slots[Inventory.SELECTION_SIZE] = Inventory.SLOT_OFFHAND;

		for (int slot : slots) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || !stack.isStackable()) continue;
			int max = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize(stack));
			for (Target target : targets) {
				if (stack.getCount() >= max) break;
				int taken = take(target.container(), stack, max - stack.getCount());
				if (taken > 0) {
					stack.grow(taken);
					items += taken;
					involved.add(target.pos());
					target.container().setChanged();
				}
			}
		}
		if (items > 0) inventory.setChanged();
		return new Result(StowResultPayload.OK, items, targets.size(), List.copyOf(involved));
	}

	/** Removes up to {@code amount} items identical to {@code like} from the container; returns how many. */
	static int take(Container container, ItemStack like, int amount) {
		int taken = 0;
		// From the last slot backwards, so the stacks you see first in the chest stay.
		for (int i = container.getContainerSize() - 1; i >= 0 && taken < amount; i--) {
			ItemStack existing = container.getItem(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, like)) {
				int n = Math.min(amount - taken, existing.getCount());
				existing.shrink(n);
				if (existing.isEmpty()) container.setItem(i, ItemStack.EMPTY);
				taken += n;
			}
		}
		return taken;
	}

	// ------------------------------------------------------------------ targets

	/** Inventory slots that may be stowed: main inventory, the hotbar if asked, minus held and locked slots. */
	private static List<Integer> stowableSlots(ServerPlayer player, StowRequestPayload request) {
		Set<Integer> locked = new HashSet<>(request.lockedSlots());
		int selected = player.getInventory().getSelectedSlot();
		List<Integer> slots = new ArrayList<>();
		int first = request.has(StowRequestPayload.HOTBAR) ? 0 : Inventory.SELECTION_SIZE;
		for (int slot = first; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (slot != selected && !locked.contains(slot)) slots.add(slot);
		}
		return slots;
	}

	/** Allowed, usable containers within range, nearest first. */
	private static List<Target> findTargets(ServerPlayer player, StowRequestPayload request, ServerConfig config) {
		ServerLevel level = player.level();
		int range = Math.clamp(request.range(), 1, config.maxRange);
		Vec3 eyes = player.getEyePosition();
		BlockPos center = player.blockPosition();
		double maxDistanceSq = (double) range * range;
		boolean enderChests = request.has(StowRequestPayload.ENDER_CHEST) && config.allowEnderChest;
		List<Target> targets = new ArrayList<>();
		Target enderChest = null;

		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-range, -range, -range), center.offset(range, range, range))) {
			if (!level.isLoaded(pos)) continue;
			BlockEntity blockEntity = level.getBlockEntity(pos);
			if (blockEntity == null) continue;
			double distanceSq = eyes.distanceToSqr(Vec3.atCenterOf(pos));
			if (distanceSq > maxDistanceSq) continue;

			if (blockEntity instanceof EnderChestBlockEntity) {
				// Every ender chest opens the same inventory: keep only the nearest one.
				if (enderChests && (enderChest == null || distanceSq < enderChest.distanceSq())
						&& claimAllows(player, pos, config)) {
					enderChest = new Target(pos.immutable(), player.getEnderChestInventory(), blockEntity, false, distanceSq);
				}
				continue;
			}
			if (!(blockEntity instanceof BaseContainerBlockEntity container)) continue;

			boolean shulkerBox = container instanceof ShulkerBoxBlockEntity;
			boolean allowed = (request.has(StowRequestPayload.CHESTS) && container instanceof ChestBlockEntity)
					|| (request.has(StowRequestPayload.BARRELS) && container instanceof BarrelBlockEntity)
					|| (request.has(StowRequestPayload.SHULKER_BOXES) && shulkerBox);
			if (!allowed) continue;

			// Unopened loot chests: reading their contents would generate the loot. Leave them alone.
			if (container instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null) continue;
			// Respect vanilla container locks (and spectator rules), same as opening it by hand.
			if (!container.canOpen(player)) continue;
			if (!claimAllows(player, pos, config)) continue;

			targets.add(new Target(pos.immutable(), container, container, shulkerBox, distanceSq));
		}
		if (enderChest != null) targets.add(enderChest);
		targets.sort(Comparator.comparingDouble(Target::distanceSq));
		return targets;
	}

	/** Asks claim/protection mods (through Common Protection API) whether the player may use this block. */
	private static boolean claimAllows(ServerPlayer player, BlockPos pos, ServerConfig config) {
		return !config.respectClaims || CommonProtection.canInteractBlock(player.level(), pos, player.nameAndId(), player);
	}

	// ------------------------------------------------------------------ container helpers

	/** No shulker boxes (or other container items) inside shulker boxes. */
	private static boolean accepts(Target target, ItemStack stack) {
		return !target.shulkerBox() || stack.getItem().canFitInsideContainerItems();
	}

	private static boolean containsSameItem(Container container, ItemStack stack) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			if (ItemStack.isSameItemSameComponents(container.getItem(i), stack)) return true;
		}
		return false;
	}

	/** Same item with other components (e.g. other enchantments), or another item from the same group. */
	private static boolean containsSimilar(Container container, ItemStack stack, List<TagKey<Item>> groups) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack other = container.getItem(i);
			if (other.isEmpty()) continue;
			if (other.getItem() == stack.getItem() || ItemGroups.matches(groups, other)) return true;
		}
		return false;
	}

	private static int maxStack(Container container, ItemStack stack) {
		return Math.min(container.getMaxStackSize(stack), stack.getMaxStackSize());
	}

	private static boolean hasRoomFor(Container container, ItemStack stack) {
		int max = maxStack(container, stack);
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack existing = container.getItem(i);
			if (existing.isEmpty() ? container.canPlaceItem(i, stack)
					: ItemStack.isSameItemSameComponents(existing, stack) && existing.getCount() < max) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Moves as much of {@code stack} as fits into the container: first topping up matching
	 * stacks, then using empty slots. Shrinks {@code stack} and returns how many items moved.
	 */
	static int insert(Container container, ItemStack stack) {
		int start = stack.getCount();
		int max = maxStack(container, stack);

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
