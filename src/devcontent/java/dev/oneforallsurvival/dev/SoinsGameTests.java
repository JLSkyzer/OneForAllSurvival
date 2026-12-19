package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Soin ciblé, côté serveur (lot M1, tâche 3) : le soin ouvert sur un joueur, la partie choisie qui seule monte, le
 * plafond des premiers secours, les interruptions (bouger, être frappé, changer de case) qui ne consomment rien, les
 * refus (patient trop loin, hors de vue, paquet d'une autre pile) et deux soignants sur un même patient. Objet d'essai :
 * {@code oneforallsurvival:test_first_aid} (2 points, 20 tics, plafond du réglage, 75 %). Espace fermé (pourtour et
 * plafond) : un soin garde les joueurs plus d'une seconde.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SoinsGameTests {

    private static final String LOT = "medecin_soins";
    static final ResourceLocation TEST_FIRST_AID = new ResourceLocation("oneforallsurvival", "test_first_aid");
    private static final float EPS = 1e-4f;

    private static final List<Scene> SCENES = new ArrayList<>();

    private SoinsGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        for (Scene s : new ArrayList<>(SCENES)) {
            s.ranger();
        }
    }

    /** Les joueurs d'un essai, rendus citoyens et déconnectés à la fin de cet essai seulement. */
    static final class Scene {
        final GameTestHelper helper;
        private final List<Runnable> rendre = new ArrayList<>();

        Scene(GameTestHelper helper) {
            this.helper = helper;
            synchronized (SCENES) {
                SCENES.add(this);
            }
            fermer(helper);
        }

        JoueurDeTest joueur(String nom, String role, Vec3 place) {
            MinecraftServer serveur = helper.getLevel().getServer();
            String suffixe = Long.toString(System.nanoTime(), 36);
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(),
                    nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5)), helper.absoluteVec(place));
            UUID uuid = j.uuid();
            RoleSavedData.get(serveur).book().assign(uuid, role);
            rendre.add(() -> {
                if (j.connecte()) {
                    j.quitter();
                }
                RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            });
            return j;
        }

        /** Comme {@link #joueur}, mais le rôle est donné AVANT l'entrée en jeu : l'entrée le voit (médecin qui se connecte). */
        JoueurDeTest joueurRoleAvant(String nom, String role, Vec3 place) {
            MinecraftServer serveur = helper.getLevel().getServer();
            String suffixe = Long.toString(System.nanoTime(), 36);
            String complet = nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5));
            UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + complet)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            RoleSavedData.get(serveur).book().assign(uuid, role);
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), complet, helper.absoluteVec(place));
            rendre.add(() -> {
                if (j.connecte()) {
                    j.quitter();
                }
                RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            });
            return j;
        }

        void ranger() {
            for (int i = rendre.size() - 1; i >= 0; i--) {
                rendre.get(i).run();
            }
            rendre.clear();
            synchronized (SCENES) {
                SCENES.remove(this);
            }
        }
    }

    /** Pourtour et plafond de pierre (une lampe au plafond) sur le gabarit : rien n'entre, rien ne tombe. */
    static void fermer(GameTestHelper helper) {
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                boolean bord = x == 0 || x == 7 || z == 0 || z == 7;
                for (int y = 1; y <= 3; y++) {
                    helper.setBlock(new BlockPos(x, y, z), bord ? Blocks.STONE : Blocks.AIR);
                }
                helper.setBlock(new BlockPos(x, 4, z), x == 3 && z == 3 ? Blocks.GLOWSTONE : Blocks.STONE);
            }
        }
    }

    static float vie(JoueurDeTest j, EnumPlayerPart part) {
        return FirstAidBody.part(j.joueur(), part).orElseThrow().current();
    }

    /** Les parties autres que {@code sauf}, pour vérifier qu'elles n'ont pas bougé. */
    static List<PartState> autres(JoueurDeTest j, EnumPlayerPart sauf) {
        return FirstAidBody.parts(j.joueur()).stream().filter(s -> s.part() != sauf).toList();
    }

    /** Ouvre le soin du soignant (accroupi, tourné vers le patient, ou sur soi) avec une pile neuve en main. */
    static void ouvrir(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient, int n) {
        ServerPlayer p = soignant.joueur();
        SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(TEST_FIRST_AID, n));
        if (patient != soignant) {
            p.setShiftKeyDown(true);
            SoinsReservesGameTests.regarder(p, patient.joueur());
        }
        soignant.soinsOuvertsRecus();
        SoinsReservesGameTests.utiliser(p);
        List<CarePackets.Open> ouverts = soignant.soinsOuvertsRecus();
        helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid()),
                "soin ouvert sur le patient : " + ouverts);
    }

    static boolean choisir(JoueurDeTest soignant, JoueurDeTest patient, EnumPlayerPart part) {
        return TreatmentService.choose(soignant.joueur(), patient.uuid(), part, InteractionHand.MAIN_HAND,
                TEST_FIRST_AID);
    }

    private static long cles(JoueurDeTest j, String cle) {
        return j.clesRecues().stream().filter(("message.oneforallsurvival.care." + cle)::equals).count();
    }

    /**
     * Un citoyen soigne le bras gauche d'un autre par le vrai paquet du client : seul le bras gauche monte (+2), le bras
     * droit, aussi blessé, et les autres parties ne bougent pas ; la pile perd un exemplaire, à la fin seulement.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPansementSoigneLaPartieChoisie(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        var avant = new java.util.concurrent.atomic.AtomicReference<List<PartState>>();
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.RIGHT_ARM, 0.5f);
                    avant.set(autres(patient, EnumPlayerPart.LEFT_ARM));
                    ouvrir(helper, soignant, patient, 3);
                    soignant.envoyer(new CarePackets.Choose(patient.uuid(), EnumPlayerPart.LEFT_ARM,
                            InteractionHand.MAIN_HAND, TEST_FIRST_AID));
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(),
                        "le paquet du client lance le soin"))
                .thenExecute(() -> {
                    helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3, "rien de consommé au début");
                    List<CarePackets.Progress> av = soignant.soinsAvancesRecus();
                    helper.assertTrue(av.size() == 1 && av.get(0).status() == CarePackets.Status.RUNNING
                            && av.get(0).total() == 20, "avancement de départ : " + av);
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(),
                        "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 2.5f) < EPS,
                                "bras gauche 0,5 → 2,5 : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(autres(patient, EnumPlayerPart.LEFT_ARM).equals(avant.get()),
                                "les autres parties n'ont pas bougé : " + autres(patient, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 2,
                                "un exemplaire consommé : " + soignant.joueur().getMainHandItem());
                        List<CarePackets.Progress> av = soignant.soinsAvancesRecus();
                        helper.assertTrue(av.size() == 1 && av.get(0).status() == CarePackets.Status.DONE,
                                "avancement de fin : " + av);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Le plafond des premiers secours (75 % : 3 points d'un bras de 4) : 2,5 → 3 et pas 4,5 ; une partie déjà au-dessus
     * (3,5) ne baisse pas et le soin, qui n'apporterait rien, est refusé sans rien consommer. Sur soi, même règle.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leSoinNeDepassePasLeMaximum(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 2.5f);
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.RIGHT_LEG, 4f);
                    ouvrir(helper, soignant, patient, 3);
                    soignant.clesRecues();
                    helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.RIGHT_LEG),
                            "jambe pleine (plus de plafond avant le maximum) : refusé");
                    helper.assertTrue(cles(soignant, "no_need") == 1, "dit une fois");
                    helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.RIGHT_LEG) - 4f) < EPS, "aucune baisse");
                    ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "bras à 2,5 : le soin part");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(),
                        "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(vie(patient, EnumPlayerPart.LEFT_ARM) > 3f + EPS
                                && vie(patient, EnumPlayerPart.LEFT_ARM) <= 4f + EPS,
                                "bras gauche monté au-delà de l'ancien plafond de 3, jamais au-dessus du maximum : "
                                        + vie(patient, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 2,
                                "un seul exemplaire consommé : " + soignant.joueur().getMainHandItem());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Le soignant bouge de plus d'un demi-bloc pendant le soin : interrompu, rien de consommé, rien de soigné. Bouger de
     * 0,4 bloc avant ne l'interrompt pas.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void bougerInterromptSansConsommer(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    ServerPlayer p = soignant.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 0.4);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(), "0,4 bloc : toléré");
                    ServerPlayer p = soignant.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 0.3);
                    soignant.clesRecues();
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "soin arrêté");
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3,
                                "rien de consommé : " + soignant.joueur().getMainHandItem());
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS,
                                "rien de soigné : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                        List<CarePackets.Progress> av = soignant.soinsAvancesRecus();
                        helper.assertTrue(!av.isEmpty() && av.get(av.size() - 1).status()
                                == CarePackets.Status.INTERRUPTED, "avancement interrompu : " + av);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le soignant est frappé pendant le soin : interrompu, rien de consommé, rien de soigné. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void etreFrappeInterromptSansConsommer(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerPlayer p = soignant.joueur();
                    // Une source qui passe l'invulnérabilité d'arrivée : le joueur d'essai n'est pas tiqué.
                    boolean touche = p.hurt(p.damageSources().fellOutOfWorld(), 1f);
                    helper.assertTrue(touche, "le coup porte");
                    helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "frappé : soin arrêté net");
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3,
                                "rien de consommé : " + soignant.joueur().getMainHandItem());
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS,
                                "rien de soigné : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le soignant change de case pendant le soin : interrompu ; revenir à la case ne le reprend pas. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void changerDeCaseInterrompt(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        int[] caseDepart = new int[1];
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    caseDepart[0] = soignant.joueur().getInventory().selected;
                    ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
                })
                .thenIdle(5)
                .thenExecute(() -> soignant.joueur().getInventory().selected = (caseDepart[0] + 1) % 9)
                .thenIdle(2)
                .thenExecute(() -> soignant.joueur().getInventory().selected = caseDepart[0])
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "soin arrêté");
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3,
                                "rien de consommé : " + soignant.joueur().getMainHandItem());
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS,
                                "rien de soigné : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Portée et vue, revérifiées à chaque temps : un patient à 4 blocs (vu accroupi, portée de Medical Remedies 5) n'est
     * pas ouvert ; derrière un mur à 2 blocs non plus ; un patient ouvert à 2 blocs puis parti à 20 est refusé au choix ;
     * un patient qui s'éloigne au tout dernier tic du soin n'est pas soigné.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPatientAVingtBlocsEstRefuse(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 3.5));
        boolean[] eloigne = new boolean[1];
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    ServerPlayer p = soignant.joueur();
                    // 4 blocs : vu, mais hors de portée.
                    SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(TEST_FIRST_AID, 3));
                    p.setShiftKeyDown(true);
                    SoinsReservesGameTests.regarder(p, patient.joueur());
                    soignant.clesRecues();
                    SoinsReservesGameTests.utiliser(p);
                    helper.assertTrue(soignant.soinsOuvertsRecus().isEmpty() && cles(soignant, "too_far") == 1,
                            "4 blocs : trop loin, dit une fois");
                    // Derrière un mur, à 2 blocs.
                    patient.joueur().setPos(helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
                    helper.setBlock(new BlockPos(2, 1, 3), Blocks.STONE);
                    helper.setBlock(new BlockPos(2, 2, 3), Blocks.STONE);
                    SoinsReservesGameTests.regarder(p, patient.joueur());
                    SoinsReservesGameTests.utiliser(p);
                    helper.assertTrue(soignant.soinsOuvertsRecus().isEmpty() && cles(soignant, "not_visible") == 1,
                            "derrière un mur : hors de vue");
                    helper.setBlock(new BlockPos(2, 1, 3), Blocks.AIR);
                    helper.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
                    // Ouvert à 2 blocs, parti à 20 : refusé au choix.
                    ouvrir(helper, soignant, patient, 3);
                    Vec3 pres = patient.joueur().position();
                    patient.joueur().setPos(pres.add(20, 0, 0));
                    helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.LEFT_ARM) && cles(soignant,
                            "too_far") == 1, "20 blocs : refusé au choix");
                    patient.joueur().setPos(pres);
                    // Ouvert et lancé, puis le patient part au dernier tic.
                    ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
                })
                .thenWaitUntil(() -> {
                    var v = TreatmentService.running(soignant.uuid());
                    if (v.isPresent() && v.get().elapsed() == v.get().total() - 1 && !eloigne[0]) {
                        // Ce tic du monde passe avant le tic du serveur qui finirait le soin.
                        patient.joueur().setPos(patient.joueur().position().add(20, 0, 0));
                        eloigne[0] = true;
                    }
                    helper.assertTrue(eloigne[0] && v.isEmpty(), "attente du dernier tic");
                })
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS,
                                "parti au dernier tic : rien de soigné (" + vie(patient, EnumPlayerPart.LEFT_ARM) + ")");
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3,
                                "rien de consommé : " + soignant.joueur().getMainHandItem());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Un paquet de choix n'est qu'une demande : une autre pile mise en main après l'ouverture, un autre objet nommé, une
     * autre main, un autre patient, ou aucun soin ouvert : refusé, rien ne commence, rien n'est consommé.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPaquetAvecUneAutrePileEstRefuse(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest soignant = s.joueur("so_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        JoueurDeTest autre = s.joueur("so_a", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 5.5));
        try {
            FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
            FirstAidBody.set(autre.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
            ServerPlayer p = soignant.joueur();
            helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "aucun soin ouvert : refusé");
            ouvrir(helper, soignant, patient, 3);
            SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(TEST_FIRST_AID, 3));
            helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "autre pile en main : refusé");
            ouvrir(helper, soignant, patient, 3);
            helper.assertTrue(!TreatmentService.choose(p, patient.uuid(), EnumPlayerPart.LEFT_ARM,
                    InteractionHand.MAIN_HAND, new ResourceLocation("oneforallsurvival", "test_medical")),
                    "autre objet nommé : refusé");
            ouvrir(helper, soignant, patient, 3);
            helper.assertTrue(!TreatmentService.choose(p, patient.uuid(), EnumPlayerPart.LEFT_ARM,
                    InteractionHand.OFF_HAND, TEST_FIRST_AID), "autre main : refusé");
            ouvrir(helper, soignant, patient, 3);
            helper.assertTrue(!choisir(soignant, autre, EnumPlayerPart.LEFT_ARM), "autre patient que l'ouvert : refusé");
            helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "rien ne commence");
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "rien de consommé");
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS
                    && Math.abs(vie(autre, EnumPlayerPart.LEFT_ARM) - 0.5f) < EPS, "rien de soigné");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /**
     * Deux soignants sur le même bras : les deux soins finissent, chacun consomme sa pile, et le bras monte jusqu'au
     * maximum, sans plafond (0 → 2 → 4). Un second choix pendant un soin en cours est refusé (un soin par soignant).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void deuxSoignantsSurUnPatient(GameTestHelper helper) {
        Scene s = new Scene(helper);
        JoueurDeTest a = s.joueur("so_a", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest b = s.joueur("so_b", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 1.5));
        JoueurDeTest patient = s.joueur("so_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0f);
                    ouvrir(helper, a, patient, 3);
                    ouvrir(helper, b, patient, 3);
                    helper.assertTrue(choisir(a, patient, EnumPlayerPart.LEFT_ARM), "premier soignant");
                    helper.assertTrue(choisir(b, patient, EnumPlayerPart.LEFT_ARM), "second soignant");
                    a.clesRecues();
                    helper.assertTrue(!choisir(a, patient, EnumPlayerPart.RIGHT_ARM) && cles(a, "busy") == 1,
                            "un second soin du même soignant : refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(a.uuid()).isEmpty()
                        && TreatmentService.running(b.uuid()).isEmpty(), "deux soins finis"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 4f) < EPS,
                                "bras plein (4 sur 4), pas au-delà : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(a.joueur().getMainHandItem().getCount() == 2
                                && b.joueur().getMainHandItem().getCount() == 2, "chacun sa pile, un exemplaire");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
