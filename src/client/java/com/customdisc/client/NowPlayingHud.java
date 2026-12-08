package com.customdisc.client;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** "Now Playing" banner: fully visible for 3 s, fades out, completely gone at 4 s. */
public final class NowPlayingHud {
	private static volatile String title;
	private static volatile long shownAt;

	private NowPlayingHud() {}

	public static void show(String newTitle) {
		shownAt = Util.getMillis();
		title = newTitle;
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		String t = title;
		if (t == null) return;
		long elapsed = Util.getMillis() - shownAt;
		if (elapsed >= 4000) {
			title = null;
			return;
		}
		float a = elapsed <= 3000 ? 1f : 1f - (elapsed - 3000) / 1000f;
		int alpha = (int) (a * 255);
		if (alpha < 8) return; // Minecraft treats very low text alpha as opaque, so skip the last frames

		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int maxText = Math.max(60, g.guiWidth() - 90);
		String shown = font.width(t) > maxText ? font.plainSubstrByWidth(t, maxText - font.width("...")) + "..." : t;

		int boxW = Math.max(font.width(shown), font.width("NOW PLAYING")) + 34;
		int boxH = 28;
		int x = (g.guiWidth() - boxW) / 2;
		int y = 12;

		int bg = ((int) (alpha * 0.75f) << 24) | 0x101018;
		int accent = (alpha << 24) | 0xE52D27;
		g.fill(x, y, x + boxW, y + boxH, bg);
		g.fill(x, y, x + 3, y + boxH, accent);
		g.drawString(font, "\u266A", x + 10, y + 10, (alpha << 24) | 0xE52D27, true);
		g.drawString(font, "NOW PLAYING", x + 24, y + 5, (alpha << 24) | 0xAAAAAA, false);
		g.drawString(font, shown, x + 24, y + 16, (alpha << 24) | 0xFFFFFF, true);
	}
}
