package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.CasinoVaultBlockEntity;
import dev.oneforallsurvival.casino.CasinoVaultItem;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.client.CasinoShopScreen;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import dev.oneforallsurvival.casino.client.BlackjackScreen;
import dev.oneforallsurvival.casino.client.CasinoVaultScreen;
import dev.oneforallsurvival.casino.client.RouletteScreen;
import dev.oneforallsurvival.casino.client.DiceScreen;
import dev.oneforallsurvival.casino.client.FairReportScreen;
import dev.oneforallsurvival.casino.client.RiggingScreen;
import dev.oneforallsurvival.casino.fairness.FairnessService;
import dev.oneforallsurvival.casino.fairness.RigSetting;
import dev.oneforallsurvival.casino.client.SlotScreen;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteLayout;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import dev.oneforallsurvival.casino.dice.DiceDraw;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTables;
import dev.oneforallsurvival.dev.FilmTournage;
import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.client.CoinAccountScreen;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;

/**
 * Le chapitre « Casino » du wiki (lot C1) : la salle (coffre, vendeur et racheteur de jetons), la création et la pose du
 * coffre, le choix d'un coffre pour y relier un PNJ, l'achat et le rachat de jetons au PNJ, un rachat refusé avec l'alerte
 * de trésorerie, et les commandes de gestion (statut, suivi, registre). Robin est l'équipe (opérateur) ; Maelle, simulée,
 * est la seconde cliente. Chaque scène écrit ses positions par rapport à l'origine de son terrain.
 */
public final class ScenesCasino implements Chapitre {

    private static final String FORTUNE = "Lost Fortune";
    private static final String DOREE = "Pointe Dorée";
    private static final String DOUBLON = "Doublon";
    private static final String BRELAN = "Brelan";
    private static final String MAELLE = "Maelle";
    private static final BlockPos COFFRE = new BlockPos(0, 0, -2);

    @Override
    public String id() {
        return "casino";
    }

    @Override
    public void scenes(Atelier atelier) {
        salle(atelier);
        coffre(atelier);
        selection(atelier);
        vendeur(atelier);
        racheteur(atelier);
        refus(atelier);
        roulette(atelier);
        if (System.getProperty("oneforallsurvival.wiki.seul", "").contains("film-roulette")) {
            filmRoulette(atelier);
        }
        blackjack(atelier);
        machine(atelier);
        des(atelier);
        controle(atelier);
        gestion(atelier);
        salleDesJeux(atelier);
        if (System.getProperty("oneforallsurvival.wiki.seul", "").contains("sens")) {
            sens(atelier);
        }
    }

    // --- le décor et les outils ---------------------------------------------------------------------------------------

    /** Le sol de bois sombre, le mur du fond, deux comptoirs et un tapis rouge : la petite salle du casino. */
    private static void salle(Lieu lieu) {
        ile(lieu);
        ScenesEconomie.quitterFigurants();
        BlockState sol = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState mur = Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (int x = -5; x <= 5; x++) {
            for (int z = -3; z <= 4; z++) {
                lieu.poser(x, -1, z, sol);
            }
            for (int y = 0; y <= 3; y++) {
                lieu.poser(x, y, -3, mur);
            }
        }
        for (int z = -2; z <= 1; z++) {
            for (int y = 0; y <= 3; y++) {
                lieu.poser(-5, y, z, mur);
                lieu.poser(5, y, z, mur);
            }
        }
        for (int z = -1; z <= 4; z++) {
            for (int x = -1; x <= 1; x++) {
                lieu.poser(x, 0, z, Blocks.RED_CARPET.defaultBlockState());
            }
        }
        for (int x : new int[] {-4, -3, -2, 2, 3, 4}) {
            lieu.poser(x, 0, 0, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
    }

    /** Crée le casino s'il manque et vide son coffre, puis y verse ces pièces. */
    private static void tresorerie(Lieu lieu, String casino, long or, long argent, long cuivre) {
        CasinoAccounts comptes = CasinoAccounts.get(lieu.serveur());
        comptes.create(casino);
        for (Coin c : Coin.values()) {
            comptes.remove(casino, c, comptes.count(casino, c));
        }
        EnumMap<Coin, Long> pieces = new EnumMap<>(Coin.class);
        pieces.put(Coin.GOLD, or);
        pieces.put(Coin.SILVER, argent);
        pieces.put(Coin.COPPER, cuivre);
        comptes.deposit(casino, pieces);
    }

    /** Pose le bloc du coffre et le note comme sa pose par l'équipe le fait. */
    private static void poserCoffre(Lieu lieu, String casino, BlockPos rel) {
        BlockPos p = lieu.p(rel.getX(), rel.getY(), rel.getZ());
        lieu.poser(rel.getX(), rel.getY(), rel.getZ(), CasinoRegistry.VAULT.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        if (!(lieu.monde().getBlockEntity(p) instanceof CasinoVaultBlockEntity be)) {
            throw new IllegalStateException("pas de bloc d'entité du coffre en " + p);
        }
        be.setCasino(casino);
        CasinoAccounts.get(lieu.serveur()).setPosition(casino, GlobalPos.of(lieu.monde().dimension(), p));
    }

    private static CasinoNpcEntity pnj(Lieu lieu, double x, double z, int genre, int apparence, String casino) {
        CasinoNpcEntity npc = CasinoNpcEntity.spawn(lieu.monde(), lieu.v(x, 0, z), 0F, genre, casino);
        npc.setLook(apparence);
        return npc;
    }

    private static void equiper(ServerPlayer j, ItemStack... piles) {
        j.getInventory().clearContent();
        for (int i = 0; i < piles.length; i++) {
            j.getInventory().setItem(i, piles[i]);
        }
        j.getInventory().selected = 8;
    }

    private static ItemStack jetons(ChipValue valeur, int n) {
        return new ItemStack(valeur.item(), n);
    }

    private static ItemStack pieces(Coin coin, int n) {
        return new ItemStack(coin.item(), n);
    }

    /** Le pas « interface visible, sans le reste » : les noms au-dessus des têtes et rien d'autre. */
    private static void nomsVisibles(Minecraft mc) {
        WikiStudio.ath(mc, true);
        WikiStudio.elements();
        WikiStudio.reticule(false);
        mc.gameRenderer.setRenderHand(false);
    }

    private static void barreVisible(Minecraft mc) {
        WikiStudio.ath(mc, true);
        WikiStudio.elements(VanillaGuiOverlay.HOTBAR);
        WikiStudio.reticule(false);
        mc.gameRenderer.setRenderHand(false);
    }

    private static void barreEtMessage(Minecraft mc) {
        WikiStudio.ath(mc, true);
        WikiStudio.elements(VanillaGuiOverlay.RECORD_OVERLAY);
        WikiStudio.reticule(false);
        mc.gameRenderer.setRenderHand(false);
    }

    private static CasinoNpcEntity pnjProche(Minecraft mc, int genre) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CasinoNpcEntity n && n.kind() == genre && n.distanceTo(mc.player) < 5.0F) {
                return n;
            }
        }
        throw new IllegalStateException("aucun PNJ de genre " + genre + " à moins de 5 blocs");
    }

    /** Un vrai clic droit, main vide, sur le PNJ. */
    private static void parler(Minecraft mc, int genre) {
        FilmTournage.tenirVide(mc);
        mc.gameMode.interact(mc.player, pnjProche(mc, genre), InteractionHand.MAIN_HAND);
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    private static void appuyer(Minecraft mc, String cle) {
        AbstractWidget w = FilmTournage.widget(mc.screen, cle)
                .orElseThrow(() -> new IllegalStateException("aucun bouton " + cle + " sur " + mc.screen));
        ((Button) w).onPress();
    }

    /** Le bouton « + » de la rangée {@code rangee} (0 : jeton de 1, 1 : de 5, 2 : de 25), pressé {@code fois} fois. */
    private static void plus(Minecraft mc, int rangee, int fois) {
        List<Button> boutons = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getMessage().getString().equals("+")).toList();
        if (boutons.size() != 3) {
            throw new IllegalStateException("trois boutons « + » attendus, trouvés " + boutons.size());
        }
        for (int i = 0; i < fois; i++) {
            boutons.get(rangee).onPress();
        }
    }

    private static CasinoShopScreen boutique(Minecraft mc) {
        if (!(mc.screen instanceof CasinoShopScreen e)) {
            throw new IllegalStateException("écran d'échange absent : " + mc.screen);
        }
        return e;
    }

