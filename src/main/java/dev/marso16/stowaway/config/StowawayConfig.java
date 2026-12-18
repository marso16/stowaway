package dev.marso16.stowaway.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.stow.Stower;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Client settings, stored in {@code config/stowaway.json}. Sent to the server with each
 * request; the server enforces its own limits (see {@link ServerConfig}).
 */
public final class StowawayConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(Stowaway.MOD_ID + ".json");

	/** Search radius in blocks (1 to 16). */
	public int range = 8;
	/** Also stow items from the hotbar (the selected slot is never stowed). */
	public boolean includeHotbar = false;
	public boolean chests = true;
	public boolean barrels = true;
	public boolean shulkerBoxes = true;
	/** Your ender chest counts as one more container (when one is in range). */
	public boolean enderChest = true;
	/** Also stow into containers holding similar items (any log with logs, any ore with ores...). */
	public boolean similarItems = false;
	/** Show particle trails to the containers that received items. */
	public boolean particles = true;
	/** Holding the stow key outlines the containers that would receive items; stow on release. */
	public boolean previewOnHold = true;
	/** Show the "Stow here" button next to chest, barrel and shulker box screens. */
	public boolean stowHereButton = true;
	/** Player inventory slots Stowaway never moves (0-8 hotbar, 9-35 main inventory). */
	public Set<Integer> lockedSlots = new TreeSet<>();
	/** Whether the one-time "how to use" chat tip has been shown. */
	public boolean welcomeShown = false;

	public StowRequestPayload toRequest(int mode) {
		int flags = (includeHotbar ? StowRequestPayload.HOTBAR : 0)
				| (chests ? StowRequestPayload.CHESTS : 0)
				| (barrels ? StowRequestPayload.BARRELS : 0)
				| (shulkerBoxes ? StowRequestPayload.SHULKER_BOXES : 0)
				| (enderChest ? StowRequestPayload.ENDER_CHEST : 0)
				| (similarItems ? StowRequestPayload.SIMILAR_ITEMS : 0);
		return new StowRequestPayload(mode, range, flags,
				lockedSlots.stream().limit(StowRequestPayload.MAX_LOCKED).toList());
	}

	public static StowawayConfig load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				StowawayConfig config = GSON.fromJson(reader, StowawayConfig.class);
				if (config != null) {
					config.range = Math.clamp(config.range, 1, Stower.MAX_RANGE);
					// Settings files from older versions don't have the newer fields.
					config.lockedSlots = config.lockedSlots == null ? new TreeSet<>() : new TreeSet<>(config.lockedSlots);
					return config;
				}
			} catch (IOException | JsonParseException e) {
				Stowaway.LOGGER.warn("Could not read {}, using defaults", FILE, e);
			}
		}
		StowawayConfig config = new StowawayConfig();
		config.save();
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			Stowaway.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
