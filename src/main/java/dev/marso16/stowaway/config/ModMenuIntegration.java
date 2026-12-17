package dev.marso16.stowaway.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import dev.marso16.stowaway.client.StowawayClient;

/** Settings (gear) button on Mod Menu's Mods screen. Only loaded when Mod Menu is installed. */
public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> new StowawayConfigScreen(parent, StowawayClient.config());
	}
}
