package com.customdisc;

import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Pure-Java YouTube link helpers (no Minecraft classes, usable on both sides). */
public final class YoutubeUtil {
	/** Either a single video or (for playlist-only links) a playlist whose first item is used. */
	public record Ref(String videoId, String playlistId) {
		public String url() {
			return videoId != null
					? "https://www.youtube.com/watch?v=" + videoId
					: "https://www.youtube.com/playlist?list=" + playlistId;
		}
	}

	private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");
	private static final Pattern LIST = Pattern.compile("[A-Za-z0-9_-]{10,64}");
	private static final Set<String> ID_PATHS = Set.of("shorts", "embed", "live", "v", "e");
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	private YoutubeUtil() {}

	/** @return the parsed reference, or null if this is not a YouTube link. */
	public static Ref parse(String input) {
		if (input == null) return null;
		String s = input.trim();
		if (s.isEmpty() || s.length() > 2048) return null;
		if (!s.contains("://")) s = "https://" + s;

		URI uri;
		try {
			uri = new URI(s);
		} catch (URISyntaxException e) {
			return null;
		}
		String host = uri.getHost();
		if (host == null) return null;
		host = host.toLowerCase(Locale.ROOT);

		boolean shortHost = host.equals("youtu.be") || host.equals("www.youtu.be");
		boolean ytHost = host.equals("youtube.com") || host.endsWith(".youtube.com")
				|| host.equals("youtube-nocookie.com") || host.endsWith(".youtube-nocookie.com");
		if (!shortHost && !ytHost) return null;

		Map<String, String> query = parseQuery(uri.getRawQuery());
		String[] seg = Arrays.stream((uri.getPath() == null ? "" : uri.getPath()).split("/"))
				.filter(x -> !x.isEmpty()).toArray(String[]::new);

		String id = null;
		if (shortHost) {
			if (seg.length > 0) id = seg[0];
		} else if (seg.length >= 2 && ID_PATHS.contains(seg[0])) {
			id = seg[1];
		} else {
			id = query.get("v");
		}
		if (id != null && !ID.matcher(id).matches()) id = null;

		String list = query.get("list");
		if (list != null && !LIST.matcher(list).matches()) list = null;

		if (id != null) return new Ref(id, null);
		if (list != null) return new Ref(null, list);
		return null;
	}

	private static Map<String, String> parseQuery(String raw) {
		Map<String, String> map = new HashMap<>();
		if (raw == null) return map;
		for (String part : raw.split("&")) {
			int eq = part.indexOf('=');
			if (eq <= 0) continue;
			map.putIfAbsent(URLDecoder.decode(part.substring(0, eq), StandardCharsets.UTF_8),
					URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
		}
		return map;
	}

	/** Looks up the video title through YouTube's public oEmbed endpoint. Blocking; call off-thread. Null on failure. */
	public static String fetchTitle(Ref ref) {
		try {
			String api = "https://www.youtube.com/oembed?format=json&url="
					+ URLEncoder.encode(ref.url(), StandardCharsets.UTF_8);
			HttpRequest req = HttpRequest.newBuilder(URI.create(api))
					.timeout(Duration.ofSeconds(8))
					.header("User-Agent", "customdisc-mod")
					.GET().build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (res.statusCode() != 200) return null;
			String title = JsonParser.parseString(res.body()).getAsJsonObject().get("title").getAsString().trim();
			return title.isEmpty() ? null : title;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		} catch (Exception e) {
			return null;
		}
	}
}
