package com.customdisc.client.audio;

import com.customdisc.YoutubeUtil;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Turns a YouTube link into a cached local audio file (downloaded once, replays are instant). */
public final class TrackResolver {
	public record Track(String id, String title, Path file, String ffmpeg) {}

	private static final Object DOWNLOAD_LOCK = new Object();

	private TrackResolver() {}

	/** Blocking: always call from a worker thread. */
	public static Track resolve(String rawLink, Consumer<String> status) throws Exception {
		YoutubeUtil.Ref ref = YoutubeUtil.parse(rawLink);
		if (ref == null) throw new IllegalArgumentException("That is not a valid YouTube link.");

		status.accept("Checking audio tools...");
		String ffmpeg = Tools.ffmpeg(status);

		if (ref.videoId() != null) {
			Track cached = cached(ref.videoId(), ffmpeg);
			if (cached != null) return cached;
		}

		String ytdlp = Tools.ytDlp(status).toString();

		status.accept("Fetching video info...");
		Tools.Result meta = Tools.run(List.of(ytdlp, "--no-warnings", "--no-playlist", "--playlist-items", "1",
				"--print", "id", "--print", "title", ref.url()));
		if (meta.code() != 0) throw new IOException(cleanError(meta.err()));
		String[] lines = meta.out().strip().split("\\R");
		if (lines.length == 0 || lines[0].isBlank()) throw new IOException("YouTube returned no video information.");
		String id = lines[0].trim();
		String title = lines.length > 1 && !lines[1].isBlank() ? lines[1].trim() : id;

		synchronized (DOWNLOAD_LOCK) {
			Track cached = cached(id, ffmpeg);
			if (cached != null) return cached;

			status.accept("Downloading audio: " + title);
			Files.createDirectories(Tools.CACHE);
			Tools.Result dl = Tools.run(List.of(ytdlp, "--no-warnings", "--no-playlist", "--playlist-items", "1",
					"-f", "bestaudio/best", "--no-progress",
					"-o", Tools.CACHE.resolve("%(id)s.%(ext)s").toString(), ref.url()));
			if (dl.code() != 0) throw new IOException(cleanError(dl.err()));

			Path file = findAudio(id);
			if (file == null) throw new IOException("The download finished but no audio file was found.");
			Files.writeString(Tools.CACHE.resolve(id + ".meta"), title, StandardCharsets.UTF_8);
			return new Track(id, title, file, ffmpeg);
		}
	}

	private static Track cached(String id, String ffmpeg) throws IOException {
		Path meta = Tools.CACHE.resolve(id + ".meta");
		if (!Files.exists(meta)) return null;
		Path file = findAudio(id);
		if (file == null) return null;
		return new Track(id, Files.readString(meta, StandardCharsets.UTF_8), file, ffmpeg);
	}

	private static Path findAudio(String id) throws IOException {
		if (!Files.isDirectory(Tools.CACHE)) return null;
		try (Stream<Path> list = Files.list(Tools.CACHE)) {
			return list.filter(p -> {
				String n = p.getFileName().toString();
				return n.startsWith(id + ".") && !n.contains(".part") && !n.endsWith(".ytdl") && !n.endsWith(".meta");
			}).findFirst().orElse(null);
		}
	}

	private static String cleanError(String stderr) {
		String best = null;
		for (String line : stderr.split("\\R")) {
			if (line.contains("ERROR")) best = line;
		}
		if (best == null) {
			String[] lines = stderr.strip().split("\\R");
			best = lines.length == 0 || lines[0].isBlank() ? "yt-dlp failed with no message." : lines[lines.length - 1];
		}
		return best.replaceFirst("^.*?ERROR:\\s*", "").strip();
	}
}
