package dev.marso16.stowaway.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.network.StowRequestPayload;
import dev.marso16.stowaway.stow.Stower;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Client settings, stored in {@code config/stowaway.json}. Sent to the server with each
 * stow request; the server enforces its own limits (e.g. maximum range).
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
	/** Show particle trails to the containers that received items. */
	public boolean particles = true;
	/** Whether the one-time "how to use" chat tip has been shown. */
	public boolean welcomeShown = false;

	public StowRequestPayload toRequest() {
		return new StowRequestPayload(range, includeHotbar, chests, barrels, shulkerBoxes);
	}

	public static StowawayConfig load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				StowawayConfig config = GSON.fromJson(reader, StowawayConfig.class);
				if (config != null) {
					config.range = Math.clamp(config.range, 1, Stower.MAX_RANGE);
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
