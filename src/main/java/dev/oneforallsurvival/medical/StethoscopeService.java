package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Le stéthoscope qui sert (lot M2, tâche 7 ; cahier, 40). Un objet du tag {@code oneforallsurvival:stethoscopes} (le vrai
 * {@code hospitals:stethoscope}, qui n'a aucun geste à lui) ausculte, en clic droit, un joueur à 3 blocs et en vue, ou
 * soi-même quand rien d'autre n'est visé. Le médecin (ou l'équipe) reçoit la fiche complète ({@link DiagnosisPacket},
 * écran en lecture seule) ; tout autre joueur lit une ligne en barre d'action ({@link Diagnosis#forCitizen}) et ne reçoit
 * jamais de fiche. Le serveur revérifie tout : un faux joueur (déployeur) n'ausculte pas, ni un joueur à terre ; un
 * patient trop loin ou derrière un mur est refusé, un message, rien d'envoyé.
 *
 * <p>Le geste n'a pas de durée et ne consomme rien ; un même clic arrive parfois en deux paquets (joueur visé, puis objet
 * utilisé) : un second geste dans les {@value #GAP_TICKS} tics est ignoré.
 */
public final class StethoscopeService {

    public static final TagKey<Item> STETHOSCOPES =
            TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, "stethoscopes"));

    static final String KEY = Diagnosis.KEY;
    /** Portée de l'écoute, des yeux du médecin à la boîte du patient (la portée d'un clic sur une entité). */
    static final double REACH = 3.0;
    static final long GAP_TICKS = 6;

    private static final Map<UUID, Long> LAST = new HashMap<>();

    private StethoscopeService() {}

    /** Clic droit sur un joueur avec un stéthoscope. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player) || !event.getItemStack().is(STETHOSCOPES)) {
            return;
        }
        if (event.getLevel().isClientSide()) {
            // Le paquet part quand même ; ici le geste s'arrête, sans second paquet d'usage de l'objet.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer healer && event.getTarget() instanceof ServerPlayer patient) {
            event.setCanceled(true);
            event.setCancellationResult(listen(healer, patient) ? InteractionResult.CONSUME : InteractionResult.FAIL);
        }
    }

    /** Clic droit dans le vide : soi-même (ou le joueur visé, si le clic sur lui a pris ce chemin). */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer healer)
                || !event.getItemStack().is(STETHOSCOPES)) {
            return;
        }
        Entity looked = healer.isSpectator() ? null : CareGate.lookedAt(healer, REACH);
        ServerPlayer patient = looked instanceof ServerPlayer other ? other : healer;
        event.setCanceled(true);
        event.setCancellationResult(listen(healer, patient) ? InteractionResult.CONSUME : InteractionResult.FAIL);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    /**
     * Le médecin (ou n'importe qui) écoute {@code patient}. Vrai si le geste est traité (ou répété d'un même clic).
     */
    static boolean listen(ServerPlayer healer, ServerPlayer patient) {
        if (healer instanceof FakePlayer || patient instanceof FakePlayer || DownedService.isDowned(healer)) {
            return false;
        }
        long now = healer.serverLevel().getGameTime();
        Long last = LAST.get(healer.getUUID());
        if (last != null && now - last >= 0 && now - last < GAP_TICKS) {
            return true;
        }
        String refusal = refusal(healer, patient);
        if (refusal != null) {
            LAST.put(healer.getUUID(), now);
            healer.displayClientMessage(Component.translatable(KEY + refusal), true);
            return false;
        }
        LAST.put(healer.getUUID(), now);
        String name = healer == patient ? "" : DoctorAlerts.nameSeenBy(healer, patient);
        if (RoleGate.canDoDoctorWork(healer)) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> healer),
                    new DiagnosisPacket(patient.getUUID(), name, diagnose(patient)));
        } else {
            Component who = healer == patient ? Component.translatable(KEY + "you") : Component.literal(name);
            long signs = WoundSigns.pack(BodyWounds.get(patient));
            healer.displayClientMessage(Component.translatable(KEY + "citizen", who, Diagnosis.forCitizen(
                    DownedService.isDowned(patient), WoundSigns.bleeding(signs), WoundSigns.limping(signs))), true);
        }
        return true;
    }

    /** « too_far » ou « not_visible », ou rien : on s'ausculte de partout, un autre se tient à 3 blocs et en vue. */
    static String refusal(ServerPlayer healer, ServerPlayer patient) {
        if (healer == patient) {
            return null;
        }
        if (patient.level() != healer.level()) {
            return "too_far";
        }
        Vec3 eye = healer.getEyePosition();
        if (patient.getBoundingBox().distanceToSqr(eye) > REACH * REACH) {
            return "too_far";
        }
        return healer.hasLineOfSight(patient) ? null : "not_visible";
    }

    /** La fiche complète d'un joueur, lue sur son état du moment. */
    public static Diagnosis diagnose(ServerPlayer patient) {
        int downedTicks = DownedService.state(patient).map(DownedState::ticksLeft).orElse(-1);
        MobEffectInstance convalescence = patient.getEffect(MedicalRegistry.CONVALESCENT.get());
        List<EffectLine> effects = new ArrayList<>();
        for (MobEffectInstance e : patient.getActiveEffects()) {
            // Les effets d'état du mod ont leurs lignes à part ; l'antalgique, lui, explique un blessé qui ne boite plus.
            if (MedicalEffects.isOurs(e.getEffect()) && e.getEffect() != MedicalRegistry.PAINKILLER.get()) {
                continue;
            }
            effects.add(new EffectLine(e.getEffect().getDescriptionId(), e.getAmplifier(),
                    e.isInfiniteDuration() ? Diagnosis.INFINITE : Diagnosis.secondsOf(e.getDuration())));
        }
        return Diagnosis.forDoctor(FirstAidBody.parts(patient), WoundEvents.isWounded(patient), downedTicks,
                convalescence == null ? 0 : convalescence.getDuration(), effects,
                Diagnosis.woundLines(BodyWounds.get(patient), FractureService.now(patient),
                        MedicalConfig.consolidationMinutes(), MedicalConfig.corticoidBonusMinutes(),
                        MedicalConfig.antibioticDoses()),
                LastBlow.get(patient));
    }

    /** Pour les essais : oublie le dernier geste de ce joueur (le délai entre deux clics ne compte pas pour le test suivant). */
    public static void forget(UUID player) {
        LAST.remove(player);
    }
}
