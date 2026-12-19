package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * L'infection des plaies (lot M4, features 43 et 35). Une plaie ouverte (saignement qui coule, fracture ouverte) peut
 * s'infecter : laissée sans soin, à chaque contrôle ; soignée, au moment du geste, davantage avec des mains sales. Une
 * partie infectée ne guérit plus. Sans antibiotiques elle donne la fièvre (faiblesse, faim), puis devient grave et fait
 * perdre de la vie au torse, jamais sous le plancher des blessés : elle ne tue pas et ne met pas à terre. Elle n'avance
 * que joueur connecté.
 */
public final class InfectionService {

    /** La source des pertes d'une infection grave (répartition First Aid au torse). */
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(OneForAllSurvival.MODID, "infection"));

    /** La fièvre repose ses effets avant qu'ils finissent : durée posée, et reste sous lequel on la repose. */
    private static final int FEVER_TICKS = 100;
    private static final int FEVER_REFRESH = 40;

    @Nullable
    private static DoubleSupplier forced;

    private InfectionService() {}

    /** Jet imposé (essais) : l'infection se déclare si le jet est sous la chance. Nul pour le hasard. */
    public static void useRolls(@Nullable DoubleSupplier rolls) {
        forced = rolls;
    }

    static InfectionRules.Config config() {
        return new InfectionRules.Config(MedicalConfig.infectionBaseChance(), MedicalConfig.infectionDirtyHandsFactor(),
                MedicalConfig.infectionDirtyInstrumentFactor(), MedicalConfig.infectionLocalMinutes() * 1200,
                MedicalConfig.infectionFeverMinutes() * 1200, MedicalConfig.antibioticDoses(),
                MedicalConfig.doseGapSeconds() * 20);
    }

    /** L'infection de cette partie, s'il y en a une. */
    public static Optional<Wound> find(ServerPlayer player, EnumPlayerPart part) {
        return WoundRules.find(BodyWounds.get(player), part, WoundKind.Family.INFECTION);
    }

    public static boolean infected(ServerPlayer player, EnumPlayerPart part) {
        return find(player, part).isPresent();
    }

    /** Une plaie ouverte : le sang y coule (saignement externe sans garrot) ou l'os a percé (fracture ouverte). */
    public static boolean openWound(ServerPlayer player, EnumPlayerPart part) {
        return BodyWounds.of(player, part).stream().anyMatch(InfectionService::isOpen);
    }

    private static boolean isOpen(Wound w) {
        return switch (w.kind()) {
            case BLEED_LIGHT, BLEED_SEVERE -> (w.b() & BleedingRules.TOURNIQUET) == 0;
            case FRACTURE -> (w.a() & FractureRules.OPEN) != 0;
            case BLEED_INTERNAL, INFECTION -> false;
        };
    }

    /** Le soignant vient de toucher une plaie ouverte : ses mains décident du risque. */
    public static void onTreatedOpenWound(ServerPlayer healer, ServerPlayer patient, EnumPlayerPart part) {
        onTreatedOpenWound(healer, patient, part, false);
    }

    /**
     * Le même geste avec un instrument qui peut être sale (lot M5, tâche 6) : un instrument sale multiplie le risque
     * ({@code infectionDirtyInstrumentFactor}), en plus des mains.
     */
    public static void onTreatedOpenWound(ServerPlayer healer, ServerPlayer patient, EnumPlayerPart part,
            boolean dirtyInstrument) {
        boolean dirty = !healer.hasEffect(MedicalRegistry.CLEAN_HANDS.get());
        risk(patient, part, InfectionRules.chance(dirty, dirtyInstrument, config()));
    }

    private static void risk(ServerPlayer patient, EnumPlayerPart part, double chance) {
        if (infected(patient, part)) {
            return;
        }
        double roll = forced != null ? forced.getAsDouble() : patient.getRandom().nextDouble();
        if (roll < chance) {
            infect(patient, part);
        }
    }

    /** Pose une infection locale ; faux si la partie en a déjà une. */
    public static boolean infect(ServerPlayer patient, EnumPlayerPart part) {
        InfectionRules.State state = InfectionRules.State.fresh();
        if (!BodyWounds.add(patient, new Wound(part, WoundKind.INFECTION, FractureService.now(patient), state.a(),
                state.b()))) {
            return false;
        }
        tell(patient, "local", part);
        record(patient, "local", part);
        WoundsService.refresh(patient);
        return true;
    }

    /**
     * Un tic d'un joueur connecté : les plaies ouvertes sont contrôlées à leur intervalle, chaque infection avance, la
     * fièvre pèse et le stade grave fait perdre de la vie. {@code now} est le temps du monde.
     */
    public static void tick(ServerPlayer player, long now) {
        if (!player.isAlive() || player.isSpectator() || DownedService.isDowned(player)) {
            return;
        }
        InfectionRules.Config config = config();
        long check = MedicalConfig.infectionCheckSeconds() * 20L;
        int severe = MedicalConfig.infectionSevereSeconds() * 20;
        boolean fever = false;
        for (Wound w : BodyWounds.get(player)) {
            if (isOpen(w)) {
                long open = now - w.sinceGameTime();
                if (open > 0 && open % check == 0) {
                    risk(player, w.part(), InfectionRules.chance(false, false, config));
                }
            }
            if (w.kind() != WoundKind.INFECTION) {
                continue;
            }
            InfectionRules.State before = InfectionRules.State.decode(w.a(), w.b());
            if (NaturalHealingRules.infectionFades(before.stage(), before.ticks(), openWound(player, w.part()),
                    MedicalConfig.infectionTimes())) {
                cureNaturally(player, w.part());
                continue;
            }
            InfectionRules.State after = InfectionRules.tick(before, config);
            BodyWounds.replace(player, new Wound(w.part(), w.kind(), w.sinceGameTime(), after.a(), after.b()));
            if (after.stage() != before.stage()) {
                String step = after.stage().name().toLowerCase(Locale.ROOT);
                tell(player, step, w.part());
                record(player, step, w.part());
            }
            fever |= after.stage() != InfectionRules.Stage.LOCAL;
            if (after.stage() == InfectionRules.Stage.SEVERE && after.ticks() > 0 && after.ticks() % severe == 0) {
                BleedingService.drain(player, EnumPlayerPart.BODY, DAMAGE, MedicalConfig.infectionLossPoints());
            }
        }
        if (fever) {
            fever(player, MobEffects.WEAKNESS);
            fever(player, MobEffects.HUNGER);
        }
    }

    /**
     * Un effet de la fièvre, discret et « ambiant » : c'est ce qui le distingue des malus de First Aid, qu'un antalgique
     * suspend alors que la fièvre ne se suspend pas.
     */
    private static void fever(ServerPlayer player, MobEffect effect) {
        MobEffectInstance has = player.getEffect(effect);
        if (has == null || has.getDuration() < FEVER_REFRESH) {
            player.addEffect(new MobEffectInstance(effect, FEVER_TICKS, 0, true, false));
        }
    }

    /**
     * Une dose d'antibiotique (lot M4, tâche 7) : elle compte pour chaque infection locale ou fiévreuse ; au compte,
     * l'infection guérit. Le stade grave demande l'opération. Rend le nombre d'infections pour lesquelles elle a compté.
     */
    public static int dose(ServerPlayer patient) {
        int counted = 0;
        InfectionRules.Config config = config();
        for (Wound w : BodyWounds.get(patient)) {
            if (w.kind() != WoundKind.INFECTION) {
                continue;
            }
            InfectionRules.Taken taken = InfectionRules.dose(InfectionRules.State.decode(w.a(), w.b()), config);
            switch (taken.dose()) {
                case CURED -> {
                    BodyWounds.remove(patient, x -> x.part() == w.part() && x.kind() == WoundKind.INFECTION);
                    tell(patient, "healed", w.part());
                    record(patient, "healed", w.part());
                    counted++;
                }
                case COUNTED -> {
                    BodyWounds.replace(patient, new Wound(w.part(), w.kind(), w.sinceGameTime(), taken.state().a(),
                            taken.state().b()));
                    tell(patient, "dose", w.part());
                    counted++;
                }
                case SURGERY -> tell(patient, "surgery", w.part());
                case TOO_SOON -> { }
            }
        }
        if (counted > 0) {
            WoundsService.refresh(patient);
        }
        return counted;
    }

    /**
     * Guérit l'infection de cette partie, quel que soit son stade (l'opération du stade grave, lot M5) : le patient
     * l'apprend et le dossier la dit guérie. Faux s'il n'y a pas d'infection à cette partie.
     */
    public static boolean cure(ServerPlayer patient, EnumPlayerPart part) {
        if (BodyWounds.remove(patient, x -> x.part() == part && x.kind() == WoundKind.INFECTION) == 0) {
            return false;
        }
        tell(patient, "healed", part);
        record(patient, "healed", part);
        WoundsService.refresh(patient);
        return true;
    }

    /** Le corps a vaincu l'infection (temps ou sommeil) : le joueur est prévenu et le dossier la dit guérie. */
    private static void cureNaturally(ServerPlayer patient, EnumPlayerPart part) {
        BodyWounds.remove(patient, x -> x.part() == part && x.kind() == WoundKind.INFECTION);
        tell(patient, "natural", part);
        record(patient, "healed", part);
        WoundsService.refresh(patient);
    }

    /**
     * Une nuit dormie (réglage {@code infectionSleepCures}) : l'infection locale est chassée, la fièvre et l'infection
     * grave retombent d'un stade (les doses d'antibiotique prises restent comptées).
     */
    public static void sleep(ServerPlayer player) {
        for (Wound w : BodyWounds.get(player)) {
            if (w.kind() != WoundKind.INFECTION) {
                continue;
            }
            InfectionRules.State state = InfectionRules.State.decode(w.a(), w.b());
            switch (NaturalHealingRules.sleepOnInfection(state.stage(), MedicalConfig.infectionSleepCures())) {
                case CURE -> cureNaturally(player, w.part());
                case EASE -> {
                    InfectionRules.Stage stage = NaturalHealingRules.eased(state.stage());
                    InfectionRules.State eased = new InfectionRules.State(stage, 0, state.doses(), state.gap());
                    BodyWounds.replace(player, new Wound(w.part(), w.kind(), w.sinceGameTime(), eased.a(), eased.b()));
                    tell(player, "eased", w.part());
                    record(player, stage.name().toLowerCase(Locale.ROOT), w.part());
                    WoundsService.refresh(player);
                }
                case NONE -> { }
            }
        }
    }

    private static void record(ServerPlayer patient, String step, EnumPlayerPart part) {
        MedicalRecords.write(patient, RecordText.infection(RecordText.Stamp.now(patient.server), step,
                part.name().toLowerCase(Locale.ROOT)));
    }

    private static void tell(ServerPlayer player, String what, EnumPlayerPart part) {
        player.sendSystemMessage(Component.translatable("message.oneforallsurvival.infection." + what,
                BleedingService.at(part)));
    }
}
