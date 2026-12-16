package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alert.AlertKind;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.alert.WhistleItem;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'appel à l'aide de la ville (cahier du policier, feature 64 ; lot P5, tâches 1 à 3) : le sifflet d'un habitant ouvre une
 * alerte avec repère chez les seuls policiers connectés, sous le nom que ses voisins lisent ; un policier qui répond la clôt
 * pour tous ; l'équipe n'y change rien. Les alertes sont globales au serveur : chaque essai a son lot, pour ne pas lire celles
 * des autres.
 */
@GameTestHolder("p5")
@PrefixGameTestTemplate(false)
public final class AlerteVilleGameTests {

    private static final String LOT_A = "police_alerte_a";
    private static final String LOT_B = "police_alerte_b";
    private static final String LOT_C = "police_alerte_c";
    private static final String LOT_D = "police_alerte_d";
    private static final String LOT_E = "police_alerte_e";
    private static final String LIGNE = "message.oneforallsurvival.alert.line.whistle";
    private static final String POLICE = RoleBook.POLICE_ROLE_ID;

    private AlerteVilleGameTests() {}

    @AfterBatch(batch = LOT_A)
    public static void apresA(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT_B)
    public static void apresB(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT_C)
    public static void apresC(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT_D)
    public static void apresD(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT_E)
    public static void apresE(ServerLevel level) {
        nettoyer(level);
    }

    private static void nettoyer(ServerLevel level) {
        RoleAlerts.clear();
        WhistleItem.forgetCooldowns();
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        return MenottesGameTests.joueur(s, nom, POLICE, x, z);
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return SerrureGameTests.citoyen(s, nom, x, z);
    }

    /** Les lignes d'alerte de ce type parmi des messages reçus. */
    private static List<TranslatableContents> lignes(List<Component> messages, String cle) {
        List<TranslatableContents> out = new ArrayList<>();
        for (Component c : messages) {
            if (c.getContents() instanceof TranslatableContents t && cle.equals(t.getKey())) {
                out.add(t);
            }
        }
        return out;
    }

    private static AlertMarkersPacket derniere(List<AlertMarkersPacket> paquets) {
        return paquets.isEmpty() ? null : paquets.get(paquets.size() - 1);
    }

    // --- Lot A : qui reçoit ----------------------------------------------------------------------------------------

