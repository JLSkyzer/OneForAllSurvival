package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * Les fractures (lot M4, feature 37) : une chute casse une jambe ou un pied, un coup violent un membre. La gêne suit la
 * fracture et non la vie de la partie : soigner le membre ne la lève pas. L'attelle l'atténue, le plâtre du médecin lance
 * la consolidation ({@link ConsolidationService}).
 */
public final class FractureService {

    /** Les causes qui peuvent casser un membre : chute et coups violents. */
    public static final TagKey<DamageType> CAUSES =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "fracture_causes"));

    /** Ce que ferait un soin à la fracture d'une partie. */
    public enum Bone { NOTHING, SPLINT, CAST, NO_FRACTURE, ALREADY_CAST, HIDDEN, OPEN }

    @Nullable
    private static DoubleSupplier forced;

    private FractureService() {}

    /** Jets imposés (essais) : « ouverte » puis « cachée », en alternance, pour chaque partie. Nul pour le hasard. */
    public static void useRolls(@Nullable DoubleSupplier rolls) {
        forced = rolls;
    }

    private static double roll(ServerPlayer player) {
        return forced != null ? forced.getAsDouble() : player.getRandom().nextDouble();
    }

    static FractureRules.Thresholds thresholds() {
        return new FractureRules.Thresholds(MedicalConfig.fractureFallPoints(), MedicalConfig.fractureHitPoints(),
                MedicalConfig.fractureOpenPoints(), MedicalConfig.fractureOpenChance(),
                MedicalConfig.fractureHiddenChance());
    }

    /** Après le plancher du monde, comme le saignement : ce que ce coup a réellement retiré à chaque membre. */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(CAUSES)
                || DownedService.isDowned(player)) {
            return;
        }
        FractureRules.DamageKind kind = event.getSource().is(DamageTypeTags.IS_FALL) ? FractureRules.DamageKind.FALL
                : FractureRules.DamageKind.HIT;
        float[] removed = FirstAidBody.removed(event);
        EnumPlayerPart[] parts = EnumPlayerPart.VALUES;
        // Une explosion répartit sur les huit parties : seule la plus touchée peut se casser, comme elle seule saigne.
        int only = event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                ? BleedingRules.mostHit(removed, player.getRandom().nextDouble()) : -1;
        for (int i = 0; i < parts.length; i++) {
            if (only >= 0 && i != only) {
                continue;
            }
            Optional<FractureRules.Fracture> fracture = FractureRules.classify(parts[i], removed[i], kind,
                    roll(player), roll(player), thresholds());
            if (fracture.isPresent()) {
                inflict(player, parts[i], fracture.get());
            }
        }
    }

    /** Pose la fracture ; une fracture ouverte remplace une fracture fermée (attelle et plâtre sont perdus). */
    private static void inflict(ServerPlayer player, EnumPlayerPart part, FractureRules.Fracture fracture) {
        int flags = (fracture.open() ? FractureRules.OPEN : 0) | (fracture.hidden() ? FractureRules.HIDDEN : 0);
        Wound wound = new Wound(part, WoundKind.FRACTURE, now(player), flags, 0);
        Optional<Wound> old = find(player, part);
        if (old.isEmpty()) {
            BodyWounds.add(player, wound);
        } else if (fracture.open() && (old.get().a() & FractureRules.OPEN) == 0) {
            BodyWounds.replace(player, wound);
        } else {
            return;
        }
        tell(player, fracture.hidden() ? "pain" : fracture.open() ? "open" : "begin", part);
        if (!fracture.hidden()) {
            // Une fracture cachée n'entre au dossier qu'une fois révélée (radiographie).
            record(player, null, "found", part);
        }
        WoundsService.refresh(player);
    }

    /** La fracture de cette partie, s'il y en a une. */
    public static Optional<Wound> find(ServerPlayer player, EnumPlayerPart part) {
        return WoundRules.find(BodyWounds.get(player), part, WoundKind.Family.FRACTURE);
    }

    /** Vrai si le blessé la connaît (fracture non cachée). */
    public static boolean isVisible(Wound wound) {
        return wound.kind() == WoundKind.FRACTURE && (wound.a() & FractureRules.HIDDEN) == 0;
    }

    /**
     * Ce que ferait ce soin à la fracture de cette partie. L'attelle ne répond que d'une fracture connue : un geste ou
     * une partie grisée ne doivent jamais révéler une fracture cachée.
     */
    public static Bone would(ServerPlayer patient, EnumPlayerPart part, CareItem care) {
        Optional<Wound> wound = find(patient, part);
        int flags = wound.map(Wound::a).orElse(0);
        if (care.treats().contains(CareTreat.FRACTURE_CAST)) {
            return wound.isEmpty() ? Bone.NO_FRACTURE : castable(flags);
        }
        if (care.treats().contains(CareTreat.FRACTURE_SPLINT) && wound.isPresent()
                && (flags & (FractureRules.HIDDEN | FractureRules.SPLINTED)) == 0) {
            return Bone.SPLINT;
        }
        return Bone.NOTHING;
    }

    /** {@link Bone#CAST} si ces drapeaux acceptent un plâtre, sinon la raison du refus. */
    private static Bone castable(int flags) {
        if ((flags & FractureRules.CAST) != 0) {
            return Bone.ALREADY_CAST;
        }
        if ((flags & FractureRules.HIDDEN) != 0) {
            return Bone.HIDDEN;
        }
        return (flags & FractureRules.OPEN) != 0 ? Bone.OPEN : Bone.CAST;
    }

    /**
     * Applique le soin à la fracture de cette partie. Une attelle posée pour soigner la vie d'un membre immobilise aussi
     * une fracture cachée, sans le dire. Rend ce qui peut être annoncé.
     */
    public static Bone treat(ServerPlayer patient, EnumPlayerPart part, CareItem care, ServerPlayer healer) {
        Bone bone = would(patient, part, care);
        if (bone == Bone.CAST) {
            if (FractureRules.castHealsAtOnce(MedicalConfig.doctorCastAtOnce(), healer != null
                    && RoleGate.canDoDoctorWork(healer))) {
                healAtOnce(patient, part, healer);
            } else {
                cast(patient, part, healer);
            }
        } else if (care.treats().contains(CareTreat.FRACTURE_SPLINT)) {
            splint(patient, part);
        }
        return bone;
    }

    /**
     * Révèle la fracture cachée de cette partie (radiographie, lot M5) : le blessé la connaît, elle entre au dossier et
     * un médecin peut la plâtrer. Faux s'il n'y a pas de fracture cachée à cette partie ; rien ne change alors.
     */
    public static boolean reveal(ServerPlayer patient, EnumPlayerPart part) {
        Optional<Wound> wound = find(patient, part);
        if (wound.isEmpty() || wound.get().kind() != WoundKind.FRACTURE || (wound.get().a() & FractureRules.HIDDEN) == 0) {
            return false;
        }
        Wound w = wound.get();
        BodyWounds.replace(patient, new Wound(part, w.kind(), w.sinceGameTime(), w.a() & ~FractureRules.HIDDEN, w.b()));
        tell(patient, "revealed", part);
        record(patient, null, "found", part);
        WoundsService.refresh(patient);
        return true;
    }

    /** Révèle toutes les fractures cachées de ce patient ; rend les parties révélées, dans l'ordre du corps. */
    public static java.util.List<EnumPlayerPart> revealAll(ServerPlayer patient) {
        java.util.List<EnumPlayerPart> revealed = new java.util.ArrayList<>();
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            if (reveal(patient, part)) {
                revealed.add(part);
            }
        }
        return revealed;
    }

    /**
     * Ferme la fracture ouverte de cette partie (opération, lot M5) : elle reste une fracture, que le plâtre peut
     * désormais consolider. Faux s'il n'y a pas de fracture ouverte à cette partie ; rien ne change alors.
     */
    public static boolean close(ServerPlayer patient, EnumPlayerPart part) {
        Optional<Wound> wound = find(patient, part);
        if (wound.isEmpty() || (wound.get().a() & FractureRules.OPEN) == 0) {
            return false;
        }
        Wound w = wound.get();
        BodyWounds.replace(patient, new Wound(part, w.kind(), w.sinceGameTime(), w.a() & ~FractureRules.OPEN, w.b()));
        WoundsService.refresh(patient);
        return true;
    }

    /** Immobilise la fracture de cette partie ; faux s'il n'y en a pas ou si elle l'est déjà. */
    public static boolean splint(ServerPlayer patient, EnumPlayerPart part) {
        Optional<Wound> wound = find(patient, part);
        if (wound.isEmpty() || (wound.get().a() & FractureRules.SPLINTED) != 0) {
            return false;
        }
        Wound w = wound.get();
        BodyWounds.replace(patient, new Wound(part, w.kind(), w.sinceGameTime(), w.a() | FractureRules.SPLINTED, w.b()));
        if (isVisible(w)) {
            tell(patient, "splinted", part);
        }
        WoundsService.refresh(patient);
        return true;
    }

    /**
     * Le plâtre d'un médecin : la fracture est plâtrée puis retirée aussitôt (« plâtrée » signé du médecin au dossier, « consolidée » sans signature comme toute consolidation,
     * message de consolidation au blessé). Le geste a déjà vérifié que la fracture est fermée et connue.
     */
    private static void healAtOnce(ServerPlayer patient, EnumPlayerPart part, ServerPlayer healer) {
        record(patient, healer, "cast", part);
        WoundsService.cure(patient, o -> o.part() == part && o.kind() == WoundKind.FRACTURE);
        tell(patient, "healed", part);
        record(patient, null, "healed", part);
        MedicalSounds.careDone(patient);
    }

    /** Plâtre une fracture fermée et connue : la consolidation part de maintenant, le membre est immobilisé. */
    public static Bone cast(ServerPlayer patient, EnumPlayerPart part, ServerPlayer healer) {
        Optional<Wound> wound = find(patient, part);
        if (wound.isEmpty()) {
            return Bone.NO_FRACTURE;
        }
        int flags = wound.get().a();
        Bone bone = castable(flags);
        if (bone != Bone.CAST) {
            return bone;
        }
        // Le plâtre garde l'avance de la consolidation naturelle : il ne fait que l'accélérer, jamais la ralentir.
        long start = ConsolidationRules.castStart(wound.get().sinceGameTime(), now(patient),
                MedicalConfig.fractureNaturalMinutes(), MedicalConfig.consolidationMinutes());
        BodyWounds.replace(patient, new Wound(part, WoundKind.FRACTURE, start,
                flags | FractureRules.SPLINTED | FractureRules.CAST, 0));
        patient.sendSystemMessage(Component.translatable("message.oneforallsurvival.fracture.cast",
                BleedingService.at(part), MedicalConfig.consolidationMinutes()));
        record(patient, healer, "cast", part);
        WoundsService.refresh(patient);
        return Bone.CAST;
    }

    /** Une nuit dormie (réglage {@code fractureSleepBonusMinutes}) : chaque fracture, plâtrée ou non, avance dans sa guérison. */
    public static void sleep(ServerPlayer player) {
        int bonus = MedicalConfig.fractureSleepBonusMinutes();
        if (bonus <= 0) {
            return;
        }
        boolean moved = false;
        for (Wound w : BodyWounds.get(player)) {
            if (w.kind() == WoundKind.FRACTURE) {
                BodyWounds.replace(player, new Wound(w.part(), w.kind(),
                        ConsolidationRules.afterSleep(w.sinceGameTime(), bonus), w.a(), w.b()));
                moved = true;
            }
        }
        if (moved) {
            ConsolidationService.tick(player);
        }
    }

    /** Une dose de corticoïde (lot M4, tâche 7) : chaque plâtre se rapproche de la fin ; rend le nombre de plâtres. */
    public static int corticoid(ServerPlayer patient) {
        int helped = 0;
        for (Wound w : BodyWounds.get(patient)) {
            if (w.kind() == WoundKind.FRACTURE && (w.a() & FractureRules.CAST) != 0) {
                int doses = ConsolidationRules.dose(w.b(), MedicalConfig.corticoidMaxDoses());
                if (doses != w.b()) {
                    BodyWounds.replace(patient, new Wound(w.part(), w.kind(), w.sinceGameTime(), w.a(), doses));
                    helped++;
                }
            }
        }
        ConsolidationService.tick(patient);
        return helped;
    }

    /** Le temps du monde principal, qui court patient connecté ou non. */
    static long now(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    static void record(ServerPlayer patient, @Nullable ServerPlayer healer, String step, EnumPlayerPart part) {
        RecordText.Author author = RecordText.Author.of(healer);
        MedicalRecords.write(patient, RecordText.fracture(RecordText.Stamp.now(patient.server), author.id(),
                author.name(), step, part.name().toLowerCase(Locale.ROOT)));
    }

    static void tell(ServerPlayer player, String what, EnumPlayerPart part) {
        player.sendSystemMessage(Component.translatable("message.oneforallsurvival.fracture." + what,
                BleedingService.at(part)));
    }
}
