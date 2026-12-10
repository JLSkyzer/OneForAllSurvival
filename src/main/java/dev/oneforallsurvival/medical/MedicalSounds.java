package dev.oneforallsurvival.medical;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Les retours sonores du métier de médecin (revue des lots M1 et M2, 09/12/2026) : jusque-là rien ne s'entendait, ni la
 * chute d'un joueur mis à terre, ni son relevage, ni le choc du défibrillateur, ni la fin d'un soin. Des sons du jeu, joués
 * à l'endroit du patient pour tous ceux qui sont à portée : le médecin, le blessé et les témoins savent ce qui vient de
 * se passer sans regarder le chat.
 */
public final class MedicalSounds {

    /** Un corps qui s'écroule. */
    static final SoundEvent DOWNED = SoundEvents.PLAYER_BIG_FALL;
    /** Une inspiration, au relevage. */
    static final SoundEvent REVIVED = SoundEvents.PLAYER_BREATH;
    /** Le claquement sec du choc. */
    static final SoundEvent SHOCK = SoundEvents.LIGHTNING_BOLT_IMPACT;
    /** Le tissu qu'on serre, à la fin d'un soin. */
    static final SoundEvent CARE_DONE = SoundEvents.ARMOR_EQUIP_LEATHER;

    /** Une goutte, toutes les trois pertes d'un saignement. */
    static final SoundEvent BLOOD_DROP = SoundEvents.POINTED_DRIPSTONE_DRIP_WATER;

    private MedicalSounds() {}

    public static void bloodDrop(ServerPlayer patient) {
        play(patient, BLOOD_DROP, 0.8f, 0.7f);
    }

    public static void downed(ServerPlayer patient) {
        play(patient, DOWNED, 1.0f, 0.8f);
    }

    public static void revived(ServerPlayer patient) {
        play(patient, REVIVED, 1.0f, 0.9f);
    }

    public static void shock(ServerPlayer patient) {
        play(patient, SHOCK, 0.5f, 1.8f);
    }

    public static void careDone(ServerPlayer patient) {
        play(patient, CARE_DONE, 0.7f, 1.3f);
    }

    private static void play(ServerPlayer at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
