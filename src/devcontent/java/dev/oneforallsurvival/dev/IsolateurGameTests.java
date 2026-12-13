package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.PharmacieEssais.*;

import dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'isolateur de préparation (lot M6) : une préparation donne la substance active de sa famille ; seules les
 * préparations y entrent ; un citoyen est refusé ; le contenu survit à la sauvegarde.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class IsolateurGameTests {

    static final String LOT_PRODUIT = "hopital_isolateur_produit";
    static final String LOT_ENTREES = "hopital_isolateur_entrees";

    private IsolateurGameTests() {}

    @AfterBatch(batch = LOT_PRODUIT)
    public static void apresProduit(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_ENTREES)
    public static void apresEntrees(ServerLevel level) {
        ranger(level);
    }

    /** Vingt secondes : une préparation d'opioïdes donne une substance d'opioïdes, une à la fois. */
    @GameTest(template = "test/plancher", batch = LOT_PRODUIT, timeoutTicks = 900)
    public static void lIsolateurProduitUneSubstanceDeLaFamille(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.ISOLATOR, true);
        JoueurDeTest med = medecin(scene, "IsoMed");
        long[] debut = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    etat(helper).set(0, preparation("opioid", 3));
                    helper.assertTrue(lancer(helper, med), "le lot part");
                    helper.assertTrue(etat(helper).total() == 400, "vingt secondes : " + etat(helper).total());
                    debut[0] = helper.getLevel().getGameTime();
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "en cours"))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    helper.assertTrue(ecoule >= 399 && ecoule <= 404, "quatre cents ticks : " + ecoule);
                    helper.assertTrue(est(d.get(0), preparation("opioid", 2)), "une prise : " + contenu(d));
                    helper.assertTrue(est(d.get(1), substance("opioid", 1)), "la substance : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Ce qui n'est pas une préparation n'entre pas (clic maj) ; un citoyen est refusé ; la sauvegarde garde tout. */
    @GameTest(template = "test/plancher", batch = LOT_ENTREES, timeoutTicks = 400)
    public static void seulesLesPreparationsEntrentEtUnCitoyenEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.ISOLATOR, true);
        JoueurDeTest med = medecin(scene, "EntMed");
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "EntCit", RoleBook.DEFAULT_ROLE_ID, PRES);
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    helper.assertTrue(dev.oneforallsurvival.hospital.pharmacy.PharmacyService.open(med.joueur(),
                            helper.getLevel(), helper.absolutePos(S), StationKind.ISOLATOR), "le menu s'ouvre");
                    PharmacyMenu menu = (PharmacyMenu) med.joueur().containerMenu;
                    Inventory inv = med.joueur().getInventory();
                    inv.setItem(9, new ItemStack(Items.SUGAR, 4));
                    inv.setItem(10, substance("antalgic", 1));
                    inv.setItem(11, preparation("antalgic", 2));
                    // Les cases de l'inventaire suivent les deux cases de la machine.
                    menu.quickMoveStack(med.joueur(), 2);
                    menu.quickMoveStack(med.joueur(), 3);
                    helper.assertTrue(etat(helper).get(0).isEmpty(), "ni sucre ni substance : " + contenu(etat(helper)));
                    helper.assertTrue(!menu.getSlot(1).mayPlace(preparation("antalgic", 1)), "rien dans la sortie");
                    menu.quickMoveStack(med.joueur(), 4);
                    helper.assertTrue(est(etat(helper).get(0), preparation("antalgic", 2)), contenu(etat(helper)));
                    med.joueur().closeContainer();
                    helper.assertTrue(!lancer(helper, citoyen) && !etat(helper).running(), "un citoyen ne lance pas");
                    CompoundTag sauve = coffret.saveWithoutMetadata();
                    CabinetBlockEntity relu = new CabinetBlockEntity(coffret.getBlockPos(), coffret.getBlockState());
                    relu.load(sauve);
                    StationData d = relu.knownStation(helper.absolutePos(S)).orElse(null);
                    helper.assertTrue(d != null && est(d.get(0), preparation("antalgic", 2)),
                            "la préparation survit à la sauvegarde : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }
}
