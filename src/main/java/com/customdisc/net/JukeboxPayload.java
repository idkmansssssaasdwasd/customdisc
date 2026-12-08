package com.customdisc.net;

import com.customdisc.CustomDiscMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: start (or stop) playing a link for the jukebox at pos. offsetMs = how far into the song we are. */
public record JukeboxPayload(boolean start, BlockPos pos, String url, String title, long offsetMs)
		implements CustomPacketPayload {

	public static final CustomPacketPayload.Type<JukeboxPayload> TYPE =
			new CustomPacketPayload.Type<>(CustomDiscMod.id("jukebox"));

	public static final StreamCodec<RegistryFriendlyByteBuf, JukeboxPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, JukeboxPayload::start,
			BlockPos.STREAM_CODEC, JukeboxPayload::pos,
			ByteBufCodecs.STRING_UTF8, JukeboxPayload::url,
			ByteBufCodecs.STRING_UTF8, JukeboxPayload::title,
			ByteBufCodecs.VAR_LONG, JukeboxPayload::offsetMs,
			JukeboxPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
