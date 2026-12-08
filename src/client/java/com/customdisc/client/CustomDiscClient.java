package com.customdisc.client;

import com.customdisc.CustomDiscMod;
import com.customdisc.ModItems;
import com.customdisc.client.audio.ClientAudio;
import com.customdisc.client.gui.Mp3Screen;
import com.customdisc.net.JukeboxPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;

/** Client-only entrypoint: audio engine, GUI, HUD. Never loaded on a dedicated server. */
public class CustomDiscClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// jukebox messages from the server
		ClientPlayNetworking.registerGlobalReceiver(JukeboxPayload.TYPE,
				(payload, context) -> ClientAudio.onJukebox(payload));

		ClientTickEvents.END_CLIENT_TICK.register(ClientAudio::tick);

		// new world / leaving a world: stop all audio
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientAudio.stopEverything());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientAudio.stopEverything());

		HudElementRegistry.addLast(CustomDiscMod.id("now_playing"), NowPlayingHud::render);

		// right-click with the MP3 Player -> open the GUI (client side only; the event also fires on the
		// integrated server thread, so check isClientSide)
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() && player.getItemInHand(hand).is(ModItems.MP3_PLAYER)) {
				Minecraft.getInstance().setScreen(new Mp3Screen());
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}
}
