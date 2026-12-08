package com.customdisc;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModComponents {
	public static final DataComponentType<YoutubeData> YOUTUBE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			CustomDiscMod.id("youtube"),
			DataComponentType.<YoutubeData>builder()
					.persistent(YoutubeData.CODEC)
					.networkSynchronized(YoutubeData.STREAM_CODEC)
					.build());

	private ModComponents() {}

	public static void init() {}
}
