package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.PharmacieEssais.*;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyData;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PillFlaskItem;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La pharmacie de bout en bout (lot M6) : des ingrédients au flacon de pilules par les quatre machines ; aucune recette
 * ni aucun villageois ne produit de pilule ; une coupure ne perd rien ; deux salles ne se mélangent pas ; les objets
 * intermédiaires passent les entonnoirs sans se mélanger.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PharmacieGameTests {

    static final String LOT_CHAINE = "hopital_pharmacie_chaine";
    static final String LOT_SEULE = "hopital_pharmacie_seule";
    static final String LOT_SALLES = "hopital_pharmacie_salles";
    static final String LOT_ENTONNOIR = "hopital_pharmacie_entonnoir";
    static final String LOT_POIDS = "hopital_pharmacie_poids";
    static final ResourceLocation PILULE = new ResourceLocation("minecraft", "poisonous_potato");

    private PharmacieGameTests() {}

    @AfterBatch(batch = LOT_CHAINE)
    public static void apresChaine(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_SALLES)
    public static void apresSalles(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_POIDS)
    public static void apresPoids(ServerLevel level) {
        ranger(level);
    }

    /**
     * Deux pesées, deux substances, seize pilules, un flacon, dans la même salle. La machine à gélules subit une coupure
     * au milieu d'un lot : rien n'est perdu ni fabriqué deux fois.
     */
    @GameTest(template = "test/plancher", batch = LOT_CHAINE, timeoutTicks = 1200)
    public static void laChaineDonneDesPilulesEnQuantite(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        BlockPos balance = S;
        BlockPos isolateur = new BlockPos(5, 1, 2);
        BlockPos gelules = new BlockPos(4, 1, 5);
        BlockPos flacons = new BlockPos(3, 1, 4);
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        helper.setBlock(isolateur, machine(StationKind.ISOLATOR));
        helper.setBlock(gelules, machine(StationKind.CAPSULE_MACHINE));
        helper.setBlock(flacons, machine(StationKind.BOTTLE_MACHINE));
        coffret.requestScan();
        JoueurDeTest med = medecin(scene, "ChaineMed");
        raccourcir();
        var seq = helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret, balance, isolateur, gelules, flacons))
                .thenExecute(() -> {
                    StationData d = etat(helper, balance);
                    antalgiques(d);
                    d.set(0, new ItemStack(Items.DANDELION, 4));
                    d.set(1, new ItemStack(Items.HONEY_BOTTLE, 1));
                    helper.assertTrue(lancer(helper, med, balance), "première pesée");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, balance).running(), "pesée 1"))
                .thenExecute(() -> {
                    StationData d = etat(helper, balance);
                    d.set(1, new ItemStack(Items.HONEY_BOTTLE, 1));
                    helper.assertTrue(lancer(helper, med, balance), "seconde pesée");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, balance).running(), "pesée 2"))
                .thenExecute(() -> {
                    StationData b = etat(helper, balance);
                    helper.assertTrue(est(b.get(3), preparation("antalgic", 2)), "deux préparations : " + contenu(b));
                    etat(helper, isolateur).set(0, b.get(3).copy());
                    b.set(3, ItemStack.EMPTY);
                    helper.assertTrue(lancer(helper, med, isolateur), "isolement 1");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, isolateur).running(), "isolement 1"))
                .thenExecute(() -> helper.assertTrue(lancer(helper, med, isolateur), "isolement 2"))
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, isolateur).running(), "isolement 2"))
                .thenExecute(() -> {
                    StationData i = etat(helper, isolateur);
                    helper.assertTrue(est(i.get(1), substance("antalgic", 2)), "deux substances : " + contenu(i));
                    StationData g = etat(helper, gelules);
                    g.set(0, i.get(1).copy());
                    i.set(1, ItemStack.EMPTY);
                    helper.assertTrue(choisir(helper, med, gelules, indexDe(helper, "antalgic", PILULE)), "choix");
                    helper.assertTrue(lancer(helper, med, gelules), "gélules 1");
                })
                .thenExecuteAfter(10, () -> coffret.drainEnergy(Integer.MAX_VALUE))
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure"))
                .thenExecuteAfter(60, () -> {
                    StationData g = etat(helper, gelules);
                    helper.assertTrue(g.running() && g.get(1).isEmpty() && est(g.get(0), substance("antalgic", 2)),
                            "la coupure ne perd rien et ne finit rien : " + contenu(g));
                    for (int n = 0; n < 40; n++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, gelules).running(), "gélules 1"))
                .thenExecute(() -> helper.assertTrue(lancer(helper, med, gelules), "gélules 2"))
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, gelules).running(), "gélules 2"))
                .thenExecute(() -> {
                    StationData g = etat(helper, gelules);
                    helper.assertTrue(g.get(0).isEmpty() && est(g.get(1), new ItemStack(Items.POISONOUS_POTATO, 16)),
                            "seize pilules : " + contenu(g));
                    StationData f = etat(helper, flacons);
                    f.set(0, g.get(1).copy());
                    g.set(1, ItemStack.EMPTY);
                    f.set(1, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get()));
                    helper.assertTrue(lancer(helper, med, flacons), "remplissage");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, flacons).running(), "remplissage"))
                .thenExecute(() -> {
                    StationData f = etat(helper, flacons);
                    helper.assertTrue(est(f.get(2), PillFlaskItem.of(PILULE, 16)), "le flacon : " + contenu(f));
                    helper.assertTrue(etat(helper, balance).get(2).getCount() == 3, "cinq sels, deux pris");
                    scene.ranger();
                });
        seq.thenSucceed();
    }

    /** Ni recette (tables, fours, établis) ni métier de villageois ne donne une pilule ou un intermédiaire. */
    @GameTest(template = "test/plancher", batch = LOT_SEULE, timeoutTicks = 200)
    public static void seulesLesMachinesProduisentDesPilules(GameTestHelper helper) {
        List<ResourceLocation> pilules = PharmacyData.table().pills();
        helper.assertTrue(pilules.contains(new ResourceLocation("hospitals:pill_1")), "les données sont chargées");
        List<String> fautes = new ArrayList<>();
        for (Recipe<?> recette : helper.getLevel().getRecipeManager().getRecipes()) {
            ItemStack sortie = recette.getResultItem(helper.getLevel().registryAccess());
            ResourceLocation objet = ForgeRegistries.ITEMS.getKey(sortie.getItem());
            boolean pilule = pilules.contains(objet) && objet.getNamespace().equals("hospitals");
            if (pilule || sortie.is(PharmacyRegistry.PREPARATION.get()) || sortie.is(PharmacyRegistry.SUBSTANCE.get())
                    || sortie.is(PharmacyRegistry.FLASK.get())) {
                // Ouvrir un flacon d'Hospitals rend huit pilules par une procédure, pas par une recette.
                fautes.add(recette.getId() + " -> " + objet);
            }
        }
        helper.assertTrue(fautes.isEmpty(), "des recettes produisent des pilules : " + fautes);
        Villager villageois = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 3));
        RandomSource hasard = RandomSource.create(1);
        for (var metier : VillagerTrades.TRADES.entrySet()) {
            for (VillagerTrades.ItemListing[] niveau : metier.getValue().values()) {
                for (VillagerTrades.ItemListing offre : niveau) {
                    MerchantOffer echange;
                    try {
                        echange = offre.getOffer(villageois, hasard);
                    } catch (RuntimeException e) {
                        continue;
                    }
                    if (echange != null) {
                        ResourceLocation objet = ForgeRegistries.ITEMS.getKey(echange.getResult().getItem());
                        helper.assertTrue(!(objet.getNamespace().equals("hospitals") && pilules.contains(objet)),
                                metier.getKey() + " vend " + objet);
                    }
                }
            }
        }
        villageois.discard();
        helper.succeed();
    }

    /** Deux coffrets, deux balances : chacune son contenu, le courant de l'une coupé ne touche pas l'autre. */
    @GameTest(template = "test/plancher", batch = LOT_SALLES, timeoutTicks = 500)
    public static void uneStationDUnAutreCoffretNEstPasMelangee(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity un = salle(helper, StationKind.BALANCE, true);
        BlockPos coffret2 = new BlockPos(2, 1, 6);
        BlockPos balance2 = new BlockPos(4, 1, 5);
        CabinetBlockEntity deux = StationsGameTests.poserCoffret(helper, coffret2, true);
        helper.setBlock(balance2, machine(StationKind.BALANCE));
        JoueurDeTest med = medecin(scene, "DeuxMed");
        raccourcir();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    enMarche(helper, un, S);
                    enMarche(helper, deux, balance2);
                })
                .thenExecute(() -> {
                    helper.assertTrue(!StationsGameTests.dansLaSalle(helper, un, balance2), "chacun sa salle");
                    antalgiques(etat(helper, S));
                    StationData b = etat(helper, balance2);
                    helper.assertTrue(b.contents().isEmpty(), "la seconde est vide : " + contenu(b));
                    antalgiques(b);
                    helper.assertTrue(lancer(helper, med, S) && lancer(helper, med, balance2), "les deux partent");
                    deux.drainEnergy(Integer.MAX_VALUE);
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper, S).running(), "la première finit"))
                .thenExecute(() -> {
                    helper.assertTrue(est(etat(helper, S).get(3), preparation("antalgic", 1)), "première faite");
                    StationData b = etat(helper, balance2);
                    helper.assertTrue(b.running() && b.get(3).isEmpty() && b.get(0).getCount() == 2,
                            "la seconde attend le courant : " + contenu(b));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Deux familles dans un entonnoir vers un coffre : deux piles distinctes, leur famille gardée. */
    @GameTest(template = "test/plancher", batch = LOT_ENTONNOIR, timeoutTicks = 300)
    public static void lesIntermediairesPassentLesEntonnoirsSansSeMelanger(GameTestHelper helper) {
        BlockPos coffre = new BlockPos(3, 1, 3);
        BlockPos entonnoir = coffre.above();
        helper.setBlock(coffre, Blocks.CHEST);
        helper.setBlock(entonnoir, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity haut = (HopperBlockEntity) helper.getBlockEntity(entonnoir);
        haut.setItem(0, preparation("antalgic", 2));
        haut.setItem(1, preparation("antibiotic", 2));
        haut.setItem(2, substance("antalgic", 1));
        helper.startSequence()
                .thenExecuteAfter(80, () -> {
                    ChestBlockEntity bas = (ChestBlockEntity) helper.getBlockEntity(coffre);
                    helper.assertTrue(est(bas.getItem(0), preparation("antalgic", 2))
                            && est(bas.getItem(1), preparation("antibiotic", 2))
                            && est(bas.getItem(2), substance("antalgic", 1)),
                            "trois piles : " + bas.getItem(0).getTag() + " " + bas.getItem(1).getTag() + " "
                                    + bas.getItem(2).getTag());
                })
                .thenSucceed();
    }

    /** Fait F8 : douze machines pleines dans un coffret, le poids de son état sauvegardé. */
    @GameTest(template = "test/plancher", batch = LOT_POIDS, timeoutTicks = 300)
    public static void douzeStationsPesentPeuDansLeCoffret(GameTestHelper helper) {
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        List<BlockPos> places = new ArrayList<>();
        for (int x = 1; x <= 6 && places.size() < 12; x += 1) {
            places.add(new BlockPos(x, 1, 4));
            places.add(new BlockPos(x, 1, 5));
        }
        places.forEach(p -> helper.setBlock(p, machine(StationKind.BALANCE)));
        coffret.requestScan();
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret, places.toArray(BlockPos[]::new)))
                .thenExecute(() -> {
                    for (BlockPos p : places) {
                        StationData d = etat(helper, p);
                        antalgiques(d);
                        d.set(3, preparation("antalgic", 16));
                        d.set(4, new ItemStack(Items.GLASS_BOTTLE, 16));
                    }
                    try {
                        var sortie = new java.io.ByteArrayOutputStream();
                        NbtIo.writeCompressed(coffret.saveWithoutMetadata(), sortie);
                        var brut = new java.io.ByteArrayOutputStream();
                        NbtIo.write(coffret.saveWithoutMetadata(), new java.io.DataOutputStream(brut));
                        LogUtils.getLogger().info("F8 : coffret à 12 stations pleines : {} octets NBT, {} compressés",
                                brut.size(), sortie.size());
                        helper.assertTrue(brut.size() < 8192, "moins de 8 Ko : " + brut.size());
                    } catch (java.io.IOException e) {
                        helper.fail(e.toString());
                    }
                    for (BlockPos p : places) {
                        StationData d = etat(helper, p);
                        for (int i = 0; i < d.slots(); i++) {
                            d.set(i, ItemStack.EMPTY);
                        }
                    }
                })
                .thenSucceed();
    }
}
