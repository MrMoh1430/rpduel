package com.rpduel.client;

import com.rpduel.RpDuel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Looping fight track that can fade out smoothly. Plays on the "Jukebox/Note Blocks" volume slider. */
public class FightMusic extends AbstractTickableSoundInstance {
    public static final SoundEvent EVENT =
            SoundEvent.createVariableRangeEvent(new ResourceLocation(RpDuel.MODID, "fight_music"));
    private static final float MAX = 0.85F;

    private boolean fading;

    public FightMusic() {
        super(EVENT, SoundSource.RECORDS, RandomSource.create());
        this.looping = true;
        this.delay = 0;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.volume = 0.05F;
    }

    public void fadeOut() {
        fading = true;
    }

    @Override
    public void tick() {
        if (fading) {
            volume -= 0.035F;
            if (volume <= 0.0F) {
                volume = 0.0F;
                stop();
            }
        } else if (volume < MAX) {
            volume = Math.min(MAX, volume + 0.08F);
        }
    }
}
