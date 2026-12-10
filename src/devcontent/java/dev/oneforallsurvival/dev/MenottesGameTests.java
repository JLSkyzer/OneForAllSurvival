package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.trade.TradeService;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintRules;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintService.Outcome;
import dev.oneforallsurvival.police.StunEffect;
import dev.oneforallsurvival.police.SurrenderRequests;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les menottes, la clé, la reddition et la lutte (lot P1, tâche 4), par les vrais chemins du serveur : le clic droit de
 * l'objet sur un joueur, la commande de reddition, la clé, la mort. Le délai en temps connecté a son lot
 * ({@link MenottesTempsGameTests}).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MenottesGameTests {

    private static final String LOT = "police_menottes";

    private MenottesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RestraintService.useRoll(null);
        RestraintService.useClock(null);
        RestraintService.reset();
        PoliceRestraints.useCuffs(null);
        SoinsGameTests.apres(level);
    }

    static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, String role, double x, double z) {
        return s.joueur(nom, role, new Vec3(x, 1, z));
    }

    static void enMain(ServerPlayer p, ItemStack pile) {
        SoinsReservesGameTests.enMain(p, pile);
    }

    /** Un policier qui tient des menottes, une cible étourdie : le chemin du clic droit de l'objet. */
    static Outcome menotterUnEtourdi(ServerPlayer police, ServerPlayer cible, ItemStack menottes) {
        enMain(police, menottes);
        StunEffect.apply(cible, 400);
        Outcome sortie = RestraintService.cuff(police, cible, InteractionHand.MAIN_HAND);
        StunEffect.remove(cible);
        return sortie;
    }

    static List<PoliceJournal.Entry> lignes(GameTestHelper helper, PoliceAction action, ServerPlayer cible) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .filter(e -> e.action() == action && cible.getUUID().equals(e.target())).toList();
    }

    static List<CriminalRecords.Line> casier(GameTestHelper helper, ServerPlayer cible, PoliceAction action) {
        return CriminalRecords.get(helper.getLevel().getServer()).lines(cible.getUUID()).stream()
                .filter(l -> l.action() == action).toList();
    }

    private static AABB boite(GameTestHelper helper) {
        BlockPos a = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos b = helper.absolutePos(new BlockPos(8, 6, 8));
        return new AABB(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    static List<ItemEntity> auSol(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite(helper));
    }

    private static int compte(ServerPlayer p, Item objet) {
        int n = 0;
        for (ItemStack pile : p.getInventory().items) {
            if (pile.is(objet)) {
                n += pile.getCount();
            }
        }
        for (ItemStack pile : p.getInventory().offhand) {
            if (pile.is(objet)) {
                n += pile.getCount();
            }
        }
        return n;
    }

    private static BlockHitResult surLeBloc(GameTestHelper helper, int x, int y, int z) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
    }

    // --- Poser -----------------------------------------------------------------------------------------------------

    /** §7 du cahier : un joueur debout qui ne s'est pas rendu n'est pas menotté ; il reçoit une demande, rien n'est posé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void onNeMenottePasUnJoueurDeboutQuiNeSEstPasRendu(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_pol", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_deb", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            enMain(police.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2));
            cible.composantsRecus();
            Outcome sortie = RestraintService.cuff(police.joueur(), cible.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(sortie == Outcome.ASKED, "debout : une demande, pas de menottes : " + sortie);
            helper.assertTrue(!Restraint.isCuffed(cible.joueur())
                    && PoliceRestraints.level(cible.joueur()) == RestraintRules.Level.FREE, "rien n'est posé");
            helper.assertTrue(police.joueur().getMainHandItem().getCount() == 2, "les menottes restent en main");
            List<String> commandes = cible.composantsRecus().stream()
                    .flatMap(c -> JoueurDeTest.commandes(c).stream()).toList();
            helper.assertTrue(commandes.stream().anyMatch(c -> c.startsWith("/police surrender ")),
                    "la cible lit un lien « Se rendre » : " + commandes);
            helper.assertTrue(lignes(helper, PoliceAction.SURRENDER_ASKED, cible.joueur()).size() == 1
                    && lignes(helper, PoliceAction.CUFF, cible.joueur()).isEmpty(),
                    "une ligne de demande au journal, aucune de menottes");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Le clic droit des menottes sur un étourdi les pose : l'objet quitte la main (une seule), l'état porte la pile, le
     * policier et le temps zéro ; marche à 40 % ; une ligne au journal et au casier ; les deux sont prévenus.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unEtourdiSeMenotte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_pe", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_ce", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            double marche = cible.joueur().getAttributeValue(Attributes.MOVEMENT_SPEED);
            ItemStack menottes = new ItemStack(PoliceRegistry.HANDCUFFS.get(), 3);
            menottes.setHoverName(Component.literal("Menottes de Moore"));
            enMain(police.joueur(), menottes);
            StunEffect.apply(cible.joueur(), 400);
            police.clesRecues();
            cible.clesRecues();
            InteractionResult r = police.joueur().interactOn(cible.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(r.consumesAction(), "le clic droit est pris en charge : " + r);
            ServerPlayer p = cible.joueur();
            helper.assertTrue(Restraint.isCuffed(p) && PoliceRestraints.level(p) == RestraintRules.Level.CUFFED,
                    "menotté");
            helper.assertTrue(police.joueur().getMainHandItem().getCount() == 2, "une paire quitte la main : "
                    + police.joueur().getMainHandItem());
            Restraint etat = Restraint.read(p).orElseThrow();
            helper.assertTrue(etat.by().equals(police.uuid()) && etat.connectedMillis() == 0L
                    && etat.cuffs().is(PoliceRegistry.HANDCUFFS.get()) && etat.cuffs().getCount() == 1
                    && etat.cuffs().getHoverName().getString().equals("Menottes de Moore"),
                    "état : policier, zéro, pile renommée gardée : " + etat.cuffs());
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)
                    - marche * (1 - RestraintRules.CUFFED_SLOWNESS) * (1 - RestraintRules.STUNNED_SLOWNESS)) < 1e-6,
                    "marche : étourdi (20 %) et menotté (40 %) : " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
            StunEffect.remove(p);
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)
                    - marche * (1 - RestraintRules.CUFFED_SLOWNESS)) < 1e-6, "menotté seul : 40 % de la marche");
            helper.assertTrue(cible.clesRecues().contains("message.oneforallsurvival.police.cuffed_you"),
                    "la cible est prévenue");
            helper.assertTrue(police.clesRecues().contains("message.oneforallsurvival.police.cuffed_other"),
                    "le policier est prévenu");
            helper.assertTrue(lignes(helper, PoliceAction.CUFF, p).size() == 1
                    && lignes(helper, PoliceAction.CUFF, p).get(0).author().equals(police.uuid()),
                    "une ligne au journal, signée du policier");
            helper.assertTrue(casier(helper, p, PoliceAction.CUFF).size() == 1, "une ligne au casier");
            String pose = casier(helper, p, PoliceAction.CUFF).get(0).text();
            helper.assertTrue(pose.equals("menotté (étourdi)"), "le casier dit la pose des menottes : " + pose);
            // Déjà menotté : refus, rien ne repart de la main.
            Outcome encore = RestraintService.cuff(police.joueur(), p, InteractionHand.MAIN_HAND);
            helper.assertTrue(encore == Outcome.ALREADY && police.joueur().getMainHandItem().getCount() == 2,
                    "déjà menotté : " + encore);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Un joueur qui se rend se menotte : par la commande du lien, la cible acceptant elle-même, aussitôt. Le code est
     * refusé à un autre joueur, valable à 30 s moins un tic et refusé à 30 s. Trop loin, rien ne se pose.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unJoueurQuiSeRendSeMenotte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_sp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_sc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            JoueurDeTest autre = joueur(s, "me_sa", RoleBook.DEFAULT_ROLE_ID, 5.5, 5.5);
            ServerPlayer pol = police.joueur();

            // Le délai, au tic près, par les règles : 599 tics passe, 600 non, et pas pour un autre.
            long t0 = 100_000L;
            String code = SurrenderRequests.ask(pol, cible.joueur(), t0);
            helper.assertTrue(SurrenderRequests.accept(autre.joueur(), code, t0 + 10).isEmpty(),
                    "un autre joueur ne peut pas accepter");
            helper.assertTrue(SurrenderRequests.accept(cible.joueur(), code, t0 + 600).isEmpty(),
                    "à 30 s : refusé");
            code = SurrenderRequests.ask(pol, cible.joueur(), t0);
            Optional<java.util.UUID> accepte = SurrenderRequests.accept(cible.joueur(), code, t0 + 599);
            helper.assertTrue(accepte.isPresent() && accepte.get().equals(police.uuid()), "à 30 s moins un tic : accepté");
            helper.assertTrue(SurrenderRequests.accept(cible.joueur(), code, t0 + 5).isEmpty(),
                    "un code ne sert qu'une fois");

            // Le chemin réel : le lien du chat, la commande lancée par la cible (niveau 0).
            enMain(pol, new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2));
            cible.composantsRecus();
            helper.assertTrue(RestraintService.cuff(pol, cible.joueur(), InteractionHand.MAIN_HAND) == Outcome.ASKED,
                    "demande");
            String commande = cible.composantsRecus().stream().flatMap(c -> JoueurDeTest.commandes(c).stream())
                    .filter(c -> c.startsWith("/police surrender ")).findFirst().orElseThrow();
            // Trop loin : la cible s'éloigne, la demande échoue (et se consomme), le policier garde ses menottes.
            cible.joueur().moveTo(helper.absoluteVec(new Vec3(7.5, 1, 7.5)));
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    cible.joueur().createCommandSourceStack(), commande.substring(1));
            helper.assertTrue(!Restraint.isCuffed(cible.joueur()) && pol.getMainHandItem().getCount() == 2,
                    "trop loin : rien ne se pose");
            cible.joueur().moveTo(helper.absoluteVec(new Vec3(3.5, 1, 2.5)));
            helper.assertTrue(RestraintService.cuff(pol, cible.joueur(), InteractionHand.MAIN_HAND) == Outcome.ASKED,
                    "nouvelle demande");
            String neuf = cible.composantsRecus().stream().flatMap(c -> JoueurDeTest.commandes(c).stream())
                    .filter(c -> c.startsWith("/police surrender ")).findFirst().orElseThrow();
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    autre.joueur().createCommandSourceStack(), neuf.substring(1));
            helper.assertTrue(!Restraint.isCuffed(cible.joueur()), "la commande d'un autre joueur ne menotte personne");
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    cible.joueur().createCommandSourceStack(), neuf.substring(1));
            helper.assertTrue(Restraint.isCuffed(cible.joueur()) && pol.getMainHandItem().getCount() == 1,
                    "la cible se rend : menottée, une paire de moins");
            helper.assertTrue(lignes(helper, PoliceAction.SURRENDERED, cible.joueur()).size() == 1
                    && lignes(helper, PoliceAction.CUFF, cible.joueur()).size() == 1, "reddition puis menottes au journal");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Ce qu'un menotté ne fait pas -------------------------------------------------------------------------------

    /**
     * Review Focus 3, avec de vraies menottes : un menotté ne jette rien (touche Q, Ctrl+Q, hors de l'écran), n'échange pas
     * ses mains, ne mange pas, n'ouvre ni bourse, ni téléphone, ni coffre, ne monte pas dans un bateau, ne fait aucun
     * échange, ne pose ni ne casse. Chaque objet est dans sa case à la fin ; le témoin libre fait les gestes.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMenotteNeSeSertDeRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_np", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest menotte = joueur(s, "me_nm", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            JoueurDeTest libre = joueur(s, "me_nl", RoleBook.DEFAULT_ROLE_ID, 5.5, 5.5);
            ServerPlayer p = menotte.joueur();
            helper.assertTrue(menotterUnEtourdi(police.joueur(), p, new ItemStack(PoliceRegistry.HANDCUFFS.get()))
                    == Outcome.DONE, "départ : menotté");

            // Jets.
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
            p.drop(false);
            p.drop(true);
            p.inventoryMenu.clicked(36, 0, ClickType.THROW, p);
            p.inventoryMenu.clicked(36, 1, ClickType.THROW, p);
            helper.assertTrue(auSol(helper).isEmpty() && p.getInventory().getItem(0).getCount() == 5
                    && compte(p, Items.DIAMOND) == 5, "jets : rien au sol, 5 diamants dans leur case : "
                    + p.getInventory().getItem(0) + " au sol " + auSol(helper).size());
            // Les diamants vont hors de la barre : la suite met autre chose en main sans les écraser.
            p.getInventory().setItem(9, p.getInventory().removeItemNoUpdate(0));

            // Mains.
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.EMERALD));
            p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            helper.assertTrue(p.getMainHandItem().is(Items.DIAMOND) && p.getOffhandItem().is(Items.EMERALD),
                    "les mains ne s'échangent pas");

            // Manger, bourse, téléphone.
            enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
            p.startUsingItem(InteractionHand.MAIN_HAND);
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!p.isUsingItem() && p.getMainHandItem().getCount() == 2, "la pomme n'est pas mangée");
            enMain(p, new ItemStack(EconomyRegistry.PURSE.get()));
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(p.containerMenu == p.inventoryMenu, "la bourse ne s'ouvre pas");
            enMain(p, new ItemStack(PhoneRegistry.PHONE.get()));
            InteractionResult tel = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!tel.consumesAction() && p.getMainHandItem().is(PhoneRegistry.PHONE.get()),
                    "le téléphone ne s'ouvre pas : " + tel);
            enMain(p, ItemStack.EMPTY);

            // Coffre, bateau.
            helper.setBlock(new BlockPos(4, 1, 6), Blocks.CHEST);
            InteractionResult coffre = p.gameMode.useItemOn(p, p.serverLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    surLeBloc(helper, 4, 1, 6));
            helper.assertTrue(p.containerMenu == p.inventoryMenu, "le coffre ne s'ouvre pas : " + coffre);
            Boat bateau = new Boat(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 6.5)).x,
                    helper.absoluteVec(new Vec3(1.5, 1, 6.5)).y, helper.absoluteVec(new Vec3(1.5, 1, 6.5)).z);
            helper.getLevel().addFreshEntity(bateau);
            PlayerInteractEvent.EntityInteract monter = new PlayerInteractEvent.EntityInteract(p,
                    InteractionHand.MAIN_HAND, bateau);
            MinecraftForge.EVENT_BUS.post(monter);
            helper.assertTrue(monter.isCanceled(), "le menotté ne monte pas dans un bateau");
            PlayerInteractEvent.EntityInteract montreLibre = new PlayerInteractEvent.EntityInteract(libre.joueur(),
                    InteractionHand.MAIN_HAND, bateau);
            MinecraftForge.EVENT_BUS.post(montreLibre);
            helper.assertTrue(!montreLibre.isCanceled(), "témoin : un joueur libre monte");
            bateau.discard();

            // Échange, pose, casse.
            helper.assertTrue(TradeService.request(p, libre.joueur()) == TradeService.RequestResult.BUSY,
                    "aucun échange proposé par un menotté");
            helper.assertTrue(TradeService.request(libre.joueur(), p) == TradeService.RequestResult.BUSY,
                    "aucun échange proposé à un menotté");
            helper.assertTrue(TradeService.request(libre.joueur(), police.joueur()) == TradeService.RequestResult.SENT,
                    "témoin : deux joueurs libres se proposent un échange");
            TradeService.deny(police.joueur(), libre.joueur());
            enMain(p, new ItemStack(Items.STONE, 4));
            InteractionResult pose = p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                    surLeBloc(helper, 5, 0, 4));
            helper.assertTrue(!pose.consumesAction() && p.getMainHandItem().getCount() == 4, "aucun bloc posé");
            helper.setBlock(new BlockPos(6, 1, 1), Blocks.STONE);
            helper.assertTrue(!p.gameMode.destroyBlock(helper.absolutePos(new BlockPos(6, 1, 1)))
                    && helper.getBlockState(new BlockPos(6, 1, 1)).is(Blocks.STONE), "aucun bloc cassé");
            helper.assertTrue(p.getInventory().getItem(9).is(Items.DIAMOND) && p.getInventory().getItem(9).getCount() == 5
                    && p.getOffhandItem().is(Items.EMERALD) && p.getMainHandItem().is(Items.STONE)
                    && p.getMainHandItem().getCount() == 4,
                    "chaque objet est resté dans sa case : " + p.getInventory().getItem(9) + " " + p.getOffhandItem() + " "
                            + p.getMainHandItem());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Ouvrir ----------------------------------------------------------------------------------------------------

    /**
     * La clé ouvre les menottes et les rend à celui qui la tient, dans son inventaire ; la clé reste. Dans toutes les
     * mains : un policier, puis un citoyen sur un autre menotté. Sans menottes, rien. Une ligne à chaque ouverture.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCleRendLesMenottesAQuiLaTient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_kp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest premier = joueur(s, "me_k1", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            JoueurDeTest second = joueur(s, "me_k2", RoleBook.DEFAULT_ROLE_ID, 3.5, 4.5);
            JoueurDeTest passant = joueur(s, "me_kc", RoleBook.DEFAULT_ROLE_ID, 5.5, 3.5);
            ServerPlayer pol = police.joueur();
            helper.assertTrue(menotterUnEtourdi(pol, premier.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2))
                    == Outcome.DONE
                    && menotterUnEtourdi(pol, second.joueur(), pol.getMainHandItem()) == Outcome.DONE,
                    "départ : deux menottés");
            ServerPlayer a = premier.joueur();
            ServerPlayer b = second.joueur();
            helper.assertTrue(a.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().stream()
                    .anyMatch(m -> m.getName().contains("cuffed")), "la lenteur du menotté est posée");
            // Témoin : la clé sur quelqu'un qui n'est pas menotté ne fait rien.
            enMain(passant.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
            passant.joueur().interactOn(police.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(compte(passant.joueur(), PoliceRegistry.HANDCUFFS.get()) == 0, "libre : rien");

            // Un policier ouvre le premier : les menottes entrent dans son inventaire, la clé reste.
            int avant = compte(pol, PoliceRegistry.HANDCUFFS.get());
            enMain(pol, new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
            pol.interactOn(a, InteractionHand.MAIN_HAND);
            helper.assertTrue(!Restraint.isCuffed(a) && PoliceRestraints.level(a) == RestraintRules.Level.FREE,
                    "ouvert");
            helper.assertTrue(compte(pol, PoliceRegistry.HANDCUFFS.get()) == avant + 1 && auSol(helper).isEmpty(),
                    "les menottes vont à qui tient la clé : " + compte(pol, PoliceRegistry.HANDCUFFS.get()) + " au sol "
                            + auSol(helper).size());
            helper.assertTrue(pol.getMainHandItem().is(PoliceRegistry.HANDCUFFS_KEY.get()), "la clé reste en main");
            helper.assertTrue(lignes(helper, PoliceAction.UNCUFF_KEY, a).size() == 1
                    && lignes(helper, PoliceAction.UNCUFF_KEY, a).get(0).author().equals(police.uuid())
                    && casier(helper, a, PoliceAction.UNCUFF_KEY).size() == 1, "journal et casier de l'ouverture");
            helper.assertTrue(a.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().stream()
                    .noneMatch(m -> m.getName().contains("cuffed")), "la lenteur est retirée");

            // N'importe qui : un citoyen sans rôle ouvre le second.
            enMain(passant.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
            passant.joueur().moveTo(helper.absoluteVec(new Vec3(3.5, 1, 5.5)));
            passant.joueur().interactOn(b, InteractionHand.MAIN_HAND);
            helper.assertTrue(!Restraint.isCuffed(b), "un citoyen ouvre avec la clé");
            helper.assertTrue(compte(passant.joueur(), PoliceRegistry.HANDCUFFS.get()) == 1
                    && passant.joueur().getMainHandItem().is(PoliceRegistry.HANDCUFFS_KEY.get()),
                    "les menottes sont au citoyen, la clé aussi");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Se débattre : touche relâchée, rien ; maintenue avec un tirage trop haut, rien ; maintenue avec un tirage sous la
     * chance, les menottes s'ouvrent et tombent aux pieds du joueur (pas dans les mains d'un autre).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seDebattreFinitParLibererAvecUnAleaInjecte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_dp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_dc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            ServerPlayer p = cible.joueur();
            helper.assertTrue(menotterUnEtourdi(police.joueur(), p, new ItemStack(PoliceRegistry.HANDCUFFS.get()))
                    == Outcome.DONE, "départ : menotté");
            long t = 5_000_000_000_000L;
            RestraintService.useClock(() -> t);
            RestraintService.useRoll(() -> 0.0);
            RestraintService.sample(helper.getLevel().getServer(), t);
            helper.assertTrue(Restraint.isCuffed(p), "touche relâchée : même avec un tirage de 0, rien");
            RestraintService.struggle(p, true);
            RestraintService.useRoll(() -> 99.9);
            RestraintService.sample(helper.getLevel().getServer(), t);
            helper.assertTrue(Restraint.isCuffed(p) && RestraintService.isStruggling(p), "tirage trop haut : rien");
            RestraintService.struggle(p, false);
            RestraintService.useRoll(() -> 0.0);
            RestraintService.sample(helper.getLevel().getServer(), t);
            helper.assertTrue(Restraint.isCuffed(p), "relâchée : rien");
            RestraintService.struggle(p, true);
            RestraintService.sample(helper.getLevel().getServer(), t);
            helper.assertTrue(!Restraint.isCuffed(p), "maintenue et tirage sous la chance : libéré");
            List<ItemEntity> sol = auSol(helper);
            helper.assertTrue(sol.size() == 1 && sol.get(0).getItem().is(PoliceRegistry.HANDCUFFS.get())
                    && sol.get(0).distanceTo(p) < 2.0, "les menottes tombent aux pieds du joueur : " + sol.size());
            helper.assertTrue(lignes(helper, PoliceAction.UNCUFF_STRUGGLE, p).size() == 1
                    && !RestraintService.isStruggling(p), "une ligne UNCUFF_STRUGGLE, la lutte est finie");
        } finally {
            RestraintService.useClock(null);
            RestraintService.useRoll(null);
            s.ranger();
        }
        helper.succeed();
    }

    /** La mort libère : les menottes tombent aux pieds, une ligne UNCUFF_DEATH, plus de lenteur ni d'état. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMortLibereEtLesMenottesTombent(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "me_mp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_mc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            ServerPlayer p = cible.joueur();
            helper.assertTrue(menotterUnEtourdi(police.joueur(), p, new ItemStack(PoliceRegistry.HANDCUFFS.get()))
                    == Outcome.DONE, "départ : menotté");
            RestraintService.onDeath(new LivingDeathEvent(p, p.damageSources().generic()));
            helper.assertTrue(!Restraint.isCuffed(p), "la mort libère");
            List<ItemEntity> sol = auSol(helper);
            helper.assertTrue(sol.size() == 1 && sol.get(0).getItem().is(PoliceRegistry.HANDCUFFS.get()),
                    "les menottes tombent : " + sol.size());
            helper.assertTrue(lignes(helper, PoliceAction.UNCUFF_DEATH, p).size() == 1, "une ligne UNCUFF_DEATH");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Des menottes dans les mains d'un citoyen ne font rien : refus annoncé, rien posé, rien au journal. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesMenottesDUnCitoyenNeFontRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest citoyen = joueur(s, "me_cc", RoleBook.DEFAULT_ROLE_ID, 2.5, 2.5);
            JoueurDeTest cible = joueur(s, "me_cx", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            enMain(citoyen.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2));
            StunEffect.apply(cible.joueur(), 400);
            citoyen.clesRecues();
            Outcome sortie = RestraintService.cuff(citoyen.joueur(), cible.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(sortie == Outcome.NOT_ALLOWED, "refusé : " + sortie);
            citoyen.joueur().interactOn(cible.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(!Restraint.isCuffed(cible.joueur()) && citoyen.joueur().getMainHandItem().getCount() == 2,
                    "rien n'est posé, les menottes restent en main");
            helper.assertTrue(citoyen.clesRecues().contains("message.oneforallsurvival.police_only"),
                    "le refus est annoncé");
            helper.assertTrue(lignes(helper, PoliceAction.CUFF, cible.joueur()).isEmpty(), "rien au journal");
            StunEffect.remove(cible.joueur());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
