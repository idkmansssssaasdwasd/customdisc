package com.customdisc.client.gui;

import com.customdisc.client.audio.ClientAudio;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Opens on right-click with the MP3 Player: link box, Paste, Play, Pause/Resume, Stop. */
public class Mp3Screen extends Screen {
	private static String lastLink = "";

	private EditBox linkBox;
	private Button pauseButton;

	public Mp3Screen() {
		super(Component.translatable("gui.customdisc.mp3.title"));
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		int top = this.height / 2 - 55;

		linkBox = new EditBox(this.font, cx - 150, top + 22, 300, 20, Component.translatable("gui.customdisc.mp3.link"));
		linkBox.setMaxLength(2048);
		linkBox.setHint(Component.translatable("gui.customdisc.mp3.hint"));
		linkBox.setValue(lastLink);
		this.addRenderableWidget(linkBox);
		this.setInitialFocus(linkBox);

		this.addRenderableWidget(Button.builder(Component.translatable("gui.customdisc.mp3.paste"), b -> {
			String clip = this.minecraft.keyboardHandler.getClipboard();
			linkBox.setValue(clip == null ? "" : clip.trim());
		}).bounds(cx - 150, top + 48, 96, 20).build());

		this.addRenderableWidget(Button.builder(Component.translatable("gui.customdisc.mp3.play"), b -> {
			lastLink = linkBox.getValue().trim();
			ClientAudio.playMp3(lastLink);
		}).bounds(cx - 48, top + 48, 96, 20).build());

		pauseButton = Button.builder(Component.translatable("gui.customdisc.mp3.pause"), b -> ClientAudio.togglePause())
				.bounds(cx + 54, top + 48, 96, 20).build();
		this.addRenderableWidget(pauseButton);

		this.addRenderableWidget(Button.builder(Component.translatable("gui.customdisc.mp3.stop"),
				b -> ClientAudio.stopMp3()).bounds(cx - 150, top + 74, 146, 20).build());

		this.addRenderableWidget(Button.builder(Component.translatable("gui.customdisc.mp3.done"),
				b -> this.onClose()).bounds(cx + 4, top + 74, 146, 20).build());
	}

	@Override
	public void tick() {
		super.tick();
		if (pauseButton != null) {
			pauseButton.setMessage(Component.translatable(ClientAudio.isMp3Paused()
					? "gui.customdisc.mp3.resume" : "gui.customdisc.mp3.pause"));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false; // keep the world (and the music) running while the menu is open
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int cx = this.width / 2;
		int top = this.height / 2 - 55;
		graphics.drawCenteredString(this.font, this.title, cx, top + 6, 0xFFFFFFFF);

		String status = ClientAudio.status();
		int max = 300;
		if (this.font.width(status) > max) status = this.font.plainSubstrByWidth(status, max - 10) + "...";
		graphics.drawCenteredString(this.font, Component.literal(status), cx, top + 102, 0xFFAAAAAA);
	}
}
