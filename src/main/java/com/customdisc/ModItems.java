package com.customdisc;

import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;

public final class ModItems {
	/** Points at data/customdisc/jukebox_song/youtube.json */
	public static final ResourceKey<JukeboxSong> YOUTUBE_SONG =
			ResourceKey.create(Registries.JUKEBOX_SONG, CustomDiscMod.id("youtube"));

	public static final Item YOUTUBE_DISC = register("youtube_disc",
			p -> new Item(p.stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(YOUTUBE_SONG)));

	public static final Item MP3_PLAYER = register("mp3_player",
			p -> new Item(p.stacksTo(1).rarity(Rarity.UNCOMMON)));

	private ModItems() {}

	private static Item register(String name, Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, CustomDiscMod.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
	}

	public static void init() {}
}
