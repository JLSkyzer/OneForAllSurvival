package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.record.MedicalCopyItem;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.medical.record.RecordPackets;
import dev.oneforallsurvival.medical.record.RecordService;
import dev.oneforallsurvival.medical.record.RecordSnapshot;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le dossier médical entre les mains du médecin (lot M3, tâche 7 ; cahier, 49) : l'ouvrir avec le porte-bloc ou le dossier
 * (sur un patient à 3 blocs et en vue, ou sur soi dans le vide), y écrire une note, en remettre une copie. Personne
 * d'autre ne reçoit rien : les paquets sont lus dans les octets envoyés à chaque joueur d'essai. L'objet est
 * {@code oneforallsurvival:test_record_tool} (même tag que ceux d'Hospitals).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class DossierUsageGameTests {

    private static final String LOT = "dossier_usage";
    private static final String LOT_B = "dossier_usage_copie";
    private static final ResourceLocation OUTIL = new ResourceLocation("oneforallsurvival", "test_record_tool");
    private static final String KEY = "message.oneforallsurvival.record.";

    private DossierUsageGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_B)
    public static void apresCopie(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static ItemStack outil() {
        return SoinsReservesGameTests.pile(OUTIL, 1);
    }

    private static JoueurDeTest avec(SoinsGameTests.Scene s, String nom, String role, double x, double z) {
        JoueurDeTest j = s.joueur(nom, role, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, outil());
        return j;
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z) {
        return avec(s, nom, RoleBook.DOCTOR_ROLE_ID, x, z);
    }

    private static MedicalRecords dossiers(GameTestHelper helper) {
        return MedicalRecords.get(helper.getLevel().getServer());
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    /** Des lignes anciennes au dossier de ce patient : la i-ième à l'instant i. */
    private static void remplir(JoueurDeTest patient, int n) {
        for (int i = 1; i <= n; i++) {
            MedicalRecords.write(patient.joueur(), RecordText.downed(new RecordText.Stamp(i, i, i)));
        }
    }

    private static InteractionResult ouvrir(JoueurDeTest soignant, ServerPlayer patient) {
        RecordService.forgetDelays(soignant.uuid());
        SoinsReservesGameTests.regarder(soignant.joueur(), patient);
        return soignant.joueur().interactOn(patient, InteractionHand.MAIN_HAND);
    }

    /** Ouvre, vérifie qu'une page est partie, et oublie ce qui a été lu. */
    private static void ouvert(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient) {
        soignant.dossiersRecus();
        ouvrir(soignant, patient.joueur());
        helper.assertTrue(soignant.dossiersRecus().size() == 1, "dossier ouvert");
        soignant.messagesRecus();
    }

    private static void noter(JoueurDeTest j, UUID patient, String texte) {
        RecordService.forgetDelays(j.uuid());
        j.envoyer(new RecordPackets.AddNote(patient, texte));
    }

    private static List<RecordLine> dossier(GameTestHelper helper, JoueurDeTest j) {
        return dossiers(helper).lines(j.uuid());
    }

    private static ItemStack copie(JoueurDeTest j) {
        for (ItemStack s : j.joueur().getInventory().items) {
            if (s.is(MedicalRegistry.MEDICAL_COPY.get())) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void rienRecu(GameTestHelper helper, JoueurDeTest j, String qui) {
        helper.assertTrue(j.dossiersRecus().isEmpty(), qui + " ne reçoit aucune page de dossier");
        helper.assertTrue(j.avisDossierRecus().isEmpty(), qui + " ne reçoit aucun avis de dossier");
    }

    // --- Ouvrir ----------------------------------------------------------------------------------------------------

    /** Clic droit sur le patient : le médecin reçoit sa page, la plus récente d'abord ; le patient ne reçoit rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinOuvreLeDossierDUnPatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m1", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p1", 4.5, 3.5);
            remplir(patient, 3);
            medecin.dossiersRecus();
            patient.dossiersRecus();
            InteractionResult r = ouvrir(medecin, patient.joueur());
            List<RecordPackets.Open> recus = medecin.dossiersRecus();
            helper.assertTrue(r == InteractionResult.CONSUME && recus.size() == 1, "une page : " + r + " " + recus);
            RecordPackets.Open o = recus.get(0);
            helper.assertTrue(o.patient().equals(patient.uuid()) && !o.self() && !o.refresh()
                    && o.name().contains(nom(patient)), "le patient : " + o.name());
            helper.assertTrue(o.total() == 3 && o.pages() == 1 && o.page() == 0 && o.noteMax() == 200, "comptes : " + o);
            helper.assertTrue(o.lines().stream().map(RecordLine::gameTime).toList().equals(List.of(3L, 2L, 1L)),
                    "la plus récente d'abord : " + o.lines());
            rienRecu(helper, patient, "le patient");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Dans le vide, le médecin ouvre le sien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinOuvreLeSien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m2", 2.5, 3.5);
            medecin.dossiersRecus();
            RecordService.forgetDelays(medecin.uuid());
            InteractionResult r = SoinsReservesGameTests.utiliser(medecin.joueur());
            List<RecordPackets.Open> recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).self() && recus.get(0).patient().equals(medecin.uuid())
                    && recus.get(0).name().isEmpty() && recus.get(0).total() == 0, "le sien, vide : " + r + " " + recus);
            noter(medecin, medecin.uuid(), "pour moi");
            helper.assertTrue(dossier(helper, medecin).size() == 1, "il s'écrit une note");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Citoyen, policier, ingénieur : un message, aucune page, sur autrui comme dans le vide ; paquets forgés sans effet. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p3", 4.5, 3.5);
            remplir(patient, 2);
            patient.dossiersRecus();
            for (String role : List.of(RoleBook.DEFAULT_ROLE_ID, RoleBook.POLICE_ROLE_ID, RoleBook.ENGINEER_ROLE_ID)) {
                JoueurDeTest j = avec(s, "du_c3", role, 2.5, 3.5);
                j.messagesRecus();
                InteractionResult sur = ouvrir(j, patient.joueur());
                helper.assertTrue(sur == InteractionResult.FAIL && j.messagesRecus().contains(KEY + "doctor_only"),
                        role + " sur autrui : refusé avec un message (" + sur + ")");
                RecordService.forgetDelays(j.uuid());
                SoinsReservesGameTests.utiliser(j.joueur());
                helper.assertTrue(j.messagesRecus().contains(KEY + "doctor_only"), role + " dans le vide : refusé");
                rienRecu(helper, j, role);
                noter(j, patient.uuid(), "forgée");
                j.envoyer(new RecordPackets.AskPage(patient.uuid(), 0));
                j.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
                rienRecu(helper, j, role + " (paquets forgés)");
                j.quitter();
            }
            helper.assertTrue(dossier(helper, patient).size() == 2, "rien d'écrit : " + dossier(helper, patient));
            helper.assertTrue(copie(patient).isEmpty(), "aucune copie");
            rienRecu(helper, patient, "le patient");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Le patient ne voit pas son dossier : ni page quand on l'ouvre, ni en la demandant lui-même. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePatientNeVoitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m4", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p4", 4.5, 3.5);
            patient.dossiersRecus();
            ouvert(helper, medecin, patient);
            noter(medecin, patient.uuid(), "secret");
            medecin.envoyer(new RecordPackets.AskPage(patient.uuid(), 0));
            patient.envoyer(new RecordPackets.AskPage(patient.uuid(), 0));
            patient.envoyer(new RecordPackets.AddNote(patient.uuid(), "à moi"));
            rienRecu(helper, patient, "le patient");
            helper.assertTrue(dossier(helper, patient).size() == 1, "une seule note : celle du médecin");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Trop loin ou derrière un mur : refusé à l'ouverture, et à chaque geste d'un écran resté ouvert. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPatientHorsDePorteeOuDerriereUnMur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m5", 1.5, 3.5);
            JoueurDeTest loin = BlesseGameTests.joueur(s, "du_l5", 6.5, 3.5);
            JoueurDeTest derriere = BlesseGameTests.joueur(s, "du_w5", 3.6, 5.5);
            for (int y = 1; y <= 3; y++) {
                for (int z = 4; z <= 6; z++) {
                    helper.setBlock(new BlockPos(2, y, z), Blocks.STONE);
                }
            }
            medecin.dossiersRecus();
            medecin.messagesRecus();
            helper.assertTrue(ouvrir(medecin, loin.joueur()) == InteractionResult.FAIL
                    && medecin.messagesRecus().contains(KEY + "too_far"), "à 5 blocs : refusé");
            helper.assertTrue(ouvrir(medecin, derriere.joueur()) == InteractionResult.FAIL
                    && medecin.messagesRecus().contains(KEY + "not_visible"), "derrière un mur : refusé");
            rienRecu(helper, medecin, "le médecin");
            // Ouvert de près, puis le patient s'éloigne.
            Vec3 pres = helper.absoluteVec(new Vec3(3.5, 1, 3.5));
            Vec3 aLEcart = helper.absoluteVec(new Vec3(6.5, 1, 3.5));
            loin.joueur().setPos(pres);
            ouvert(helper, medecin, loin);
            loin.joueur().setPos(aLEcart);
            noter(medecin, loin.uuid(), "trop tard");
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "too_far"), "avis « trop loin »");
            medecin.envoyer(new RecordPackets.AskPage(loin.uuid(), 0));
            medecin.envoyer(new RecordPackets.GiveCopy(loin.uuid()));
            helper.assertTrue(medecin.dossiersRecus().isEmpty(), "aucune page de loin");
            helper.assertTrue(dossier(helper, loin).isEmpty() && copie(loin).isEmpty(), "rien d'écrit ni remis");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- Écrire ----------------------------------------------------------------------------------------------------

    /** La note part du client, s'écrit au nom du médecin, sans codes de format ; l'écran reçoit la page à jour. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneNoteSAjoute(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m6", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p6", 4.5, 3.5);
            ouvert(helper, medecin, patient);
            medecin.avisDossierRecus();
            noter(medecin, patient.uuid(), "§cAllergie\nmorphine");
            List<RecordPackets.Open> recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).refresh() && recus.get(0).total() == 1
                    && recus.get(0).lines().get(0).args().equals(List.of("Allergie morphine")), "page à jour : " + recus);
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "note_added"), "avis « note ajoutée »");
            noter(medecin, patient.uuid(), "a".repeat(200));
            // Un second envoi dans la même seconde est refusé : le dossier ne se vide pas à coups de notes.
            medecin.avisDossierRecus();
            medecin.envoyer(new RecordPackets.AddNote(patient.uuid(), "encore"));
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "too_fast"), "trop vite");
            noter(medecin, patient.uuid(), "  §a  ");
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "note_empty"), "note vide refusée");
            List<RecordLine> lignes = dossier(helper, patient);
            helper.assertTrue(lignes.size() == 2 && lignes.get(0).kind() == RecordKind.NOTE
                    && lignes.get(0).author().equals(medecin.uuid()) && lignes.get(0).authorName().equals(nom(medecin))
                    && lignes.get(1).args().get(0).length() == 200, "deux notes : " + lignes);
            helper.assertTrue(dossiers(helper).find(nom(patient)).equals(java.util.Optional.of(patient.uuid())),
                    "le dossier se retrouve par le nom du patient");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Trop longue, pour un autre patient, rôle perdu, mains vides : refusée. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneNoteForgeeEstRefusee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m7", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p7", 4.5, 3.5);
            JoueurDeTest autre = BlesseGameTests.joueur(s, "du_a7", 2.5, 5.5);
            ouvert(helper, medecin, patient);
            medecin.avisDossierRecus();
            noter(medecin, patient.uuid(), "a".repeat(201));
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "note_too_long"), "trop longue : refusée");
            noter(medecin, autre.uuid(), "sans l'avoir ouvert");
            noter(medecin, UUID.randomUUID(), "personne");
            helper.assertTrue(dossier(helper, patient).isEmpty() && dossier(helper, autre).isEmpty(), "rien d'écrit");
            medecin.envoyer(new RecordPackets.AskPage(autre.uuid(), 0));
            helper.assertTrue(medecin.dossiersRecus().isEmpty(), "aucune page d'un autre dossier");
            // Le droit se relit à chaque geste.
            var book = RoleSavedData.get(helper.getLevel().getServer()).book();
            book.assign(medecin.uuid(), RoleBook.DEFAULT_ROLE_ID);
            noter(medecin, patient.uuid(), "plus médecin");
            helper.assertTrue(dossier(helper, patient).isEmpty(), "plus médecin : rien");
            book.assign(medecin.uuid(), RoleBook.DOCTOR_ROLE_ID);
            // Et l'objet doit être encore en main.
            medecin.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            medecin.avisDossierRecus();
            noter(medecin, patient.uuid(), "mains vides");
            helper.assertTrue(dossier(helper, patient).isEmpty()
                    && medecin.avisDossierRecus().contains(KEY + "no_tool"), "mains vides : refusée");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Un second médecin ouvre le même dossier, y lit la note du premier et y écrit la sienne. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAutreMedecinPeutEcrire(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest premier = medecin(s, "du_m8", 2.5, 3.5);
            JoueurDeTest second = medecin(s, "du_n8", 4.5, 5.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p8", 4.5, 3.5);
            ouvert(helper, premier, patient);
            noter(premier, patient.uuid(), "du premier");
            second.dossiersRecus();
            ouvrir(second, patient.joueur());
            List<RecordPackets.Open> recus = second.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).lines().size() == 1
                    && recus.get(0).lines().get(0).authorName().equals(nom(premier)), "il lit la note : " + recus);
            noter(second, patient.uuid(), "du second");
            helper.assertTrue(dossier(helper, patient).size() == 2
                    && dossier(helper, patient).get(1).authorName().equals(nom(second)), "deux auteurs");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- La copie --------------------------------------------------------------------------------------------------

    /** Les 30 dernières lignes dans l'inventaire du patient, une copie par 30 s, sans aucun identifiant ni agresseur. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void laCopieSeRemetAuPatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m9", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p9", 4.5, 3.5);
            ouvert(helper, medecin, patient);
            medecin.avisDossierRecus();
            medecin.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
            helper.assertTrue(copie(patient).isEmpty() && medecin.avisDossierRecus().contains(KEY + "copy_empty"),
                    "un dossier vide ne se copie pas");
            remplir(patient, 40);
            JoueurDeTest agresseur = BlesseGameTests.joueur(s, "du_g9", 5.5, 5.5);
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), patient.joueur());
            ATerreGameTests.estATerre(helper, patient.joueur(), "le patient");
            patient.dossiersRecus();
            patient.messagesRecus();
            medecin.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
            helper.assertTrue(medecin.avisDossierRecus().contains(KEY + "copy_given"), "avis « copie remise »");
            ItemStack copie = copie(patient);
            helper.assertTrue(!copie.isEmpty(), "dans l'inventaire du patient");
            helper.assertTrue(patient.messagesRecus().contains(KEY + "copy_received"), "le patient est prévenu");
            RecordSnapshot lue = MedicalCopyItem.read(copie).orElse(null);
            helper.assertTrue(lue != null && lue.lines().size() == 30, "30 lignes : " + lue);
            helper.assertTrue(lue.patient().contains(nom(patient)) && lue.doctor().equals(nom(medecin)),
                    "patient et médecin : " + lue.patient() + " " + lue.doctor());
            helper.assertTrue(lue.lines().get(29).kind() == RecordKind.DOWNED && lue.lines().get(0).dayTime() == 12,
                    "les dernières, dans l'ordre : " + lue.lines().get(0).dayTime());
            CompoundTag nbt = copie.getTag();
            String ecrit = String.valueOf(nbt);
            helper.assertTrue(!ecrit.contains(nom(agresseur)), "aucun agresseur : " + ecrit);
            helper.assertTrue(lue.lines().stream().allMatch(l -> l.author().equals(RecordLine.NOBODY))
                    && !ecrit.contains("[I;"), "aucun identifiant : " + ecrit);
            patient.joueur().getInventory().clearContent();
            medecin.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
            helper.assertTrue(copie(patient).isEmpty() && medecin.avisDossierRecus().contains(KEY + "copy_wait"),
                    "une seule par 30 s");
            // Inventaire plein : la copie tombe à ses pieds et n'est pas détruite, même en créatif.
            RecordService.forgetDelays(patient.uuid());
            for (int i = 0; i < patient.joueur().getInventory().items.size(); i++) {
                patient.joueur().getInventory().items.set(i, new ItemStack(Items.STONE, 64));
            }
            patient.joueur().getAbilities().instabuild = true;
            medecin.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
            patient.joueur().getAbilities().instabuild = false;
            List<ItemEntity> auSol = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    patient.joueur().getBoundingBox().inflate(3),
                    e -> e.getItem().is(MedicalRegistry.MEDICAL_COPY.get()));
            helper.assertTrue(auSol.size() == 1, "une copie au sol : " + auSol.size());
            auSol.forEach(ItemEntity::discard);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Sous cagoule, ni l'écran ni la copie ne nomment le patient. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void unPatientMasqueNEstPasNomme(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m10", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p10", 4.5, 3.5);
            patient.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
            remplir(patient, 1);
            medecin.dossiersRecus();
            ouvrir(medecin, patient.joueur());
            List<RecordPackets.Open> recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).name().equals(NameVisibility.maskedName().getString())
                    && !recus.get(0).name().contains(nom(patient)), "nom masqué à l'écran : " + recus);
            medecin.envoyer(new RecordPackets.GiveCopy(patient.uuid()));
            RecordSnapshot lue = MedicalCopyItem.read(copie(patient)).orElse(null);
            helper.assertTrue(lue != null && lue.patient().isEmpty()
                    && !String.valueOf(copie(patient).getTag()).contains(nom(patient)), "ni sur la copie : " + lue);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- Faux joueur, équipe, pages --------------------------------------------------------------------------------

    /** Un déployeur au nom du médecin ne lit rien. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void unFakePlayerNeLitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "du_m11", 1.5, 1.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p11", 3.5, 2.5);
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(medecin.uuid(), "[Deployeur]"));
        ItemStack avant = faux.getMainHandItem();
        try {
            remplir(patient, 1);
            medecin.dossiersRecus();
            patient.dossiersRecus();
            faux.setPos(helper.absoluteVec(new Vec3(1.5, 1, 2.5)));
            faux.setItemInHand(InteractionHand.MAIN_HAND, outil());
            RecordService.forgetDelays(faux.getUUID());
            SoinsReservesGameTests.regarder(faux, patient.joueur());
            InteractionResult r = faux.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(r == InteractionResult.FAIL, "sur un joueur : refusé (" + r + ")");
            r = SoinsReservesGameTests.utiliser(faux);
            helper.assertTrue(r == InteractionResult.FAIL, "dans le vide : refusé (" + r + ")");
            RecordService.addNote(faux, patient.uuid(), "machine");
            RecordService.giveCopy(faux, patient.uuid());
            rienRecu(helper, medecin, "le médecin imité");
            rienRecu(helper, patient, "le patient");
            helper.assertTrue(dossier(helper, patient).size() == 1 && copie(patient).isEmpty(), "rien d'écrit");
            helper.succeed();
        } finally {
            faux.setItemInHand(InteractionHand.MAIN_HAND, avant);
            s.ranger();
        }
    }

    /** L'équipe (niveau 2) sans le rôle lit et écrit. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void lEquipeLitSansRole(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        var ops = helper.getLevel().getServer().getPlayerList().getOps();
        JoueurDeTest equipe = avec(s, "du_e12", RoleBook.DEFAULT_ROLE_ID, 2.5, 3.5);
        try {
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p12", 4.5, 3.5);
            ops.add(new ServerOpListEntry(equipe.joueur().getGameProfile(), 2, false));
            equipe.dossiersRecus();
            ouvrir(equipe, patient.joueur());
            helper.assertTrue(equipe.dossiersRecus().size() == 1, "l'équipe lit");
            noter(equipe, patient.uuid(), "de l'équipe");
            helper.assertTrue(dossier(helper, patient).size() == 1, "et écrit");
            helper.succeed();
        } finally {
            ops.remove(equipe.joueur().getGameProfile());
            s.ranger();
        }
    }

    /** Un long dossier se lit page par page : 50 lignes, la plus récente d'abord. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void unLongDossierSeLitParPages(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "du_m13", 2.5, 3.5);
            JoueurDeTest patient = BlesseGameTests.joueur(s, "du_p13", 4.5, 3.5);
            remplir(patient, 120);
            medecin.dossiersRecus();
            ouvrir(medecin, patient.joueur());
            List<RecordPackets.Open> recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).pages() == 3 && recus.get(0).total() == 120
                    && recus.get(0).lines().size() == 50 && recus.get(0).lines().get(0).gameTime() == 120
                    && recus.get(0).lines().get(49).gameTime() == 71, "première page : " + recus);
            medecin.envoyer(new RecordPackets.AskPage(patient.uuid(), 2));
            recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).page() == 2 && recus.get(0).refresh()
                    && recus.get(0).lines().size() == 20 && recus.get(0).lines().get(19).gameTime() == 1,
                    "dernière page : " + recus);
            medecin.envoyer(new RecordPackets.AskPage(patient.uuid(), 99));
            recus = medecin.dossiersRecus();
            helper.assertTrue(recus.size() == 1 && recus.get(0).page() == 2, "page bornée : " + recus);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
