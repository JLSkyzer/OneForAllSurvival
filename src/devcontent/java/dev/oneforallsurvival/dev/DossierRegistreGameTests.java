package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le dossier médical se remplit tout seul (lot M3, tâche 6 ; cahier du médecin, 49) : chaque soin fini, premier secours
 * compris, chaque mise à terre (sans auteur) et chaque relevage y laissent une ligne ; il est plafonné, survit à
 * l'écriture sur le disque, et l'équipe le lit par {@code /medical record}, joueur présent ou non.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class DossierRegistreGameTests {

    private static final String LOT = "dossier_registre";

    private DossierRegistreGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        return j;
    }

    private static JoueurDeTest aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest victime = BlesseGameTests.joueur(s, nom, x, z);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime;
    }

    private static MedicalRecords dossiers(GameTestHelper helper) {
        return MedicalRecords.get(helper.getLevel().getServer());
    }

    private static List<RecordLine> dossier(GameTestHelper helper, JoueurDeTest j) {
        return dossiers(helper).lines(j.uuid());
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    private static String cle(Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static void soin(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient, String objet) {
        ServerPlayer p = soignant.joueur();
        boolean medical = objet.equals("test_medical");
        SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(
                new net.minecraft.resources.ResourceLocation("oneforallsurvival", objet), 3));
        if (patient != soignant) {
            p.setShiftKeyDown(true);
            SoinsReservesGameTests.regarder(p, patient.joueur());
        }
        FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
        helper.assertTrue(TreatmentService.open(p, patient.joueur(), InteractionHand.MAIN_HAND),
                "soin ouvert (" + (medical ? "médical" : "premier secours") + ")");
        helper.assertTrue(TreatmentService.choose(p, patient.uuid(), EnumPlayerPart.LEFT_ARM, InteractionHand.MAIN_HAND,
                new net.minecraft.resources.ResourceLocation("oneforallsurvival", objet)), "le soin part");
    }

    // --- Les soins ---------------------------------------------------------------------------------------------------

    /** Un soin du médecin : une ligne chez le patient (soignant, objet, partie, jour), écrite à la fin seulement. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unSoinMedicalLaisseUneLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "dr_m", 2.5, 3.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "dr_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    soin(helper, medecin, patient, "test_medical");
                    helper.assertTrue(dossier(helper, patient).isEmpty(), "rien avant la fin du soin");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(medecin.uuid()).isEmpty(), "fini"))
                .thenExecute(() -> {
                    try {
                        List<RecordLine> lignes = dossier(helper, patient);
                        helper.assertTrue(lignes.size() == 1, "une ligne : " + lignes);
                        RecordLine l = lignes.get(0);
                        helper.assertTrue(l.kind() == RecordKind.CARE, "soin : " + l);
                        helper.assertTrue(l.author().equals(medecin.uuid()) && l.authorName().equals(nom(medecin)),
                                "au nom du soignant : " + l.authorName());
                        helper.assertTrue(l.args().equals(List.of("oneforallsurvival:test_medical", "left_arm")),
                                "objet et partie : " + l.args());
                        helper.assertTrue(Math.abs(l.dayTime() - helper.getLevel().getServer().overworld().getDayTime())
                                < 100 && l.epochMillis() > 0, "heure du monde et date : " + l.dayTime());
                        helper.assertTrue(cle(RecordText.text(l)).equals("record.oneforallsurvival.care"),
                                "texte : " + RecordText.text(l));
                        helper.assertTrue(dossier(helper, medecin).isEmpty(), "rien au dossier du soignant");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Question M3-Q1, réponse A : le premier secours d'un citoyen entre au dossier, à son nom, avec la mention « premier
     * secours » ; un soin interrompu n'écrit rien.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unPremierSecoursLaisseUneLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = BlesseGameTests.joueur(s, "dr_c", 2.5, 3.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "dr_cp", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> soin(helper, citoyen, patient, "test_first_aid"))
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(citoyen.uuid()).isEmpty(), "fini"))
                .thenExecute(() -> {
                    List<RecordLine> lignes = dossier(helper, patient);
                    helper.assertTrue(lignes.size() == 1 && lignes.get(0).kind() == RecordKind.FIRST_AID,
                            "une ligne de premier secours : " + lignes);
                    helper.assertTrue(lignes.get(0).textKey().equals("record.oneforallsurvival.first_aid")
                            && lignes.get(0).authorName().equals(nom(citoyen)), "mention et soignant : "
                            + lignes.get(0).textKey() + " " + lignes.get(0).authorName());
                    soin(helper, citoyen, patient, "test_first_aid");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerPlayer p = citoyen.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 1.0);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(dossier(helper, patient).size() == 1, "un soin interrompu n'écrit rien : "
                                + dossier(helper, patient));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    // --- À terre et relevage -----------------------------------------------------------------------------------------

    /** « Mis à terre », sans auteur : le nom de l'agresseur n'est nulle part au dossier ; achever n'ajoute rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMiseATerreLaisseUneLigneSansAuteur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "dr_v", 2.5, 3.5);
            JoueurDeTest agresseur = BlesseGameTests.joueur(s, "dr_agr", 5.5, 3.5);
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            List<RecordLine> lignes = dossier(helper, victime);
            helper.assertTrue(lignes.size() == 1 && lignes.get(0).kind() == RecordKind.DOWNED,
                    "une ligne « à terre » : " + lignes);
            RecordLine l = lignes.get(0);
            helper.assertTrue(l.author().equals(RecordLine.NOBODY) && l.authorName().isEmpty() && l.args().isEmpty(),
                    "sans auteur : " + l.authorName() + " " + l.args());
            helper.assertTrue(RecordText.author(l).isEmpty(), "aucun nom à montrer");
            String ecrit = dossiers(helper).save(new net.minecraft.nbt.CompoundTag()).toString();
            helper.assertTrue(!ecrit.contains(nom(agresseur)), "nom de l'agresseur au registre des dossiers");
            helper.assertTrue(dossier(helper, agresseur).isEmpty(), "rien au dossier de l'agresseur");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Garde-fou, médecin, défibrillateur, équipe : chaque relevage dit son moyen ; seuls les deux soignants signent. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unRelevageLaisseUneLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest garde = aTerre(helper, s, "dr_g", 1.5, 1.5);
        JoueurDeTest equipe = aTerre(helper, s, "dr_e", 5.5, 1.5);
        JoueurDeTest releve = aTerre(helper, s, "dr_r", 4.5, 3.5);
        JoueurDeTest choque = aTerre(helper, s, "dr_d", 4.5, 5.5);
        JoueurDeTest medecin = medecin(s, "dr_rm", 2.5, 3.5);
        JoueurDeTest secouriste = medecin(s, "dr_dm", 2.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    // Le garde-fou, par le tic du serveur : il reste un tic d'attente.
                    DownedState.put(garde.joueur(), new DownedState(1, 0L));
                    MinecraftServer serveur = helper.getLevel().getServer();
                    serveur.getCommands().performPrefixedCommand(
                            serveur.createCommandSourceStack().withSuppressedOutput(),
                            "medical revive " + nom(equipe));
                    ServerPlayer p = medecin.joueur();
                    p.setShiftKeyDown(true);
                    SoinsReservesGameTests.regarder(p, releve.joueur());
                    p.interactOn(releve.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(TreatmentService.isReviving(medecin.uuid()), "relevage à mains nues");
                    ItemStack defibrillateur = new ItemStack(MedicalRegistry.DEFIBRILLATOR.get());
                    ItemBattery.store(defibrillateur, MedicalConfig.defibCapacity(), MedicalConfig.defibCapacity());
                    ServerPlayer d = secouriste.joueur();
                    d.setItemInHand(InteractionHand.MAIN_HAND, defibrillateur);
                    SoinsReservesGameTests.regarder(d, choque.joueur());
                    d.interactOn(choque.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(TreatmentService.isReviving(secouriste.uuid()), "choc en cours");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(releve.joueur())
                        && !DownedService.isDowned(choque.joueur()) && !DownedService.isDowned(garde.joueur())
                        && !DownedService.isDowned(equipe.joueur()), "tous relevés"))
                .thenExecute(() -> {
                    try {
                        verifierRelevage(helper, garde, "guard", null);
                        verifierRelevage(helper, equipe, "staff", null);
                        verifierRelevage(helper, releve, "doctor", medecin);
                        verifierRelevage(helper, choque, "defibrillator", secouriste);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    private static void verifierRelevage(GameTestHelper helper, JoueurDeTest patient, String moyen,
            JoueurDeTest soignant) {
        List<RecordLine> lignes = dossier(helper, patient);
        helper.assertTrue(lignes.size() == 2 && lignes.get(0).kind() == RecordKind.DOWNED
                && lignes.get(1).kind() == RecordKind.REVIVED, moyen + " : à terre puis relevé : " + lignes);
        RecordLine l = lignes.get(1);
        helper.assertTrue(l.textKey().equals("record.oneforallsurvival.revived." + moyen), moyen + " : " + l.textKey());
        if (soignant == null) {
            helper.assertTrue(l.author().equals(RecordLine.NOBODY) && l.authorName().isEmpty(), moyen + " sans nom");
        } else {
            helper.assertTrue(l.author().equals(soignant.uuid()) && l.authorName().equals(nom(soignant)),
                    moyen + " signé : " + l.authorName());
        }
    }

    // --- Le registre -------------------------------------------------------------------------------------------------

    /** 201 lignes par la porte publique : il en reste 200, la première partie. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePlafondEstDur(GameTestHelper helper) {
        helper.assertTrue(MedicalConfig.recordMaxLines() == 200 && MedicalConfig.recordNoteMax() == 200
                && MedicalConfig.recordCopyLines() == 30, "réglages par défaut");
        MedicalRecords dossiers = dossiers(helper);
        UUID patient = UUID.randomUUID();
        for (int i = 0; i < 201; i++) {
            dossiers.append(patient, RecordText.downed(new RecordText.Stamp(i, i, i)));
        }
        helper.assertTrue(dossiers.lines(patient).size() == 200 && dossiers.lines(patient).get(0).gameTime() == 1,
                "plafond : " + dossiers.lines(patient).size());
        helper.succeed();
    }

    /** Écrit sur le disque avec le monde puis relu du fichier : les mêmes lignes. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDossierSurvitALaRelance(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            JoueurDeTest patient = BlesseGameTests.joueur(s, "dr_f", 2.5, 3.5);
            JoueurDeTest medecin = medecin(s, "dr_fm", 4.5, 3.5);
            MedicalRecords.write(patient.joueur(), RecordText.downed(RecordText.Stamp.now(serveur)));
            helper.assertTrue(dossiers(helper).addNote(patient.uuid(), medecin.joueur(), "Allergie : morphine"),
                    "note écrite");
            serveur.overworld().getDataStorage().save();
            var fichier = serveur.getWorldPath(LevelResource.ROOT)
                    .resolve("data/oneforallsurvival_medical_records.dat").toFile();
            helper.assertTrue(fichier.isFile(), "fichier écrit : " + fichier);
            MedicalRecords relu = MedicalRecords.load(NbtIo.readCompressed(fichier).getCompound("data"));
            helper.assertTrue(relu.lines(patient.uuid()).equals(dossier(helper, patient))
                    && relu.lines(patient.uuid()).size() == 2, "relu : " + relu.lines(patient.uuid()));
            helper.assertTrue(relu.find(nom(patient)).equals(java.util.Optional.of(patient.uuid())), "nom relu");
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            s.ranger();
        }
    }

    /** La note est nettoyée et bornée ; vide, rien ; sous cagoule, le dossier ne nomme pas son auteur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneNoteDuMedecinEstNettoyee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "dr_n", 2.5, 3.5);
            UUID patient = UUID.randomUUID();
            MedicalRecords dossiers = dossiers(helper);
            helper.assertTrue(dossiers.addNote(patient, medecin.joueur(), "§cAllergie\nmorphine"), "écrite");
            helper.assertTrue(!dossiers.addNote(patient, medecin.joueur(), " §a \n "), "note vide refusée");
            helper.assertTrue(dossiers.addNote(patient, medecin.joueur(), "a".repeat(500)), "longue : écrite");
            medecin.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
            helper.assertTrue(dossiers.addNote(patient, medecin.joueur(), "masqué"), "écrite sous cagoule");
            List<RecordLine> lignes = dossiers.lines(patient);
            helper.assertTrue(lignes.size() == 3, "trois notes : " + lignes);
            helper.assertTrue(lignes.get(0).args().equals(List.of("Allergie morphine"))
                    && lignes.get(0).authorName().equals(nom(medecin)), "nettoyée : " + lignes.get(0).args());
            helper.assertTrue(lignes.get(1).args().get(0).length() == 200, "bornée à 200");
            RecordLine masquee = lignes.get(2);
            helper.assertTrue(masquee.authorName().isEmpty() && masquee.author().equals(RecordLine.NOBODY)
                    && RecordText.author(masquee).map(DossierRegistreGameTests::cle)
                            .equals(java.util.Optional.of("name.oneforallsurvival.masked")), "masqué sans nom");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- La commande de l'équipe -------------------------------------------------------------------------------------

    /** {@code /medical record <joueur>} lit le dossier d'un absent ; niveau 0 : rien ne se lit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCommandeDeLEquipeLitUnDossierHorsLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            JoueurDeTest patient = BlesseGameTests.joueur(s, "dr_h", 2.5, 3.5);
            String nom = nom(patient);
            MedicalRecords.write(patient.joueur(), RecordText.downed(RecordText.Stamp.now(serveur)));
            MedicalRecords.write(patient.joueur(), RecordText.revived(RecordText.Stamp.now(serveur),
                    DownedService.Revival.DOCTOR, UUID.randomUUID(), "Robin"));
            patient.quitter();

            List<Component> recu = new ArrayList<>();
            int lues = serveur.getCommands().performPrefixedCommand(ecoute(serveur, recu), "medical record " + nom);
            helper.assertTrue(lues == 2 && recu.size() == 3, "en-tête et deux lignes : " + lues + " " + recu);
            helper.assertTrue(cle(recu.get(0)).equals("command.oneforallsurvival.medical.record.header"),
                    "en-tête : " + cle(recu.get(0)));
            helper.assertTrue(cle(recu.get(1)).equals("command.oneforallsurvival.medical.record.line_by")
                    && cle(recu.get(2)).equals("command.oneforallsurvival.medical.record.line"),
                    "la plus récente d'abord : " + recu);

            List<Component> refus = new ArrayList<>();
            int rien = serveur.getCommands().performPrefixedCommand(ecoute(serveur, refus).withPermission(0),
                    "medical record " + nom);
            helper.assertTrue(rien == 0 && refus.stream().noneMatch(c -> cle(c)
                    .startsWith("command.oneforallsurvival.medical.record")), "niveau 0 refusé : " + refus);

            List<Component> vide = new ArrayList<>();
            serveur.getCommands().performPrefixedCommand(ecoute(serveur, vide), "medical record Personne_ici");
            helper.assertTrue(vide.size() == 1
                    && cle(vide.get(0)).equals("command.oneforallsurvival.medical.record.none"), "inconnu : " + vide);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    private static CommandSourceStack ecoute(MinecraftServer serveur, List<Component> recu) {
        return serveur.createCommandSourceStack().withSource(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                recu.add(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        });
    }
}
