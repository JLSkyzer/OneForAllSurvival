package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.machine.MachineEnergyStorage;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alarm.AlarmTransmitterBlockEntity;
import dev.oneforallsurvival.police.alert.AlertKind;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.lock.LockpickService;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le transmetteur d'alarme (cahier du policier, feature 65 ; lot P5, tâche 4) : machine électrique sans usure, qui alerte
 * les policiers au front montant d'un signal de redstone, et seulement sous courant. Le courant d'essai est poussé dans sa
 * réserve (4 FE par tick) ; une coupure vide la réserve en une demi-seconde. Un lot par essai : les alertes sont globales.
 */
@GameTestHolder("p5")
@PrefixGameTestTemplate(false)
public final class AlarmeGameTests {

    private static final String LOT = "police_alarme";
    private static final BlockPos ALARME = new BlockPos(3, 1, 3);
    private static final BlockPos SIGNAL = new BlockPos(3, 1, 2);
    private static final String POLICE = RoleBook.POLICE_ROLE_ID;

    private AlarmeGameTests() {}

    @AfterBatch(batch = LOT + "_a")
    public static void apresA(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_b")
    public static void apresB(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_c")
    public static void apresC(ServerLevel level) {
        nettoyer(level);
    }

    @AfterBatch(batch = LOT + "_d")
    public static void apresD(ServerLevel level) {
        nettoyer(level);
    }

    private static void nettoyer(ServerLevel level) {
        RoleAlerts.clear();
        LockpickService.useRolls(null);
        SoinsGameTests.apres(level);
    }

    private static AlarmTransmitterBlockEntity poser(GameTestHelper helper, BlockPos pos, String etiquette) {
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, PoliceRegistry.ALARM_TRANSMITTER.get().defaultBlockState());
        helper.assertTrue(helper.getBlockEntity(pos) instanceof AlarmTransmitterBlockEntity, "pas de transmetteur");
        AlarmTransmitterBlockEntity be = (AlarmTransmitterBlockEntity) helper.getBlockEntity(pos);
        be.setLabel(etiquette);
        return be;
    }

    /** Le courant d'essai : de quoi remplir la réserve (un tick de consommation de plus qu'elle ne vide). */
    private static void alimenter(AlarmTransmitterBlockEntity be) {
        ((MachineEnergyStorage) be.energy()).setStored(AlertConfig.alarmCapacity());
    }

    /** Le journal est commun à tout le serveur d'essai : chaque essai compte les lignes écrites depuis son départ. */
    private static long avant;

    private static long lignesAlarme(GameTestHelper helper) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .filter(e -> e.action() == PoliceAction.ALARM).count();
    }

