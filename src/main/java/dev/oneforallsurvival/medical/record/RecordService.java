package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.CareGate;
import dev.oneforallsurvival.medical.NatureService;
import dev.oneforallsurvival.medical.DoctorAlerts;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Le dossier médical entre les mains du médecin (lot M3, tâche 7 ; cahier, 49). Un objet du tag
 * {@code oneforallsurvival:record_tools} (le porte-bloc et le dossier d'Hospitals, qui n'ont aucun geste à eux) ouvre, en
 * clic droit, le dossier d'un joueur à 3 blocs et en vue, ou le sien dans le vide. Le médecin (ou l'équipe, niveau 2) le
 * lit page par page, y écrit une note et en remet une copie au patient.
 *
 * <p>Le serveur revérifie tout à chaque geste : rôle (jamais un faux joueur), joueur debout, dossier réellement ouvert
 * par ce médecin, patient présent, à 3 blocs et en vue, objet encore en main. Personne d'autre ne reçoit de paquet.
 */
public final class RecordService {

    public static final TagKey<Item> TOOLS =
            TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, "record_tools"));

    static final String KEY = "message.oneforallsurvival.record.";
    /** Portée, des yeux du médecin à la boîte du patient (celle du stéthoscope). */
    static final double REACH = 3.0;
    /** Un même clic arrive parfois en deux paquets. */
    static final long OPEN_GAP = 6;
    /** Une note par seconde au plus : un client modifié ne chasse pas les anciennes lignes à coups de notes. */
    static final long NOTE_GAP = 20;
    /** Une copie par patient et par 30 secondes. */
    static final long COPY_GAP = 600;

    /** Le patient du dossier que chaque médecin a ouvert en dernier. */
    private static final Map<UUID, UUID> OPENED = new HashMap<>();
    private static final Map<UUID, Long> LAST_OPEN = new HashMap<>();
    private static final Map<UUID, Long> LAST_NOTE = new HashMap<>();
    /** Par patient. */
    private static final Map<UUID, Long> LAST_COPY = new HashMap<>();
    /** Par patient : un constat toutes les 30 secondes. */
    private static final Map<UUID, Long> LAST_REPORT = new HashMap<>();

    private RecordService() {}

    // --- Les gestes avec l'objet -------------------------------------------------------------------------------------

    /** Clic droit sur un joueur avec le porte-bloc ou le dossier. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player) || !event.getItemStack().is(TOOLS)) {
            return;
        }
        if (event.getLevel().isClientSide()) {
            // Le paquet part quand même ; ici le geste s'arrête, sans second paquet d'usage de l'objet.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer doctor && event.getTarget() instanceof ServerPlayer patient) {
            event.setCanceled(true);
            event.setCancellationResult(open(doctor, patient) ? InteractionResult.CONSUME : InteractionResult.FAIL);
        }
    }

    /** Clic droit dans le vide : son propre dossier (ou le joueur visé, si le clic sur lui a pris ce chemin). */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer doctor)
                || !event.getItemStack().is(TOOLS)) {
            return;
        }
        Entity looked = doctor.isSpectator() ? null : CareGate.lookedAt(doctor, REACH);
        ServerPlayer patient = looked instanceof ServerPlayer other ? other : doctor;
        event.setCanceled(true);
        event.setCancellationResult(open(doctor, patient) ? InteractionResult.CONSUME : InteractionResult.FAIL);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        OPENED.remove(id);
        LAST_OPEN.remove(id);
        LAST_NOTE.remove(id);
    }

    /** Vrai si le dossier de {@code patient} s'ouvre (ou si le geste répète un même clic). */
    static boolean open(ServerPlayer doctor, ServerPlayer patient) {
        if (doctor instanceof FakePlayer || patient instanceof FakePlayer || DownedService.isDowned(doctor)) {
            return false;
        }
        long now = doctor.server.overworld().getGameTime();
        if (RecordRules.tooSoon(LAST_OPEN.get(doctor.getUUID()), now, OPEN_GAP)) {
            return doctor.getUUID().equals(patient.getUUID())
                    || patient.getUUID().equals(OPENED.get(doctor.getUUID()));
        }
        LAST_OPEN.put(doctor.getUUID(), now);
        String refusal = RoleGate.canDoDoctorWork(doctor) ? reach(doctor, patient) : "doctor_only";
        if (refusal != null) {
            doctor.displayClientMessage(Component.translatable(KEY + refusal), true);
            return false;
        }
        OPENED.put(doctor.getUUID(), patient.getUUID());
        send(doctor, patient, 0, false);
        return true;
    }

    // --- Les gestes de l'écran (paquets du client, jamais cru) -------------------------------------------------------

    public static void addNote(ServerPlayer doctor, UUID patientId, String text) {
        ServerPlayer patient = opened(doctor, patientId);
        if (patient == null) {
            return;
        }
        long now = doctor.server.overworld().getGameTime();
        if (text.length() > MedicalConfig.recordNoteMax()) {
            notice(doctor, patientId, "note_too_long");
        } else if (RecordRules.tooSoon(LAST_NOTE.get(doctor.getUUID()), now, NOTE_GAP)) {
            notice(doctor, patientId, "too_fast");
        } else {
            MedicalRecords records = MedicalRecords.get(doctor.server);
            records.remember(patientId, patient.getGameProfile().getName());
            if (!records.addNote(patientId, doctor, text)) {
                notice(doctor, patientId, "note_empty");
                return;
            }
            LAST_NOTE.put(doctor.getUUID(), now);
            send(doctor, patient, 0, true);
            notice(doctor, patientId, "note_added");
        }
    }

    public static void giveCopy(ServerPlayer doctor, UUID patientId) {
        ServerPlayer patient = opened(doctor, patientId);
        if (patient == null) {
            return;
        }
        List<RecordLine> all = MedicalRecords.get(doctor.server).lines(patientId);
        long now = doctor.server.overworld().getGameTime();
        if (all.isEmpty()) {
            notice(doctor, patientId, "copy_empty");
            return;
        }
        if (RecordRules.tooSoon(LAST_COPY.get(patientId), now, COPY_GAP)) {
            notice(doctor, patientId, "copy_wait");
            return;
        }
        LAST_COPY.put(patientId, now);
        List<RecordLine> last = all.subList(Math.max(0, all.size() - MedicalConfig.recordCopyLines()), all.size())
                .stream().map(RecordPackets::bounded).toList();
        RecordText.Stamp stamp = RecordText.Stamp.now(doctor.server);
        // Un visage caché ne se nomme pas sur un papier que n'importe qui lira, même quand l'équipe le remet.
        String patientName = NameVisibility.hidesName(patient) ? "" : DoctorAlerts.nameSeenBy(doctor, patient);
        ItemStack copy = new ItemStack(MedicalRegistry.MEDICAL_COPY.get());
        MedicalCopyItem.write(copy, new RecordSnapshot(patientName, RecordText.Author.of(doctor).name(),
                stamp.dayTime(), stamp.epochMillis(), last));
        hand(patient, copy);
        notice(doctor, patientId, "copy_given");
        if (patient != doctor) {
            patient.displayClientMessage(Component.translatable(KEY + "copy_received"), false);
        }
    }

    /**
     * Le constat d'agression (lot P4, feature 57), à la réquisition du policier : le médecin qui a ouvert le dossier d'un
     * patient en établit un, d'après la dernière mise à terre de ce patient. Il reçoit un papier (nature, objet, lieu,
     * date ; « mis à terre » et, s'il y a eu acharnement, « achevé à terre ») et les mêmes lignes s'inscrivent au dossier.
     * <b>L'agresseur n'y figure jamais</b> : seul le registre caché le garde, lu par l'équipe seule.
     */
    public static void giveReport(ServerPlayer doctor, UUID patientId) {
        ServerPlayer patient = opened(doctor, patientId);
        if (patient == null) {
            return;
        }
        MinecraftServer server = doctor.server;
        long now = server.overworld().getGameTime();
        if (RecordRules.tooSoon(LAST_REPORT.get(patientId), now, COPY_GAP)) {
            notice(doctor, patientId, "report_wait");
            return;
        }
        List<AssaultTraces.Trace> episode =
                AssaultReports.latestEpisode(AssaultTraces.get(server).of(patientId));
        if (episode.isEmpty()) {
            notice(doctor, patientId, "report_none");
            return;
        }
        LAST_REPORT.put(patientId, now);
        RecordText.Stamp stamp = RecordText.Stamp.now(server);
        RecordText.Author author = RecordText.Author.of(doctor);
        List<RecordLine> lines = AssaultReports.lines(episode,
                t -> NatureService.of(server.registryAccess(), t.damageType(), t.item()), stamp, author.id(),
                author.name());
        MedicalRecords records = MedicalRecords.get(server);
        records.remember(patientId, patient.getGameProfile().getName());
        List<RecordLine> known = records.lines(patientId);
        for (RecordLine line : lines) {
            // Le même constat redemandé n'ajoute rien au dossier : les mêmes faits, les mêmes lignes.
            if (known.stream().noneMatch(k -> k.kind() == RecordKind.ASSAULT && k.textKey().equals(line.textKey())
                    && k.args().equals(line.args()))) {
                records.append(patientId, line);
            }
        }
        String patientName = NameVisibility.hidesName(patient) ? "" : DoctorAlerts.nameSeenBy(doctor, patient);
        ItemStack report = new ItemStack(MedicalRegistry.ASSAULT_REPORT.get());
        AssaultReportItem.write(report, new RecordSnapshot(patientName, author.name(), stamp.dayTime(),
                stamp.epochMillis(), lines.stream().map(RecordPackets::bounded).toList()));
        hand(doctor, report);
        send(doctor, patient, 0, true);
        notice(doctor, patientId, "report_given");
    }

    public static void page(ServerPlayer doctor, UUID patientId, int page) {
        ServerPlayer patient = opened(doctor, patientId);
        if (patient != null) {
            send(doctor, patient, page, true);
        }
    }

    // --- Le contrôle commun ------------------------------------------------------------------------------------------

    /**
     * Le patient du dossier que ce médecin a ouvert, s'il a toujours le droit d'y toucher ; sinon nul. Sans droit ni
     * dossier ouvert, rien n'est répondu ; au-delà de la portée ou l'objet rangé, un avis.
     */
    @Nullable
    private static ServerPlayer opened(ServerPlayer doctor, UUID patientId) {
        if (doctor instanceof FakePlayer || DownedService.isDowned(doctor) || !RoleGate.canDoDoctorWork(doctor)
                || !patientId.equals(OPENED.get(doctor.getUUID()))) {
            return null;
        }
        ServerPlayer patient = doctor.server.getPlayerList().getPlayer(patientId);
        String refusal;
        if (patient == null) {
            refusal = "gone";
        } else if (!doctor.getItemInHand(InteractionHand.MAIN_HAND).is(TOOLS)
                && !doctor.getItemInHand(InteractionHand.OFF_HAND).is(TOOLS)) {
            refusal = "no_tool";
        } else {
            refusal = reach(doctor, patient);
        }
        if (refusal != null) {
            notice(doctor, patientId, refusal);
            return null;
        }
        return patient;
    }

    /** « too_far » ou « not_visible », ou rien : son propre dossier se lit de partout. */
    @Nullable
    private static String reach(ServerPlayer doctor, ServerPlayer patient) {
        if (doctor.getUUID().equals(patient.getUUID())) {
            return null;
        }
        if (patient.level() != doctor.level()) {
            return "too_far";
        }
        Vec3 eye = doctor.getEyePosition();
        if (patient.getBoundingBox().distanceToSqr(eye) > REACH * REACH) {
            return "too_far";
        }
        return doctor.hasLineOfSight(patient) ? null : "not_visible";
    }

    // --- Envois ------------------------------------------------------------------------------------------------------

    private static void send(ServerPlayer doctor, ServerPlayer patient, int asked, boolean refresh) {
        List<RecordLine> newestFirst =
                new ArrayList<>(MedicalRecords.get(doctor.server).lines(patient.getUUID()));
        Collections.reverse(newestFirst);
        int pages = Math.max(1, (newestFirst.size() + RecordPackets.PAGE - 1) / RecordPackets.PAGE);
        int page = Math.max(0, Math.min(asked, pages - 1));
        int from = page * RecordPackets.PAGE;
        List<RecordLine> shown =
                newestFirst.subList(from, Math.min(newestFirst.size(), from + RecordPackets.PAGE));
        boolean self = doctor.getUUID().equals(patient.getUUID());
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> doctor),
                new RecordPackets.Open(patient.getUUID(), self ? "" : DoctorAlerts.nameSeenBy(doctor, patient), self,
                        newestFirst.size(), page, pages, MedicalConfig.recordNoteMax(), refresh, shown));
    }

    private static void notice(ServerPlayer doctor, UUID patient, String key) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> doctor),
                new RecordPackets.Notice(patient, KEY + key));
    }

    /** La copie dans le sac, ou aux pieds du patient et pour lui seul : jamais détruite (créatif compris). */
    private static void hand(ServerPlayer patient, ItemStack copy) {
        if (patient.getInventory().getFreeSlot() >= 0) {
            patient.getInventory().add(copy);
            patient.inventoryMenu.broadcastChanges();
            return;
        }
        // Posée à la main, sans passer par « jeter » : rien ne l'annule ni ne la perd (joueur à terre ou menotté).
        ItemEntity dropped = new ItemEntity(patient.level(), patient.getX(), patient.getY() + 0.2, patient.getZ(), copy);
        dropped.setNoPickUpDelay();
        dropped.setTarget(patient.getUUID());
        patient.level().addFreshEntity(dropped);
    }

    /** Pour les essais : les délais de ce joueur (médecin ou patient) sont oubliés. */
    public static void forgetDelays(UUID player) {
        LAST_OPEN.remove(player);
        LAST_NOTE.remove(player);
        LAST_COPY.remove(player);
        LAST_REPORT.remove(player);
    }
}
