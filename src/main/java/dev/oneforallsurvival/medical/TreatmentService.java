package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le seul chemin du serveur pour soigner une partie du corps, sur soi comme sur autrui (cahier du médecin, feature 33).
 *
 * <p>Trois temps : {@link #open} (le soignant clique ; le serveur envoie au client les parties du patient), {@link
 * #choose} (le client demande une partie ; le serveur revérifie tout et lance le soin), puis le tic ({@link #tick}) qui
 * fait avancer le soin, l'interrompt (soignant ou patient qui bouge de plus de {@link #MOVE_TOLERANCE} bloc, qui est
 * frappé, qui part ; patient hors de {@link #REACH} blocs ou hors de vue ; objet qui n'est plus la pile de départ ; rôle
 * perdu) et le finit : la partie monte ({@link CareRules#healed}), effets donnés et retirés, puis la pile perd un
 * exemplaire. Un soin interrompu ne consomme rien et ne soigne rien. Un soin en cours par soignant.
 *
 * <p>Le relevage d'un joueur à terre par un médecin ({@link #startRevive}, lot M2 tâche 5) suit le même chemin : accroupi,
 * main vide, clic droit sur le joueur à terre ; {@code doctorReviveSeconds} d'attente, interrompue comme un soin ; à la
 * fin, {@link DownedService#revive} (convalescence comprise). Un soin médical sur un joueur à terre soigne la partie
 * choisie sans le relever, et un premier secours de même.
 *
 * <p>Les pansements de First Aid posés sur soi par l'écran de First Aid gardent leur chemin ; le plafond des premiers
 * secours y est tenu à chaque tic ({@link #enforceFirstAidCap}). Le plafond ne vaut que pour les citoyens : un médecin
 * (rôle médecin ou équipe) soigne jusqu'au maximum de la partie avec n'importe quel objet de soin, ferme aussi le
 * saignement grave avec un objet qui n'arrête que le léger, et son plâtre retire la fracture aussitôt
 * ({@link FractureService#treat}).
 */
public final class TreatmentService {

    /** Distance maximale entre soignant et patient, en blocs. */
    public static final double REACH = 3.0;
    /** Mouvement toléré du soignant et du patient pendant un soin, en blocs. */
    public static final double MOVE_TOLERANCE = 0.5;
    /** Une ouverture sans choix de partie expire au bout de ce nombre de tics. */
    static final long OPEN_TICKS = 1200;
    /** La barre d'action redit l'avancement tous les ce nombre de tics. */
    static final int ACTION_BAR_EVERY = 10;

    static final String KEY = "message.oneforallsurvival.care.";

    /** Un soin ouvert : le client a reçu les parties du patient et doit choisir. */
    private record Opening(UUID patient, InteractionHand hand, ItemStack stack, long tick) {
    }

    private static final class Treatment {
        final UUID patient;
        final EnumPlayerPart part;
        final InteractionHand hand;
        final ItemStack stack;
        final int total;
        final Vec3 healerStart;
        final Vec3 patientStart;
        /** Objet sans soin chiffré : il agit sur tout le corps, aucune partie n'est nommée (tâche 4). */
        final boolean whole;
        /** Relevage d'un joueur à terre : aucun paquet d'écran, aucune partie soignée. */
        final boolean revive;
        /** Relevage au défibrillateur (la pile est tenue, un choc coûte une charge) ; sinon, main vide. */
        final boolean defib;
        int elapsed;

        Treatment(UUID patient, EnumPlayerPart part, InteractionHand hand, ItemStack stack, int total, Vec3 healerStart,
                Vec3 patientStart, boolean whole, boolean revive, boolean defib) {
            this.revive = revive;
            this.defib = defib;
            this.patient = patient;
            this.part = part;
            this.hand = hand;
            this.stack = stack;
            this.total = total;
            this.healerStart = healerStart;
            this.patientStart = patientStart;
            this.whole = whole;
        }
    }

    /** Un soin en cours, vu de l'extérieur (essais, écran). */
    public record View(UUID patient, EnumPlayerPart part, int elapsed, int total) {

        @Override
        public String toString() {
            return "TreatmentService.View[patient=<masqué>, part=" + part + ", " + elapsed + "/" + total + "]";
        }
    }

    /** Partie que le serveur choisit seul pour un objet sans soin chiffré (collyre, adrénaline) : rien n'y monte. */
    static final EnumPlayerPart WHOLE_BODY_PART = EnumPlayerPart.BODY;

    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    /** Le dernier clic qui a ouvert un soin, par soignant : un même clic arrive en deux paquets. */
    private static final Map<UUID, Opening> LAST_CLICK = new HashMap<>();
    private static final Map<UUID, Treatment> RUNNING = new HashMap<>();
    /** Le tic où chaque relevage a commencé (le second paquet d'un même clic ne le relance pas). */
    private static final Map<UUID, Long> START = new HashMap<>();
    /** Vie de la partie quand un pansement de First Aid a été vu pour la première fois (plafond sans baisse). */
    private static final Map<Object, Float> HEALER_START = new WeakHashMap<>();

    private TreatmentService() {}

    // --- Ouverture ---------------------------------------------------------------------------------------------

    /**
     * Le soignant ouvre le soin de {@code patient} (lui-même ou un autre joueur) avec l'objet tenu dans {@code hand} :
     * le client reçoit les parties du patient, et celles auxquelles le soin n'apporterait rien. Un objet sans soin
     * chiffré ne fait pas choisir de partie : le soin part aussitôt (tâche 4). Refusé (message, une fois) si un soin est
     * en cours, si l'objet n'est pas un soin permis à ce soignant, si le patient est hors de portée ou de vue.
     *
     * @return vrai si le soin est ouvert (ou l'était déjà pour ce clic)
     */
    public static boolean open(ServerPlayer healer, ServerPlayer patient, InteractionHand hand) {
        ItemStack stack = healer.getItemInHand(hand);
        Optional<CareItem> item = CareItems.get(stack).map(c -> c.forHands(doctorHands(healer)));
        if (item.isEmpty() || !CareGate.mayUse(healer, item.get()) || !FirstAidBody.hasBody(patient)) {
            return false;
        }
        long now = healer.serverLevel().getGameTime();
        Opening previous = LAST_CLICK.get(healer.getUUID());
        if (previous != null && previous.tick() == now && previous.patient().equals(patient.getUUID())
                && previous.stack() == stack) {
            return true; // le même clic arrive en deux paquets (joueur visé, puis objet utilisé)
        }
        if (RUNNING.containsKey(healer.getUUID())) {
            tell(healer, "busy");
            return false;
        }
        String refusal = reachRefusal(healer, patient);
        if (refusal != null) {
            tell(healer, refusal);
            return false;
        }
        Opening opening = new Opening(patient.getUUID(), hand, stack, now);
        OPENINGS.put(healer.getUUID(), opening);
        LAST_CLICK.put(healer.getUUID(), opening);
        CareItem care = item.get();
        List<PartState> parts = FirstAidBody.parts(patient);
        send(healer, new CarePackets.Open(patient.getUUID(), patient.getGameProfile().getName(), parts, care.item(),
                hand, care.useTicks(), care.choosesPart(), blocked(healer, patient, parts, care),
                WoundSigns.pack(BodyWounds.get(patient))));
        // Une partie grisée ne se clique pas : celui qui ne sait pas quoi faire d'un saignement grave l'apprend ici.
        for (PartState s : parts) {
            String why = refusal(healer, patient, s, care);
            if (why != null && TOLD_AT_OPEN.contains(why)) {
                tell(healer, why, BleedingService.at(s.part()));
            }
        }
        if (!care.choosesPart() && !choose(healer, patient.getUUID(), WHOLE_BODY_PART, hand, care.item())) {
            send(healer, new CarePackets.Progress(patient.getUUID(), WHOLE_BODY_PART, CarePackets.Status.REFUSED, 0,
                    0));
        }
        return true;
    }

    /** Les refus dits dès l'ouverture : la partie grisée ne se clique pas, et la raison guide le soignant. */
    private static final java.util.Set<String> TOLD_AT_OPEN =
            java.util.Set.of("severe_bleeding", "fracture_open", "fracture_hidden", "infected",
                    "wound_unhealthy");

    /** Les parties auxquelles ce soin n'apporterait rien, un bit par partie ({@link #refusal}). */
    private static int blocked(ServerPlayer healer, ServerPlayer patient, List<PartState> parts, CareItem care) {
        int mask = 0;
        for (PartState s : parts) {
            if (refusal(healer, patient, s, care) != null) {
                mask |= 1 << s.part().ordinal();
            }
        }
        return mask;
    }

    /**
     * Pourquoi ce soin ne se fait pas sur cette partie, ou nul s'il lui apporte quelque chose : il traite sa blessure, ou
     * remonte sa vie ou donne un effet ({@link CareRules#brings}). Une partie qui saigne gravement ne remonte pas tant
     * que le saignement n'est pas arrêté.
     */
    @Nullable
    private static String refusal(ServerPlayer healer, ServerPlayer patient, PartState s, CareItem care) {
        BleedingRules.TreatResult treated = BleedingService.would(patient, s.part(), care,
                RoleGate.canDoDoctorWork(healer));
        if (treated == BleedingRules.TreatResult.REFUSED) {
            return "tourniquet_limb";
        }
        FractureService.Bone bone = FractureService.would(patient, s.part(), care);
        String broken = switch (bone) {
            case NO_FRACTURE -> "fracture_none";
            case ALREADY_CAST -> "fracture_cast_already";
            case HIDDEN -> "fracture_hidden";
            case OPEN -> "fracture_open";
            case NOTHING, SPLINT, CAST -> null;
        };
        if (broken != null) {
            return broken;
        }
        boolean stops = treated == BleedingRules.TreatResult.STOPPED
                || treated == BleedingRules.TreatResult.TOURNIQUET;
        if (!stops && care.heal() > 0f && BleedingService.severeOpen(patient, s.part())) {
            return "severe_bleeding";
        }
        if (treated != BleedingRules.TreatResult.NOTHING || bone != FractureService.Bone.NOTHING) {
            return null;
        }
        if (care.heal() > 0f && InfectionService.infected(patient, s.part())) {
            // Le blessé et le médecin lisent « infectée » ; un autre citoyen, seulement qu'il faut un médecin.
            return healer == patient || RoleGate.canDoDoctorWork(healer) ? "infected" : "wound_unhealthy";
        }
        // Les effets d'une attelle ne la justifient pas à eux seuls : sur un membre intact elle n'est pas dépensée.
        boolean effects = care.hasEffects() && !care.treats().contains(CareTreat.FRACTURE_SPLINT);
        return CareRules.brings(s.current(), s.max(), care.heal(), care.capFraction(), care.level(), effects)
                ? null : "no_need";
    }

    // --- Choix -------------------------------------------------------------------------------------------------

    /** Un paquet du client : choix d'une partie, ou renoncement. Un choix refusé ferme l'écran ({@code REFUSED}). */
    static void receive(ServerPlayer healer, CarePackets.Choose packet) {
        if (packet.part() == null) {
            giveUp(healer, packet.patient());
        } else if (!choose(healer, packet.patient(), packet.part(), packet.hand(), packet.item())) {
            send(healer, new CarePackets.Progress(packet.patient(), packet.part(), CarePackets.Status.REFUSED, 0, 0));
        }
    }

    /**
     * Le soignant choisit une partie du patient ouvert. Rien n'est cru : il faut une ouverture vers ce patient, avec cette
     * main, encore fraîche ; la même pile dans cette main, du même objet ; le rôle ; le patient à portée et en vue ; un
     * soin qui apporte quelque chose. Refusé : message, rien ne commence, rien n'est consommé.
     *
     * @return vrai si le soin commence
     */
    public static boolean choose(ServerPlayer healer, UUID patientId, EnumPlayerPart part, InteractionHand hand,
            ResourceLocation itemId) {
        if (RUNNING.containsKey(healer.getUUID())) {
            tell(healer, "busy");
            return false;
        }
        Opening opening = OPENINGS.get(healer.getUUID());
        long now = healer.serverLevel().getGameTime();
        ItemStack stack = healer.getItemInHand(hand);
        Optional<CareItem> item = CareItems.get(stack).map(c -> c.forHands(doctorHands(healer)));
        if (opening == null || !opening.patient().equals(patientId) || opening.hand() != hand
                || now - opening.tick() > OPEN_TICKS || now < opening.tick()
                || opening.stack() != stack || item.isEmpty() || !item.get().item().equals(itemId)) {
            tell(healer, "refused");
            return false;
        }
        OPENINGS.remove(healer.getUUID());
        if (!CareGate.mayUse(healer, item.get())) {
            tell(healer, "refused");
            return false;
        }
        ServerPlayer patient = healer.server.getPlayerList().getPlayer(patientId);
        if (patient == null || patient.level() != healer.level()) {
            tell(healer, "refused");
            return false;
        }
        String refusal = reachRefusal(healer, patient);
        if (refusal != null) {
            tell(healer, refusal);
            return false;
        }
        CareItem care = item.get();
        EnumPlayerPart target = care.choosesPart() ? part : WHOLE_BODY_PART;
        Optional<PartState> state = FirstAidBody.part(patient, target);
        if (state.isEmpty()) {
            tell(healer, "refused");
            return false;
        }
        String useless = refusal(healer, patient, state.get(), care);
        if (useless != null) {
            tell(healer, useless, BleedingService.at(target));
            return false;
        }
        Treatment t = new Treatment(patientId, target, hand, stack, care.useTicks(), healer.position(),
                patient.position(), !care.choosesPart(), false, false);
        RUNNING.put(healer.getUUID(), t);
        send(healer, new CarePackets.Progress(patientId, target, CarePackets.Status.RUNNING, 0, t.total));
        actionBar(healer, t);
        return true;
    }

    /** Le soignant renonce : le soin ouvert ou en cours sur ce patient s'arrête, sans rien consommer. */
    static void giveUp(ServerPlayer healer, UUID patientId) {
        Opening opening = OPENINGS.get(healer.getUUID());
        if (opening != null && opening.patient().equals(patientId)) {
            OPENINGS.remove(healer.getUUID());
        }
        Treatment t = RUNNING.get(healer.getUUID());
        if (t != null && t.patient.equals(patientId)) {
            interrupt(healer, t);
        }
    }

    // --- Relevage --------------------------------------------------------------------------------------------------

    /**
     * Le médecin relève un joueur à terre, mains vides : le serveur revérifie tout (soignant ni à terre ni faux joueur,
     * rôle de médecin ou équipe, patient à terre, autre que lui, à portée et en vue, aucun soin en cours) et lance
     * l'attente de {@code doctorReviveSeconds}. Refusé : message, rien ne commence. Le même clic arrive en deux paquets :
     * le second est reconnu et ignoré.
     *
     * @return vrai si le relevage est en cours (ou l'était déjà pour ce clic)
     */
    public static boolean startRevive(ServerPlayer healer, ServerPlayer patient) {
        if (healer == patient || !DownedService.isDowned(patient) || healer instanceof FakePlayer
                || DownedService.isDowned(healer) || !healer.getMainHandItem().isEmpty()
                || !healer.getOffhandItem().isEmpty()) {
            return false;
        }
        if (!RoleGate.canDoDoctorWork(healer)) {
            return false;
        }
        long now = healer.serverLevel().getGameTime();
        Treatment running = RUNNING.get(healer.getUUID());
        if (running != null) {
            if (running.revive && running.patient.equals(patient.getUUID())
                    && now == START.getOrDefault(healer.getUUID(), -1L)) {
                return true; // le même clic, second paquet
            }
            tell(healer, "busy");
            return false;
        }
        String refusal = reachRefusal(healer, patient);
        if (refusal != null) {
            tell(healer, refusal);
            return false;
        }
        OPENINGS.remove(healer.getUUID());
        int total = MedicalConfig.doctorReviveSeconds() * 20;
        RUNNING.put(healer.getUUID(), new Treatment(patient.getUUID(), WHOLE_BODY_PART, InteractionHand.MAIN_HAND,
                ItemStack.EMPTY, total, healer.position(), patient.position(), true, true, false));
        START.put(healer.getUUID(), now);
        actionBar(healer, RUNNING.get(healer.getUUID()));
        return true;
    }

    /**
     * Le médecin pose le défibrillateur tenu dans {@code hand} sur un joueur : le serveur revérifie tout (soignant ni à
     * terre ni faux joueur, rôle de médecin ou équipe, la même pile dans la main, patient autre que lui, à portée et en
     * vue, aucun soin en cours) puis demande à {@link DefibrillatorRules#canShock} : patient à terre, charge pour un
     * choc, délai écoulé. Refusé : message, rien ne commence, rien n'est dépensé. Le geste dure {@code defibUseTicks} ;
     * le choc (charge, délai, relevage) n'a lieu qu'à sa fin, revérifié. Le même clic arrive en deux paquets : le
     * second est reconnu et ignoré.
     *
     * @return vrai si le geste est en cours (ou l'était déjà pour ce clic)
     */
    public static boolean startDefibrillation(ServerPlayer healer, ServerPlayer patient, InteractionHand hand) {
        ItemStack stack = healer.getItemInHand(hand);
        if (healer == patient || healer instanceof FakePlayer || DownedService.isDowned(healer)
                || !(stack.getItem() instanceof DefibrillatorItem)) {
            return false;
        }
        if (!RoleGate.canDoDoctorWork(healer)) {
            return false;
        }
        long now = healer.serverLevel().getGameTime();
        Treatment running = RUNNING.get(healer.getUUID());
        if (running != null) {
            if (running.defib && running.patient.equals(patient.getUUID()) && running.stack == stack
                    && now == START.getOrDefault(healer.getUUID(), -1L)) {
                return true; // le même clic, second paquet
            }
            tell(healer, "busy");
            return false;
        }
        DefibrillatorRules.Refusal refusal = shockRefusal(healer, patient, stack);
        if (refusal != DefibrillatorRules.Refusal.NONE) {
            tell(healer, "defib_" + refusal.name().toLowerCase(Locale.ROOT));
            return false;
        }
        String reach = reachRefusal(healer, patient);
        if (reach != null) {
            tell(healer, reach);
            return false;
        }
        OPENINGS.remove(healer.getUUID());
        RUNNING.put(healer.getUUID(), new Treatment(patient.getUUID(), WHOLE_BODY_PART, hand, stack,
                MedicalConfig.defibUseTicks(), healer.position(), patient.position(), true, true, true));
        START.put(healer.getUUID(), now);
        actionBar(healer, RUNNING.get(healer.getUUID()));
        return true;
    }

    private static DefibrillatorRules.Refusal shockRefusal(ServerPlayer healer, ServerPlayer patient, ItemStack stack) {
        return DefibrillatorRules.canShock(DefibrillatorItem.stored(stack), MedicalConfig.defibCost(),
                healer.getCooldowns().isOnCooldown(stack.getItem()), DownedService.isDowned(patient));
    }

    /** Ce soignant relève-t-il quelqu'un en ce moment ? */
    public static boolean isReviving(UUID healer) {
        Treatment t = RUNNING.get(healer);
        return t != null && t.revive;
    }

    // --- Tic -------------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tick(event.getServer());
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            enforceFirstAidCap(p);
        }
    }

    /** Fait avancer chaque soin d'un tic ; l'interrompt ou le finit. */
    static void tick(MinecraftServer server) {
        if (RUNNING.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(RUNNING.keySet())) {
            Treatment t = RUNNING.get(id);
            ServerPlayer healer = server.getPlayerList().getPlayer(id);
            if (healer == null) {
                RUNNING.remove(id);
                continue;
            }
            t.elapsed++;
            if (!stillValid(healer, t)) {
                interrupt(healer, t);
            } else if (t.elapsed >= t.total) {
                finish(healer, t);
            } else if (t.elapsed % ACTION_BAR_EVERY == 0) {
                actionBar(healer, t);
            }
        }
    }

    /**
     * Le soin peut-il continuer ? Soignant et patient connectés, dans le même monde, immobiles à la tolérance près ;
     * patient à portée et en vue ; la pile de départ toujours dans la même main ; rôle toujours permis. Revérifié à
     * chaque tic, le dernier compris.
     */
    private static boolean stillValid(ServerPlayer healer, Treatment t) {
        ServerPlayer patient = healer.server.getPlayerList().getPlayer(t.patient);
        if (patient == null || patient.level() != healer.level() || !healer.isAlive() || !patient.isAlive()) {
            return false;
        }
        if (CareRules.interrupted(t.healerStart, healer.position(), MOVE_TOLERANCE)
                || CareRules.interrupted(t.patientStart, patient.position(), MOVE_TOLERANCE)) {
            return false;
        }
        if (reachRefusal(healer, patient) != null) {
            return false;
        }
        if (t.defib) {
            return DownedService.isDowned(patient) && !DownedService.isDowned(healer) && RoleGate.canDoDoctorWork(healer)
                    && healer.getItemInHand(t.hand) == t.stack && t.stack.getItem() instanceof DefibrillatorItem;
        }
        if (t.revive) {
            return DownedService.isDowned(patient) && !DownedService.isDowned(healer) && RoleGate.canDoDoctorWork(healer)
                    && healer.getMainHandItem().isEmpty() && healer.getOffhandItem().isEmpty();
        }
        ItemStack inHand = healer.getItemInHand(t.hand);
        if (inHand != t.stack || inHand.isEmpty()) {
            return false;
        }
        Optional<CareItem> item = CareItems.get(inHand);
        return item.isPresent() && CareGate.mayUse(healer, item.get());
    }

    private static void finish(ServerPlayer healer, Treatment t) {
        RUNNING.remove(healer.getUUID());
        ServerPlayer patient = healer.server.getPlayerList().getPlayer(t.patient);
        if (t.defib) {
            shock(healer, patient, t);
            return;
        }
        if (t.revive) {
            if (DownedService.revive(patient, DownedService.Revival.DOCTOR, healer)) {
                healer.displayClientMessage(Component.translatable(KEY + "done_revive", patient.getDisplayName()), true);
            }
            return;
        }
        CareItem care = CareItems.get(t.stack).orElseThrow().forHands(doctorHands(healer));
        PartState state = FirstAidBody.part(patient, t.part).orElseThrow();
        // La blessure a pu changer pendant le geste : un objet qui la traite ne part pas pour rien.
        String useless = care.treats().isEmpty() && !BleedingService.severeOpen(patient, t.part)
                && !InfectionService.infected(patient, t.part) ? null : refusal(healer, patient, state, care);
        if (useless != null) {
            tell(healer, useless, BleedingService.at(t.part));
            send(healer, new CarePackets.Progress(t.patient, t.part, CarePackets.Status.REFUSED, 0, 0));
            return;
        }
        // Lus avant le geste : le soin peut arrêter le saignement, mais la plaie était ouverte quand on l'a touchée.
        boolean openWound = care.choosesPart() && InfectionService.openWound(patient, t.part);
        boolean infected = InfectionService.infected(patient, t.part);
        BleedingRules.TreatResult treated = BleedingService.treat(patient, t.part, care,
                RoleGate.canDoDoctorWork(healer));
        FractureService.Bone bone = FractureService.treat(patient, t.part, care, healer);
        // Une partie infectée ne guérit plus : le geste (arrêter le sang, immobiliser) reste, sa vie ne monte pas.
        float after = infected ? state.current()
                : CareRules.healed(state.current(), state.max(), care.heal(), care.capFraction(), care.level());
        FirstAidBody.healTo(patient, t.part, after);
        for (CareItem.EffectGrant grant : care.effects()) {
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(grant.effect());
            if (effect != null) {
                patient.addEffect(new MobEffectInstance(effect, grant.ticks(), grant.amplifier()), healer);
            }
        }
        for (ResourceLocation clear : care.clears()) {
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(clear);
            if (effect != null) {
                patient.removeEffect(effect);
            }
        }
        // Lu avant que la consommation ne vide la pile : un instrument sale compte dans le risque (lot M5).
        boolean dirtyTool = dev.oneforallsurvival.hospital.sterile.Sterility.isDirty(t.stack);
        consume(healer, t, care);
        if (openWound) {
            InfectionService.onTreatedOpenWound(healer, patient, t.part, dirtyTool);
        }
        RecordText.Author author = RecordText.Author.of(healer);
        MedicalRecords.write(patient, RecordText.care(RecordText.Stamp.now(healer.server), author.id(), author.name(),
                care.level(), care.item(), t.whole ? null : t.part.name().toLowerCase(Locale.ROOT)));
        send(healer, new CarePackets.Progress(t.patient, t.part, CarePackets.Status.DONE, t.total, t.total));
        MedicalSounds.careDone(patient);
        String done = switch (treated) {
            case STOPPED -> "done_stopped";
            case SLOWED -> "done_slowed";
            case TOURNIQUET -> "done_tourniquet";
            default -> switch (bone) {
                case SPLINT -> "done_splinted";
                case CAST -> "done_cast";
                default -> "done";
            };
        };
        healer.displayClientMessage(t.whole ? Component.translatable(KEY + "done_whole")
                : Component.translatable(KEY + done, partName(t.part)), true);
    }

    /**
     * Le choc, à la fin du geste : les règles sont relues (la batterie ou le délai ont pu changer pendant la seconde),
     * la charge part, le délai court, le patient est relevé avec le bonus du défibrillateur. Un créatif ne dépense
     * aucune charge.
     */
    private static void shock(ServerPlayer healer, ServerPlayer patient, Treatment t) {
        DefibrillatorRules.Refusal refusal = shockRefusal(healer, patient, t.stack);
        if (refusal != DefibrillatorRules.Refusal.NONE) {
            tell(healer, "defib_" + refusal.name().toLowerCase(Locale.ROOT));
            return;
        }
        if (!healer.getAbilities().instabuild) {
            DefibrillatorItem.spendShock(t.stack);
        }
        healer.getCooldowns().addCooldown(t.stack.getItem(), MedicalConfig.defibCooldownSeconds() * 20);
        if (DownedService.revive(patient, DownedService.Revival.DEFIBRILLATOR, healer)) {
            MedicalSounds.shock(patient);
            healer.displayClientMessage(Component.translatable(KEY + "done_defib", patient.getDisplayName()), true);
        }
    }

    /**
     * La pile perd un exemplaire (ou un usage, pour un objet usable) et le soignant reçoit l'objet rendu après usage
     * (seringue vide, flacon : tâche 4), posé à ses pieds si son inventaire est plein ; rien en créatif.
     */
    private static void consume(ServerPlayer healer, Treatment t, CareItem care) {
        if (healer.getAbilities().instabuild) {
            return;
        }
        if (t.stack.isDamageableItem()) {
            t.stack.hurtAndBreak(1, healer, p -> p.broadcastBreakEvent(t.hand));
        } else {
            t.stack.shrink(1);
        }
        if (care.returns() != null) {
            Item back = ForgeRegistries.ITEMS.getValue(care.returns());
            if (back != null && back != Items.AIR) {
                healer.getInventory().placeItemBackInInventory(new ItemStack(back));
            }
        }
    }

    private static void interrupt(ServerPlayer healer, Treatment t) {
        RUNNING.remove(healer.getUUID());
        if (!t.revive) {
            send(healer, new CarePackets.Progress(t.patient, t.part, CarePackets.Status.INTERRUPTED,
                    Math.min(t.elapsed, t.total), t.total));
        }
        healer.displayClientMessage(Component.translatable(KEY + "interrupted"), true);
    }

    // --- Interruptions par événement ----------------------------------------------------------------------------

    /** Un coup reçu par un soignant ou un patient interrompt le soin. */
    public static void onLivingAttack(LivingAttackEvent event) {
        // La perte de sang n'est pas un coup : sans cette exception un blessé qui saigne ne pourrait jamais être soigné.
        if (event.isCanceled() || RUNNING.isEmpty() || !(event.getEntity() instanceof ServerPlayer hit)
                || event.getSource().is(BleedingService.WOUND_DAMAGE)) {
            return;
        }
        stopInvolving(hit);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            OPENINGS.remove(p.getUUID());
            LAST_CLICK.remove(p.getUUID());
            START.remove(p.getUUID());
            stopInvolving(p);
        }
    }

    /** Interrompt tout soin dont ce joueur est le soignant ou le patient. */
    public static void stopInvolving(ServerPlayer player) {
        UUID id = player.getUUID();
        for (UUID healerId : new ArrayList<>(RUNNING.keySet())) {
            Treatment t = RUNNING.get(healerId);
            if (healerId.equals(id) || t.patient.equals(id)) {
                ServerPlayer healer = player.server.getPlayerList().getPlayer(healerId);
                if (healer != null) {
                    interrupt(healer, t);
                } else {
                    RUNNING.remove(healerId);
                }
            }
        }
    }

    // --- Plafond des pansements de First Aid posés par leur propre écran --------------------------------------------

    /**
     * Tient le plafond des premiers secours sur les pansements de First Aid en cours : au plafond, le pansement s'arrête
     * (fait F5) ; une partie que le dernier soin a fait passer au-dessus y est ramenée, jamais sous la vie qu'elle avait
     * quand le pansement a été vu pour la première fois.
     */
    public static void enforceFirstAidCap(ServerPlayer player) {
        for (FirstAidBody.ActiveHealer h : FirstAidBody.healers(player)) {
            Optional<CareItem> item = CareItems.get(h.stack()).map(c -> c.forHands(doctorHands(player)));
            if (item.isEmpty() || item.get().level() != CareLevel.FIRST_AID) {
                continue;
            }
            PartState s = h.part();
            if (!dressing(player, s.part(), h, item.get())) {
                continue;
            }
            float start = HEALER_START.computeIfAbsent(h.handle(), k -> s.current());
            float ceiling = s.max() * item.get().capFraction();
            if (s.current() >= ceiling) {
                float allowed = Math.max(ceiling, start);
                if (s.current() > allowed) {
                    FirstAidBody.set(player, s.part(), allowed);
                }
                FirstAidBody.stopHealer(player, s.part());
            }
        }
    }

    /**
     * Un pansement posé par l'écran de First Aid : à sa pose il traite le saignement de la partie comme un soin ciblé.
     * Sur un saignement grave qu'il n'arrête pas, il est retiré (et l'objet rendu s'il venait d'être posé).
     *
     * @return faux si le pansement a été retiré
     */
    private static boolean dressing(ServerPlayer player, EnumPlayerPart part, FirstAidBody.ActiveHealer healer,
            CareItem item) {
        boolean fresh = !HEALER_START.containsKey(healer.handle());
        boolean doctor = RoleGate.canDoDoctorWork(player);
        item = item.forHands(doctor);
        BleedingRules.TreatResult treated = BleedingService.would(player, part, item, doctor);
        if (BleedingService.severeOpen(player, part) && treated != BleedingRules.TreatResult.STOPPED) {
            return refuseDressing(player, part, healer, fresh, "severe_bleeding");
        }
        if (treated != BleedingRules.TreatResult.STOPPED && treated != BleedingRules.TreatResult.SLOWED
                && InfectionService.infected(player, part)) {
            return refuseDressing(player, part, healer, fresh, "infected");
        }
        if (fresh) {
            boolean openWound = InfectionService.openWound(player, part);
            BleedingService.treat(player, part, item, doctor);
            if (openWound) {
                InfectionService.onTreatedOpenWound(player, player, part);
            }
        }
        return true;
    }

    /** Retire un pansement de First Aid qui ne peut rien : l'objet revient s'il venait d'être posé. Rend faux. */
    private static boolean refuseDressing(ServerPlayer player, EnumPlayerPart part, FirstAidBody.ActiveHealer healer,
            boolean fresh, String why) {
        FirstAidBody.stopHealer(player, part);
        if (fresh) {
            if (!player.getAbilities().instabuild) {
                player.getInventory().placeItemBackInInventory(new ItemStack(healer.stack().getItem()));
            }
            tell(player, why, BleedingService.at(part));
        }
        return false;
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Le soin en cours de ce soignant, s'il y en a un. */
    public static Optional<View> running(UUID healer) {
        Treatment t = RUNNING.get(healer);
        return t == null ? Optional.empty() : Optional.of(new View(t.patient, t.part, t.elapsed, t.total));
    }

    /** Oublie tout (essais). */
    public static void clear() {
        OPENINGS.clear();
        LAST_CLICK.clear();
        RUNNING.clear();
        START.clear();
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    /**
     * Ce soignant agit-il en médecin ? Rôle de médecin ou équipe, jamais un faux joueur : ses gestes ne sont pas
     * plafonnés par les premiers secours (le plafond tient pour les citoyens, {@link CareRules#capFor}).
     */
    static boolean doctorHands(ServerPlayer healer) {
        return !(healer instanceof FakePlayer) && RoleGate.canDoDoctorWork(healer);
    }

    /** Pourquoi ce patient n'est pas à portée de soin, ou nul. Sur soi : toujours à portée. */
    @Nullable
    private static String reachRefusal(ServerPlayer healer, ServerPlayer patient) {
        if (healer == patient) {
            return null;
        }
        if (patient.level() != healer.level() || healer.distanceToSqr(patient) > REACH * REACH) {
            return "too_far";
        }
        if (!healer.hasLineOfSight(patient)) {
            return "not_visible";
        }
        return null;
    }

    static Component partName(EnumPlayerPart part) {
        return Component.translatable("oneforallsurvival.care.part." + part.name().toLowerCase(Locale.ROOT));
    }

    private static void actionBar(ServerPlayer healer, Treatment t) {
        int percent = t.total == 0 ? 100 : Math.min(100, t.elapsed * 100 / t.total);
        if (t.revive) {
            healer.displayClientMessage(Component.translatable(KEY + (t.defib ? "progress_defib" : "progress_revive"),
                    percent), true);
            return;
        }
        healer.displayClientMessage(t.whole ? Component.translatable(KEY + "progress_whole", percent)
                : Component.translatable(KEY + "progress", partName(t.part), percent), true);
    }

    private static void tell(ServerPlayer player, String what, Object... args) {
        player.sendSystemMessage(Component.translatable(KEY + what, args));
    }

    private static void send(ServerPlayer player, Object packet) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
