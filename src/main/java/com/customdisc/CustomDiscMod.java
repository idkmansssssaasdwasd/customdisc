package com.customdisc;

import com.customdisc.command.DiscCommand;
import com.customdisc.net.JukeboxPayload;
import com.customdisc.server.JukeboxTracker;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;

/** Common entrypoint: runs on the dedicated server, the integrated server and the client. */
public class CustomDiscMod implements ModInitializer {
	public static final String MOD_ID = "customdisc";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModComponents.init();
		ModSounds.init();
		ModItems.init();

		// Server -> client message telling clients which jukebox should play which link.
		PayloadTypeRegistry.playS2C().register(JukeboxPayload.TYPE, JukeboxPayload.CODEC);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> DiscCommand.register(dispatcher));

		ServerTickEvents.END_SERVER_TICK.register(JukeboxTracker::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> JukeboxTracker.clear());

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(entries -> entries.accept(ModItems.MP3_PLAYER));
	}
}
