package com.customdisc.client.audio;

import com.customdisc.ModItems;
import com.customdisc.YoutubeUtil;
import com.customdisc.client.NowPlayingHud;
import com.customdisc.net.JukeboxPayload;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Owns every audio stream on this client: the private MP3 Player stream and the positional jukebox streams. */
public final class ClientAudio {
	private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "customdisc-worker");
		t.setDaemon(true);
		return t;
	});

	// ---------------------------------------------------------------- MP3 player state
	private static volatile int mp3Gen;
	private static volatile AudioStream mp3Stream;
	private static volatile boolean mp3Loading;
	private static volatile boolean mp3Paused;
	private static volatile String status = "Idle";

	// ---------------------------------------------------------------- jukebox state
	private static final class Juke {
		final String url;
		final long createdTick;
		volatile AudioStream stream;
		volatile boolean dead;

		Juke(String url, long createdTick) {
			this.url = url;
			this.createdTick = createdTick;
		}
	}

	private static final Map<BlockPos, Juke> JUKES = new ConcurrentHashMap<>();
	private static long tickCounter;
	private static ClientLevel lastLevel;

	private ClientAudio() {}

	public static String status() { return status; }
	public static boolean isMp3Active() { return mp3Stream != null || mp3Loading; }
	public static boolean isMp3Paused() { return mp3Paused; }

	// ================================================================ MP3 player

	public static void playMp3(String rawLink) {
		String link = rawLink == null ? "" : rawLink.trim();
		if (YoutubeUtil.parse(link) == null) {
			status = "That is not a valid YouTube link.";
			chat("That is not a valid YouTube link.", ChatFormatting.RED);
			return;
		}
		stopMp3();
		final int gen = ++mp3Gen;
		mp3Loading = true;
		mp3Paused = false;
		status = "Loading...";

		POOL.execute(() -> {
			try {
				TrackResolver.Track track = TrackResolver.resolve(link, s -> {
					if (gen == mp3Gen) status = s;
				});
				if (gen != mp3Gen) return;

				AudioStream stream = new AudioStream(track.ffmpeg(), track.file(), 0,
						() -> { if (gen == mp3Gen) { mp3Stream = null; status = "Finished."; } },
						err -> { if (gen == mp3Gen) { mp3Stream = null; status = "Error: " + err; chat(err, ChatFormatting.RED); } });
				stream.setGain(mp3Volume());
				mp3Stream = stream;
				mp3Loading = false;
				status = "Playing: " + track.title();
				stream.start();
				Minecraft.getInstance().execute(() -> NowPlayingHud.show(track.title()));
			} catch (Exception e) {
				if (gen == mp3Gen) {
					mp3Loading = false;
					status = "Error: " + e.getMessage();
					chat(e.getMessage(), ChatFormatting.RED);
				}
			}
		});
	}

	public static void stopMp3() {
		mp3Gen++;
		AudioStream s = mp3Stream;
		mp3Stream = null;
		if (s != null) s.stop();
		mp3Loading = false;
		mp3Paused = false;
		status = "Stopped.";
	}

	public static void togglePause() {
		AudioStream s = mp3Stream;
		if (s == null) return;
		mp3Paused = !mp3Paused;
		s.setPaused(mp3Paused);
		status = mp3Paused ? "Paused." : "Playing.";
	}

	// ================================================================ jukebox

	public static void onJukebox(JukeboxPayload p) {
		BlockPos pos = p.pos().immutable();
		if (!p.start()) {
			removeJuke(pos);
			return;
		}
		Juke existing = JUKES.get(pos);
		if (existing != null && existing.url.equals(p.url())) return;
		removeJuke(pos);

		Juke juke = new Juke(p.url(), tickCounter);
		JUKES.put(pos, juke);
		POOL.execute(() -> {
			try {
				TrackResolver.Track track = TrackResolver.resolve(p.url(), s -> {});
				if (juke.dead) return;
				AudioStream stream = new AudioStream(track.ffmpeg(), track.file(), p.offsetMs(),
						() -> {},
						err -> chat("Jukebox audio failed: " + err, ChatFormatting.RED));
				stream.setGain(0f); // the tick loop raises it according to distance
				juke.stream = stream;
				stream.start();
				Minecraft.getInstance().execute(() -> {
					Minecraft mc = Minecraft.getInstance();
					if (!juke.dead && mc.gui != null) mc.gui.setNowPlaying(Component.literal(track.title()));
				});
			} catch (Exception e) {
				if (!juke.dead) chat("Jukebox: " + e.getMessage(), ChatFormatting.RED);
				removeJuke(pos);
			}
		});
	}

	private static void removeJuke(BlockPos pos) {
		Juke j = JUKES.remove(pos);
		if (j == null) return;
		j.dead = true;
		AudioStream s = j.stream;
		if (s != null) s.stop();
	}

	private static void stopAllJukes() {
		for (BlockPos pos : JUKES.keySet()) removeJuke(pos);
	}

	/** Called when joining/leaving a world: stop everything. */
	public static void stopEverything() {
		stopAllJukes();
		stopMp3();
		lastLevel = null;
	}

	// ================================================================ per-tick update

	public static void tick(Minecraft mc) {
		tickCounter++;
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			stopAllJukes();
			if (isMp3Active()) stopMp3();
			return;
		}

		// dimension change: the old dimension's jukeboxes are gone for us
		if (mc.level != lastLevel) {
			if (lastLevel != null) stopAllJukes();
			lastLevel = mc.level;
		}

		boolean gamePaused = mc.isPaused();

		// ---- MP3 player: only plays while the item is somewhere in the inventory
		if (isMp3Active() && !hasMp3(player)) {
			stopMp3();
			chat("MP3 Player left your inventory - music stopped.", ChatFormatting.GRAY);
		}
		AudioStream mp3 = mp3Stream;
		if (mp3 != null) {
			mp3.setGain(mp3Volume());
			mp3.setPan(0f);
			mp3.setPaused(mp3Paused || gamePaused);
		}

		// ---- jukeboxes: positional volume + stereo pan
		Vec3 ear = player.getEyePosition();
		float yawRad = (float) Math.toRadians(player.getYRot());
		double rightX = -Math.cos(yawRad);
		double rightZ = -Math.sin(yawRad);
		float master = mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.RECORDS);

		for (Map.Entry<BlockPos, Juke> entry : JUKES.entrySet()) {
			BlockPos pos = entry.getKey();
			Juke juke = entry.getValue();

			if (tickCounter - juke.createdTick > 40) { // grace period for the block update to arrive
				BlockState state = mc.level.getBlockState(pos);
				if (!state.is(Blocks.JUKEBOX) || !state.getValue(JukeboxBlock.HAS_RECORD)) {
					removeJuke(pos); // disc removed, jukebox broken, chunk unloaded...
					continue;
				}
			}

			AudioStream stream = juke.stream;
			if (stream == null) continue;

			double dx = pos.getX() + 0.5 - ear.x;
			double dy = pos.getY() + 0.5 - ear.y;
			double dz = pos.getZ() + 0.5 - ear.z;
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

			double falloff = Math.max(0.0, 1.0 - dist / 64.0); // vanilla discs are audible out to ~64 blocks
			stream.setGain((float) (falloff * falloff) * master);
			double pan = dist < 1.0 ? 0.0 : ((dx * rightX + dz * rightZ) / Math.max(1e-6, Math.sqrt(dx * dx + dz * dz))) * 0.7;
			stream.setPan((float) (Math.sqrt(dx * dx + dz * dz) < 1.0 ? 0.0 : pan));
			stream.setPaused(gamePaused);
		}
	}

	private static float mp3Volume() {
		Minecraft mc = Minecraft.getInstance();
		return mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.MUSIC);
	}

	private static boolean hasMp3(LocalPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (inv.getItem(i).is(ModItems.MP3_PLAYER)) return true;
		}
		// item currently held on the mouse cursor in an inventory screen still counts
		return player.containerMenu != null && player.containerMenu.getCarried().is(ModItems.MP3_PLAYER);
	}

	private static void chat(String text, ChatFormatting color) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) mc.player.displayClientMessage(Component.literal(text).withStyle(color), false);
		});
	}
}
