package com.customdisc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Data stored inside a YouTube disc item (data component). */
public record YoutubeData(String url, String title) {
	public static final Codec<YoutubeData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("url").forGetter(YoutubeData::url),
			Codec.STRING.optionalFieldOf("title", "").forGetter(YoutubeData::title)
	).apply(i, YoutubeData::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, YoutubeData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, YoutubeData::url,
			ByteBufCodecs.STRING_UTF8, YoutubeData::title,
			YoutubeData::new
	);
}
