package com.customdisc;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	/** Silent sound used by the jukebox song so vanilla plays nothing; the real audio comes from the mod. */
	public static final SoundEvent SILENCE = register("silence");

	private ModSounds() {}

	private static SoundEvent register(String name) {
		Identifier id = CustomDiscMod.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {}
}
