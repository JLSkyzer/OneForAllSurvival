package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.DoctorAlerts;
import dev.oneforallsurvival.medical.DownedMarkersPacket;
import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MarkerRules;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'alerte et le repère des médecins (lot M2, tâche 4 ; cahier, 38 B). Chaque médecin connecté lit « ⚠ nom est à terre à
 * N blocs (direction) » et reçoit la liste des joueurs à terre de sa dimension ({@link DownedMarkersPacket}, décodée
 * depuis les octets que le serveur envoie) ; un citoyen, un policier ou l'équipe sans le rôle ne reçoivent ni ligne ni
 * paquet ; la liste se met à jour dans le tic quand le blessé est relevé (médecin, garde-fou, défibrillateur, équipe),
 * se déconnecte, meurt ou change de monde. Le serveur d'essai ne tique pas ses joueurs : les repères partent au tic du
 * serveur ({@code ServerTickEvent}), d'où les attentes de quelques tics.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AlerteGameTests {

    private static final String LOT = "medecin_alerte";
    private static final String LOT_FIN = "medecin_alerte_fin";
    private static final String ALERTE = "message.oneforallsurvival.downed.alert";
    private static final String DOCTEUR = RoleBook.DOCTOR_ROLE_ID;

    private AlerteGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_FIN)
    public static void apresFin(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = s.joueur(nom, DOCTEUR, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        return j;
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return BlesseGameTests.joueur(s, nom, x, z);
    }

    /** Les lignes d'alerte (clé) parmi des messages reçus, avec leurs arguments. */
    private static List<TranslatableContents> alertes(List<Component> messages) {
        List<TranslatableContents> out = new ArrayList<>();
        for (Component c : messages) {
            if (c.getContents() instanceof TranslatableContents t && ALERTE.equals(t.getKey())) {
                out.add(t);
            }
        }
        return out;
    }

    /** Le nom dit par une alerte. */
    private static String nomDit(TranslatableContents alerte) {
        return String.valueOf(alerte.getArgs()[0]);
    }

    /** La phrase de position d'une alerte (« where.many », « where.one », « where.other_world »). */
    private static TranslatableContents ou(TranslatableContents alerte) {
        return (TranslatableContents) ((Component) alerte.getArgs()[1]).getContents();
    }

    /** Les lignes d'alerte qui nomment {@code nom} : les essais d'un lot tournent ensemble, les autres blessés y parlent aussi. */
    private static List<TranslatableContents> alertesSur(List<Component> messages, String nom) {
        return alertes(messages).stream().filter(a -> nom.equals(nomDit(a))).toList();
    }

    /** Le repère de ce joueur dans cette liste, ou {@code null} (liste absente ou blessé absent). */
    private static Marker marqueur(DownedMarkersPacket paquet, UUID id) {
        if (paquet == null) {
            return null;
        }
        return paquet.markers().stream().filter(m -> m.player().equals(id)).findFirst().orElse(null);
    }

    private static DownedMarkersPacket derniere(List<DownedMarkersPacket> paquets) {
        return paquets.isEmpty() ? null : paquets.get(paquets.size() - 1);
    }

    private static void faireOp(MinecraftServer serveur, JoueurDeTest j) {
        serveur.getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(),
                NameVisibility.STAFF_LEVEL, false));
    }

    private static void defaireOp(MinecraftServer serveur, JoueurDeTest j) {
        serveur.getPlayerList().getOps().remove(j.joueur().getGameProfile());
    }

    // --- Prévenus --------------------------------------------------------------------------------------------------

    /** Deux médecins lisent le nom, la distance et la direction, et reçoivent un repère sur le blessé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueMedecinEstPrevenu(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest d1 = medecin(s, "al_d1", 2.5, 2.5);
        JoueurDeTest d2 = medecin(s, "al_d2", 5.5, 5.5);
        JoueurDeTest victime = citoyen(s, "al_v1", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_a1", 5.5, 2.5);
        List<DownedMarkersPacket> vus1 = new ArrayList<>();
        List<DownedMarkersPacket> vus2 = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    d1.composantsRecus();
                    d2.composantsRecus();
                    d1.reperesRecus();
                    d2.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                    ATerreGameTests.estATerre(helper, victime.joueur(), "chaque médecin");
                    String nom = victime.joueur().getGameProfile().getName();
                    for (JoueurDeTest d : List.of(d1, d2)) {
                        List<TranslatableContents> lues = alertesSur(d.composantsRecus(), nom);
                        helper.assertTrue(lues.size() == 1, "une ligne d'alerte pour "
                                + d.joueur().getGameProfile().getName() + " : " + lues.size());
                        helper.assertTrue(nom.equals(nomDit(lues.get(0))), "le nom du blessé : " + nomDit(lues.get(0)));
                        TranslatableContents ou = ou(lues.get(0));
                        helper.assertTrue("message.oneforallsurvival.downed.where.many".equals(ou.getKey()),
                                "phrase de position : " + ou.getKey());
                        int attendue = MarkerRules.distance(d.joueur().position(), victime.joueur().position());
                        helper.assertTrue(Integer.valueOf(attendue).equals(ou.getArgs()[0]),
                                "distance " + attendue + " attendue, lue " + ou.getArgs()[0]);
                        String sens = MarkerRules.direction(d.joueur().position(), victime.joueur().position()).key();
                        helper.assertTrue(("message.oneforallsurvival.downed.dir." + sens).equals(
                                ((TranslatableContents) ((Component) ou.getArgs()[1]).getContents()).getKey()),
                                "direction " + sens + " attendue");
                    }
                    // La victime n'est pas « prévenue » par ce canal, et l'agresseur (citoyen) non plus.
                    helper.assertTrue(alertes(victime.composantsRecus()).isEmpty(), "la victime ne lit pas d'alerte");
                    helper.assertTrue(alertes(agresseur.composantsRecus()).isEmpty(), "l'agresseur ne lit pas d'alerte");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    vus1.addAll(d1.reperesRecus());
                    vus2.addAll(d2.reperesRecus());
                    for (List<DownedMarkersPacket> vus : List.of(vus1, vus2)) {
                        Marker m = marqueur(derniere(vus), victime.joueur().getUUID());
                        helper.assertTrue(m != null, "un repère sur le blessé : " + vus);
                        ServerPlayer v = victime.joueur();
                        helper.assertTrue(m.player().equals(v.getUUID()) && m.name().equals(v.getGameProfile().getName()),
                                "le repère nomme le blessé : " + m.name());
                        helper.assertTrue(Math.abs(m.x() - v.getX()) < 1e-6 && Math.abs(m.z() - v.getZ()) < 1e-6
                                && Math.abs(m.y() - v.getY()) < 1e-6, "le repère est sur le blessé");
                        helper.assertTrue(m.secondsLeft() > 80 && m.secondsLeft() <= 90,
                                "temps restant (90 s) : " + m.secondsLeft());
                    }
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un citoyen (et la victime, et l'agresseur) ne reçoit ni ligne ni paquet de repère, même longtemps après. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCitoyenNeRecoitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "al_cm", 2.5, 2.5);
        JoueurDeTest temoin = citoyen(s, "al_ct", 5.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_cv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_ca", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    for (JoueurDeTest j : List.of(medecin, temoin, victime, agresseur)) {
                        j.composantsRecus();
                        j.reperesRecus();
                    }
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    helper.assertTrue(!medecin.reperesRecus().isEmpty(), "témoin positif : le médecin a bien un repère");
                    for (JoueurDeTest j : List.of(temoin, victime, agresseur)) {
                        String nom = j.joueur().getGameProfile().getName();
                        helper.assertTrue(j.reperesRecus().isEmpty(), "aucun paquet de repère pour " + nom);
                        helper.assertTrue(alertes(j.composantsRecus()).isEmpty(), "aucune alerte pour " + nom);
                    }
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** L'équipe du serveur (niveau 2) sans le rôle de médecin ne reçoit rien : le repère n'est pas un droit de l'équipe. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEquipeSansRoleNeRecoitPasDeRepere(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest equipe = citoyen(s, "al_eq", 2.5, 2.5);
        JoueurDeTest medecin = medecin(s, "al_em", 5.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_ev", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_ea", 5.5, 5.5);
        faireOp(serveur, equipe);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(equipe.joueur().hasPermissions(NameVisibility.STAFF_LEVEL), "témoin : niveau 2");
                    equipe.composantsRecus();
                    equipe.reperesRecus();
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!medecin.reperesRecus().isEmpty(), "témoin positif : le médecin a un repère");
                        helper.assertTrue(equipe.reperesRecus().isEmpty(), "l'équipe sans rôle ne reçoit pas de repère");
                        helper.assertTrue(alertes(equipe.composantsRecus()).isEmpty(), "ni d'alerte");
                    } finally {
                        defaireOp(serveur, equipe);
                    }
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Le repère suit le blessé : sa nouvelle position arrive dans la seconde. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leRepereSuitLeBlesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "al_sm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_sv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_sa", 5.5, 5.5);
        List<DownedMarkersPacket> vus = new ArrayList<>();
        Vec3[] arrivee = new Vec3[1];
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    vus.addAll(medecin.reperesRecus());
                    helper.assertTrue(marqueur(derniere(vus), victime.joueur().getUUID()) != null, "premier repère");
                    ServerPlayer v = victime.joueur();
                    arrivee[0] = new Vec3(v.getX() + 3.0, v.getY(), v.getZ() - 2.0);
                    v.teleportTo(arrivee[0].x, arrivee[0].y, arrivee[0].z);
                    vus.clear();
                })
                .thenWaitUntil(() -> {
                    vus.addAll(medecin.reperesRecus());
                    DownedMarkersPacket p = derniere(vus);
                    Marker m = marqueur(p, victime.joueur().getUUID());
                    helper.assertTrue(m != null && Math.abs(m.x() - arrivee[0].x) < 1e-6
                            && Math.abs(m.z() - arrivee[0].z) < 1e-6,
                            "le repère a suivi le blessé : " + vus);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Relevé (médecin ici ; garde-fou, défibrillateur et équipe passent par le même point) : la liste se vide dans le tic. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leRepereDisparaitAuRelevage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "al_rm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_rv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_ra", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(marqueur(p, victime.joueur().getUUID()) != null, "témoin : le repère existe");
                    helper.assertTrue(DownedService.revive(victime.joueur(), DownedService.Revival.DOCTOR), "relevé");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(p != null && marqueur(p, victime.joueur().getUUID()) == null,
                            "le repère a disparu : " + p);
                })
                .thenIdle(30)
                .thenExecute(() -> helper.assertTrue(medecin.reperesRecus().stream()
                        .allMatch(q -> marqueur(q, victime.joueur().getUUID()) == null),
                        "plus rien n'est envoyé ensuite"))
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un médecin qui se connecte pendant qu'un joueur est à terre lit la ligne d'alerte et reçoit le repère. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinQuiSeConnecteEstPrevenu(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest victime = citoyen(s, "al_lv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_la", 5.5, 5.5);
        JoueurDeTest[] tard = new JoueurDeTest[1];
        helper.startSequence()
                .thenExecute(() -> {
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                    tard[0] = s.joueurRoleAvant("al_lm", DOCTEUR, new Vec3(2.5, 1, 2.5));
                    List<TranslatableContents> lues = alertesSur(tard[0].composantsALaConnexion(),
                            victime.joueur().getGameProfile().getName());
                    helper.assertTrue(lues.size() == 1, "une ligne d'alerte à la connexion : " + lues.size());
                    helper.assertTrue(victime.joueur().getGameProfile().getName().equals(nomDit(lues.get(0))),
                            "elle nomme le blessé : " + nomDit(lues.get(0)));
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(tard[0].reperesRecus());
                    helper.assertTrue(marqueur(p, victime.joueur().getUUID()) != null,
                            "le repère est arrivé au médecin connecté : " + p);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un médecin qui perd son rôle ne reçoit plus rien (ni mises à jour, ni nouvelle alerte). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinQuiPerdSonRoleNeRecoitPlusRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest ancien = medecin(s, "al_pm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_pv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_pa", 5.5, 5.5);
        JoueurDeTest autre = citoyen(s, "al_pn", 5.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> {
                    ancien.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(derniere(ancien.reperesRecus()) != null, "témoin : il recevait le repère");
                    RoleSavedData.get(serveur).book().assign(ancien.uuid(), RoleBook.DEFAULT_ROLE_ID);
                    ancien.composantsRecus();
                    ancien.reperesRecus();
                    // Une seconde mise à terre, après la perte du rôle.
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), autre.joueur());
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    helper.assertTrue(ancien.reperesRecus().isEmpty(), "plus aucun repère après la perte du rôle");
                    helper.assertTrue(alertes(ancien.composantsRecus()).isEmpty(), "plus aucune alerte");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** La cagoule masque le nom au médecin ordinaire (ligne et repère) ; le médecin de l'équipe lit le vrai nom. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCagouleMasqueLeNom(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest ordinaire = medecin(s, "al_gm", 2.5, 2.5);
        JoueurDeTest equipe = medecin(s, "al_ge", 5.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_gv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_ga", 5.5, 5.5);
        faireOp(serveur, equipe);
        helper.startSequence()
                .thenExecute(() -> {
                    ordinaire.composantsRecus();
                    equipe.composantsRecus();
                    ordinaire.reperesRecus();
                    equipe.reperesRecus();
                    victime.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
                    helper.assertTrue(NameVisibility.hidesName(victime.joueur()), "témoin : la cagoule cache le nom");
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        String vrai = victime.joueur().getGameProfile().getName();
                        String masque = NameVisibility.maskedName().getString();
                        List<TranslatableContents> o = alertesSur(ordinaire.composantsRecus(), masque);
                        List<TranslatableContents> e = alertesSur(equipe.composantsRecus(), vrai);
                        helper.assertTrue(o.size() == 1 && masque.equals(nomDit(o.get(0))),
                                "le médecin ordinaire lit « " + masque + " » : "
                                        + o.stream().map(AlerteGameTests::nomDit).toList());
                        helper.assertTrue(e.size() == 1 && vrai.equals(nomDit(e.get(0))),
                                "le médecin de l'équipe lit le vrai nom : "
                                        + e.stream().map(AlerteGameTests::nomDit).toList());
                        Marker mo = marqueur(derniere(ordinaire.reperesRecus()), victime.joueur().getUUID());
                        Marker me = marqueur(derniere(equipe.reperesRecus()), victime.joueur().getUUID());
                        helper.assertTrue(mo != null && me != null, "les deux médecins ont un repère sur le blessé");
                        helper.assertTrue(masque.equals(mo.name()) && !vrai.equals(mo.name()),
                                "le repère du médecin ordinaire est masqué : " + mo.name());
                        helper.assertTrue(vrai.equals(me.name()),
                                "le repère de l'équipe garde le vrai nom : " + me.name());
                    } finally {
                        defaireOp(serveur, equipe);
                    }
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Disparaît tout de suite -----------------------------------------------------------------------------------

    /** Un blessé qui se déconnecte : son repère part de la liste du médecin dans le tic. */
    @GameTest(template = "test/plancher", batch = LOT_FIN)
    public static void leRepereDisparaitALaDeconnexion(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "al_xm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_xv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_xa", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(marqueur(p, victime.joueur().getUUID()) != null, "témoin : le repère existe");
                    victime.quitter();
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(p != null && marqueur(p, victime.joueur().getUUID()) == null, "le repère a disparu à la déconnexion : " + p);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Relevé par l'équipe (/medical revive) : la liste se vide dans le tic. */
    @GameTest(template = "test/plancher", batch = LOT_FIN)
    public static void leRepereDisparaitAuRelevageParLeStaff(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest medecin = medecin(s, "al_tm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_tv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_ta", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(derniere(medecin.reperesRecus()) != null, "témoin : le repère existe");
                    String commande = "medical revive " + victime.joueur().getGameProfile().getName();
                    helper.assertTrue(serveur.getCommands().performPrefixedCommand(
                            agresseur.joueur().createCommandSourceStack().withPermission(2), commande) == 1,
                            "relevé par l'équipe");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(p != null && marqueur(p, victime.joueur().getUUID()) == null, "le repère a disparu au relevage : " + p);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un blessé qui meurt (le vide ou /kill tuent toujours) : la liste se vide dans le tic. */
    @GameTest(template = "test/plancher", batch = LOT_FIN)
    public static void leRepereDisparaitALaMort(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "al_dm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_dv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_da", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(derniere(medecin.reperesRecus()) != null, "témoin : le repère existe");
                    victime.joueur().kill();
                    helper.assertTrue(!victime.joueur().isAlive(), "le blessé est mort");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(p != null && marqueur(p, victime.joueur().getUUID()) == null, "le repère a disparu à la mort : " + p);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un blessé qui change de monde : sa liste se vide pour le médecin resté dans l'autre, et revient avec lui. */
    @GameTest(template = "test/plancher", batch = LOT_FIN)
    public static void leRepereDisparaitAuChangementDeMonde(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest medecin = medecin(s, "al_wm", 2.5, 2.5);
        JoueurDeTest victime = citoyen(s, "al_wv", 2.5, 5.5);
        JoueurDeTest agresseur = citoyen(s, "al_wa", 5.5, 5.5);
        ServerLevel ici = helper.getLevel();
        Vec3[] depart = new Vec3[1];
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.reperesRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(derniere(medecin.reperesRecus()) != null, "témoin : le repère existe");
                    ServerLevel nether = serveur.getLevel(Level.NETHER);
                    helper.assertTrue(nether != null, "l'autre monde existe");
                    ServerPlayer v = victime.joueur();
                    depart[0] = v.position();
                    v.teleportTo(nether, 0.5, 200.0, 0.5, 0f, 0f);
                    helper.assertTrue(v.level() == nether, "le blessé est dans l'autre monde");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(p != null && marqueur(p, victime.joueur().getUUID()) == null,
                            "le repère a disparu au changement de monde : " + p);
                    helper.assertTrue(DownedService.isDowned(victime.joueur()), "toujours à terre dans l'autre monde");
                    Component phrase = MarkerRules.describe(medecin.joueur().position(), victime.joueur().position(),
                            false);
                    helper.assertTrue("message.oneforallsurvival.downed.where.other_world".equals(
                            ((TranslatableContents) phrase.getContents()).getKey()), "phrase de l'autre monde");
                    victime.joueur().teleportTo(ici, depart[0].x, depart[0].y, depart[0].z, 0f, 0f);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(medecin.reperesRecus());
                    helper.assertTrue(marqueur(p, victime.joueur().getUUID()) != null, "le repère revient avec le blessé : " + p);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un médecin à terre ne voit pas son propre repère (un autre médecin voit le sien). */
    @GameTest(template = "test/plancher", batch = LOT_FIN)
    public static void unMedecinATerreNeSeVoitPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest blesse = medecin(s, "al_bm", 2.5, 5.5);
        JoueurDeTest autre = medecin(s, "al_bn", 2.5, 2.5);
        JoueurDeTest agresseur = citoyen(s, "al_ba", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    blesse.reperesRecus();
                    autre.reperesRecus();
                    blesse.composantsRecus();
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), blesse.joueur());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    DownedMarkersPacket p = derniere(autre.reperesRecus());
                    helper.assertTrue(marqueur(p, blesse.joueur().getUUID()) != null, "l'autre médecin voit le blessé");
                    helper.assertTrue(blesse.reperesRecus().stream().allMatch(q -> marqueur(q, blesse.joueur().getUUID()) == null),
                            "le médecin à terre ne reçoit pas son propre repère");
                    helper.assertTrue(alertesSur(blesse.composantsRecus(), blesse.joueur().getGameProfile().getName()).isEmpty(),
                            "ni sa propre alerte");
                    helper.assertTrue(DoctorAlerts.isDoctor(helper.getLevel().getServer(), blesse.joueur()),
                            "il reste médecin");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }
}
