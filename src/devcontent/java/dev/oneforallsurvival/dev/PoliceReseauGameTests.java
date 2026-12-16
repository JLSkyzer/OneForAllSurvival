package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.police.FineIssuePacket;
import dev.oneforallsurvival.police.cell.CellActionPacket;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintService.Outcome;
import dev.oneforallsurvival.police.RestraintStatePacket;
import dev.oneforallsurvival.police.StrugglePacket;
import dev.oneforallsurvival.role.RoleBook;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Le réseau de la contrainte (lot P1, tâche 5), côté serveur et sur les octets réellement envoyés : le protocole « 20 »,
 * l'état que le client apprend à la pose, à l'ouverture et à la reconnexion, la touche « se débattre » venue par son paquet
 * et relâchée quand le client se tait. Ce que le client en fait se voit dans un vrai client.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PoliceReseauGameTests {

    private static final String LOT = "police_reseau";

    private PoliceReseauGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RestraintService.useRoll(null);
        RestraintService.useClock(null);
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    /** Menotte la cible (étourdie le temps du geste) par un policier neuf. */
    private static JoueurDeTest menotte(GameTestHelper helper, SoinsGameTests.Scene s, String nom, JoueurDeTest cible) {
        JoueurDeTest police = s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(2.5, 1, 2.5));
        helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                new ItemStack(PoliceRegistry.HANDCUFFS.get())) == Outcome.DONE, "départ : menotté");
        return police;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClientEn19EstRefuse(GameTestHelper helper) {
        try {
            Field champ = SimpleChannel.class.getDeclaredField("instance");
            champ.setAccessible(true);
            Object instance = champ.get(BenchNetwork.CHANNEL);
            Method client = instance.getClass().getDeclaredMethod("tryClientVersionOnServer", String.class);
            Method serveur = instance.getClass().getDeclaredMethod("tryServerVersionOnClient", String.class);
            client.setAccessible(true);
            serveur.setAccessible(true);
            helper.assertTrue(!(Boolean) client.invoke(instance, "19") && !(Boolean) serveur.invoke(instance, "19"),
                    "le protocole « 19 » doit être refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "25") && !(Boolean) serveur.invoke(instance, "25"),
                    "le protocole « 25 », sans les écrans du carnet et de la cellule, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "26") && !(Boolean) serveur.invoke(instance, "26"),
                    "le protocole « 26 », sans le motif aux panneaux, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "27") && !(Boolean) serveur.invoke(instance, "27"),
                    "le protocole « 27 », sans les blessures à l'écran, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "28") && !(Boolean) serveur.invoke(instance, "28"),
                    "le protocole « 28 », sans les stations d'Hospitals, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "31") && !(Boolean) serveur.invoke(instance, "31"),
                    "le protocole « 31 », sans les serrures, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "32") && !(Boolean) serveur.invoke(instance, "32"),
                    "le protocole « 32 », sans le grenier, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "33") && !(Boolean) serveur.invoke(instance, "33"),
                    "le protocole « 33 », sans les alertes avec repère, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "34") && !(Boolean) serveur.invoke(instance, "34"),
                    "le protocole « 34 », sans le casino, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "35") && !(Boolean) serveur.invoke(instance, "35"),
                    "le protocole « 35 », sans la roulette, est refusé");
            helper.assertTrue(!(Boolean) client.invoke(instance, "36") && !(Boolean) serveur.invoke(instance, "36"),
                    "le protocole « 36 », sans le blackjack, est refusé");
            helper.assertTrue((Boolean) client.invoke(instance, "37") && (Boolean) serveur.invoke(instance, "37"),
                    "le protocole « 37 » est accepté");
        } catch (ReflectiveOperationException ex) {
            helper.fail("canal du mod illisible : " + ex);
        }
        helper.succeed();
    }

    /** La pose et l'ouverture partent au menotté, et à lui seul ; une reconnexion menotté le redit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leClientApprendLesMenottesEtLeurOuverture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest retour = null;
        try {
            JoueurDeTest cible = s.joueur("rs_etat", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
            JoueurDeTest temoin = s.joueur("rs_temoin", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 5.5));
            helper.assertTrue(cible.contraintesRecues().isEmpty(), "un joueur libre ne reçoit rien à la connexion");
            JoueurDeTest police = menotte(helper, s, "rs_pol", cible);
            List<RestraintStatePacket> recus = cible.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && recus.get(0).cuffed() && recus.get(0).connectedMillis() == 0L
                    && recus.get(0).escortedBy().isEmpty(), "à la pose : menotté : " + recus);
            helper.assertTrue(police.contraintesRecues().isEmpty() && temoin.contraintesRecues().isEmpty(),
                    "ni le policier ni un témoin ne reçoivent l'état");

            helper.assertTrue(RestraintService.release(cible.joueur(), RestraintService.Reason.STAFF, null), "ouvertes");
            recus = cible.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && !recus.get(0).cuffed(), "à l'ouverture : libre : " + recus);

            helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                    new ItemStack(PoliceRegistry.HANDCUFFS.get())) == Outcome.DONE, "de nouveau menotté");
            String nom = cible.joueur().getGameProfile().getName();
            cible.quitter();
            retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(3.5, 1, 2.5)));
            recus = retour.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && recus.get(0).cuffed(), "à la reconnexion : menotté : " + recus);
            helper.assertTrue(RestraintService.release(retour.joueur(), RestraintService.Reason.STAFF, null), "rangé");
        } finally {
            if (retour != null && retour.connecte()) {
                retour.quitter();
            }
            s.ranger();
        }
        helper.succeed();
    }

    private static long amendes(GameTestHelper helper, JoueurDeTest j) {
        return InvoiceRegistry.get(helper.getLevel().getServer()).owedBy(j.uuid()).stream()
                .filter(i -> "fine".equals(i.payeeKind())).count();
    }

    /** Un paquet forgé sans le carnet en main, par un citoyen ou de trop loin ne dresse rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansCarnetEnMainLePaquetNeDresseRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest cible = null;
        try {
            JoueurDeTest police = s.joueur("rs_carnet", RoleBook.POLICE_ROLE_ID, new Vec3(1.5, 1, 2.5));
            cible = s.joueur("rs_cite", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
            JoueurDeTest civil = s.joueur("rs_civil", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
            police.joueur().getInventory().clearContent();
            FineIssuePacket demande = new FineIssuePacket(cible.joueur().getId(), "", "Tags", 20L);
            police.envoyer(demande);
            helper.assertTrue(amendes(helper, cible) == 0L, "sans carnet : rien");
            civil.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PoliceRegistry.FINE_BOOK.get()));
            civil.envoyer(demande);
            helper.assertTrue(amendes(helper, cible) == 0L, "un citoyen avec un carnet : rien");
            police.joueur().setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PoliceRegistry.FINE_BOOK.get()));
            police.envoyer(new FineIssuePacket(999_999, "", "Tags", 20L));
            Vec3 loin = helper.absoluteVec(new Vec3(1.5, 30, 2.5));
            police.joueur().teleportTo(loin.x, loin.y, loin.z);
            police.envoyer(demande);
            helper.assertTrue(amendes(helper, cible) == 0L, "de trop loin : rien");
            Vec3 pres = helper.absoluteVec(new Vec3(1.5, 1, 2.5));
            police.joueur().teleportTo(pres.x, pres.y, pres.z);
            police.envoyer(demande);
            helper.assertTrue(amendes(helper, cible) == 1L, "témoin : carnet en main et à portée, elle est dressée");
        } finally {
            if (cible != null) {
                InvoiceRegistry registre = InvoiceRegistry.get(helper.getLevel().getServer());
                for (var i : registre.owedBy(cible.uuid())) {
                    registre.cancel(i.id(), System.currentTimeMillis());
                }
                HeldGoods.get(helper.getLevel().getServer()).takePending(cible.uuid());
            }
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * La porte fermée à clé : avec un menotté derrière, le clic ouvre l'écran et la porte reste fermée ; le paquet venu
     * de loin ou d'un citoyen ne fait rien ; à portée il incarcère puis libère ; sans personne la porte s'ouvre.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPorteOuvreLEcranEtLePaquetEstRevalide(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest detenu = null;
        try {
            JoueurDeTest police = CelluleGameTests.officier(s, "rs_porte", 2.5);
            detenu = CelluleGameTests.citoyen(s, "rs_det", 2.5, 2, 2.5);
            JoueurDeTest civil = CelluleGameTests.citoyen(s, "rs_pas", 0.5, 1, 3.5);
            PorteCelluleGameTests.salle(helper);
            // Le policier est devant la porte, du côté opposé à la pièce (la porte est dans la paroi ouest).
            CelluleGameTests.placer(helper, police, 0.5, 1, 2.5);
            ServerLevel level = helper.getLevel();
            BlockPos porte = helper.absolutePos(CelluleGameTests.DOOR);
            ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(level, porte, true);
            CelluleGameTests.menotter(helper, police, detenu);
            ServerPlayer agent = police.joueur();
            BlockHitResult clic = new BlockHitResult(Vec3.atCenterOf(porte), Direction.EAST, porte, false);
            agent.gameMode.useItemOn(agent, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, clic);
            helper.assertTrue(!level.getBlockState(porte).getValue(DoorBlock.OPEN), "un menotté dedans : l'écran, pas la porte");

            CellActionPacket incarcerer = new CellActionPacket(porte, CellActionPacket.Action.JAIL,
                    detenu.joueur().getId(), 5);
            civil.envoyer(incarcerer);
            Vec3 loin = helper.absoluteVec(new Vec3(0.5, 30, 2.5));
            agent.teleportTo(loin.x, loin.y, loin.z);
            police.envoyer(incarcerer);
            police.envoyer(new CellActionPacket(porte, CellActionPacket.Action.OPEN, 0, 0));
            helper.assertTrue(!CellService.isJailed(detenu.joueur())
                    && !level.getBlockState(porte).getValue(DoorBlock.OPEN), "citoyen ou de loin : rien");
            Vec3 pres = helper.absoluteVec(new Vec3(0.5, 1, 2.5));
            agent.teleportTo(pres.x, pres.y, pres.z);
            police.envoyer(incarcerer);
            helper.assertTrue(CellService.isJailed(detenu.joueur()), "à portée : incarcéré");
            police.envoyer(new CellActionPacket(porte, CellActionPacket.Action.OPEN, 0, 0));
            helper.assertTrue(level.getBlockState(porte).getValue(DoorBlock.OPEN)
                    && level.getBlockState(porte).getValue(CellDoorBlock.LOCKED), "ouverte sans être déverrouillée");
            agent.gameMode.useItemOn(agent, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, clic);
            helper.assertTrue(!level.getBlockState(porte).getValue(DoorBlock.OPEN), "un clic la referme");
            police.envoyer(new CellActionPacket(porte, CellActionPacket.Action.RELEASE, detenu.joueur().getId(), 0));
            helper.assertTrue(!CellService.isJailed(detenu.joueur()), "libéré par le paquet");
            ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(level, porte, true);
            agent.gameMode.useItemOn(agent, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, clic);
            helper.assertTrue(level.getBlockState(porte).getValue(DoorBlock.OPEN), "plus personne : la porte s'ouvre");
        } finally {
            if (detenu != null) {
                CellService.release(detenu.joueur(), CellService.CellRelease.STAFF, null);
                RestraintService.release(detenu.joueur(), RestraintService.Reason.STAFF, null);
            }
            s.ranger();
        }
        helper.succeed();
    }

    /** La touche entre par le paquet du client ; celle d'un joueur libre est ignorée ; le relâchement l'arrête. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laToucheVientParLePaquet(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest cible = s.joueur("rs_touche", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
            JoueurDeTest libre = s.joueur("rs_libre", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 5.5));
            menotte(helper, s, "rs_pol2", cible);
            libre.envoyer(new StrugglePacket(true));
            helper.assertTrue(!RestraintService.isStruggling(libre.joueur()), "un joueur libre ne se débat pas");
            cible.envoyer(new StrugglePacket(true));
            helper.assertTrue(RestraintService.isStruggling(cible.joueur()), "touche maintenue : il se débat");
            cible.envoyer(new StrugglePacket(false));
            helper.assertTrue(!RestraintService.isStruggling(cible.joueur()), "relâchée : il ne se débat plus");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un client qui se tait 2 s ne se débat plus ; redite, la touche compte de nouveau. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void sansNouvelleDeuxSecondesLaToucheEstRelachee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest cible = s.joueur("rs_muet", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
        menotte(helper, s, "rs_pol3", cible);
        ServerPlayer p = cible.joueur();
        // Le tirage reste trop haut pendant l'attente : le tic du serveur échantillonne lui aussi.
        RestraintService.useRoll(() -> 99.9);
        cible.envoyer(new StrugglePacket(true));
        helper.startSequence()
                .thenIdle(RestraintService.STRUGGLE_TIMEOUT_TICKS - 5)
                .thenExecute(() -> helper.assertTrue(RestraintService.isStruggling(p), "avant 2 s : encore tenue"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(!RestraintService.isStruggling(p), "après 2 s de silence : relâchée");
                    RestraintService.useRoll(() -> 0.0);
                    RestraintService.sample(helper.getLevel().getServer(), System.currentTimeMillis());
                    helper.assertTrue(Restraint.isCuffed(p), "même avec un tirage heureux : toujours menotté");
                    cible.envoyer(new StrugglePacket(true));
                    RestraintService.sample(helper.getLevel().getServer(), System.currentTimeMillis());
                    helper.assertTrue(!Restraint.isCuffed(p), "touche redite et tirage heureux : libéré");
                    RestraintService.useRoll(null);
                    s.ranger();
                })
                .thenSucceed();
    }
}
