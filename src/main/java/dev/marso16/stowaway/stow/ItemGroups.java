package dev.marso16.stowaway.stow;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * "Similar items" for the optional similar-item matching: a birch log may go into the chest
 * that holds oak logs, a diamond into the one with emeralds, and so on.
 *
 * <p>A fixed, hand-picked list of item tags: vanilla ones plus the shared {@code c:} tags that
 * Fabric and most mods use. Tags that don't exist in a world simply match nothing.
 */
public final class ItemGroups {
	private static final List<TagKey<Item>> GROUPS = new ArrayList<>();

	static {
		for (String path : List.of(
				"logs", "planks", "wooden_slabs", "wooden_stairs", "wooden_fences", "wooden_doors", "wooden_trapdoors",
				"saplings", "leaves", "small_flowers", "wool", "wool_carpets", "terracotta", "candles", "beds", "banners",
				"stone_bricks", "sand", "coals", "slabs", "stairs", "walls", "signs", "boats", "arrows")) {
			add("minecraft", path);
		}
		for (String path : List.of(
				"ores", "raw_materials", "ingots", "nuggets", "gems", "dusts", "seeds", "crops", "dyes",
				"glass_blocks", "glass_panes", "concretes", "concrete_powders", "glazed_terracottas",
				"stones", "cobblestones", "music_discs", "potions")) {
			add("c", path);
		}
	}

	private ItemGroups() {
	}

	private static void add(String namespace, String path) {
		GROUPS.add(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(namespace, path)));
	}

	/** The groups this item belongs to (usually none or one). Compute once per stack, then use {@link #matches}. */
	public static List<TagKey<Item>> groupsOf(ItemStack stack) {
		List<TagKey<Item>> groups = new ArrayList<>(2);
		for (TagKey<Item> group : GROUPS) {
			if (stack.typeHolder().is(group)) groups.add(group);
		}
		return groups;
	}

	/** True if {@code other} is in at least one of {@code groups}. */
	public static boolean matches(List<TagKey<Item>> groups, ItemStack other) {
		if (groups.isEmpty() || other.isEmpty()) return false;
		for (TagKey<Item> group : groups) {
			if (other.typeHolder().is(group)) return true;
		}
		return false;
	}
}
