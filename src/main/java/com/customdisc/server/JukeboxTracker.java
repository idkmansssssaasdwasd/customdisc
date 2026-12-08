package com.customdisc.server;

import com.customdisc.ModComponents;
import com.customdisc.YoutubeData;
import com.customdisc.net.JukeboxPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * Once per second: finds jukeboxes near players that contain a YouTube disc and tells each nearby player's
 * client to play it. Works for discs inserted by hand, hoppers, dispensers... anything, because it
 * looks at the actual jukebox contents instead of hooking one specific interaction.
 */
public final class JukeboxTracker {
	private record Key(ResourceKey<Level> dim, BlockPos pos) {}

	private static final class Active {
		final YoutubeData data;
		final long startMs;
		final Set<UUID> told = new HashSet<>();

		Active(YoutubeData data, long startMs) {
			this.data = data;
			this.startMs = startMs;
		}
	}

	private static final Map<Key, Active> ACTIVE = new HashMap<>();
	private static final int SCAN_CHUNKS = 5;     // 5 chunks = 80 blocks
	private static final double HEAR_BLOCKS = 64; // start telling players within this distance
	private static final double FORGET_BLOCKS = 80; // tell them to stop beyond this

	private JukeboxTracker() {}

	public static void clear() {
		ACTIVE.clear();
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;

		long now = System.currentTimeMillis();
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		Set<Key> alive = new HashSet<>();

		// 1) discover playing YouTube jukeboxes around every player
		for (ServerPlayer player : players) {
			ServerLevel level = (ServerLevel) player.level();
			int pcx = player.blockPosition().getX() >> 4;
			int pcz = player.blockPosition().getZ() >> 4;
			for (int dx = -SCAN_CHUNKS; dx <= SCAN_CHUNKS; dx++) {
				for (int dz = -SCAN_CHUNKS; dz <= SCAN_CHUNKS; dz++) {
					LevelChunk chunk = level.getChunkSource().getChunkNow(pcx + dx, pcz + dz);
					if (chunk == null) continue;
					for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
						if (!(be instanceof JukeboxBlockEntity jukebox)) continue;
						BlockState state = jukebox.getBlockState();
						if (!state.is(Blocks.JUKEBOX) || !state.getValue(JukeboxBlock.HAS_RECORD)) continue;
						YoutubeData data = jukebox.getTheItem().get(ModComponents.YOUTUBE);
						if (data == null) continue;

						Key key = new Key(level.dimension(), jukebox.getBlockPos().immutable());
						if (!alive.add(key)) continue; // already handled via another player
						Active active = ACTIVE.get(key);
						if (active == null || !active.data.url().equals(data.url())) {
							if (active != null) sendStop(server, key, active);
							ACTIVE.put(key, new Active(data, now));
						}
					}
				}
			}
		}

		// 2) start/stop per player, drop jukeboxes that are gone
		Iterator<Map.Entry<Key, Active>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Key, Active> entry = it.next();
			Key key = entry.getKey();
			Active active = entry.getValue();

			if (!alive.contains(key)) {
				sendStop(server, key, active);
				it.remove();
				continue;
			}

			Vec3 center = Vec3.atCenterOf(key.pos());
			for (ServerPlayer player : players) {
				boolean sameDim = player.level().dimension().equals(key.dim());
				double dist2 = sameDim ? player.distanceToSqr(center) : Double.MAX_VALUE;
				boolean told = active.told.contains(player.getUUID());
				if (!told && dist2 <= HEAR_BLOCKS * HEAR_BLOCKS) {
					ServerPlayNetworking.send(player, new JukeboxPayload(true, key.pos(),
							active.data.url(), active.data.title(), now - active.startMs));
					active.told.add(player.getUUID());
				} else if (told && dist2 > FORGET_BLOCKS * FORGET_BLOCKS) {
					ServerPlayNetworking.send(player, new JukeboxPayload(false, key.pos(), "", "", 0));
					active.told.remove(player.getUUID());
				}
			}
			active.told.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
		}
	}

	private static void sendStop(MinecraftServer server, Key key, Active active) {
		for (UUID id : active.told) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				ServerPlayNetworking.send(player, new JukeboxPayload(false, key.pos(), "", "", 0));
			}
		}
		active.told.clear();
	}
}
