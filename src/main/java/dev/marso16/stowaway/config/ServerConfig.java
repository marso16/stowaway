package dev.marso16.stowaway.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import dev.marso16.stowaway.Stowaway;
import dev.marso16.stowaway.stow.Stower;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server-side limits, in {@code config/stowaway-server.json}. Created with defaults on first start.
 * In singleplayer the built-in server uses the same file. Changes apply after a restart.
 */
public final class ServerConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(Stowaway.MOD_ID + "-server.json");

	/** Master switch: false turns every Stowaway action off on this server. */
	public boolean enabled = true;
	/** Largest search radius players may use (1 to 16). */
	public int maxRange = Stower.MAX_RANGE;
	/** Minimum ticks between two actions by the same player (20 ticks = 1 second). */
	public int cooldownTicks = 10;
	public boolean allowEnderChest = true;
	public boolean allowSimilarItems = true;
	public boolean allowRestock = true;
	public boolean allowStowHere = true;
	public boolean allowUndo = true;
	/** How long after a stow it can still be undone. */
	public int undoSeconds = 10;
	/** Skip containers that a claim/protection mod (via Common Protection API) says the player can't use. */
	public boolean respectClaims = true;
	/** Player names allowed to use Stowaway. Empty means everyone. */
	public List<String> allowedPlayers = new ArrayList<>();

	public boolean allows(ServerPlayer player) {
		return enabled && (allowedPlayers.isEmpty()
				|| allowedPlayers.stream().anyMatch(name -> name.equalsIgnoreCase(player.getGameProfile().name())));
	}

	public static ServerConfig load() {
		ServerConfig config = null;
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				config = GSON.fromJson(reader, ServerConfig.class);
			} catch (IOException | JsonParseException e) {
				Stowaway.LOGGER.warn("Could not read {}, using defaults", FILE, e);
			}
		}
		if (config == null) config = new ServerConfig();
		config.maxRange = Math.clamp(config.maxRange, 1, Stower.MAX_RANGE);
		config.cooldownTicks = Math.max(0, config.cooldownTicks);
		config.undoSeconds = Math.clamp(config.undoSeconds, 1, 600);
		if (config.allowedPlayers == null) config.allowedPlayers = new ArrayList<>();
		config.save(); // writes new fields added by updates, keeps the owner's values
		return config;
	}

	private void save() {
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