    private static boolean resultatRecu() {
        return Minecraft.getInstance().screen instanceof CasinoShopScreen e && e.getMenu().lastResult() > 0;
    }

    /** Un point de l'écran du PNJ, par rapport à son coin haut gauche. */
    private static double[] surBoutique(Minecraft mc, double dx, double dy) {
        AbstractContainerScreen<?> e = boutique(mc);
        return new double[] {e.getGuiLeft() + dx, e.getGuiTop() + dy};
    }

    private static double[] element(Minecraft mc, String id, double dx, double dy) {
        if (mc.screen instanceof CoinAccountScreen<?> s) {
            return s.elementCenter(id).map(p -> new double[] {p[0] + dx, p[1] + dy}).orElse(null);
        }
        return null;
    }

    private static void taper(Minecraft mc, String commande) {
        mc.player.connection.sendCommand(commande);
    }

    private static void chatHaut(Minecraft mc) {
        mc.options.chatHeightUnfocused().set(1.0);
        mc.gui.getChat().clearMessages(false);
    }

    private static void rangerChat(Scene scene) {
        scene.client("hauteur du chat rendue", mc -> mc.options.chatHeightUnfocused().set(0.4440559392460575))
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement", lieu -> {
                    ScenesEconomie.retours(lieu.serveur(), false);
                    ScenesEconomie.quitterFigurants();
                });
    }

    // --- la salle : couverture et vue d'ensemble ------------------------------------------------------------------------

    private void salle(Atelier atelier) {
        atelier.scene("salle")
                .serveur("salle, coffre garni, vendeur et racheteur", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    pnj(lieu, -2.5, -0.5, CasinoNpcEntity.VENDOR, 0, FORTUNE);
                    pnj(lieu, 3.5, -0.5, CasinoNpcEntity.BUYER, 1, FORTUNE);
                    equiper(lieu.joueur());
                })
                .pause(1500)
                .camera(new Vec3(0.5, 2.1, 4.8), new Vec3(0.5, 0.9, -1.2))
                .client("noms visibles", ScenesCasino::nomsVisibles)
                .pause(500)
                .prise("cover")
                .camera(new Vec3(3.4, 2.0, 3.6), new Vec3(0.2, 0.8, -0.9))
                .repereBloc("coffre", COFFRE, 0.5, 1.0, 0.5)
                .repereMonde("vendeur", new Vec3(-2.5, 1.0, -0.5))
                .repereMonde("racheteur", new Vec3(3.5, 1.0, -0.5))
                .pause(400)
                .prise("salle-hero")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- le coffre : le créer, le donner, le poser, l'ouvrir -----------------------------------------------------------

    private void coffre(Atelier atelier) {
        atelier.scene("coffre")
                .serveur("terrain nu, Robin avec des pièces, retours de commande visibles", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    for (int x = -2; x <= 2; x++) {
                        for (int y = 0; y <= 2; y++) {
                            lieu.poser(x, y, -1, Blocks.SPRUCE_PLANKS.defaultBlockState());
                        }
                    }
                    equiper(lieu.joueur(), ItemStack.EMPTY, pieces(Coin.GOLD, 3), pieces(Coin.SILVER, 12),
                            pieces(Coin.COPPER, 7));
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .camera(new Vec3(0.5, 1.9, 3.0), new Vec3(0.5, 0.8, -0.5))
                .client("chat visible", ScenesEconomie::chatVisible)
                .client("/casino creer", mc -> taper(mc, "casino creer \"" + DOREE + "\""))
                .attendre("casino créé", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.created"))
                .client("/casino coffre", mc -> taper(mc, "casino coffre \"" + DOREE + "\""))
                .attendre("coffre donné", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.vault_given"))
                .pause(900)
                .prise("coffre-commandes")
                .client("chat masqué, coffre en main", mc -> {
                    ScenesEconomie.chatMasque(mc);
                    mc.player.getInventory().selected = mc.player.getInventory().findSlotMatchingItem(
                            CasinoVaultItem.of(DOREE));
                })
                .serveur("retours coupés", lieu -> ScenesEconomie.retours(lieu.serveur(), false))
                .attendre("coffre en main", () -> Minecraft.getInstance().player.getMainHandItem()
                        .is(CasinoRegistry.VAULT_ITEM.get()))
                .client("clic droit sur le sol", mc -> FilmTournage.clicDroit(mc,
                        WikiStudio.origineEnCours().offset(0, -1, 0), Direction.UP))
                .pause(2500)
                .serveur("pose vérifiée côté serveur, sinon posée comme l'équipe la note", lieu -> {
                    ServerPlayer j = lieu.joueur();
                    boolean pose = lieu.monde().getBlockState(lieu.p(0, 0, 0)).is(CasinoRegistry.VAULT.get());
                    WikiStudio.journal("pose du coffre par clic : " + (pose ? "oui" : "NON") + ", mode "
                            + j.gameMode.getGameModeForPlayer() + ", niveau 2 : " + j.hasPermissions(2)
                            + ", main : " + j.getMainHandItem() + ", bloc : " + lieu.monde().getBlockState(lieu.p(0, 0, 0)));
                    if (!pose) {
                        poserCoffre(lieu, DOREE, new BlockPos(0, 0, 0));
                    }
                })
                .client("main vide", mc -> mc.player.getInventory().selected = 8)
                .camera(new Vec3(-0.9, 1.5, 3.0), new Vec3(0.5, 0.45, 0.5))
                .repereBloc("face", new BlockPos(0, 0, 0), 0.5, 1.0, 0.55)
                .prise("coffre-hero")
                .regarder(new BlockPos(0, 0, 0), new Vec3(0.0, 0.8, 2.3))
                .ouvrirBloc(new BlockPos(0, 0, 0), Direction.SOUTH, CasinoVaultScreen.class)
                .pause(500)
                .client("« Déposer tout »", mc -> {
                    double[] c = element(mc, "deposit_all", 0, 0);
                    if (c == null) {
                        throw new IllegalStateException("aucun élément deposit_all sur " + mc.screen);
                    }
                    mc.screen.mouseClicked(c[0], c[1], 0);
                })
                .attendre("tout déposé", () -> Minecraft.getInstance().screen instanceof CasinoVaultScreen s
                        && s.getMenu().total() > 0)
                .pause(700)
                .client("constat du coffre", mc -> constat("coffre du casino après « Déposer tout » : "
                        + ((CasinoVaultScreen) mc.screen).getMenu().total() + " cuivres"))
                .repereInterface("total", mc -> element(mc, "row.ruby.64", 17, -18))
                .repereInterface("lignes", mc -> element(mc, "row.gold.1", -24, 0))
                .repereInterface("tout", mc -> element(mc, "deposit_all", -43, 0))
                .prise("coffre-ecran")
                .fermer();
    }

    // --- relier un PNJ au coffre retenu ---------------------------------------------------------------------------------

    private void selection(Atelier atelier) {
        Scene scene = atelier.scene("selection")
                .serveur("salle, coffre de Lost Fortune, Robin sans PNJ ni sélection", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    dev.oneforallsurvival.casino.CasinoSelection.clear(lieu.joueur().getUUID());
                    equiper(lieu.joueur());
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .regarder(COFFRE, new Vec3(0.0, 0.8, 2.3))
                .client("accroupi", mc -> {
                    mc.player.getAbilities().flying = false;
                    mc.options.keyShift.setDown(true);
                    FilmTournage.tenirVide(mc);
                    barreEtMessage(mc);
                })
                .pause(900)
                .client("accroupi + clic droit sur le coffre", mc -> FilmTournage.clicDroit(mc,
                        WikiStudio.origineEnCours().offset(COFFRE), Direction.SOUTH))
                .pause(500)
                .prise("selection-barre")
                .client("debout", mc -> mc.options.keyShift.setDown(false))
                .pause(1000)
                .camera(new Vec3(0.5, 1.62, 1.3), new Vec3(0.5, 0.9, -2.0))
                .pause(600)
                .client("chat visible", ScenesEconomie::chatVisible)
                .client("/casino pnj vendeur", mc -> taper(mc, "casino pnj vendeur"))
                .attendre("PNJ créé", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.npc_vendor"))
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, -0.8))
                .client("PNJ visible", mc -> WikiStudio.ath(mc, true))
                .pause(900)
                .prise("selection-chat")
                .serveur("le PNJ de l'essai est retiré", lieu -> lieu.monde().getEntitiesOfClass(CasinoNpcEntity.class,
                        new net.minecraft.world.phys.AABB(lieu.p(0, 0, 0)).inflate(12)).forEach(Entity::discard));
        rangerChat(scene);
    }

    // --- acheter des jetons au PNJ vendeur ----------------------------------------------------------------------------

    private void vendeur(Atelier atelier) {
        atelier.scene("vendeur")
                .serveur("salle, vendeur, Robin avec 8 pièces d'or", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    pnj(lieu, 0.5, -1.0, CasinoNpcEntity.VENDOR, 0, FORTUNE);
                    equiper(lieu.joueur(), pieces(Coin.GOLD, 8));
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.62, 1.7), new Vec3(0.5, 1.2, -1.0))
                .client("clic droit sur le vendeur", mc -> parler(mc, CasinoNpcEntity.VENDOR))
                .attendre("écran d'échange", () -> Minecraft.getInstance().screen instanceof CasinoShopScreen)
                .pause(500)
                .client("2 jetons de 25, 4 de 5, 5 de 1", mc -> {
                    plus(mc, 2, 2);
                    plus(mc, 1, 4);
                    plus(mc, 0, 5);
                })
                .pause(600)
                .repereInterface("total", mc -> surBoutique(mc, 50, 106))
                .repereInterface("acheter", mc -> surBoutique(mc, 156, 160))
                .prise("vendeur-ecran")
                .client("« Acheter »", mc -> appuyer(mc, "gui.oneforallsurvival.casino.buy"))
                .attendre("résultat", ScenesCasino::resultatRecu)
                .pause(700)
                .client("constat de l'achat", mc -> constat("achat : résultat " + boutique(mc).getMenu().lastResult()
                        + " (1 = fait)"))
                .prise("vendeur-fait")
                .fermer()
                .client("barre visible", mc -> {
                    barreVisible(mc);
                    mc.player.getInventory().selected = 8;
                })
                .pause(500)
                .prise("vendeur-barre")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- revendre des jetons au PNJ racheteur ----------------------------------------------------------------------------

    private void racheteur(Atelier atelier) {
        atelier.scene("racheteur")
                .serveur("salle, racheteur, coffre garni, Robin avec 75 unités de jetons", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    pnj(lieu, 0.5, -1.0, CasinoNpcEntity.BUYER, 1, FORTUNE);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 2), jetons(ChipValue.FIVE, 4),
                            jetons(ChipValue.ONE, 5));
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.62, 1.7), new Vec3(0.5, 1.2, -1.0))
                .client("clic droit sur le racheteur", mc -> parler(mc, CasinoNpcEntity.BUYER))
                .attendre("écran d'échange", () -> Minecraft.getInstance().screen instanceof CasinoShopScreen)
                .pause(500)
                .client("« Tout mettre »", mc -> appuyer(mc, "gui.oneforallsurvival.casino.all"))
                .pause(600)
                .repereInterface("recevoir", mc -> surBoutique(mc, 60, 120))
                .repereInterface("revendre", mc -> surBoutique(mc, 156, 160))
                .prise("racheteur-ecran")
                .client("« Revendre »", mc -> appuyer(mc, "gui.oneforallsurvival.casino.sell"))
                .attendre("résultat", ScenesCasino::resultatRecu)
                .pause(700)
                .prise("racheteur-fait")
                .fermer()
                .client("barre visible", mc -> {
                    barreVisible(mc);
                    mc.player.getInventory().selected = 8;
                })
                .pause(500)
                .prise("racheteur-barre")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- la roulette (lot C2) -----------------------------------------------------------------------------------------

    private static final BlockPos TABLE = new BlockPos(0, 0, 1);

    private static GlobalPos tableGlobale(Lieu lieu) {
        return GlobalPos.of(lieu.monde().dimension(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()));
    }

    private static RouletteScreen tapis(Minecraft mc) {
        return (RouletteScreen) mc.screen;
    }

    /** Clique la case de cette mise : le vrai gestionnaire de l'écran, donc le vrai paquet. */
    private static void cliquerCase(Minecraft mc, RouletteBet mise) {
        int[] c = RouletteLayout.center(mise);
        RouletteScreen e = tapis(mc);
        e.mouseClicked(e.getGuiLeft() + RouletteScreen.CLOTH_X + c[0], e.getGuiTop() + RouletteScreen.CLOTH_Y + c[1], 0);
    }

    /** Le centre de la case ; {@code dx} décale vers le jeton (posé à côté du nom des cases larges). */
    private static double[] surCase(Minecraft mc, RouletteBet mise, int dx) {
        int[] c = RouletteLayout.center(mise);
        RouletteScreen e = tapis(mc);
        return new double[] {e.getGuiLeft() + RouletteScreen.CLOTH_X + c[0] + dx, e.getGuiTop() + RouletteScreen.CLOTH_Y + c[1]};
    }

    private static boolean phaseDuTapis(Minecraft mc, RouletteTable.Phase phase) {
        return mc.screen instanceof RouletteScreen e && e.state() != null && e.state().phase() == phase.ordinal();
    }

    /** La roue vue de près et le point regardé (table face au sud, devant la caméra de la salle). */
    private static final Vec3 ROUE_DE_PRES = new Vec3(-0.2, 2.35, 2.45);
    private static final Vec3 ROUE = new Vec3(-0.2, 1.05, 1.0);

    private static dev.oneforallsurvival.casino.client.RouletteSpins.View lancerDuWiki() {
        return dev.oneforallsurvival.casino.client.RouletteSpins.view(WikiStudio.origineEnCours().offset(TABLE));
    }

    private void roulette(Atelier atelier) {
        atelier.scene("roulette")
                .serveur("salle, coffre, table de roulette, Robin avec 75 unités de jetons", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(TABLE.getX(), TABLE.getY(), TABLE.getZ(), CasinoRegistry.ROULETTE_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    RouletteTableBlock.build(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()), Direction.SOUTH,
                            FORTUNE);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 2), jetons(ChipValue.FIVE, 4),
                            jetons(ChipValue.ONE, 5));
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, 1.0))
                .pause(600)
                .prise("roulette-table")
                .camera(ROUE_DE_PRES, ROUE)
                .pause(800)
                .prise("roulette-roue")
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, 1.0))
                .pause(600)
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("tapis ouvert", () -> Minecraft.getInstance().screen instanceof RouletteScreen e && e.state() != null)
                .pause(600)
                .prise("roulette-tapis")
                .client("25 sur le 17, 5 sur le noir, 1 sur la 2e douzaine", mc -> {
                    mc.screen.keyPressed(51, 0, 0);
                    cliquerCase(mc, RouletteBet.straight(17).orElseThrow());
                    mc.screen.keyPressed(50, 0, 0);
                    cliquerCase(mc, RouletteBet.simple(RouletteBet.Kind.BLACK).orElseThrow());
                    mc.screen.keyPressed(49, 0, 0);
                    cliquerCase(mc, RouletteBet.dozen(2).orElseThrow());
                })
                .attendre("mises reçues", () -> Minecraft.getInstance().screen instanceof RouletteScreen e && e.state() != null
                        && e.state().mine().size() == 3)
                .pause(600)
                .repereInterface("plein", mc -> surCase(mc, RouletteBet.straight(17).orElseThrow(), 0))
                .repereInterface("noir", mc -> surCase(mc, RouletteBet.simple(RouletteBet.Kind.BLACK).orElseThrow(), 15))
                .repereInterface("douzaine", mc -> surCase(mc, RouletteBet.dozen(2).orElseThrow(), 28))
                .prise("roulette-mises")
                .fermer()
                .camera(new Vec3(1.19, 1.85, 1.9), TAPIS)
                .pause(800)
                .prise("roulette-jetons")
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, 1.0))
                .serveur("le lancer : le 17 sort", lieu -> {
                    RouletteTables tables = RouletteTables.get(lieu.serveur());
                    RouletteTable table = tables.at(tableGlobale(lieu)).orElseThrow().table();
                    table.hasten(lieu.monde().getGameTime());
                    tables.tickAt(lieu.serveur(), tableGlobale(lieu), table.deadline(), () -> 17);
                })
                .attendre("la roue tourne", () -> lancerDuWiki() != null && lancerDuWiki().age(0.0F) >= 1.0)
                .fermer()
                .camera(ROUE_DE_PRES, ROUE)
                .attendre("la bille court", () -> lancerDuWiki().age(0.0F) >= 90.0)
                .prise("roulette-roue-tourne")
                .attendre("la bille descend", () -> lancerDuWiki().age(0.0F) >= 190.0)
                .prise("roulette-roue-descente")
                .attendre("la bille posée", () -> lancerDuWiki().age(0.0F) >= lancerDuWiki().packet().spinTicks() + 8)
                .prise("roulette-roue-posee")
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, 1.0))
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("résultat affiché", () -> phaseDuTapis(Minecraft.getInstance(), RouletteTable.Phase.RESULT)
                        && tapis(Minecraft.getInstance()).state().winning() == 17)
                .pause(400)
                .prise("roulette-resultat")
                .serveur("le paiement", lieu -> {
                    RouletteTables tables = RouletteTables.get(lieu.serveur());
                    RouletteTable table = tables.at(tableGlobale(lieu)).orElseThrow().table();
                    tables.tickAt(lieu.serveur(), tableGlobale(lieu), table.deadline(), null);
                })
                .attendre("lancer payé", () -> phaseDuTapis(Minecraft.getInstance(), RouletteTable.Phase.IDLE)
                        && tapis(Minecraft.getInstance()).state().lastPaid() > 0)
                .pause(600)
                .client("constat", mc -> constat("roulette : misé " + tapis(mc).state().lastStaked() + ", reçu "
                        + tapis(mc).state().lastPaid()))
                .prise("roulette-gains")
                .fermer()
                .client("barre visible", mc -> {
                    barreVisible(mc);
                    mc.player.getInventory().selected = 8;
                })
                .pause(500)
                .prise("roulette-barre")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- la video de la roulette (C3) ---------------------------------------------------------------------------------

    /** Camera : le tapis de pres (le 0 au bout, cote roue), puis de biais depuis le cote de la roue. */
    private static final Vec3 TAPIS = new Vec3(1.19, 0.87, 1.05);
    private static final Vec3 SALLE_OEIL = new Vec3(0.5, 1.9, 4.2);
    private static final Vec3 SALLE_CIBLE = new Vec3(0.5, 0.9, 1.0);

    private static void viser(Scene scene, FilmRoulette film, RouletteBet mise, int touche) {
        scene.client("touche du jeton", mc -> {
                    mc.screen.keyPressed(touche, 0, 0);
                    film.curseurVers(surCase(mc, mise, 0), 900);
                })
                .pause(1200)
                .client("pose du jeton", mc -> cliquerCase(mc, mise))
                .pause(900);
    }

    /** Filmee seulement sur demande ({@code -PwikiSeul=casino:film-roulette}), images dans run-wiki/film-roulette. */
    private void filmRoulette(Atelier atelier) {
        FilmRoulette film = new FilmRoulette();
        Scene scene = atelier.scene("film-roulette")
                .serveur("salle, coffre, table de roulette, Robin avec 75 unites de jetons", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(TABLE.getX(), TABLE.getY(), TABLE.getZ(), CasinoRegistry.ROULETTE_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    RouletteTableBlock.build(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()), Direction.SOUTH,
                            FORTUNE);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 2), jetons(ChipValue.FIVE, 4),
                            jetons(ChipValue.ONE, 5));
                })
                .pause(1500)
                .camera(SALLE_OEIL, SALLE_CIBLE)
                .pause(1500)
                .client("plan : la table", mc -> {
                    film.ouvrir(mc);
                    film.suivre(() -> lancerDuWiki() == null ? -1D : lancerDuWiki().age(mc.getFrameTime()));
                    film.plan("La table de roulette", "La roue à gauche, le tapis de mise à droite", true);
                })
                .pause(4500)
                .client("coupe", mc -> film.couper())
                .camera(new Vec3(1.19, 1.85, 1.68), TAPIS)
                .client("plan : le tapis", mc -> film.plan("Le tapis", "Le 0 au bout, du côté de la roue", true))
                .pause(4000)
                .client("coupe", mc -> film.couper())
                .camera(new Vec3(-0.75, 2.3, 1.95), new Vec3(0.55, 0.9, 1.0))
                .client("plan : de biais", mc -> film.plan("Vu de biais, côté roue", "Le 0 reste visible", true))
                .pause(3000)
                .prise("film-biais")
                .client("coupe", mc -> film.couper())
                .camera(SALLE_OEIL, SALLE_CIBLE)
                .client("plan : ouvrir le tapis", mc -> film.plan("Miser", "Clic droit sur la table", false))
                .pause(1500)
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("tapis ouvert", () -> Minecraft.getInstance().screen instanceof RouletteScreen e && e.state() != null)
                .client("gros plan du tapis", mc -> film.grosPlanEcran(true))
                .client("curseur au centre", mc -> film.curseurVers(new double[] {mc.getWindow().getGuiScaledWidth() / 2.0,
                        mc.getWindow().getGuiScaledHeight() / 2.0}, 0))
                .pause(1500)
                .client("legende", mc -> film.plan("Miser", "25 sur le 0, 5 sur le rouge, 1 sur la première douzaine", false));
        viser(scene, film, RouletteBet.straight(0).orElseThrow(), 51);
        viser(scene, film, RouletteBet.simple(RouletteBet.Kind.RED).orElseThrow(), 50);
        viser(scene, film, RouletteBet.dozen(1).orElseThrow(), 49);
        scene.attendre("mises recues", () -> Minecraft.getInstance().screen instanceof RouletteScreen e && e.state() != null
                        && e.state().mine().size() == 3)
                .client("legende", mc -> film.plan("Les mises sont ouvertes", "Compte à rebours de 30 s (écourté ici)", false))
                .pause(3000)
                .client("coupe", mc -> {
                    film.couper();
                    film.grosPlanEcran(false);
                })
                .fermer()
                .serveur("le lancer : le 0 sort", lieu -> {
                    RouletteTables tables = RouletteTables.get(lieu.serveur());
                    RouletteTable table = tables.at(tableGlobale(lieu)).orElseThrow().table();
                    table.hasten(lieu.monde().getGameTime());
                    tables.tickAt(lieu.serveur(), tableGlobale(lieu), table.deadline(), () -> 0);
                })
                .client("plan : le lancer", mc -> film.plan("Le lancer", "La roue tourne, la bille part en sens inverse", true))
                .attendre("la roue tourne", () -> lancerDuWiki() != null && lancerDuWiki().age(0.0F) >= 40.0)
                .client("coupe", mc -> film.couper())
                .camera(new Vec3(-0.2, 2.15, 2.0), new Vec3(-0.2, 1.1, 1.0))
                .client("plan : de pres", mc -> film.plan("La bille ralentit", "Elle descend, rebondit puis se pose", true))
                .attendre("la bille posee", () -> lancerDuWiki().age(0.0F) >= lancerDuWiki().packet().spinTicks())
                .client("legende", mc -> film.plan("0 vert", "La bille est dans la case du 0", true))
                .attendre("fin de l'affichage", () -> lancerDuWiki().age(0.0F) >= lancerDuWiki().packet().spinTicks() + 90)
                .client("coupe", mc -> film.couper())
                .camera(SALLE_OEIL, SALLE_CIBLE)
                .attendre("affichage fini", () -> lancerDuWiki().age(0.0F) >= lancerDuWiki().packet().spinTicks()
                        + lancerDuWiki().packet().holdTicks() + 10)
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("lancer paye", () -> phaseDuTapis(Minecraft.getInstance(), RouletteTable.Phase.IDLE)
                        && tapis(Minecraft.getInstance()).state().lastPaid() > 0)
                .client("plan : le paiement", mc -> {
                    film.curseurAbsent();
                    film.grosPlanEcran(true);
                    film.plan("Le paiement", "25 sur le 0 à 35 contre 1 : 900 jetons dans l'inventaire", false);
                })
                .pause(5000)
                .client("fin du film", mc -> {
                    long mise = tapis(mc).state().lastStaked();
                    long recu = tapis(mc).state().lastPaid();
                    film.fermer();
                    if (mise != 31 || recu != 900) {
                        throw new IllegalStateException("31 misés et 900 reçus attendus sur le 0 : " + mise + ", " + recu);
                    }
                    constat("film roulette : misé " + mise + ", reçu " + recu);
                })
                .fermer();
    }

    // --- le blackjack (lot C4) ----------------------------------------------------------------------------------------

    private static GlobalPos blackjackGlobal(Lieu lieu) {
        return GlobalPos.of(lieu.monde().dimension(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()));
    }

    private static BlackjackScreen jeu(Minecraft mc) {
        return (BlackjackScreen) mc.screen;
    }

    private static boolean phaseDuJeu(Minecraft mc, BlackjackTable.Phase phase) {
        return mc.screen instanceof BlackjackScreen e && e.state() != null && e.state().phase() == phase.ordinal();
    }

    /** Le bord gauche d'un bouton (dans l'espace qui le sépare du voisin) : le repère ne couvre jamais son libellé. */
    private static double[] bordGauche(Button b) {
        return new double[] {b.getX() - 3.0, b.getY() + b.getHeight() / 2.0};
    }

    /** Le bord haut d'un bouton. */
    private static double[] bordHaut(Button b) {
        return new double[] {b.getX() + b.getWidth() / 2.0, b.getY() - 1.0};
    }

    /** Le centre d'un bouton de l'écran du blackjack. */
    private static double[] surBouton(Button b) {
        return new double[] {b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0};
    }

    private void blackjack(Atelier atelier) {
        atelier.scene("blackjack")
                .serveur("salle, coffre, table de blackjack, Robin avec 75 unités de jetons, cartes imposées", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(TABLE.getX(), TABLE.getY(), TABLE.getZ(), CasinoRegistry.BLACKJACK_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    BlackjackTableBlock.build(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()), Direction.SOUTH,
                            FORTUNE);
                    // Robin : 5 et 6 contre un 10 ; la banque garde un 7 caché (17) ; doubler donne un roi (21).
                    BlackjackTables.get(lieu.serveur()).at(blackjackGlobal(lieu)).orElseThrow().table().shoe()
                            .stack(4, 9, 5, 6, 12);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 2), jetons(ChipValue.FIVE, 4),
                            jetons(ChipValue.ONE, 5));
                })
                .pause(1200)
                .camera(new Vec3(0.0, 1.9, 4.2), new Vec3(0.0, 0.8, 1.0))
                .pause(600)
                .prise("blackjack-table")
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("table ouverte", () -> Minecraft.getInstance().screen instanceof BlackjackScreen e && e.state() != null)
                .pause(600)
                .prise("blackjack-ecran")
                .client("deux jetons de 5", mc -> {
                    mc.screen.keyPressed(50, 0, 0);
                    jeu(mc).betButton().onPress();
                    jeu(mc).betButton().onPress();
                })
                .attendre("mise reçue", () -> phaseDuJeu(Minecraft.getInstance(), BlackjackTable.Phase.BETTING)
                        && Minecraft.getInstance().screen instanceof BlackjackScreen e && e.state().tableTotal() == 10)
                .pause(600)
                .repereInterface("miser", mc -> bordHaut(jeu(mc).betButton()))
                .repereInterface("reprendre", mc -> bordHaut(jeu(mc).takeBackButton()))
                .prise("blackjack-mise")
                .attendre("la distribution, à Robin de jouer (temps réel)", () -> phaseDuJeu(Minecraft.getInstance(),
                        BlackjackTable.Phase.PLAYING) && Minecraft.getInstance().screen instanceof BlackjackScreen e
                        && e.hitButton().active, 100_000)
                .pause(1500)
                .repereInterface("tirer", mc -> bordGauche(jeu(mc).hitButton()))
                .repereInterface("rester", mc -> bordGauche(jeu(mc).standButton()))
                .repereInterface("doubler", mc -> bordGauche(jeu(mc).doubleButton()))
                .repereInterface("partager", mc -> bordGauche(jeu(mc).splitButton()))
                .prise("blackjack-main")
                .fermer()
                .camera(new Vec3(0.0, 2.3, 2.9), new Vec3(0.0, 0.9, 1.0))
                .pause(800)
                .prise("blackjack-cartes")
                .camera(new Vec3(0.0, 1.9, 4.2), new Vec3(0.0, 0.8, 1.0))
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("table rouverte", () -> phaseDuJeu(Minecraft.getInstance(), BlackjackTable.Phase.PLAYING)
                        && Minecraft.getInstance().screen instanceof BlackjackScreen e && e.doubleButton().active)
                .client("« Doubler »", mc -> jeu(mc).doubleButton().onPress())
                .attendre("résultat affiché", () -> phaseDuJeu(Minecraft.getInstance(), BlackjackTable.Phase.RESULT))
                .pause(700)
                .prise("blackjack-resultat")
                .attendre("manche payée", () -> phaseDuJeu(Minecraft.getInstance(), BlackjackTable.Phase.IDLE)
                        && jeu(Minecraft.getInstance()).state().lastPaid() > 0, 20_000)
                .pause(700)
                .client("constat", mc -> constat("blackjack : misé " + jeu(mc).state().lastStaked() + ", reçu "
                        + jeu(mc).state().lastPaid()))
                .prise("blackjack-gains")
                .fermer()
                .client("barre visible", mc -> {
                    barreVisible(mc);
                    mc.player.getInventory().selected = 8;
                })
                .pause(500)
                .prise("blackjack-barre")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- le duel de dés (lot C5) ----------------------------------------------------------------------------------------

    private static DiceScreen ecranDes(Minecraft mc) {
        return (DiceScreen) mc.screen;
    }

    private static boolean phaseDes(Minecraft mc, DiceTable.Phase phase) {
        return mc.screen instanceof DiceScreen e && e.state() != null && e.state().phase() == phase.ordinal();
    }

    /** Un point de l'écran des dés, en pixels de l'écran, d'après son coin haut gauche. */
    private static double[] surDes(Minecraft mc, double dx, double dy) {
        DiceScreen e = ecranDes(mc);
        return new double[] {e.getGuiLeft() + dx, e.getGuiTop() + dy};
    }

    private static DiceTable tableDes(Lieu lieu) {
        return DiceTables.get(lieu.serveur()).at(tableGlobale(lieu)).orElseThrow().table();
    }

    /** Impose les prochains dés (faces de 1 à 6), dans l'ordre des lancers. */
    private static void desImposes(int... faces) {
        java.util.ArrayDeque<Integer> file = new java.util.ArrayDeque<>();
        for (int f : faces) {
            file.add(f);
        }
        DiceDraw.useSource(bound -> file.isEmpty() ? 0 : file.removeFirst() - 1);
    }

    private void des(Atelier atelier) {
        atelier.scene("des")
                .serveur("salle, coffre, table de dés, Robin avec 75 unités de jetons, Maelle avec 20", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(TABLE.getX(), TABLE.getY(), TABLE.getZ(), CasinoRegistry.DICE_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    DiceTableBlock.build(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()), Direction.SOUTH, FORTUNE);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 2), jetons(ChipValue.FIVE, 4), jetons(ChipValue.ONE, 5));
                    JoueurDeTest m = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(1.9, 0, 3.0), 180F, true);
                    m.joueur().getInventory().clearContent();
                    m.joueur().getInventory().setItem(0, jetons(ChipValue.FIVE, 4));
                })
                .pause(1200)
                .camera(new Vec3(-0.2, 1.9, 4.2), new Vec3(-0.2, 0.9, 1.0))
                .pause(600)
                .prise("des-table")
                .client("clic droit sur la table", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("écran ouvert", () -> Minecraft.getInstance().screen instanceof DiceScreen e && e.state() != null)
                .pause(600)
                .repereInterface("limites", mc -> surDes(mc, 90, 229))
                .repereInterface("commission", mc -> surDes(mc, 90, 245))
                .prise("des-ecran")
                .client("quatre jetons de 5 de défi", mc -> {
                    mc.screen.keyPressed(50, 0, 0);
                    for (int i = 0; i < 4; i++) {
                        ecranDes(mc).betButton().onPress();
                    }
                })
                .attendre("défi reçu", () -> phaseDes(Minecraft.getInstance(), DiceTable.Phase.OFFER))
                .pause(600)
                .repereInterface("miser", mc -> surDes(mc, 222, 198))
                .repereInterface("jetons", mc -> surDes(mc, 38, 198))
                .prise("des-defi")
                .serveur("Maelle accepte avec la même mise", lieu -> {
                    DiceTables tables = DiceTables.get(lieu.serveur());
                    constat("mise de Maelle : " + tables.bet(ScenesEconomie.figurant(MAELLE).joueur(), tableGlobale(lieu),
                            ChipValue.FIVE, 4));
                    desImposes(6, 4, 2, 3);
                })
                .attendre("duel lancé", () -> phaseDes(Minecraft.getInstance(), DiceTable.Phase.ROLLING)
                        && ecranDes(Minecraft.getInstance()).state().canThrow())
                .pause(600)
                .repereInterface("lancer", mc -> surDes(mc, 256, 198))
                .prise("des-lancer")
                .client("Robin lance ses dés", mc -> ecranDes(mc).throwButton().onPress())
                .attendre("dés de Robin reçus", () -> Minecraft.getInstance().screen instanceof DiceScreen e && e.state() != null
                        && e.state().seats().stream().anyMatch(v -> v.index() == 0 && v.thrown()))
                .pause(2600)
                .prise("des-robin")
                .fermer()
                .client("interface masquée, table vue du dessus", mc -> WikiStudio.ath(mc, false))
                .camera(new Vec3(-0.2, 2.2, 3.3), new Vec3(-0.2, 0.9, 1.1))
                .pause(2600)
                .prise("des-sur-la-table")
                .client("clic droit sur la table", mc -> {
                    WikiStudio.ath(mc, true);
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("écran rouvert", () -> Minecraft.getInstance().screen instanceof DiceScreen e && e.state() != null)
                .serveur("Maelle lance à son tour", lieu -> constat("lancer de Maelle : "
                        + DiceTables.get(lieu.serveur()).throwDice(ScenesEconomie.figurant(MAELLE).joueur(), tableGlobale(lieu))))
                .attendre("résultat", () -> phaseDes(Minecraft.getInstance(), DiceTable.Phase.RESULT))
                .pause(2600)
                .prise("des-resultat")
                .attendre("duel payé", () -> phaseDes(Minecraft.getInstance(), DiceTable.Phase.IDLE)
                        && ecranDes(Minecraft.getInstance()).state().lastPaid() > 0)
                .pause(600)
                .client("constat", mc -> constat("dés : misé " + ecranDes(mc).state().lastStaked() + ", reçu "
                        + ecranDes(mc).state().lastPaid()))
                .prise("des-gains")
                .serveur("tirage de production rétabli", lieu -> DiceDraw.useSource(null))
                .fermer()
                .client("barre visible", mc -> {
                    barreVisible(mc);
                    mc.player.getInventory().selected = 8;
                })
                .pause(500)
                .prise("des-barre")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }


    // --- la triche et le contrôle d'équité (lot C8) -------------------------------------------------------------------

    /**
     * Robin, gérant, règle sa roulette en faveur de Maelle ; 150 lancers sont vraiment joués et payés par le serveur (mises
     * de Maelle, tirage de production truqué par le réglage) ; puis Robin, avec le contrôleur d'équité, contrôle la table.
     */
    private void controle(Atelier atelier) {
        atelier.scene("controle")
                .serveur("salle, table de roulette, Robin gérant, Maelle avantagée, 150 lancers joués", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 40, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(TABLE.getX(), TABLE.getY(), TABLE.getZ(), CasinoRegistry.ROULETTE_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    RouletteTableBlock.build(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()), Direction.SOUTH,
                            FORTUNE);
                    CasinoAccounts.get(lieu.serveur()).addManager(lieu.joueur().getUUID(), FORTUNE);
                    JoueurDeTest m = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(1.9, 0, 3.0), 180F, true);
                    RouletteTables tables = RouletteTables.get(lieu.serveur());
                    var jeu = FairnessService.resolve(lieu.monde(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()))
                            .orElseThrow();
                    constat("réglage : " + FairnessService.rig(lieu.joueur(), jeu, RigSetting.Mode.PLAYER,
                            RigSetting.Strength.STRONG, MAELLE));
                    for (int i = 0; i < 150; i++) {
                        m.joueur().getInventory().clearContent();
                        m.joueur().getInventory().setItem(0, jetons(ChipValue.ONE, 10));
                        tables.place(m.joueur(), tableGlobale(lieu), RouletteBet.straight(i % 37).orElseThrow(),
                                ChipValue.ONE, 2);
                        RouletteTable table = tables.at(tableGlobale(lieu)).orElseThrow().table();
                        tables.tickAt(lieu.serveur(), tableGlobale(lieu), table.deadline(), null);
                        tables.tickAt(lieu.serveur(), tableGlobale(lieu), table.deadline(), null);
                    }
                    m.joueur().getInventory().clearContent();
                    // La figurante s'éloigne : de près, son nom couvrirait la prise.
                    var loin = lieu.p(TABLE.getX(), TABLE.getY() + 40, TABLE.getZ());
                    m.joueur().teleportTo(loin.getX(), loin.getY(), loin.getZ());
                    equiper(lieu.joueur(), new ItemStack(CasinoRegistry.FAIRNESS_TESTER.get()));
                    lieu.joueur().getInventory().selected = 8;
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.9, 4.2), new Vec3(0.5, 0.9, 1.0))
                .pause(600)
                .client("clic droit sur la table, main vide", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(TABLE), Direction.UP);
                })
                .attendre("tapis ouvert, onglet du gérant", () -> Minecraft.getInstance().screen instanceof RouletteScreen e
                        && e.state() != null && bouton("gui.oneforallsurvival.casino.fair.tab") != null
                        && bouton("gui.oneforallsurvival.casino.fair.tab").visible)
                .pause(600)
                .repereInterface("onglet", mc -> coin(bouton("gui.oneforallsurvival.casino.fair.tab")))
                .prise("triche-onglet")
                .client("onglet Coulisses", mc -> bouton("gui.oneforallsurvival.casino.fair.tab").onPress())
                .attendre("réglage à l'écran", () -> Minecraft.getInstance().screen instanceof RiggingScreen)
                .pause(600)
                .prise("triche-reglage")
                .fermer()
                .client("contrôleur en main, barre et message visibles", mc -> {
                    mc.player.getInventory().selected = 0;
                    barreEtMessage(mc);
                })
                .pause(600)
                .client("clic droit sur la table avec le contrôleur", mc -> FilmTournage.clicDroit(mc,
                        WikiStudio.origineEnCours().offset(TABLE), Direction.UP))
                .pause(1500)
                .prise("controle-en-cours")
                .attendre("rapport", () -> Minecraft.getInstance().screen instanceof FairReportScreen)
                .pause(600)
                .prise("controle-rapport")
                .client("dresser le procès-verbal", mc -> appuyer(mc, "gui.oneforallsurvival.casino.fair.report.seal"))
                .pause(1200)
                .client("procès-verbal en main", mc -> {
                    barreVisible(mc);
                    for (int i = 0; i < 9; i++) {
                        if (mc.player.getInventory().getItem(i).is(CasinoRegistry.FAIRNESS_REPORT.get())) {
                            mc.player.getInventory().selected = i;
                        }
                    }
                })
                .pause(600)
                .prise("controle-pv")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    /** Le bouton de l'écran ouvert qui porte ce libellé, ou rien. */
    private static Button bouton(String cle) {
        var ecran = Minecraft.getInstance().screen;
        if (ecran == null) {
            return null;
        }
        String libelle = net.minecraft.network.chat.Component.translatable(cle).getString();
        return ecran.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> libelle.equals(b.getMessage().getString())).findFirst().orElse(null);
    }

    /** Le bord bas droit du bouton : le repère n'en couvre pas le libellé. */
    private static double[] coin(Button b) {
        return new double[] {b.getX() + b.getWidth(), b.getY() + b.getHeight()};
    }

    // --- la machine à sous (lot C6) -------------------------------------------------------------------------------------

    private static final BlockPos MACHINE = new BlockPos(0, 0, 1);

    private static SlotScreen machineEcran(Minecraft mc) {
        return (SlotScreen) mc.screen;
    }

    /** Impose les trois symboles du prochain tour (la prise de vue doit montrer un gain précis, pas le hasard). */
    private static void imposer(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        SlotOdds odds = SlotMachines.currentOdds();
        SlotSymbol[] voulus = {a, b, c};
        int[] jets = new int[6];
        for (int i = 0; i < 3; i++) {
            int curseur = 0;
            for (SlotSymbol s : SlotSymbol.values()) {
                if (s == voulus[i]) {
                    jets[i] = curseur;
                }
                curseur += odds.weight(s);
            }
        }
        int[] rang = {0};
        SlotMachines.useSource(bound -> rang[0] < jets.length ? jets[rang[0]++] % bound : 0);
    }

    private static double[] surEcran(Minecraft mc, int x, int y) {
        SlotScreen e = machineEcran(mc);
        return new double[] {e.getGuiLeft() + x, e.getGuiTop() + y};
    }

    private void machine(Atelier atelier) {
        atelier.scene("machine")
                .serveur("salle, coffre, machine à sous, Robin avec 120 unités de jetons", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, FORTUNE, 12, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    BlockPos principal = lieu.p(MACHINE.getX(), MACHINE.getY(), MACHINE.getZ());
                    lieu.poser(MACHINE.getX(), MACHINE.getY(), MACHINE.getZ(), CasinoRegistry.SLOT_MACHINE.get()
                            .defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    SlotMachineBlock.build(lieu.monde(), principal, Direction.SOUTH, FORTUNE);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 4), jetons(ChipValue.FIVE, 4));
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.7, 3.6), new Vec3(0.5, 1.15, 1.5))
                .pause(600)
                .prise("machine-poste")
                .client("clic droit sur la machine", mc -> {
                    FilmTournage.tenirVide(mc);
                    FilmTournage.clicDroit(mc, WikiStudio.origineEnCours().offset(MACHINE), Direction.UP);
                })
                .attendre("écran ouvert", () -> Minecraft.getInstance().screen instanceof SlotScreen e && e.state() != null)
                .pause(600)
                .client("deux jetons de 25 et quatre de 5", mc -> {
                    SlotScreen e = machineEcran(mc);
                    e.mouseClicked(e.chipCenter(2)[0], e.chipCenter(2)[1], 0);
                    e.mouseClicked(e.chipCenter(2)[0], e.chipCenter(2)[1], 0);
                    for (int i = 0; i < 4; i++) {
                        e.mouseClicked(e.chipCenter(1)[0], e.chipCenter(1)[1], 0);
                    }
                })
                .pause(600)
                .repereInterface("cagnotte", mc -> surEcran(mc, 128, 22))
                .repereInterface("rouleaux", mc -> surEcran(mc, 128, 88))
                .repereInterface("mise", mc -> surEcran(mc, 128, 178))
                .repereInterface("levier", mc -> surEcran(mc, 68, 205))
                .repereInterface("bornes", mc -> surEcran(mc, 128, 225))
                .prise("machine-ecran")
                .client("le levier : deux cerises, 70 jetons misés", mc -> {
                    imposer(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.LEMON);
                    machineEcran(mc).pullButton().onPress();
                })
                .attendre("rouleaux en route", () -> Minecraft.getInstance().screen instanceof SlotScreen e && e.state() != null
                        && e.state().spinning())
                .pause(900)
                .prise("machine-rouleaux")
                .attendre("tour payé", () -> Minecraft.getInstance().screen instanceof SlotScreen e && e.state() != null
                        && !e.state().spinning() && e.state().lastPaid() > 0)
                .pause(600)
                .client("constat", mc -> constat("machine : misé " + machineEcran(mc).state().lastStaked() + ", reçu "
                        + machineEcran(mc).state().lastPaid() + ", cagnotte " + machineEcran(mc).state().pool()))
                .repereInterface("resultat", mc -> surEcran(mc, 128, 140))
                .prise("machine-gain")
                .fermer()
                .client("la machine de près", mc -> SlotMachines.useSource(null))
                .camera(new Vec3(0.5, 1.5, 2.9), new Vec3(0.5, 1.45, 1.5))
                .pause(700)
                .prise("machine-cagnotte")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
    }

    // --- la salle des jeux et les quatre orientations -------------------------------------------------------------------

    /** Le sol de bois sombre de {@code x0} à {@code x1} et de {@code z0} à {@code z1}, vidé au-dessus. */
    private static void plancher(Lieu lieu, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                lieu.poser(x, -1, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                for (int y = 0; y <= 3; y++) {
                    lieu.poser(x, y, z, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static GlobalPos global(Lieu lieu, BlockPos rel) {
        return GlobalPos.of(lieu.monde().dimension(), lieu.p(rel.getX(), rel.getY(), rel.getZ()));
    }

    private static void poserBlackjack(Lieu lieu, BlockPos rel, Direction face) {
        lieu.poser(rel.getX(), rel.getY(), rel.getZ(), CasinoRegistry.BLACKJACK_TABLE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, face));
        BlackjackTableBlock.build(lieu.monde(), lieu.p(rel.getX(), rel.getY(), rel.getZ()), face, FORTUNE);
    }

    private static void poserDes(Lieu lieu, BlockPos rel, Direction face) {
        lieu.poser(rel.getX(), rel.getY(), rel.getZ(), CasinoRegistry.DICE_TABLE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, face));
        DiceTableBlock.build(lieu.monde(), lieu.p(rel.getX(), rel.getY(), rel.getZ()), face, FORTUNE);
    }

    private static void poserMachine(Lieu lieu, BlockPos rel, Direction face) {
        lieu.poser(rel.getX(), rel.getY(), rel.getZ(), CasinoRegistry.SLOT_MACHINE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, face));
        SlotMachineBlock.build(lieu.monde(), lieu.p(rel.getX(), rel.getY(), rel.getZ()), face, FORTUNE);
    }

    private static JoueurDeTest joueurDeJetons(Lieu lieu, String nom, double x) {
        JoueurDeTest j = ScenesEconomie.figurant(lieu, nom, new Vec3(x, 0, 11.0), 180F, true);
        j.joueur().getInventory().clearContent();
        j.joueur().getInventory().setItem(0, jetons(ChipValue.FIVE, 40));
        j.joueur().getInventory().setItem(1, jetons(ChipValue.ONE, 40));
        return j;
    }

    private void salleDesJeux(Atelier atelier) {
        BlockPos roulette = new BlockPos(-2, 0, 0);
        BlockPos blackjack = new BlockPos(3, 0, 1);
        BlockPos des = new BlockPos(-2, 0, 4);
        atelier.scene("salle-jeux")
                .serveur("la salle : roulette, blackjack, dés et deux machines à sous", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    salle(lieu);
                    plancher(lieu, -7, 7, -2, 8);
                    tresorerie(lieu, FORTUNE, 40, 40, 30);
                    poserCoffre(lieu, FORTUNE, COFFRE);
                    lieu.poser(roulette.getX(), 0, roulette.getZ(), CasinoRegistry.ROULETTE_TABLE.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                    RouletteTableBlock.build(lieu.monde(), lieu.p(roulette.getX(), 0, roulette.getZ()), Direction.SOUTH, FORTUNE);
                    poserBlackjack(lieu, blackjack, Direction.SOUTH);
                    poserDes(lieu, des, Direction.SOUTH);
                    poserMachine(lieu, new BlockPos(2, 0, -2), Direction.SOUTH);
                    poserMachine(lieu, new BlockPos(4, 0, -2), Direction.SOUTH);
                    equiper(lieu.joueur());
                })
                .pause(1500)
                .camera(new Vec3(0.4, 3.9, 8.6), new Vec3(0.3, 0.6, 1.0))
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("des mises partout", lieu -> {
                    JoueurDeTest a = joueurDeJetons(lieu, MAELLE, 5.5);
                    JoueurDeTest b = joueurDeJetons(lieu, "Hugo", -5.5);
                    constat("salle : blackjack " + BlackjackTables.get(lieu.serveur()).bet(a.joueur(), global(lieu, blackjack),
                            ChipValue.FIVE, 2) + ", dés "
                            + DiceTables.get(lieu.serveur()).bet(a.joueur(), global(lieu, des), ChipValue.FIVE, 2) + " puis "
                            + DiceTables.get(lieu.serveur()).bet(b.joueur(), global(lieu, des), ChipValue.FIVE, 2)
                            + ", machines " + SlotMachines.get(lieu.serveur())
                                    .pull(a.joueur(), global(lieu, new BlockPos(2, 0, -2)), 1, 0, 0) + " "
                            + SlotMachines.get(lieu.serveur())
                                    .pull(b.joueur(), global(lieu, new BlockPos(4, 0, -2)), 1, 0, 0));
                })
                .pause(85_000)
                .serveur("les dés roulent", lieu -> {
                    DiceTables t = DiceTables.get(lieu.serveur());
                    constat("salle : lancer " + t.throwDice(ScenesEconomie.figurant(MAELLE).joueur(), global(lieu, des)));
                })
                .pause(2600)
                .prise("salle-jeux")
                .serveur("figurants partis", lieu -> ScenesEconomie.quitterFigurants());
    }

    /** Vérification des quatre orientations (« -PwikiSeul=casino:sens ») : chaque jeu garni, vu du côté de son joueur. */
    private void sens(Atelier atelier) {
        Direction[] faces = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
        Scene scene = atelier.scene("sens")
                .serveur("quatre de chaque, une par orientation", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    ile(lieu);
                    plancher(lieu, -4, 22, -4, 14);
                    tresorerie(lieu, FORTUNE, 40, 40, 30);
                    for (int i = 0; i < faces.length; i++) {
                        poserBlackjack(lieu, new BlockPos(i * 6, 0, 0), faces[i]);
                        poserDes(lieu, new BlockPos(i * 6, 0, 5), faces[i]);
                        poserMachine(lieu, new BlockPos(i * 6, 0, 10), faces[i]);
                    }
                    equiper(lieu.joueur());
                })
                .pause(1500)
                .camera(new Vec3(9.0, 9.0, 18.0), new Vec3(9.0, 0.0, 4.0))
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("mises et tirages", lieu -> {
                    JoueurDeTest a = joueurDeJetons(lieu, MAELLE, 8.0);
                    JoueurDeTest b = joueurDeJetons(lieu, "Hugo", 10.0);
                    for (int i = 0; i < faces.length; i++) {
                        BlackjackTables.get(lieu.serveur()).bet(a.joueur(), global(lieu, new BlockPos(i * 6, 0, 0)),
                                ChipValue.FIVE, 2);
                        BlackjackTables.get(lieu.serveur()).bet(b.joueur(), global(lieu, new BlockPos(i * 6, 0, 0)),
                                ChipValue.FIVE, 1);
                        SlotMachines.get(lieu.serveur()).pull(a.joueur(), global(lieu, new BlockPos(i * 6, 0, 10)), 1, 0, 0);
                    }
                })
                .pause(86_000)
                .serveur("les dés", lieu -> {
                    DiceTables t = DiceTables.get(lieu.serveur());
                    for (int i = 0; i < faces.length; i++) {
                        GlobalPos p = global(lieu, new BlockPos(i * 6, 0, 5));
                        t.bet(ScenesEconomie.figurant(MAELLE).joueur(), p, ChipValue.FIVE, 2);
                        t.bet(ScenesEconomie.figurant("Hugo").joueur(), p, ChipValue.FIVE, 2);
                        t.throwDice(ScenesEconomie.figurant(MAELLE).joueur(), p);
                        t.throwDice(ScenesEconomie.figurant("Hugo").joueur(), p);
                    }
                })
                .pause(2600);
        for (int i = 0; i < faces.length; i++) {
            Direction f = faces[i];
            Direction cote = f.getClockWise();
            for (int rang = 0; rang < 3; rang++) {
                double large = rang == 2 ? 0.0 : 0.5;
                Vec3 centre = new Vec3(i * 6 + 0.5 + cote.getStepX() * large, rang == 2 ? 1.1 : 0.8,
                        rang * 5 + 0.5 + cote.getStepZ() * large);
                double recul = rang == 2 ? 2.4 : 1.7;
                scene.camera(centre.add(f.getStepX() * recul, rang == 2 ? 0.7 : 1.5, f.getStepZ() * recul), centre)
                        .pause(350)
                        .prise("sens-" + new String[] {"blackjack", "des", "machine"}[rang] + "-" + f.getSerializedName());
            }
        }
        scene.serveur("figurants partis", lieu -> ScenesEconomie.quitterFigurants());
    }

    // --- un rachat refusé : l'alerte de trésorerie ----------------------------------------------------------------------

    private void refus(Atelier atelier) {
        Scene scene = atelier.scene("refus")
                .serveur("Doublon : coffre presque vide, racheteur, Robin avec 40 unités de jetons", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, DOUBLON, 0, 3, 0);
                    poserCoffre(lieu, DOUBLON, COFFRE);
                    pnj(lieu, 0.5, -1.0, CasinoNpcEntity.BUYER, 1, DOUBLON);
                    equiper(lieu.joueur(), jetons(ChipValue.TWENTY_FIVE, 1), jetons(ChipValue.FIVE, 3));
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .pause(1200)
                .camera(new Vec3(0.5, 1.62, 1.7), new Vec3(0.5, 1.2, -1.0))
                .client("clic droit sur le racheteur", mc -> parler(mc, CasinoNpcEntity.BUYER))
                .attendre("écran d'échange", () -> Minecraft.getInstance().screen instanceof CasinoShopScreen)
                .pause(500)
                .client("« Tout mettre »", mc -> appuyer(mc, "gui.oneforallsurvival.casino.all"))
                .client("chat visible", ScenesEconomie::chatVisible)
                .pause(300)
                .client("« Revendre »", mc -> appuyer(mc, "gui.oneforallsurvival.casino.sell"))
                .attendre("résultat", ScenesCasino::resultatRecu)
                .attendre("alerte reçue", () -> ScenesEconomie.cle("message.oneforallsurvival.casino.alert.refused"))
                .pause(900)
                .client("constat du refus", mc -> constat("rachat refusé : résultat "
                        + boutique(mc).getMenu().lastResult() + " (6 = refusé)"))
                .prise("refus-ecran")
                .fermer()
                .client("chat haut", mc -> mc.options.chatHeightUnfocused().set(1.0))
                .pause(500)
                .prise("alerte-chat")
                .serveur("5 pièces d'or au coffre : la trésorerie couvre de nouveau", lieu -> {
                    EnumMap<Coin, Long> or = new EnumMap<>(Coin.class);
                    or.put(Coin.GOLD, 5L);
                    CasinoAccounts.get(lieu.serveur()).deposit(DOUBLON, or);
                    CasinoAlerts.evaluate(lieu.serveur(), DOUBLON);
                })
                .attendre("trésorerie rétablie", () -> ScenesEconomie.cle("message.oneforallsurvival.casino.alert.recovered"))
                .pause(900)
                .prise("alerte-retablie");
        rangerChat(scene);
    }

    // --- le statut, le suivi et le registre ----------------------------------------------------------------------------

    private void gestion(Atelier atelier) {
        Scene scene = atelier.scene("gestion")
                .serveur("Brelan : coffre garni, Maelle connectée, retours de commande visibles", lieu -> {
                    salle(lieu);
                    tresorerie(lieu, BRELAN, 6, 0, 0);
                    poserCoffre(lieu, BRELAN, COFFRE);
                    JoueurDeTest m = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(2.4, 0, 1.4), 180F, true);
                    m.joueur().getInventory().setItem(0, pieces(Coin.GOLD, 4));
                    equiper(lieu.joueur(), pieces(Coin.GOLD, 6));
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 2.0, -3.0))
                .pause(500)
                .client("chat visible", ScenesEconomie::chatVisible)
                .client("/casino statut add Maelle Brelan", mc -> taper(mc, "casino statut add " + MAELLE + " " + BRELAN))
                .attendre("statut accordé", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.status_added"))
                .client("/casino statut list", mc -> taper(mc, "casino statut list " + BRELAN))
                .attendre("liste", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.status_line"))
                .pause(900)
                .prise("statut-chat")
                .serveur("Robin achète 40 unités, Maelle 30, Robin en revend 25", lieu -> {
                    EnumMap<ChipValue, Long> r = new EnumMap<>(ChipValue.class);
                    r.put(ChipValue.TWENTY_FIVE, 1L);
                    r.put(ChipValue.FIVE, 3L);
                    constat("achat de Robin : " + CasinoTrade.buy(lieu.joueur(), BRELAN, r));
                    EnumMap<ChipValue, Long> m = new EnumMap<>(ChipValue.class);
                    m.put(ChipValue.TWENTY_FIVE, 1L);
                    m.put(ChipValue.FIVE, 1L);
                    constat("achat de Maelle : " + CasinoTrade.buy(ScenesEconomie.figurant(MAELLE).joueur(), BRELAN, m));
                    EnumMap<ChipValue, Long> s = new EnumMap<>(ChipValue.class);
                    s.put(ChipValue.TWENTY_FIVE, 1L);
                    constat("rachat de Robin : " + CasinoTrade.redeem(lieu.joueur(), BRELAN, s));
                })
                .client("chat vidé", mc -> mc.gui.getChat().clearMessages(false))
                .client("/casino suivi Brelan", mc -> taper(mc, "casino suivi " + BRELAN))
                .attendre("suivi", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.follow_circulation"))
                .pause(900)
                .prise("suivi-chat")
                .client("chat haut, large, vidé", mc -> {
                    chatHaut(mc);
                    mc.options.chatWidth().set(1.0);
                })
                .client("/casino registre Brelan", mc -> taper(mc, "casino registre " + BRELAN))
                .attendre("registre", () -> ScenesEconomie.cle("command.oneforallsurvival.casino.ledger_head"))
                .pause(900)
                .prise("registre-chat");
        rangerChat(scene);
    }
}
