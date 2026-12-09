package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.network.chat.Component;

/**
 * Ce que le stéthoscope dit d'un joueur (lot M2, tâche 7 ; cahier, 40). Pur : le médecin lit tout (les huit parties, blessé,
 * temps à terre, convalescence, effets en cours), les autres une seule ligne ({@link #forCitizen}). Une fiche est bornée
 * à la construction (huit parties, {@value #MAX_EFFECTS} effets, durées d'un jour au plus) pour que le paquet qui la
 * porte ne dépasse jamais ce que sa lecture accepte.
 *
 * @param parts                les huit parties du corps (vide sans modèle de First Aid)
 * @param wounded              le joueur est-il blessé (plancher du monde, lot M1) ?
 * @param downedSeconds        s'il est à terre : le temps qui lui reste avant de se relever seul, en secondes
 * @param convalescenceSeconds s'il est en convalescence : le temps qui reste
 * @param effects              ses effets en cours, hors nos trois effets d'état (lignes à part)
 */
public record Diagnosis(List<PartState> parts, boolean wounded, OptionalInt downedSeconds,
        OptionalInt convalescenceSeconds, List<EffectLine> effects) {

    public static final int MAX_EFFECTS = 24;
    /** Borne d'une durée affichée (secondes) : un jour. */
    public static final int MAX_SECONDS = 86_400;
    /** Borne de la clé de traduction d'un effet. */
    public static final int MAX_KEY = 128;
    public static final int MAX_AMPLIFIER = 255;
    /** Durée d'un effet sans fin. */
    public static final int INFINITE = -1;

    public static final String KEY = "message.oneforallsurvival.stethoscope.";
    public static final String KEY_BREATHES = KEY + "breathes";
    public static final String KEY_BREATHES_FAINTLY = KEY + "breathes_faintly";

    /**
     * Un effet en cours : la clé de traduction de son nom, son niveau (0 pour le premier) et le temps qui lui reste
     * ({@link #INFINITE} s'il n'a pas de fin).
     */
    public record EffectLine(String key, int amplifier, int seconds) {

        public EffectLine {
            key = PacketBounds.cut(key, MAX_KEY);
            amplifier = Math.max(0, Math.min(MAX_AMPLIFIER, amplifier));
            seconds = seconds < 0 ? INFINITE : Math.min(MAX_SECONDS, seconds);
        }
    }

    public Diagnosis {
        parts = PacketBounds.first(parts, CarePackets.MAX_PARTS);
        downedSeconds = bounded(downedSeconds);
        convalescenceSeconds = bounded(convalescenceSeconds);
        effects = PacketBounds.first(effects, MAX_EFFECTS);
    }

    private static OptionalInt bounded(OptionalInt seconds) {
        return seconds.isPresent() ? OptionalInt.of(Math.max(0, Math.min(MAX_SECONDS, seconds.getAsInt())))
                : OptionalInt.empty();
    }

    /** Des tics en secondes, arrondies vers le haut (zéro seulement à zéro tic), comme le temps de l'écran à terre. */
    public static int secondsOf(int ticks) {
        return (int) ((Math.max(0, (long) ticks) + 19) / 20);
    }

    /**
     * La fiche du médecin.
     *
     * @param downedTicksLeft  tics qu'il reste à terre, ou négatif s'il n'est pas à terre
     * @param convalescenceTicks tics de convalescence qui restent, ou zéro (ou moins) sans convalescence
     */
    public static Diagnosis forDoctor(List<PartState> parts, boolean wounded, int downedTicksLeft,
            int convalescenceTicks, List<EffectLine> effects) {
        return new Diagnosis(parts, wounded,
                downedTicksLeft < 0 ? OptionalInt.empty() : OptionalInt.of(secondsOf(downedTicksLeft)),
                convalescenceTicks <= 0 ? OptionalInt.empty() : OptionalInt.of(secondsOf(convalescenceTicks)), effects);
    }

    /**
     * La ligne de qui n'est pas médecin (réponse de Killian à Q6) : il respire, ou, à terre, il « respire faiblement » et
     * a besoin d'un médecin. Jamais « ne respire pas » : un joueur à terre ne meurt pas.
     */
    public static Component forCitizen(boolean downed) {
        return Component.translatable(downed ? KEY_BREATHES_FAINTLY : KEY_BREATHES);
    }

    public boolean downed() {
        return downedSeconds.isPresent();
    }
}