    /** Deux policiers lisent la ligne et reçoivent un repère ; un habitant témoin et l'appelant, rien. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void leSiffletPreventLesPoliciersSeulement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        // Les policiers à plus de six blocs de l'appelant : arrivés sur place, ils prendraient l'alerte en charge d'eux-mêmes.
        JoueurDeTest p1 = policier(s, "av_p1", 12.5, 2.5);
        JoueurDeTest p2 = policier(s, "av_p2", 2.5, 12.5);
        JoueurDeTest temoin = citoyen(s, "av_t", 12.5, 12.5);
        JoueurDeTest appelant = citoyen(s, "av_c", 2.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> {
                    for (JoueurDeTest j : List.of(p1, p2, temoin, appelant)) {
                        j.composantsRecus();
                        j.alertesRecues();
                    }
                    helper.assertTrue(WhistleItem.blow(appelant.joueur()) == WhistleItem.Blow.SOUNDED, "le sifflet sonne");
                    for (JoueurDeTest p : List.of(p1, p2)) {
                        List<TranslatableContents> lues = lignes(p.composantsRecus(), LIGNE);
                        helper.assertTrue(lues.size() == 1, "une ligne chez " + p.joueur().getGameProfile().getName()
                                + " : " + lues.size());
                        helper.assertTrue(appelant.joueur().getGameProfile().getName().equals(
                                String.valueOf(lues.get(0).getArgs()[0])), "le nom de l'appelant : " + lues.get(0).getArgs()[0]);
                    }
                    helper.assertTrue(lignes(temoin.composantsRecus(), LIGNE).isEmpty(), "le témoin ne lit rien");
                    helper.assertTrue(lignes(appelant.composantsRecus(), LIGNE).isEmpty(), "l'appelant ne lit rien");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    for (JoueurDeTest p : List.of(p1, p2)) {
                        AlertMarkersPacket vu = derniere(p.alertesRecues());
                        helper.assertTrue(vu != null && vu.markers().size() == 1
                                && vu.markers().get(0).kind() == AlertKind.WHISTLE, "un repère de sifflet : " + vu);
                        var m = vu.markers().get(0);
                        helper.assertTrue(Math.abs(m.x() - appelant.joueur().getBlockX() - 0.5) < 1.0
                                && Math.abs(m.z() - appelant.joueur().getBlockZ() - 0.5) < 1.0, "le repère est sur l'appelant");
                        helper.assertTrue(m.secondsLeft() > 290 && m.secondsLeft() <= 300, "temps restant " + m.secondsLeft());
                    }
                    helper.assertTrue(temoin.alertesRecues().isEmpty() && appelant.alertesRecues().isEmpty(),
                            "ni témoin ni appelant n'ont de repère");
                    long journal = PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                            .filter(e -> e.action() == PoliceAction.WHISTLE
                                    && appelant.joueur().getUUID().equals(e.author())).count();
                    helper.assertTrue(journal == 1, "une ligne WHISTLE au journal : " + journal);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot B : le délai et le silence ----------------------------------------------------------------------------

    /** Un second coup trop tôt est refusé (une seule alerte), et le sifflet sans aucun policier ne plante pas. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void leDelaiSepareDeuxCoupsEtSansPolicierOnSiffleQuandMeme(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest appelant = citoyen(s, "av_dl", 2.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(WhistleItem.blow(appelant.joueur()) == WhistleItem.Blow.SOUNDED,
                            "sans policier connecté, le sifflet sonne quand même");
                    helper.assertTrue(WhistleItem.blow(appelant.joueur()) == WhistleItem.Blow.COOLING,
                            "le second coup trop tôt est refusé");
                    helper.assertTrue(RoleAlerts.open(POLICE).size() == 1, "une seule alerte : " + RoleAlerts.open());
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot C : le nom masqué -------------------------------------------------------------------------------------

    /** Sous une cagoule, l'appelant est « Inconnu masqué » pour le policier ; sans, son nom. */
    @GameTest(template = "test/plancher", batch = LOT_C)
    public static void unAppelantMasqueResteInconnuPourLePolicier(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest p = policier(s, "av_mp", 12.5, 12.5);
        JoueurDeTest appelant = citoyen(s, "av_mc", 2.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> {
                    p.composantsRecus();
                    appelant.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
                    WhistleItem.blow(appelant.joueur());
                    List<TranslatableContents> lues = lignes(p.composantsRecus(), LIGNE);
                    helper.assertTrue(lues.size() == 1, "une ligne : " + lues.size());
                    String dit = String.valueOf(lues.get(0).getArgs()[0]);
                    helper.assertTrue(!dit.contains("av_mc"), "le vrai nom ne fuit pas : " + dit);
                    helper.assertTrue(dit.toLowerCase().contains("masqu") || dit.toLowerCase().contains("masked"), "« Inconnu masqué » : " + dit);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    AlertMarkersPacket vu = derniere(p.alertesRecues());
                    helper.assertTrue(vu != null && !vu.markers().get(0).label().contains("av_mc"),
                            "le repère non plus : " + vu);
                    appelant.joueur().setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    // --- Lot D : répondre ------------------------------------------------------------------------------------------

    /** Un habitant ne peut pas répondre ; le premier policier clôt l'alerte pour tous, l'autre lit qui la prend. */
    @GameTest(template = "test/plancher", batch = LOT_D)
    public static void unPolicierQuiRepondClotLAlertePourTous(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest p1 = policier(s, "av_r1", 2.5, 2.5);
        JoueurDeTest p2 = policier(s, "av_r2", 8.5, 8.5);
        JoueurDeTest appelant = citoyen(s, "av_rc", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    WhistleItem.blow(appelant.joueur());
                    helper.assertTrue(RoleAlerts.respond(appelant.joueur(), 0) == RoleAlerts.Response.NOT_ALLOWED
                            || RoleAlerts.respond(appelant.joueur(), 0) == RoleAlerts.Response.NONE,
                            "un habitant ne répond pas");
                    helper.assertTrue(RoleAlerts.open(POLICE).size() == 1, "l'alerte reste ouverte");
                    p1.composantsRecus();
                    p2.composantsRecus();
                    helper.assertTrue(RoleAlerts.respond(p1.joueur(), 0) == RoleAlerts.Response.RESPONDED,
                            "le policier répond");
                    helper.assertTrue(RoleAlerts.open(POLICE).isEmpty(), "l'alerte est close pour tous");
                    helper.assertTrue(!lignes(p1.composantsRecus(), "message.oneforallsurvival.alert.taken_you").isEmpty(),
                            "le répondant lit « tu prends en charge »");
                    helper.assertTrue(!lignes(p2.composantsRecus(), "message.oneforallsurvival.alert.taken").isEmpty(),
                            "l'autre policier lit qui la prend");
                    helper.assertTrue(RoleAlerts.respond(p2.joueur(), 0) == RoleAlerts.Response.NONE,
                            "plus rien à prendre");
                    long journal = PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                            .filter(e -> e.action() == PoliceAction.ALERT_RESPOND
                                    && p1.joueur().getUUID().equals(e.author())).count();
                    helper.assertTrue(journal == 1, "une ligne ALERT_RESPOND : " + journal);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    AlertMarkersPacket vu = derniere(p2.alertesRecues());
                    helper.assertTrue(vu == null || vu.markers().isEmpty(), "le repère disparaît : " + vu);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un policier qui arrive à moins de six blocs prend l'alerte en charge sans rien taper. */
    @GameTest(template = "test/plancher", batch = LOT_E)
    public static void arriverSurPlaceClotLAlerte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest p = policier(s, "av_ar", 12.5, 12.5);
        JoueurDeTest appelant = citoyen(s, "av_ac", 2.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> {
                    WhistleItem.blow(appelant.joueur());
                    helper.assertTrue(RoleAlerts.open(POLICE).size() == 1, "alerte ouverte");
                })
                .thenIdle(25)
                .thenExecute(() -> helper.assertTrue(RoleAlerts.open(POLICE).size() == 1,
                        "loin, l'alerte reste ouverte"))
                .thenExecute(() -> p.joueur().teleportTo(appelant.joueur().getX() + 2, appelant.joueur().getY(),
                        appelant.joueur().getZ()))
                .thenIdle(25)
                .thenExecute(() -> helper.assertTrue(RoleAlerts.open(POLICE).isEmpty(),
                        "sur place, l'alerte est close : " + RoleAlerts.open()))
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Le sifflet est fabriqué à l'établi du policier : recette présente, objet dans l'étiquette de l'établi. */
    @GameTest(template = "test/plancher", batch = LOT_E)
    public static void leSiffletSeFabriqueALEtabliDuPolicier(GameTestHelper helper) {
        var recettes = helper.getLevel().getRecipeManager();
        var sifflet = new ResourceLocation("oneforallsurvival", "whistle");
        // Une recette d'établi quitte la table : elle vit dans le catalogue de l'établi, pas dans le gestionnaire de recettes.
        helper.assertTrue(recettes.byKey(sifflet).isEmpty(), "la recette du sifflet n'est pas sur la table");
        helper.assertTrue(dev.oneforallsurvival.bench.BenchCatalog.current().byId(sifflet).isPresent(),
                "la recette du sifflet est au catalogue d'un établi");
        helper.assertTrue(new ItemStack(PoliceRegistry.WHISTLE.get()).is(
                net.minecraft.tags.ItemTags.create(new ResourceLocation("oneforallsurvival", "bench/police"))),
                "le sifflet est dans l'étiquette de l'établi du policier");
        helper.succeed();
    }

}
