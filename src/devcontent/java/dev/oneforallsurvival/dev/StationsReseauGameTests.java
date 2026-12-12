package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les paquets des stations (lot M5, tâche 2), côté serveur et sur les octets réellement envoyés : un geste forgé est
 * refusé (autre bloc, trop loin, sans rôle, sans courant), la liste des stations part au client à l'entrée en jeu, la
 * lecture refuse ce qui dépasse, et la casse du coffret rend le contenu de ses stations.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class StationsReseauGameTests {

    private static final String LOT_FORGE = "hopital_stations_paquet_forge";
    private static final String LOT_LISTE = "hopital_stations_paquet_liste";
    private static final String LOT_COFFRET = "hopital_stations_coffret_casse";

    private static final BlockPos C = new BlockPos(2, 1, 2);
    private static final BlockPos S = new BlockPos(4, 1, 2);

    private StationsReseauGameTests() {}

    @AfterBatch(batch = LOT_FORGE)
    public static void apresForge(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_LISTE)
    public static void apresListe(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_COFFRET)
    public static void apresCoffret(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    /** Un paquet forgé n'atteint la station que si le serveur l'aurait laissé faire par un clic : sinon rien. */
    @GameTest(template = "test/plancher", batch = LOT_FORGE, timeoutTicks = 200)
    public static void unPaquetForgeEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        StationsGameTests.Sonde sonde = StationsGameTests.brancher(StationKind.CENTRIFUGE);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, true);
        helper.setBlock(S, StationsGameTests.centrifugeuse());
        helper.setBlock(S.south(), Blocks.STONE);
        JoueurDeTest medecin = StationsGameTests.joueur(scene, "PaqMed", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "PaqCit", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 4.5));
        JoueurDeTest loin = StationsGameTests.joueur(scene, "PaqLoin", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && StationsGameTests.dansLaSalle(helper, coffret, S), "coffret en marche avec la station"))
                .thenExecute(() -> {
                    BlockPos abs = helper.absolutePos(S);
                    // témoin : le médecin à portée, courant présent
                    helper.assertTrue(HospitalPackets.handleAction(medecin.joueur(), abs, HospitalPackets.ACTION_START)
                            && sonde.actions.get() == 1, "témoin : le geste d'un médecin à portée passe");
                    // un autre bloc que la station
                    helper.assertTrue(!HospitalPackets.handleAction(medecin.joueur(), helper.absolutePos(S.south()),
                            HospitalPackets.ACTION_START) && sonde.actions.get() == 1, "un bloc qui n'est pas une station");
                    // un bloc qui n'existe pas (air)
                    helper.assertTrue(!HospitalPackets.handleAction(medecin.joueur(), helper.absolutePos(S.north()),
                            HospitalPackets.ACTION_START) && sonde.actions.get() == 1, "de l'air n'est pas une station");
                    // un citoyen
                    helper.assertTrue(!HospitalPackets.handleAction(citoyen.joueur(), abs, HospitalPackets.ACTION_START)
                            && sonde.actions.get() == 1, "un citoyen est refusé");
                    // un médecin à 20 blocs
                    Vec3 loinDeLa = helper.absoluteVec(new Vec3(4.5, 1, 22.5));
                    loin.joueur().teleportTo(loinDeLa.x, loinDeLa.y, loinDeLa.z);
                    helper.assertTrue(loin.joueur().distanceToSqr(Vec3.atCenterOf(abs)) > 15 * 15,
                            "départ : le troisième joueur est loin");
                    helper.assertTrue(!HospitalPackets.handleAction(loin.joueur(), abs, HospitalPackets.ACTION_START)
                            && sonde.actions.get() == 1, "à 20 blocs : refusé (portée " + HospitalConfig.stationReach() + ")");
                    // un geste inconnu, sans gestionnaire : refusé sans effet ; sans gestionnaire du genre : refusé
                    StationsGameTests.debrancher();
                    helper.assertTrue(!HospitalPackets.handleAction(medecin.joueur(), abs, HospitalPackets.ACTION_START),
                            "aucun geste branché : refusé");
                    StationsGameTests.ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_FORGE + "_courant", timeoutTicks = 200)
    public static void unPaquetSansCourantEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        StationsGameTests.Sonde sonde = StationsGameTests.brancher(StationKind.CENTRIFUGE);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, false);
        helper.setBlock(S, StationsGameTests.centrifugeuse());
        JoueurDeTest medecin = StationsGameTests.joueur(scene, "PaqMed", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER
                        && StationsGameTests.dansLaSalle(helper, coffret, S), "coffret sans courant avec la station"))
                .thenExecute(() -> {
                    helper.assertTrue(!HospitalPackets.handleAction(medecin.joueur(), helper.absolutePos(S),
                            HospitalPackets.ACTION_START) && sonde.actions.get() == 0, "sans courant : refusé");
                    StationsGameTests.ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Les octets partent et se relisent tels quels ; la lecture refuse une liste trop longue ou un genre inconnu. */
    @GameTest(template = "test/plancher", batch = LOT_LISTE, timeoutTicks = 200)
    public static void laListeDesStationsPartAuClientEtSeLitSansDepasser(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        JoueurDeTest arrivant = StationsGameTests.joueur(scene, "PaqListe", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        List<HospitalPackets.Catalog> recus = arrivant.stationsRecues();
        helper.assertTrue(!recus.isEmpty(), "la liste des stations part à l'entrée en jeu");
        List<StationCatalog.Entry> attendu = new ArrayList<>(StationCatalog.all().values());
        helper.assertTrue(!attendu.isEmpty(), "le serveur connaît des stations (blocs d'essai au moins)");
        helper.assertTrue(recus.get(recus.size() - 1).entries().containsAll(attendu)
                && attendu.containsAll(recus.get(recus.size() - 1).entries()),
                "la dernière liste reçue est celle du serveur : " + recus.get(recus.size() - 1).entries());
        // aller-retour des octets
        FriendlyByteBuf octets = new FriendlyByteBuf(Unpooled.buffer());
        HospitalPackets.Catalog liste = new HospitalPackets.Catalog(attendu);
        liste.encode(octets);
        helper.assertTrue(HospitalPackets.Catalog.decode(octets).equals(liste), "la liste se relit à l'identique");
        FriendlyByteBuf geste = new FriendlyByteBuf(Unpooled.buffer());
        new HospitalPackets.Action(new BlockPos(1, 2, 3), HospitalPackets.ACTION_START).encode(geste);
        helper.assertTrue(HospitalPackets.Action.decode(geste).equals(
                new HospitalPackets.Action(new BlockPos(1, 2, 3), HospitalPackets.ACTION_START)), "le geste se relit");
        // une liste trop longue annoncée, un genre inconnu : refusés à la lecture
        FriendlyByteBuf trop = new FriendlyByteBuf(Unpooled.buffer());
        trop.writeVarInt(100_000);
        boolean refuse = false;
        try {
            HospitalPackets.Catalog.decode(trop);
        } catch (DecoderException e) {
            refuse = true;
        }
        helper.assertTrue(refuse, "une liste annoncée à 100 000 stations est refusée");
        FriendlyByteBuf inconnu = new FriendlyByteBuf(Unpooled.buffer());
        inconnu.writeVarInt(1);
        inconnu.writeResourceLocation(new ResourceLocation("minecraft:stone"));
        inconnu.writeByte(99);
        inconnu.writeBoolean(false);
        refuse = false;
        try {
            HospitalPackets.Catalog.decode(inconnu);
        } catch (DecoderException e) {
            refuse = true;
        }
        helper.assertTrue(refuse, "un genre de station inconnu est refusé");
        // construire avec trop d'éléments coupe : jamais un envoi que la lecture refuse
        List<StationCatalog.Entry> beaucoup = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            beaucoup.add(new StationCatalog.Entry(new ResourceLocation("t", "b" + i), StationKind.PURIFIER, false));
        }
        helper.assertTrue(new HospitalPackets.Catalog(beaucoup).entries().size() == 128, "la liste est coupée à 128");
        scene.ranger();
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT_COFFRET, timeoutTicks = 200)
    public static void casserLeCoffretRendLeContenuDesStations(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, true);
        BlockPos a = S;
        BlockPos b = new BlockPos(6, 1, 5);
        helper.setBlock(a, StationsGameTests.centrifugeuse());
        helper.setBlock(b, StationsGameTests.centrifugeuse());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.dansLaSalle(helper, coffret, a)
                        && StationsGameTests.dansLaSalle(helper, coffret, b), "les deux stations sont dans la salle"))
                .thenExecute(() -> {
                    StationsGameTests.remplir(helper, a, 3, 1);
                    StationsGameTests.remplir(helper, b, 2, 2);
                    // le coffret emporté : rien ne se perd, tout tombe à la position de chaque bloc
                    helper.setBlock(C, Blocks.AIR);
                    helper.assertTrue(StationsGameTests.compter(helper, a, Items.GOLD_INGOT) == 5
                            && StationsGameTests.compter(helper, b, Items.IRON_INGOT) == 3,
                            "le contenu des deux stations tombe : or " + StationsGameTests.compter(helper, a, Items.GOLD_INGOT)
                                    + ", fer " + StationsGameTests.compter(helper, b, Items.IRON_INGOT));
                    // un coffret remis sur l'emplacement reprend les stations vides
                    CabinetBlockEntity neuf = StationsGameTests.poserCoffret(helper, C, true);
                    helper.assertTrue(!neuf.holdsStation(helper.absolutePos(a)), "le nouveau coffret repart de rien");
                    StationData vide = neuf.stationData(helper.absolutePos(a)).orElse(null);
                    helper.assertTrue(vide != null && vide.isEmpty(), "l'état de la station est vide");
                    scene.ranger();
                    StationsGameTests.ranger(helper.getLevel());
                })
                .thenSucceed();
    }
}
