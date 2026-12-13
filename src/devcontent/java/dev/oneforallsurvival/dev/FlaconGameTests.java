package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.PharmacieEssais.*;

import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.pharmacy.PillFlaskItem;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les flacons (lot M6) : seize pilules d'une sorte et un flacon vide donnent un flacon plein ; accroupi, clic droit, les
 * pilules sont versées une seule fois ; le flacon vide se fabrique à la paillasse du médecin ; tout le monde peut verser.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FlaconGameTests {

    static final String LOT_REMPLIR = "hopital_flacon_remplir";
    static final String LOT_VERSER = "hopital_flacon_verser";
    static final ResourceLocation PILULE = new ResourceLocation("minecraft", "poisonous_potato");

    private FlaconGameTests() {}

    @AfterBatch(batch = LOT_REMPLIR)
    public static void apresRemplir(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_VERSER)
    public static void apresVerser(ServerLevel level) {
        ranger(level);
    }

    /** Quinze pilules ne suffisent pas ; seize et un flacon, dix secondes : un flacon plein, le reste attend. */
    @GameTest(template = "test/plancher", batch = LOT_REMPLIR, timeoutTicks = 600)
    public static void seizePilulesEtUnFlaconVideDonnentUnFlaconPlein(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.BOTTLE_MACHINE, true);
        JoueurDeTest med = medecin(scene, "FlaMed");
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "FlaCit", RoleBook.DEFAULT_ROLE_ID, PRES);
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    helper.assertTrue(PharmacyStations.accepts(StationKind.BOTTLE_MACHINE, 0,
                            new ItemStack(Items.POISONOUS_POTATO)), "une pilule entre");
                    helper.assertTrue(!PharmacyStations.accepts(StationKind.BOTTLE_MACHINE, 0,
                            new ItemStack(Items.DIRT)), "la terre n'entre pas");
                    d.set(0, new ItemStack(Items.POISONOUS_POTATO, 15));
                    d.set(1, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get(), 2));
                    helper.assertTrue(!lancer(helper, med) && !d.running(), "quinze : rien");
                    d.set(0, new ItemStack(Items.POISONOUS_POTATO, 20));
                    helper.assertTrue(!lancer(helper, citoyen) && !d.running(), "un citoyen est refusé");
                    helper.assertTrue(lancer(helper, med), "le remplissage part");
                    helper.assertTrue(d.total() == 200, "dix secondes : " + d.total());
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "en cours"))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    helper.assertTrue(est(d.get(2), PillFlaskItem.of(PILULE, 16)), "le flacon : " + contenu(d));
                    helper.assertTrue(d.get(0).getCount() == 4 && d.get(1).getCount() == 1, "le reste : " + contenu(d));
                    d.set(0, new ItemStack(Items.ROTTEN_FLESH, 16));
                    helper.assertTrue(!lancer(helper, med), "un flacon plein occupe la sortie : rien");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /**
     * Debout, rien ; accroupi, les seize pilules une seule fois et le flacon vide en main ; inventaire plein, le surplus
     * tombe aux pieds. Un citoyen peut verser un flacon reçu.
     */
    @GameTest(template = "test/plancher", batch = LOT_VERSER, timeoutTicks = 300)
    public static void verserDonneLesPilulesUneFoisSeulement(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "VerCit", RoleBook.DEFAULT_ROLE_ID, PRES);
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    ServerPlayer p = citoyen.joueur();
                    p.getInventory().clearContent();
                    p.setItemInHand(InteractionHand.MAIN_HAND, PillFlaskItem.of(PILULE, 16));
                    verser(p, false);
                    helper.assertTrue(p.getInventory().countItem(Items.POISONOUS_POTATO) == 0, "debout : rien");
                    ItemStack flacon = p.getMainHandItem();
                    verser(p, true);
                    helper.assertTrue(p.getInventory().countItem(Items.POISONOUS_POTATO) == 16, "seize : "
                            + p.getInventory().countItem(Items.POISONOUS_POTATO));
                    helper.assertTrue(p.getMainHandItem().is(PharmacyRegistry.EMPTY_FLASK.get()), "le flacon vide reste");
                    helper.assertTrue(!PillFlaskItem.pour(flacon, p, InteractionHand.MAIN_HAND), "l'ancien flacon est mort");
                    verser(p, true);
                    helper.assertTrue(p.getInventory().countItem(Items.POISONOUS_POTATO) == 16, "pas une de plus");
                    // Inventaire plein : la main garde le flacon vide, les pilules tombent.
                    for (int i = 0; i < p.getInventory().items.size(); i++) {
                        p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, PillFlaskItem.of(PILULE, 16));
                    verser(p, true);
                    helper.assertTrue(p.getMainHandItem().is(PharmacyRegistry.EMPTY_FLASK.get()), "flacon vide en main");
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(StationsGameTests.compter(helper, new net.minecraft.core.BlockPos(4, 1, 3),
                            Items.POISONOUS_POTATO) == 16, "les seize pilules aux pieds : "
                            + StationsGameTests.compter(helper, new net.minecraft.core.BlockPos(4, 1, 3),
                                    Items.POISONOUS_POTATO));
                    helper.assertTrue(dev.oneforallsurvival.bench.BenchCatalog.current()
                            .recipes(dev.oneforallsurvival.bench.BenchKind.DOCTOR).stream().anyMatch(r -> r.id().equals(
                                    new ResourceLocation("oneforallsurvival", "empty_pill_flask"))),
                            "le flacon vide est au catalogue de la paillasse du médecin");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Le clic droit dans le vide, comme le serveur le reçoit. */
    private static void verser(ServerPlayer p, boolean accroupi) {
        p.setShiftKeyDown(accroupi);
        p.gameMode.useItem(p, p.serverLevel(), p.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
    }

    /** Revue M6 : chaque objet intermédiaire dit où il va ensuite (on ne le devine pas sans JEI). */
    @GameTest(template = "test/plancher", batch = "hopital_flacon_infobulles", timeoutTicks = 100)
    public static void lesIntermediairesDisentOuIlsVont(GameTestHelper helper) {
        for (var cas : java.util.List.of(
                java.util.Map.entry(PharmacyRegistry.PREPARATION.get(), "preparation"),
                java.util.Map.entry(PharmacyRegistry.SUBSTANCE.get(), "substance"),
                java.util.Map.entry(PharmacyRegistry.EMPTY_FLASK.get(), "empty_flask"))) {
            java.util.List<net.minecraft.network.chat.Component> lignes = new java.util.ArrayList<>();
            cas.getKey().appendHoverText(new ItemStack(cas.getKey()), helper.getLevel(), lignes,
                    net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            String cle = "tooltip.oneforallsurvival.pharmacy.next." + cas.getValue();
            helper.assertTrue(lignes.stream().anyMatch(l -> l.getContents() instanceof
                    net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(cle)),
                    cas.getValue() + " : " + lignes);
        }
        helper.succeed();
    }
}
