package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.PharmacieEssais.*;

import dev.oneforallsurvival.hospital.pharmacy.PharmacyData;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.medical.PillFamilies;
import dev.oneforallsurvival.medical.PillRules;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La machine à gélules (lot M6) : une substance donne huit pilules de la sorte choisie, parmi celles de sa famille
 * seulement ; un choix forgé n'en sort pas ; un citoyen est refusé. Les pilules d'essai sont des objets du jeu classés
 * par {@code pill_families} et {@code pharmacy/test_pills.json}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class GeluleGameTests {

    static final String LOT_PRODUIT = "hopital_gelule_produit";
    static final String LOT_FAMILLE = "hopital_gelule_famille";
    static final ResourceLocation ANTALGIQUE = new ResourceLocation("minecraft", "poisonous_potato");
    static final ResourceLocation OPIOIDE = new ResourceLocation("minecraft", "rotten_flesh");
    static final ResourceLocation AUTRE = new ResourceLocation("minecraft", "beetroot");

    private GeluleGameTests() {}

    @AfterBatch(batch = LOT_PRODUIT)
    public static void apresProduit(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_FAMILLE)
    public static void apresFamille(ServerLevel level) {
        ranger(level);
    }

    /** Sans choix rien ne part ; le choix fait, quinze secondes donnent huit pilules, qui s'empilent au lot suivant. */
    @GameTest(template = "test/plancher", batch = LOT_PRODUIT, timeoutTicks = 900)
    public static void uneSubstanceDonneHuitPilulesChoisies(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.CAPSULE_MACHINE, true);
        JoueurDeTest med = medecin(scene, "GelMed");
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    etat(helper).set(0, substance("antalgic", 2));
                    helper.assertTrue(!lancer(helper, med) && !etat(helper).running(), "sans choix : rien");
                    helper.assertTrue(choisir(helper, med, S, indexDe(helper, "antalgic", ANTALGIQUE)), "le choix");
                    helper.assertTrue(lancer(helper, med), "le lot part");
                    helper.assertTrue(etat(helper).total() == 300, "quinze secondes : " + etat(helper).total());
                    helper.assertTrue(!choisir(helper, med, S, 0), "pas de changement de choix en marche");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "en cours"))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    helper.assertTrue(est(d.get(1), new ItemStack(Items.POISONOUS_POTATO, 8)), "huit : " + contenu(d));
                    helper.assertTrue(est(d.get(0), substance("antalgic", 1)), "une substance prise : " + contenu(d));
                    raccourcir();
                    helper.assertTrue(lancer(helper, med), "le choix est gardé pour le lot suivant");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "en cours"))
                .thenExecute(() -> {
                    helper.assertTrue(est(etat(helper).get(1), new ItemStack(Items.POISONOUS_POTATO, 16)),
                            "seize : " + contenu(etat(helper)));
                    // Revue M6 : la dernière substance partie, l'écran nomme encore la pilule produite.
                    var menu = new dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu(0,
                            med.joueur().getInventory(), coffret, helper.absolutePos(S), StationKind.CAPSULE_MACHINE);
                    menu.broadcastChanges();
                    helper.assertTrue(etat(helper).get(0).isEmpty() && ANTALGIQUE.equals(menu.chosenPill()),
                            "la pilule produite : " + menu.chosenPill());
                    scene.ranger();
                })
                .thenSucceed();
    }

    /**
     * La liste offerte est celle de la famille de la substance (celle de M4) ; un index forgé n'y change rien ; changer
     * de substance annule le choix ; un citoyen ne choisit pas.
     */
    @GameTest(template = "test/plancher", batch = LOT_FAMILLE, timeoutTicks = 400)
    public static void seulesLesPilulesDeLaFamilleSontOffertes(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.CAPSULE_MACHINE, true);
        JoueurDeTest med = medecin(scene, "FamMed");
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "FamCit", RoleBook.DEFAULT_ROLE_ID, PRES);
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    for (PillRules.Family famille : PillRules.Family.values()) {
                        String nom = famille.name().toLowerCase(java.util.Locale.ROOT);
                        List<ResourceLocation> offertes = PharmacyStations.pillsOf(nom);
                        helper.assertTrue(!offertes.isEmpty() && offertes.stream()
                                .allMatch(p -> PillFamilies.familyOf(p).orElse(null) == famille), nom + " : " + offertes);
                    }
                    List<ResourceLocation> autres = PharmacyStations.pillsOf(PharmacyData.OTHER);
                    helper.assertTrue(autres.contains(AUTRE) && autres.stream()
                            .allMatch(p -> PillFamilies.familyOf(p).isEmpty()
                                    && ForgeRegistries.ITEMS.containsKey(p)), "autres : " + autres);
                    StationData d = etat(helper);
                    d.set(0, substance("antalgic", 1));
                    int horsListe = PharmacyStations.pillsOf("antalgic").size();
                    helper.assertTrue(!choisir(helper, med, S, horsListe) && d.choice().isEmpty(), "index hors liste");
                    helper.assertTrue(!choisir(helper, citoyen, S, 0) && d.choice().isEmpty(), "citoyen refusé");
                    helper.assertTrue(choisir(helper, med, S, 0), "le médecin choisit");
                    d.set(0, substance("opioid", 1));
                    helper.assertTrue(!lancer(helper, med) && !d.running(),
                            "le choix d'antalgique ne vaut pas pour une substance d'opioïdes : " + d.choice());
                    d.set(0, substance(PharmacyData.OTHER, 1));
                    helper.assertTrue(choisir(helper, med, S, indexDe(helper, PharmacyData.OTHER, AUTRE)), "placebo");
                    helper.assertTrue(lancer(helper, med), "les pilules « autres » sont produites aussi");
                    scene.ranger();
                })
                .thenSucceed();
    }
}
