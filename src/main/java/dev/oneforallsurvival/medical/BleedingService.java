package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * L'hémorragie (lot M4, features 36 et 35) : un coup assez fort d'une cause listée fait saigner la partie touchée, qui
 * perd ensuite de la vie à intervalle régulier, en silence (écrite sur la partie, sans coup : voir {@link #seep}). Le
 * saignement ne progresse que joueur connecté, ni à terre ni mort, et s'arrête au plancher des blessés : il ne tue
 * jamais et ne met jamais à terre. Les gouttes de sang sont posées par le serveur, visibles de tous.
 */
public final class BleedingService {

    /** Les causes qui font saigner : arme, projectile, attaque d'un mob, explosion. */
    public static final TagKey<DamageType> CAUSES =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "bleeding_causes"));
    /** Les dégâts des blessures elles-mêmes : ils n'interrompent pas un soin. */
    public static final TagKey<DamageType> WOUND_DAMAGE =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "wound_damage"));

    /** Une goutte tous les tant de tics (deux fois plus souvent quand le saignement est grave ou interne). */
    private static final int DROPS_EVERY = 20;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.0f);

    /** Le tic de la dernière explosion qui a fait saigner chaque joueur : un dégât rejoué ne fait rien de plus. */
    private static final Map<ServerPlayer, Long> LAST_EXPLOSION = new WeakHashMap<>();

    private BleedingService() {}

    public static ResourceKey<DamageType> damageType(EnumPlayerPart part) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID,
                "bleeding_" + part.name().toLowerCase(Locale.ROOT)));
    }

    static BleedingRules.Thresholds thresholds() {
        return new BleedingRules.Thresholds(MedicalConfig.bleedLightPoints(), MedicalConfig.bleedSeverePoints(),
                MedicalConfig.bleedInternalPoints());
    }

    static BleedingRules.Intervals intervals() {
        return new BleedingRules.Intervals(MedicalConfig.bleedLightSeconds(), MedicalConfig.bleedSevereSeconds(),
                MedicalConfig.bleedInternalSeconds(), MedicalConfig.internalSlowFactor());
    }

    /**
     * Après le plancher du monde (même priorité, inscrit après {@link WoundEvents}) : ce que ce coup a réellement retiré
     * à chaque partie. Un joueur à terre, ou que ce coup vient de mettre à terre, ne saigne pas.
     */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(CAUSES)
                || DownedService.isDowned(player)) {
            return;
        }
        float[] removed = FirstAidBody.removed(event);
        EnumPlayerPart[] parts = EnumPlayerPart.VALUES;
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION)) {
            // Une explosion répartit sur les huit parties : seule la plus touchée saigne, une fois par tic (F1).
            long now = player.serverLevel().getGameTime();
            int most = BleedingRules.mostHit(removed, player.getRandom().nextDouble());
            if (most < 0 || Long.valueOf(now).equals(LAST_EXPLOSION.get(player))
                    || BleedingRules.classify(parts[most], removed[most], true, thresholds()).isEmpty()) {
                return;
            }
            LAST_EXPLOSION.put(player, now);
            inflict(player, parts[most], BleedingRules.classify(parts[most], removed[most], true, thresholds()).get());
            return;
        }
        for (int i = 0; i < parts.length; i++) {
            Optional<WoundKind> kind = BleedingRules.classify(parts[i], removed[i], true, thresholds());
            if (kind.isPresent()) {
                inflict(player, parts[i], kind.get());
            }
        }
    }

    /** Pose le saignement, ou remplace un plus faible ; prévient le joueur, une fois par saignement. */
    private static void inflict(ServerPlayer player, EnumPlayerPart part, WoundKind kind) {
        Wound wound = Wound.of(part, kind, player.serverLevel().getGameTime());
        Optional<Wound> old = WoundRules.find(BodyWounds.get(player), part, WoundKind.Family.BLEEDING);
        if (old.isEmpty()) {
            BodyWounds.add(player, wound);
        } else if (BleedingRules.replaces(kind, old.get().kind(), (old.get().b() & BleedingRules.TOURNIQUET) != 0)) {
            BodyWounds.replace(player, wound);
        } else {
            return;
        }
        player.sendSystemMessage(Component.translatable(
                "message.oneforallsurvival." + kind.name().toLowerCase(Locale.ROOT) + ".begin", at(part)));
        WoundsService.refresh(player);
    }

    /** Le saignement grave de cette partie coule-t-il encore (sans garrot) ? Aucun soin de vie ne la remonte alors. */
    public static boolean severeOpen(ServerPlayer patient, EnumPlayerPart part) {
        return find(patient, part).filter(w -> w.kind() == WoundKind.BLEED_SEVERE
                && (w.b() & BleedingRules.TOURNIQUET) == 0).isPresent();
    }

    private static Optional<Wound> find(ServerPlayer patient, EnumPlayerPart part) {
        return WoundRules.find(BodyWounds.get(patient), part, WoundKind.Family.BLEEDING);
    }

    /** Ce que ferait ce soin au saignement de cette partie, sans rien changer. */
    public static BleedingRules.TreatResult would(ServerPlayer patient, EnumPlayerPart part, CareItem care,
            boolean byDoctor) {
        Optional<Wound> wound = find(patient, part);
        int flags = wound.map(Wound::b).orElse(0);
        return BleedingRules.treat(wound.map(Wound::kind).orElse(null), (flags & BleedingRules.TOURNIQUET) != 0,
                (flags & BleedingRules.SLOWED) != 0,
                part != EnumPlayerPart.HEAD && part != EnumPlayerPart.BODY, care.treats(),
                byDoctor || care.level() == CareLevel.MEDICAL);
    }

    /**
     * Applique le soin au saignement de cette partie : arrêté (le garrot part avec lui), ralenti ou garrotté. Le patient
     * est prévenu.
     */
    public static BleedingRules.TreatResult treat(ServerPlayer patient, EnumPlayerPart part, CareItem care,
            boolean byDoctor) {
        BleedingRules.TreatResult result = would(patient, part, care, byDoctor);
        switch (result) {
            case STOPPED -> BodyWounds.remove(patient,
                    w -> w.part() == part && w.kind().family() == WoundKind.Family.BLEEDING);
            case SLOWED -> flag(patient, part, BleedingRules.SLOWED);
            case TOURNIQUET -> flag(patient, part, BleedingRules.TOURNIQUET);
            default -> {
                return result;
            }
        }
        patient.sendSystemMessage(Component.translatable(
                "message.oneforallsurvival.bleeding." + result.name().toLowerCase(Locale.ROOT), at(part)));
        WoundsService.refresh(patient);
        return result;
    }

    /** Le saignement léger s'arrête de lui-même (délai de réglage) : le joueur est prévenu. */
    private static void stopNaturally(ServerPlayer player, Wound wound) {
        BodyWounds.remove(player, w -> w.part() == wound.part() && w.kind().family() == WoundKind.Family.BLEEDING);
        player.sendSystemMessage(Component.translatable("message.oneforallsurvival.bleeding.natural", at(wound.part())));
        WoundsService.refresh(player);
    }

    private static void flag(ServerPlayer patient, EnumPlayerPart part, int flag) {
        Wound w = find(patient, part).orElseThrow();
        BodyWounds.replace(patient, new Wound(part, w.kind(), w.sinceGameTime(), w.a(), w.b() | flag));
    }

    /** « à la tête », « au bras gauche »… */
    static Component at(EnumPlayerPart part) {
        return Component.translatable("oneforallsurvival.care.part_at." + part.name().toLowerCase(Locale.ROOT));
    }

    /** Un tic d'un joueur connecté : chaque saignement avance, perd du sang à son intervalle et laisse des gouttes. */
    public static void tick(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || DownedService.isDowned(player)) {
            return;
        }
        for (Wound wound : BodyWounds.get(player)) {
            if (wound.kind().family() != WoundKind.Family.BLEEDING) {
                continue;
            }
            boolean tourniquet = (wound.b() & BleedingRules.TOURNIQUET) != 0;
            // Seul le saignement léger s'arrête seul ; le garrot retient le grave sans refermer la plaie.
            if (NaturalHealingRules.bleedStops(wound.kind(), wound.a(), MedicalConfig.bleedLightNaturalSeconds())) {
                stopNaturally(player, wound);
                continue;
            }
            if (tourniquet) {
                continue;
            }
            Wound next = new Wound(wound.part(), wound.kind(), wound.sinceGameTime(), wound.a() + 1, wound.b());
            BodyWounds.replace(player, next);
            int interval = BleedingRules.intervalTicks(next.kind(), (next.b() & BleedingRules.SLOWED) != 0,
                    intervals());
            if (next.a() % interval == 0) {
                seep(player, next.part(), MedicalConfig.bleedLossPoints());
                if (next.a() % (3 * interval) == 0) {
                    MedicalSounds.bloodDrop(player);
                }
            }
            if (next.a() % (next.kind() == WoundKind.BLEED_LIGHT ? DROPS_EVERY : DROPS_EVERY / 2) == 0) {
                drops(player, next.part());
                dev.oneforallsurvival.police.evidence.BloodTrail.drop(player);
            }
        }
    }

    /**
     * Une perte de vie passive sur cette partie (saignement, infection grave au torse), si elle en a encore à perdre
     * au-dessus du plancher. La perte est écrite directement sur la partie : elle ne passe jamais par {@code hurt}, donc
     * ni bruit de dégât, ni événement de dégât, ni secousse de caméra, ni invincibilité (Killian, 20/12/2026). La goutte
     * de sang ({@link MedicalSounds#bloodDrop}) reste le seul retour. First Aid recalcule la vie vanilla à son prochain
     * tic de modèle ; le plancher est celui du calcul ({@link BleedingRules#loss}), donc la perte ne tue ni ne met à terre.
     *
     * @return les points réellement retirés (0 si rien)
     */
    public static float seep(ServerPlayer player, EnumPlayerPart part, float points) {
        List<PartState> parts = FirstAidBody.parts(player);
        if (parts.isEmpty()) {
            return 0f;
        }
        float amount = lossFor(player, parts, part, points);
        if (amount <= 0f) {
            return 0f;
        }
        int index = FirstAidBody.index(part);
        FirstAidBody.set(player, part, parts.get(index).current() - amount);
        WoundEvents.update(player);
        return amount;
    }

    /**
     * Une perte de vie sur cette partie par sa source de dégâts, avec son retour de coup (bruit et animation de
     * dégât) : le prix d'un mauvais instrument en salle d'opération. Les pertes passives passent par {@link #seep}.
     */
    public static void drain(ServerPlayer player, EnumPlayerPart part, ResourceKey<DamageType> type, float points) {
        List<PartState> parts = FirstAidBody.parts(player);
        if (parts.isEmpty()) {
            return;
        }
        float amount = lossFor(player, parts, part, points);
        if (amount <= 0f) {
            return;
        }
        DamageSource source = new DamageSource(player.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type));
        // Le coup ne protège pas du suivant : le délai d'invincibilité est rendu tel qu'il était.
        int invulnerable = player.invulnerableTime;
        player.hurt(source, amount);
        player.invulnerableTime = invulnerable;
    }

    /** Ce que cette partie peut perdre, plancher des blessés tenu. */
    private static float lossFor(ServerPlayer player, List<PartState> parts, EnumPlayerPart part, float points) {
        float[] current = new float[parts.size()];
        int[] max = new int[parts.size()];
        int sumMax = 0;
        for (int i = 0; i < current.length; i++) {
            current[i] = parts.get(i).current();
            max[i] = parts.get(i).max();
            sumMax += max[i];
        }
        return BleedingRules.loss(current, max, FirstAidBody.index(part),
                WoundEvents.floorPoints(player, sumMax), MedicalConfig.criticalLimbFloor(), points);
    }

    /** Quelques gouttes à la hauteur de la partie, du bon côté du corps. */
    private static void drops(ServerPlayer player, EnumPlayerPart part) {
        double yaw = Math.toRadians(player.yBodyRot);
        Vec3 left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        double side = switch (part) {
            case LEFT_ARM -> 0.38;
            case RIGHT_ARM -> -0.38;
            case LEFT_LEG, LEFT_FOOT -> 0.14;
            case RIGHT_LEG, RIGHT_FOOT -> -0.14;
            case HEAD, BODY -> 0;
        };
        double height = switch (part) {
            case HEAD -> 1.65;
            case BODY, LEFT_ARM, RIGHT_ARM -> 1.15;
            case LEFT_LEG, RIGHT_LEG -> 0.6;
            case LEFT_FOOT, RIGHT_FOOT -> 0.12;
        };
        Vec3 at = player.position().add(left.scale(side)).add(0, height * player.getBbHeight() / 1.8, 0);
        player.serverLevel().sendParticles(BLOOD, at.x, at.y, at.z, 3, 0.08, 0.06, 0.08, 0.0);
    }
}