    /** Sans courant, le signal ne déclenche rien : ni alerte, ni ligne au journal ; et il le dit, muet, à la main. */
    @GameTest(template = "test/plancher", batch = LOT + "_a")
    public static void sansCourantIlResteMuet(GameTestHelper helper) {
        avant = lignesAlarme(helper);
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest police = MenottesGameTests.joueur(s, "al_mp", POLICE, 5.5, 5.5);
        AlarmTransmitterBlockEntity be = poser(helper, ALARME, "Bijouterie");
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.NO_POWER, "sans courant : " + be.state());
                    police.composantsRecus();
                    helper.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    helper.assertTrue(RoleAlerts.open(POLICE).isEmpty(), "aucune alerte : " + RoleAlerts.open());
                    helper.assertTrue(lignesAlarme(helper) - avant == 0, "rien au journal");
                    AlertMarkersPacket vu = police.alertesRecues().isEmpty() ? null : police.alertesRecues().get(0);
                    helper.assertTrue(vu == null, "aucun repère chez le policier");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Sous courant : un front montant ouvre l'alerte, sous le nom du transmetteur ; un second signal trop tôt, rien ; pas d'usure. */
    @GameTest(template = "test/plancher", batch = LOT + "_b", timeoutTicks = 300)
    public static void sousCourantIlAlerteLesPoliciersUneFoisParDelai(GameTestHelper helper) {
        avant = lignesAlarme(helper);
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        // Le policier à plus de six blocs du transmetteur : arrivé sur place, il prendrait l'alerte en charge de lui-même.
        JoueurDeTest police = MenottesGameTests.joueur(s, "al_bp", POLICE, 12.5, 12.5);
        JoueurDeTest habitant = SerrureGameTests.citoyen(s, "al_bh", 6.5, 6.5);
        AlarmTransmitterBlockEntity be = poser(helper, ALARME, "Bijouterie");
        helper.startSequence()
                .thenExecuteFor(6, () -> alimenter(be))
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.RUNNING, "sous courant : " + be.state());
                    police.composantsRecus();
                    habitant.composantsRecus();
                    police.alertesRecues();
                    helper.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                    helper.assertTrue(RoleAlerts.open(POLICE).size() == 1
                            && RoleAlerts.open(POLICE).get(0).kind() == AlertKind.ALARM
                            && "Bijouterie".equals(RoleAlerts.open(POLICE).get(0).label()),
                            "une alerte « Bijouterie » : " + RoleAlerts.open());
                    helper.assertTrue(lignesAlarme(helper) - avant == 1, "une ligne au journal");
                    helper.assertTrue(habitant.composantsRecus().stream().noneMatch(c ->
                            c.getString().contains("Bijouterie")), "l'habitant ne lit rien");
                    // Un second front trop tôt : retiré puis remis.
                    helper.setBlock(SIGNAL, Blocks.AIR);
                    helper.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                    helper.assertTrue(RoleAlerts.open(POLICE).size() == 1, "le délai tient : " + RoleAlerts.open());
                })
                .thenExecuteFor(6, () -> alimenter(be))
                .thenExecute(() -> {
                    List<AlertMarkersPacket> vus = police.alertesRecues();
                    helper.assertTrue(!vus.isEmpty() && vus.get(vus.size() - 1).markers().size() == 1
                            && vus.get(vus.size() - 1).markers().get(0).kind() == AlertKind.ALARM
                            && vus.get(vus.size() - 1).markers().get(0).label().equals("Bijouterie"),
                            "le policier a le repère nommé : " + vus);
                    helper.assertTrue(be.condition() >= 100.0, "sans usure : " + be.condition());
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Une coupure de courant le rend muet en une demi-seconde, même s'il marchait un instant plus tôt. */
    @GameTest(template = "test/plancher", batch = LOT + "_c", timeoutTicks = 300)
    public static void laCoupureLeRendMuet(GameTestHelper helper) {
        avant = lignesAlarme(helper);
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MenottesGameTests.joueur(s, "al_cp", POLICE, 5.5, 5.5);
        AlarmTransmitterBlockEntity be = poser(helper, ALARME, "");
        be.setOwner(java.util.UUID.nameUUIDFromBytes("proprio".getBytes()), "Marc");
        helper.startSequence()
                .thenExecuteFor(6, () -> alimenter(be))
                .thenExecute(() -> helper.assertTrue(be.state() == MachineState.RUNNING, "il tourne : " + be.state()))
                // plus de courant : la réserve de 40 FE se vide en 10 ticks
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.NO_POWER, "coupé : " + be.state());
                    helper.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                    helper.assertTrue(RoleAlerts.open(POLICE).isEmpty(), "muet après la coupure : " + RoleAlerts.open());
                    helper.assertTrue(lignesAlarme(helper) - avant == 0, "rien au journal");
                    helper.assertTrue(be.displayName().equals("Marc"), "sans étiquette : le nom du propriétaire");
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Un coffre crocheté émet le signal de la serrure forcée : le transmetteur voisin alerte les policiers. */
    @GameTest(template = "test/plancher", batch = LOT + "_d", timeoutTicks = 400)
    public static void uneSerrureCrocheteeDeclencheLAlarme(GameTestHelper helper) {
        avant = lignesAlarme(helper);
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        BlockPos coffre = SerrureGameTests.coffre(helper, new BlockPos(3, 1, 5));
        AlarmTransmitterBlockEntity be = poser(helper, new BlockPos(4, 1, 5), "Boutique");
        ServerPlayer proprio = SerrureGameTests.citoyen(s, "al_dp", 6.5, 6.5).joueur();
        ServerPlayer voleur = SerrureGameTests.citoyen(s, "al_dv", 2.5, 2.5).joueur();
        MenottesGameTests.joueur(s, "al_dpol", POLICE, 8.5, 8.5);
        SerrureGameTests.poser(helper, proprio, coffre);
        helper.startSequence()
                .thenExecuteFor(6, () -> alimenter(be))
                .thenExecute(() -> {
                    LockpickService.useRolls(() -> 0.0);
                    MenottesGameTests.enMain(voleur, new ItemStack(PoliceRegistry.LOCKPICK.get()));
                    for (int k = 0; k < 10; k++) {
                        voleur.doTick();
                    }
                    voleur.getCooldowns().removeCooldown(PoliceRegistry.LOCKPICK.get());
                    voleur.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(coffre));
                    SerrureGameTests.clic(voleur, coffre);
                    for (int k = 0; k < 130; k++) {
                        voleur.doTick();
                    }
                    helper.assertTrue(RoleAlerts.open(POLICE).stream().anyMatch(a -> a.kind() == AlertKind.ALARM
                            && "Boutique".equals(a.label())), "l'alarme part avec la serrure forcée : " + RoleAlerts.open());
                    helper.assertTrue(lignesAlarme(helper) - avant == 1, "une ligne ALARM au journal");
                    voleur.closeContainer();
                    SerrureGameTests.oublier(level, coffre);
                })
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /**
     * Cahier du policier, §3 : le transmetteur et l'enregistreur sont des machines électriques du socle, fabriquées à
     * l'établi d'ingénieur (celui par défaut : aucun des établis de métier ne les réclame).
     */
    @GameTest(template = "test/plancher", batch = LOT + "_f")
    public static void lesMachinesDeLAlarmeSeFabriquentALEtabliDIngenieur(GameTestHelper helper) {
        var recettes = helper.getLevel().getRecipeManager();
        for (String id : new String[] {"alarm_transmitter", "passage_recorder"}) {
            var cle = new net.minecraft.resources.ResourceLocation("oneforallsurvival", id);
            var objet = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(cle);
            helper.assertTrue(objet != null && objet != net.minecraft.world.item.Items.AIR, id + " est un objet du mod");
            // Une recette d'établi quitte la table : elle vit dans le catalogue de l'établi qui la fabrique.
            helper.assertTrue(recettes.byKey(cle).isEmpty(), id + " n'est plus sur la table");
            helper.assertTrue(dev.oneforallsurvival.bench.BenchCatalog.current().kindOf(cle).orElse(null)
                    == dev.oneforallsurvival.bench.BenchKind.ENGINEER, id + " se fabrique à l'établi d'ingénieur");
        }
        helper.succeed();
    }
}
