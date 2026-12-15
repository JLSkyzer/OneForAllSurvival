package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.phone.social.PacketBounds;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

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
 * @param effects              ses effets en cours, hors les effets d'état du mod (lignes à part) ; l'antalgique y est
 * @param wounds               ses blessures durables (lot M4), de la tête aux pieds, fractures cachées comprises
 */
public record Diagnosis(List<PartState> parts, boolean wounded, OptionalInt downedSeconds,
        OptionalInt convalescenceSeconds, List<EffectLine> effects, List<WoundLine> wounds,
        Optional<Blow> lastBlow) {

    /** La nature du dernier coup reçu et son ancienneté (lot P4, feature 57) : lue du médecin seul. */
    public record Blow(WoundNature nature, int ageSeconds) {

        public Blow {
            Objects.requireNonNull(nature, "nature");
            ageSeconds = Math.max(0, Math.min(MAX_SECONDS, ageSeconds));
        }
    }

    /** Une fiche sans dernier coup connu. */
    public Diagnosis(List<PartState> parts, boolean wounded, OptionalInt downedSeconds,
            OptionalInt convalescenceSeconds, List<EffectLine> effects, List<WoundLine> wounds) {
        this(parts, wounded, downedSeconds, convalescenceSeconds, effects, wounds, Optional.empty());
    }

    public static final int MAX_EFFECTS = 24;
    /** Borne d'une durée affichée (secondes) : un jour. */
    public static final int MAX_SECONDS = 86_400;
    /** Borne de la clé de traduction d'un effet. */
    public static final int MAX_KEY = 128;
    public static final int MAX_AMPLIFIER = 255;
    /** Au plus trois blessures (saignement, fracture, infection) par partie. */
    public static final int MAX_WOUNDS = 3 * CarePackets.MAX_PARTS;
    public static final int MAX_STATE = 255;
    public static final int MAX_WOUND_DOSES = 31;
    /** Durée d'un effet sans fin. */
    public static final int INFINITE = -1;

    public static final String KEY = "message.oneforallsurvival.stethoscope.";
    public static final String KEY_BREATHES = KEY + "breathes";
    public static final String KEY_BREATHES_FAINTLY = KEY + "breathes_faintly";
    public static final String KEY_BLEEDS = KEY + "bleeds";
    public static final String KEY_LIMPS = KEY + "limps";
    public static final String KEY_BLEEDS_AND_LIMPS = KEY + "bleeds_and_limps";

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

    /** L'ordre des lignes de blessures : de la tête aux pieds, comme l'écran. */
    private static final List<EnumPlayerPart> HEAD_TO_FEET = List.of(EnumPlayerPart.HEAD, EnumPlayerPart.BODY,
            EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM, EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG,
            EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT);

    /**
     * Une blessure telle que le médecin la lit.
     *
     * @param state   saignement : drapeaux {@link BleedingRules#TOURNIQUET} et {@link BleedingRules#SLOWED} ; fracture :
     *                drapeaux de {@link FractureRules} ; infection : rang du stade
     * @param seconds fracture plâtrée : temps de consolidation qui reste ; zéro sinon
     * @param doses   fracture : corticoïdes comptés ; infection : antibiotiques comptés
     * @param needed  infection : doses qui la guérissent ; zéro sinon
     */
    public record WoundLine(EnumPlayerPart part, WoundKind kind, int state, int seconds, int doses, int needed) {

        public WoundLine {
            Objects.requireNonNull(part, "part");
            Objects.requireNonNull(kind, "kind");
            state = Math.max(0, Math.min(MAX_STATE, state));
            seconds = Math.max(0, Math.min(MAX_SECONDS, seconds));
            doses = Math.max(0, Math.min(MAX_WOUND_DOSES, doses));
            needed = Math.max(0, Math.min(MAX_WOUND_DOSES, needed));
        }
    }

    /** Les lignes de ces blessures à l'instant {@code now} du monde, de la tête aux pieds. */
    public static List<WoundLine> woundLines(List<Wound> wounds, long now, int consolidationMinutes,
            int corticoidBonusMinutes, int antibioticDoses) {
        return wounds.stream()
                .sorted(Comparator.<Wound>comparingInt(w -> HEAD_TO_FEET.indexOf(w.part()))
                        .thenComparing(Wound::kind))
                .map(w -> switch (w.kind()) {
                    case BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL -> new WoundLine(w.part(), w.kind(),
                            w.b() & (BleedingRules.TOURNIQUET | BleedingRules.SLOWED), 0, 0, 0);
                    case FRACTURE -> new WoundLine(w.part(), w.kind(), w.a(),
                            (w.a() & FractureRules.CAST) == 0 ? 0
                                    : secondsOf((int) Math.min(Integer.MAX_VALUE, ConsolidationRules.remaining(
                                            w.sinceGameTime(), now, consolidationMinutes, w.b(),
                                            corticoidBonusMinutes))),
                            w.b(), 0);
                    case INFECTION -> {
                        InfectionRules.State s = InfectionRules.State.decode(w.a(), w.b());
                        yield new WoundLine(w.part(), w.kind(), s.stage().ordinal(), 0, s.doses(), antibioticDoses);
                    }
                })
                .toList();
    }

    public Diagnosis {
        parts = PacketBounds.first(parts, CarePackets.MAX_PARTS);
        downedSeconds = bounded(downedSeconds);
        convalescenceSeconds = bounded(convalescenceSeconds);
        effects = PacketBounds.first(effects, MAX_EFFECTS);
        wounds = PacketBounds.first(wounds, MAX_WOUNDS);
        lastBlow = lastBlow == null ? Optional.empty() : lastBlow;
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
            int convalescenceTicks, List<EffectLine> effects, List<WoundLine> wounds) {
        return new Diagnosis(parts, wounded,
                downedTicksLeft < 0 ? OptionalInt.empty() : OptionalInt.of(secondsOf(downedTicksLeft)),
                convalescenceTicks <= 0 ? OptionalInt.empty() : OptionalInt.of(secondsOf(convalescenceTicks)), effects,
                wounds);
    }

    /** La fiche du médecin avec la nature du dernier coup (lot P4). */
    public static Diagnosis forDoctor(List<PartState> parts, boolean wounded, int downedTicksLeft,
            int convalescenceTicks, List<EffectLine> effects, List<WoundLine> wounds, Optional<Blow> lastBlow) {
        Diagnosis d = forDoctor(parts, wounded, downedTicksLeft, convalescenceTicks, effects, wounds);
        return new Diagnosis(d.parts(), d.wounded(), d.downedSeconds(), d.convalescenceSeconds(), d.effects(),
                d.wounds(), lastBlow);
    }

    /**
     * La ligne de qui n'est pas médecin (réponse de Killian à Q6 du lot M2) : il respire, ou, à terre, il « respire
     * faiblement » et a besoin d'un médecin. Jamais « ne respire pas » : un joueur à terre ne meurt pas. S'y ajoute ce qui
     * se voit : il saigne, il boite (lot M4). Rien d'autre.
     */
    public static Component forCitizen(boolean downed, boolean bleeding, boolean limping) {
        MutableComponent line = Component.translatable(downed ? KEY_BREATHES_FAINTLY : KEY_BREATHES);
        if (bleeding || limping) {
            String sign = bleeding && limping ? KEY_BLEEDS_AND_LIMPS : bleeding ? KEY_BLEEDS : KEY_LIMPS;
            line.append(" ").append(Component.translatable(sign));
        }
        return line;
    }

    public boolean downed() {
        return downedSeconds.isPresent();
    }
}
