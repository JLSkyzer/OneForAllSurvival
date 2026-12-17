package dev.oneforallsurvival.substance.client;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/** Le même son, moins fort et un peu plus grave. */
final class MuffledSound implements SoundInstance {

    private final SoundInstance sound;

    MuffledSound(SoundInstance sound) {
        this.sound = sound;
    }

    @Override
    public ResourceLocation getLocation() {
        return sound.getLocation();
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        return sound.resolve(manager);
    }

    @Override
    public Sound getSound() {
        return sound.getSound();
    }

    @Override
    public SoundSource getSource() {
        return sound.getSource();
    }

    @Override
    public boolean isLooping() {
        return sound.isLooping();
    }

    @Override
    public boolean isRelative() {
        return sound.isRelative();
    }

    @Override
    public int getDelay() {
        return sound.getDelay();
    }

    @Override
    public float getVolume() {
        return sound.getVolume() * 0.55F;
    }

    @Override
    public float getPitch() {
        return sound.getPitch() * 0.82F;
    }

    @Override
    public double getX() {
        return sound.getX();
    }

    @Override
    public double getY() {
        return sound.getY();
    }

    @Override
    public double getZ() {
        return sound.getZ();
    }

    @Override
    public Attenuation getAttenuation() {
        return sound.getAttenuation();
    }

    @Override
    public boolean canStartSilent() {
        return sound.canStartSilent();
    }

    @Override
    public boolean canPlaySound() {
        return sound.canPlaySound();
    }
}
