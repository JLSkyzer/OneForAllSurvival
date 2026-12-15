package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.machine.MachineEnergyStorage;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alarm.AlarmTransmitterBlockEntity;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.alert.AlertKind;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.recorder.PassageRecorderBlock;
import dev.oneforallsurvival.police.recorder.PassageRecorderBlockEntity;
import dev.oneforallsurvival.police.recorder.RecorderLog.Entry;
import dev.oneforallsurvival.police.recorder.RecorderLog.Kind;
import dev.oneforallsurvival.police.recorder.RecorderOpenPacket;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import dev.oneforallsurvival.police.recorder.RecorderService;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'enregistreur de passage (cahier du policier, feature 66 ; lot P5, tâches 5 et 6) : il note qui entre dans sa zone, avec
 * l'heure, « Inconnu masqué » sous une cagoule ou une citrouille, laisse un trou visible après une coupure, n'écrit rien
 * sans courant, émet une impulsion de redstone qui déclenche un transmetteur relié, et n'ouvre sa lecture qu'au
 * propriétaire, aux policiers et à l'équipe. L'horloge du serveur est pilotée ({@link EconomyClock#setClock}) : on ne
 * attend pas dix vraies secondes. Un lot par essai (horloge et alertes sont globales).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EnregistreurGameTests {

    private static final String LOT = "police_enregistreur";
    private static final BlockPos ENREG = new BlockPos(3, 1, 3);
    private static final String POLICE = RoleBook.POLICE_ROLE_ID;

    private EnregistreurGameTests() {}

    @AfterBatch(batch = LOT + "_a")
    public static void apresA(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_b")
    public static void apresB(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_c")
    public static void apresC(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_d")
    public static void apresD(ServerLevel level) {
        nettoyer(level);
    }

    private static void nettoyer(ServerLevel level) {
        EconomyClock.reset();
        RoleAlerts.clear();
        SoinsGameTests.apres(level);
    }

    private static PassageRecorderBlockEntity poser(GameTestHelper helper, BlockPos pos, ServerPlayer proprietaire) {
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, PoliceRegistry.PASSAGE_RECORDER.get().defaultBlockState());
        helper.assertTrue(helper.getBlockEntity(pos) instanceof PassageRecorderBlockEntity, "pas d'enregistreur");
        PassageRecorderBlockEntity be = (PassageRecorderBlockEntity) helper.getBlockEntity(pos);
        if (proprietaire != null) {
            be.setOwner(proprietaire.getUUID(), proprietaire.getGameProfile().getName());
        }
        be.setZone(new Zone(5, 3, 5));
        return be;
    }

    private static void alimenter(PassageRecorderBlockEntity be) {
        ((MachineEnergyStorage) be.energy()).setStored(AlertConfig.recorderCapacity());
    }

    private static void entrer(GameTestHelper helper, ServerPlayer p) {
        var c = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 1.0, 3.5));
        p.teleportTo(c.x, c.y, c.z);
    }

    private static void sortir(GameTestHelper helper, ServerPlayer p) {
        var c = helper.absoluteVec(new net.minecraft.world.phys.Vec3(11.5, 1.0, 11.5));
        p.teleportTo(c.x, c.y, c.z);
    }

    // --- Lot A : ce qu'il note -------------------------------------------------------------------------------------

    /** Une entrée par passage ; cagoule et citrouille : « inconnu masqué » sans nom ; le nom du Tab sinon. */
    @GameTest(template = "p5:test/plancher", batch = LOT + "_a", timeoutTicks = 400)
    public static void ilNoteQuiEntreEtGardeLesMasquesAnonymes(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer clair = SerrureGameTests.citoyen(s, "en_clair", 11.5, 11.5).joueur();
        ServerPlayer cagoule = SerrureGameTests.citoyen(s, "en_cagoule", 11.5, 12.5).joueur();
        ServerPlayer citrouille = SerrureGameTests.citoyen(s, "en_citrouille", 12.5, 11.5).joueur();
        cagoule.setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
        citrouille.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        PassageRecorderBlockEntity be = poser(helper, ENREG, null);
        helper.startSequence()
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.RUNNING, "il tourne : " + be.state());
                    entrer(helper, clair);
                    entrer(helper, cagoule);
                    entrer(helper, citrouille);
                })
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> {
                    List<Entry> lignes = be.log().entries();
                    helper.assertTrue(lignes.size() == 3, "trois entrées : " + lignes);
                    long clairs = lignes.stream().filter(e -> !e.masked() && e.name().equals("en_clair")).count();
                    long masques = lignes.stream().filter(e -> e.masked() && e.name().isEmpty()).count();
                    helper.assertTrue(clairs == 1 && masques == 2, "un nom, deux masqués sans nom : " + lignes);
                    helper.assertTrue(lignes.stream().noneMatch(e -> e.toString().contains("en_c")),
                            "aucun nom dans le texte d'un masqué");
                    sortir(helper, clair);
                })
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> {
                    entrer(helper, clair);
                })
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> helper.assertTrue(be.log().entries().size() == 4,
                        "un nouveau passage est une nouvelle ligne : " + be.log().entries().size()))
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot B : coupure, trou, silence ----------------------------------------------------------------------------

    /** Sans courant il n'écrit rien ; la coupure laisse un trou « aucun relevé de… à… », et le passant n'y est pas nommé. */
    @GameTest(template = "p5:test/plancher", batch = LOT + "_b", timeoutTicks = 500)
    public static void laCoupureLaisseUnTrouEtPersonneDedans(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer voleur = SerrureGameTests.citoyen(s, "en_voleur", 11.5, 11.5).joueur();
        PassageRecorderBlockEntity be = poser(helper, ENREG, null);
        AtomicLong horloge = new AtomicLong(1_000_000L);
        EconomyClock.setClock(horloge::get);
        helper.startSequence()
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> helper.assertTrue(be.state() == MachineState.RUNNING && be.log().armed(),
                        "il a tourné : " + be.state()))
                // coupure : plus de courant, la réserve se vide ; trente secondes plus tard le voleur entre
                .thenExecuteFor(25, () -> horloge.addAndGet(100))
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.NO_POWER, "coupé : " + be.state());
                    horloge.addAndGet(30_000);
                    entrer(helper, voleur);
                })
                .thenExecuteFor(12, () -> horloge.addAndGet(100))
                .thenExecute(() -> {
                    helper.assertTrue(be.log().entries().isEmpty(), "sans courant, rien n'est noté : " + be.log().entries());
                    horloge.addAndGet(5_000);
                })
                // le courant revient alors que le voleur est déjà dedans
                .thenExecuteFor(12, () -> alimenter(be))
                .thenExecute(() -> {
                    List<Entry> lignes = be.log().entries();
                    helper.assertTrue(lignes.size() == 1 && lignes.get(0).kind() == Kind.GAP,
                            "un trou, aucune entrée : " + lignes);
                    helper.assertTrue(lignes.get(0).to() - lignes.get(0).from() >= 30_000, "le trou dure : " + lignes.get(0));
                    helper.assertTrue(!lignes.get(0).toString().contains("en_voleur"), "personne n'est nommé dans le trou");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot C : qui lit -------------------------------------------------------------------------------------------

    /** Le propriétaire et le policier lisent, un habitant non ; la lecture d'un policier est au journal, celle du propriétaire non. */
    @GameTest(template = "p5:test/plancher", batch = LOT + "_c", timeoutTicks = 300)
    public static void seulsLeProprietaireEtLesPoliciersLisent(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest proprio = SerrureGameTests.citoyen(s, "en_proprio", 4.5, 4.5);
        JoueurDeTest police = MenottesGameTests.joueur(s, "en_police", POLICE, 5.5, 5.5);
        JoueurDeTest passant = SerrureGameTests.citoyen(s, "en_passant", 6.5, 6.5);
        PassageRecorderBlockEntity be = poser(helper, ENREG, proprio.joueur());
        BlockPos pos = helper.absolutePos(ENREG);
        helper.startSequence()
                .thenExecuteFor(6, () -> alimenter(be))
                .thenExecute(() -> {
                    for (JoueurDeTest j : List.of(proprio, police, passant)) {
                        j.lecturesRecues();
                    }
                    helper.assertTrue(RecorderService.open(proprio.joueur(), pos), "le propriétaire lit");
                    helper.assertTrue(RecorderService.open(police.joueur(), pos), "le policier lit");
                    helper.assertTrue(!RecorderService.open(passant.joueur(), pos), "l'habitant ne lit pas");
                    List<RecorderOpenPacket> p = proprio.lecturesRecues();
                    helper.assertTrue(p.size() == 1 && p.get(0).canConfigure(), "le propriétaire peut régler : " + p);
                    List<RecorderOpenPacket> q = police.lecturesRecues();
                    helper.assertTrue(q.size() == 1 && !q.get(0).canConfigure(), "le policier lit sans régler : " + q);
                    helper.assertTrue(passant.lecturesRecues().isEmpty(), "rien pour l'habitant");
                    long lectures = PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                            .filter(e -> e.action() == PoliceAction.RECORDER_READ).count();
                    helper.assertTrue(lectures == 1, "seule la lecture du policier est au journal : " + lectures);
                    // régler : le propriétaire, oui (borné), le policier, non
                    helper.assertTrue(RecorderService.set(proprio.joueur(), pos, new Zone(99, 99, 99)), "le propriétaire règle");
                    helper.assertTrue(be.zone().equals(new Zone(AlertConfig.recorderMaxX(), AlertConfig.recorderMaxY(),
                            AlertConfig.recorderMaxZ())), "zone bornée : " + be.zone());
                    helper.assertTrue(!RecorderService.set(police.joueur(), pos, new Zone(1, 1, 1)), "le policier ne règle pas");
                    helper.assertTrue(!RecorderService.set(passant.joueur(), pos, new Zone(1, 1, 1)), "l'habitant non plus");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot D : l'impulsion et l'alarme reliée ---------------------------------------------------------------------

    /** Une entrée émet une impulsion de redstone ; un transmetteur sous courant à côté alerte les policiers. */
    @GameTest(template = "p5:test/plancher", batch = LOT + "_d", timeoutTicks = 400)
    public static void uneEntreeDeclencheLeTransmetteurRelie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MenottesGameTests.joueur(s, "en_dpol", POLICE, 8.5, 8.5);
        ServerPlayer intrus = SerrureGameTests.citoyen(s, "en_intrus", 11.5, 11.5).joueur();
        PassageRecorderBlockEntity be = poser(helper, ENREG, null);
        BlockPos voisin = ENREG.east();
        helper.setBlock(voisin.below(), Blocks.STONE);
        helper.setBlock(voisin, PoliceRegistry.ALARM_TRANSMITTER.get().defaultBlockState());
        AlarmTransmitterBlockEntity alarme = (AlarmTransmitterBlockEntity) helper.getBlockEntity(voisin);
        alarme.setLabel("Entrepôt");
        helper.startSequence()
                .thenExecuteFor(12, () -> {
                    alimenter(be);
                    ((MachineEnergyStorage) alarme.energy()).setStored(AlertConfig.alarmCapacity());
                })
                .thenExecute(() -> {
                    helper.assertTrue(RoleAlerts.open(POLICE).isEmpty(), "rien avant l'entrée");
                    entrer(helper, intrus);
                })
                .thenExecuteFor(10, () -> {
                    alimenter(be);
                    ((MachineEnergyStorage) alarme.energy()).setStored(AlertConfig.alarmCapacity());
                })
                .thenExecute(() -> {
                    helper.assertTrue(be.log().entries().size() == 1, "l'entrée est notée");
                    helper.assertTrue(helper.getBlockState(ENREG).getValue(PassageRecorderBlock.POWERED),
                            "l'impulsion est en cours");
                    helper.assertTrue(RoleAlerts.open(POLICE).stream().anyMatch(a -> a.kind() == AlertKind.ALARM
                            && "Entrepôt".equals(a.label())), "le transmetteur relié alerte : " + RoleAlerts.open());
                })
                .thenExecuteFor(30, () -> alimenter(be))
                .thenExecute(() -> helper.assertTrue(!helper.getBlockState(ENREG).getValue(PassageRecorderBlock.POWERED),
                        "l'impulsion est finie"))
                .thenExecute(s::ranger)
                .thenSucceed();
    }
}
