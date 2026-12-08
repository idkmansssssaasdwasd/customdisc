package com.customdisc.client.audio;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/** Finds / downloads yt-dlp and ffmpeg into <game dir>/customdisc/bin and runs external processes. */
public final class Tools {
	public static final Path ROOT = FabricLoader.getInstance().getGameDir().resolve("customdisc");
	public static final Path BIN = ROOT.resolve("bin");
	public static final Path CACHE = ROOT.resolve("cache");

	private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	private static final String ARCH = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
	private static final boolean WINDOWS = OS.contains("win");
	private static final boolean MAC = OS.contains("mac");
	private static final boolean ARM = ARCH.contains("aarch64") || ARCH.contains("arm64");

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.ALWAYS)
			.connectTimeout(Duration.ofSeconds(20))
			.build();
	private static final Object LOCK = new Object();
	private static volatile String ffmpegCmd;

	public record Result(int code, String out, String err) {}

	private Tools() {}

	// ---------------------------------------------------------------- yt-dlp

	public static Path ytDlp(Consumer<String> status) throws IOException, InterruptedException {
		synchronized (LOCK) {
			Files.createDirectories(BIN);
			Path file = BIN.resolve(WINDOWS ? "yt-dlp.exe" : "yt-dlp");
			boolean missing = !Files.exists(file);
			// YouTube changes often; refresh yt-dlp if it is older than 3 days.
			boolean stale = !missing && Duration.between(Files.getLastModifiedTime(file).toInstant(), Instant.now()).toDays() >= 3;
			if (missing || stale) {
				String asset = WINDOWS ? "yt-dlp.exe" : MAC ? "yt-dlp_macos" : ARM ? "yt-dlp_linux_aarch64" : "yt-dlp_linux";
				try {
					status.accept(missing ? "Downloading yt-dlp (first time only)..." : "Updating yt-dlp...");
					download("https://github.com/yt-dlp/yt-dlp/releases/latest/download/" + asset, file);
					file.toFile().setExecutable(true, false);
				} catch (IOException e) {
					if (missing) throw new IOException("Could not download yt-dlp: " + e.getMessage(), e);
					// keep the old copy if the update fails
				}
			}
			return file;
		}
	}

	// ---------------------------------------------------------------- ffmpeg

	/** @return a command usable with ProcessBuilder (absolute path, or "ffmpeg" if it is on PATH). */
	public static String ffmpeg(Consumer<String> status) throws IOException, InterruptedException {
		String cached = ffmpegCmd;
		if (cached != null) return cached;
		synchronized (LOCK) {
			if (ffmpegCmd != null) return ffmpegCmd;

			Path bundled = findBundledFfmpeg();
			if (bundled != null) return ffmpegCmd = bundled.toString();

			List<String> candidates = MAC
					? List.of("ffmpeg", "/opt/homebrew/bin/ffmpeg", "/usr/local/bin/ffmpeg")
					: List.of("ffmpeg");
			for (String c : candidates) {
				if (works(c)) return ffmpegCmd = c;
			}

			if (MAC) {
				throw new IOException("ffmpeg was not found. Install it with Homebrew: brew install ffmpeg");
			}

			status.accept("Downloading ffmpeg (first time only, ~100 MB)...");
			Files.createDirectories(BIN);
			String asset = WINDOWS ? "ffmpeg-master-latest-win64-lgpl.zip"
					: ARM ? "ffmpeg-master-latest-linuxarm64-lgpl.tar.xz"
					: "ffmpeg-master-latest-linux64-lgpl.tar.xz";
			Path archive = BIN.resolve(asset);
			download("https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/" + asset, archive);

			status.accept("Unpacking ffmpeg...");
			Path dest = BIN.resolve("ffmpeg");
			deleteRecursively(dest);
			Files.createDirectories(dest);
			// 'tar' ships with Windows 10+, macOS and Linux and understands both .zip and .tar.xz
			Result r = run(List.of("tar", "-xf", archive.toString(), "-C", dest.toString()));
			Files.deleteIfExists(archive);
			if (r.code() != 0) throw new IOException("Could not unpack ffmpeg: " + r.err().strip());

			bundled = findBundledFfmpeg();
			if (bundled == null) throw new IOException("ffmpeg was downloaded but the executable was not found.");
			return ffmpegCmd = bundled.toString();
		}
	}

	private static Path findBundledFfmpeg() throws IOException {
		Path dir = BIN.resolve("ffmpeg");
		if (!Files.isDirectory(dir)) return null;
		try (Stream<Path> walk = Files.walk(dir)) {
			Path found = walk.filter(Files::isRegularFile)
					.filter(p -> {
						String n = p.getFileName().toString();
						return (n.equals("ffmpeg") || n.equals("ffmpeg.exe"))
								&& p.getParent() != null && p.getParent().getFileName().toString().equals("bin");
					})
					.findFirst().orElse(null);
			if (found != null) found.toFile().setExecutable(true, false);
			return found;
		}
	}

	private static boolean works(String cmd) {
		try {
			return run(List.of(cmd, "-version")).code() == 0;
		} catch (Exception e) {
			return false;
		}
	}

	// ---------------------------------------------------------------- helpers

	private static void download(String url, Path target) throws IOException, InterruptedException {
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		Files.deleteIfExists(tmp);
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofMinutes(30))
				.header("User-Agent", "customdisc-mod")
				.GET().build();
		HttpResponse<Path> res = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
		if (res.statusCode() != 200) {
			Files.deleteIfExists(tmp);
			throw new IOException("HTTP " + res.statusCode() + " while downloading " + url);
		}
		Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
	}

	private static void deleteRecursively(Path dir) throws IOException {
		if (!Files.exists(dir)) return;
		try (Stream<Path> walk = Files.walk(dir)) {
			for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
				Files.deleteIfExists(p);
			}
		}
	}

	/** Runs a process to completion and captures stdout/stderr as UTF-8. */
	public static Result run(List<String> cmd) throws IOException, InterruptedException {
		ProcessBuilder pb = new ProcessBuilder(cmd);
		pb.environment().put("PYTHONUTF8", "1");
		pb.environment().put("PYTHONIOENCODING", "utf-8");
		Process p = pb.start();
		p.getOutputStream().close();

		StringBuilder err = new StringBuilder();
		Thread errReader = new Thread(() -> {
			try {
				err.append(new String(p.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
			} catch (IOException ignored) {
			}
		}, "customdisc-stderr");
		errReader.setDaemon(true);
		errReader.start();

		String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		int code = p.waitFor();
		errReader.join(2000);
		return new Result(code, out, err.toString());
	}
}
