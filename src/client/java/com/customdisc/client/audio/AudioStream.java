package com.customdisc.client.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Decodes a cached audio file with ffmpeg (-> raw 44.1 kHz stereo PCM on a pipe) and plays it through
 * Java Sound. Volume and stereo pan can be changed live, which is how positional jukebox audio is done.
 */
public final class AudioStream {
	private static final AudioFormat FORMAT = new AudioFormat(44100f, 16, 2, true, false);

	private final String ffmpeg;
	private final Path file;
	private final long offsetMs;
	private final Runnable onFinished;
	private final Consumer<String> onError;

	private volatile float gain = 1f;
	private volatile float pan = 0f; // -1 = left, +1 = right
	private volatile boolean paused;
	private volatile boolean stopped;
	private volatile Process process;
	private volatile SourceDataLine line;

	public AudioStream(String ffmpeg, Path file, long offsetMs, Runnable onFinished, Consumer<String> onError) {
		this.ffmpeg = ffmpeg;
		this.file = file;
		this.offsetMs = offsetMs;
		this.onFinished = onFinished;
		this.onError = onError;
	}

	public void start() {
		Thread t = new Thread(this::run, "customdisc-audio");
		t.setDaemon(true);
		t.start();
	}

	public void setGain(float gain) { this.gain = Math.max(0f, gain); }
	public void setPan(float pan) { this.pan = Math.max(-1f, Math.min(1f, pan)); }
	public void setPaused(boolean paused) { this.paused = paused; }

	public void stop() {
		stopped = true;
		Process p = process;
		if (p != null) p.destroy();
		SourceDataLine l = line;
		if (l != null) {
			try {
				l.stop();
				l.flush();
				l.close();
			} catch (Exception ignored) {
			}
		}
	}

	private float leftGain() { return gain * (pan > 0 ? 1f - pan : 1f); }
	private float rightGain() { return gain * (pan < 0 ? 1f + pan : 1f); }

	private void run() {
		boolean error = false;
		try {
			SourceDataLine l = AudioSystem.getSourceDataLine(FORMAT);
			l.open(FORMAT, 16384); // ~93 ms buffer so volume changes feel immediate
			line = l;
			if (stopped) { l.close(); return; }
			l.start();

			List<String> cmd = new ArrayList<>(List.of(ffmpeg, "-v", "error", "-nostdin"));
			if (offsetMs > 0) {
				cmd.add("-ss");
				cmd.add(String.format(Locale.ROOT, "%.3f", offsetMs / 1000.0));
			}
			cmd.addAll(List.of("-i", file.toString(), "-vn", "-f", "s16le", "-ac", "2", "-ar", "44100", "pipe:1"));
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectError(ProcessBuilder.Redirect.DISCARD);
			Process p = pb.start();
			process = p;

			long total = 0;
			byte[] buf = new byte[4096];
			float curL = leftGain(), curR = rightGain();
			try (InputStream in = p.getInputStream()) {
				while (!stopped) {
					int n = readFully(in, buf);
					if (n <= 0) break;
					n -= n % 4;
					if (n == 0) break;
					total += n;

					float tl = leftGain(), tr = rightGain();
					int frames = n / 4;
					for (int f = 0; f < frames; f++) { // ramp the gain across the buffer to avoid clicks
						float t = (f + 1) / (float) frames;
						float gl = curL + (tl - curL) * t;
						float gr = curR + (tr - curR) * t;
						int i = f * 4;
						short sl = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
						short sr = (short) ((buf[i + 2] & 0xFF) | (buf[i + 3] << 8));
						int ol = clamp(Math.round(sl * gl));
						int or = clamp(Math.round(sr * gr));
						buf[i] = (byte) ol;
						buf[i + 1] = (byte) (ol >> 8);
						buf[i + 2] = (byte) or;
						buf[i + 3] = (byte) (or >> 8);
					}
					curL = tl;
					curR = tr;

					while (paused && !stopped) {
						if (l.isRunning()) l.stop();
						Thread.sleep(40);
					}
					if (stopped) break;
					if (!l.isRunning()) l.start();
					l.write(buf, 0, n);
				}
			}
			if (!stopped) {
				if (total == 0 && offsetMs == 0) {
					error = true;
					onError.accept("Could not decode the audio file (is ffmpeg working?).");
				} else {
					l.drain();
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			if (!stopped) {
				error = true;
				onError.accept("Audio playback failed: " + e.getMessage());
			}
		} finally {
			boolean natural = !stopped && !error;
			stop();
			if (natural) onFinished.run();
		}
	}

	private static int readFully(InputStream in, byte[] buf) throws IOException {
		int off = 0;
		while (off < buf.length) {
			int r = in.read(buf, off, buf.length - off);
			if (r < 0) break;
			off += r;
		}
		return off;
	}

	private static int clamp(int v) {
		return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v));
	}
}
