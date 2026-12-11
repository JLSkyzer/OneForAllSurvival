package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesElectricite.face;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.client.TownBoardRenderer;
import dev.oneforallsurvival.economy.client.TownFinancesCache;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownLevy;
import dev.oneforallsurvival.townhall.TownLevyData;
import dev.oneforallsurvival.townhall.TownTaxes;
import dev.oneforallsurvival.townhall.client.DeskConfirmScreen;
import dev.oneforallsurvival.townhall.client.DeskFormScreen;
import dev.oneforallsurvival.townhall.client.TownHallScreen;
import dev.oneforallsurvival.economy.town.TownBoardBlock;
import dev.oneforallsurvival.economy.town.TownFinances;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.client.PowerPanelScreen;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout;
import dev.oneforallsurvival.phone.net.client.OperatorPanelScreen;
import dev.oneforallsurvival.phone.net.OperatorActionPacket;
import dev.oneforallsurvival.townhall.FieldDecisions;
import dev.oneforallsurvival.townhall.FieldGesture;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.townhall.Announcements;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Le chapitre « Maire » du wiki : la mairie avec sa maire (un joueur simulé, Maelle, nommé par la console) et son nom
 * préfixé au-dessus de la tête ; la nomination tapée au chat ; les gestes de la mairie sur les réseaux ({@code /power},
 * {@code /operator}). Le joueur de l'atelier (Robin) est opérateur (monde solo avec commandes) : ses commandes passent
 * aussi pour lui comme pour l'équipe ; les réponses sont celles qu'un maire reçoit (même chemin, même message).
 */
public final class ScenesMaire implements Chapitre {

    private static final BlockPos TRESOR = new BlockPos(-3, 0, -2);
    private static final BlockPos TABLEAU = new BlockPos(0, 0, -2);
    private static final String MAELLE = "Maelle";
    private static final String LUCAS = "Lucas";
    private static final String FOURNISSEUR = "Courant de la Baie";
    private static final String OPERATEUR = "Radio du Lagon";

    @Override
    public String id() {
        return "maire";
    }

    @Override
    public void scenes(Atelier atelier) {
        mairie(atelier);
        nommer(atelier);
        reseaux(atelier);
        terrain(atelier);
        terrainAvis(atelier);
        taxeVentes(atelier);
        annonces(atelier);
        registre(atelier);
        alerte(atelier);
        annonceTableau(atelier);
        tableauAnnonce(atelier);
        bureau(atelier);
    }

    // --- la taxe sur les ventes, les annonces, le registre, l'alerte (lot maire M1) --------------------------------

    private static final String TITRE_PORT = "Fête du port";
    private static final String TEXTE_PORT = "Rendez-vous samedi soir au ponton. La mairie offre le pain.";

    /** Robin maire, retours de commande visibles, annonces remises à zéro, chat vide et pleine largeur. */
    private static Scene sceneChat(Atelier atelier, String nom) {
        return atelier.scene(nom)
                .serveur("Robin maire ; aucune annonce", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + lieu.joueur().getGameProfile().getName());
                    Announcements.get(lieu.serveur()).resetForTests();
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .pause(500)
                .client("chat visible", ScenesEconomie::chatVisible);
    }

    /** Un message de plus de dix lignes : tout doit rester à l'image. */
    private static void chatHaut(net.minecraft.client.Minecraft mc) {
        mc.options.chatHeightUnfocused().set(1.0);
        mc.gui.getChat().clearMessages(false);
    }

    private static void rangerChat(Scene scene) {
        scene.client("hauteur du chat rendue", mc -> mc.options.chatHeightUnfocused().set(0.4440559392460575))
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement", lieu -> {
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    Announcements.get(lieu.serveur()).resetForTests();
                    ScenesEconomie.retours(lieu.serveur(), false);
                    ScenesEconomie.quitterFigurants();
                });
    }

    private static void taxeVentes(Atelier atelier) {
        Scene scene = sceneChat(atelier, "taxe-ventes")
                .client("/townhall tax sales 5", mc -> mc.player.connection.sendCommand(
                        "townhall tax sales 5 financer le port"))
                .attendre("taxe fixée", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.sales_tax.set"))
                .attendre("annonce automatique", () -> ScenesEconomie.cle("message.oneforallsurvival.townhall.announcement"))
                .pause(1000)
                .prise("taxe-ventes-chat")
                .client("chat haut, vidé", ScenesMaire::chatHaut)
                .client("/townhall", mc -> mc.player.connection.sendCommand("townhall"))
                .attendre("la mairie", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.title"))
                .pause(1000)
                .prise("townhall-chat")
                .serveur("taxe remise à zéro", lieu -> dev.oneforallsurvival.townhall.TownTaxes.get(lieu.serveur())
                        .resetForTests());
        rangerChat(scene);
    }

    private static void annonces(Atelier atelier) {
        Scene scene = sceneChat(atelier, "annonces")
                .client("/townhall announce", mc -> mc.player.connection.sendCommand(
                        "townhall announce " + TITRE_PORT + " | " + TEXTE_PORT))
                .attendre("publiée", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.announce.done"))
                .pause(1000)
                .prise("annonce-chat")
                .client("chat vidé", mc -> mc.gui.getChat().clearMessages(false))
                .client("/townhall announcements", mc -> mc.player.connection.sendCommand("townhall announcements"))
                .attendre("liste", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.announcements.header"))
                .pause(1000)
                .prise("annonces-liste");
        rangerChat(scene);
    }

    private static void registre(Atelier atelier) {
        Scene scene = sceneChat(atelier, "registre")
                .serveur("trois décisions de Robin, maire", lieu -> {
                    ServerPlayer robin = lieu.joueur();
                    var source = robin.createCommandSourceStack().withSuppressedOutput();
                    for (String c : new String[] {"townhall tax sales 5 financer le port",
                            "power tax 5 entretien des lignes", "townhall announce " + TITRE_PORT + " | " + TEXTE_PORT}) {
                        lieu.serveur().getCommands().performPrefixedCommand(source, c);
                    }
                })
                .pause(1000)
                .client("chat haut, vidé", ScenesMaire::chatHaut)
                .client("chat large", mc -> mc.options.chatWidth().set(1.0))
                .client("/townhall log", mc -> mc.player.connection.sendCommand("townhall log"))
                .attendre("registre", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.log.header"))
                .pause(1000)
                .prise("registre-chat")
                .serveur("taxes remises", lieu -> {
                    dev.oneforallsurvival.townhall.TownTaxes.get(lieu.serveur()).resetForTests();
                    ScenesEconomie.console(lieu.serveur(), "power tax 0");
                });
        rangerChat(scene);
    }

    private static void alerte(Atelier atelier) {
        Scene scene = atelier.scene("alerte")
                .serveur("la mairie ; Maelle, maire, au trésor", lieu -> {
                    mairieDecor(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.figurant(lieu, MAELLE, new Vec3(TRESOR.getX() + 0.5, 0, TRESOR.getZ() + 2.0), 180F, true);
                    ScenesEconomie.console(lieu.serveur(), "role set " + MAELLE + " citoyen");
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + MAELLE);
                    ScenesEconomie.console(lieu.serveur(), "eco treasury give 1000 Fonds de la ville");
                    Announcements.get(lieu.serveur()).resetForTests();
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .pause(500)
                .client("chat visible", ScenesEconomie::chatVisible)
                .serveur("Maelle retire une émeraude (1 000 cuivres), avec un motif", lieu -> {
                    ServerPlayer p = lieu.serveur().getPlayerList().getPlayerByName(MAELLE);
                    BlockPos ou = lieu.p(TRESOR.getX(), 0, TRESOR.getZ());
                    // Posé par le décor, le bloc n'est pas le trésor noté : sans cela, l'ouverture est refusée.
                    TreasuryAccount.get(lieu.serveur())
                            .setPosition(net.minecraft.core.GlobalPos.of(lieu.monde().dimension(), ou));
                    boolean ouvert = dev.oneforallsurvival.economy.town.TreasuryBlock.open(p, ou);
                    long avant = TreasuryAccount.get(lieu.serveur()).total();
                    dev.oneforallsurvival.economy.town.TreasuryActionPacket.apply(p,
                            new dev.oneforallsurvival.economy.town.TreasuryActionPacket(ou,
                                    dev.oneforallsurvival.economy.CoinRequest.withdraw(
                                            dev.oneforallsurvival.economy.Coin.EMERALD, 1), "réparation du quai"));
                    p.closeContainer();
                    constat("retrait : ouvert " + ouvert + ", trésor " + avant + " -> "
                            + TreasuryAccount.get(lieu.serveur()).total());
                })
                .attendre("alerte reçue", () -> ScenesEconomie.cle("message.oneforallsurvival.townhall.spend_alert"))
                .pause(1000)
                .prise("alerte-chat");
        rangerChat(scene);
    }

    private static void annonceTableau(Atelier atelier) {
        atelier.scene("annonce-tableau")
                .serveur("la mairie ; une annonce courte", lieu -> {
                    mairieDecor(lieu);
                    ScenesEconomie.quitterFigurants();
                    Announcements.get(lieu.serveur()).resetForTests();
                    publier(lieu, TITRE_PORT, TEXTE_PORT);
                })
                .attendre("annonce reçue", () -> annonceRecue(TITRE_PORT))
                .camera(new Vec3(TABLEAU.getX() + 0.5, 1.6, TABLEAU.getZ() + 3.6),
                        new Vec3(TABLEAU.getX() + 0.5, 1.1, TABLEAU.getZ()))
                .attendre("face « Annonce »", () -> debutDeFace(true))
                .prise("tableau-annonce")
                .serveur("rangement", lieu -> Announcements.get(lieu.serveur()).resetForTests());
    }

    // --- la face « Annonce » du tableau ---------------------------------------------------------------------------

    /** Le titre le plus long (48 caractères). */
    private static final String TITRE_LONG = "Fête du port : grande réunion de toute la ville!";
    /** Le texte le plus long (280 caractères) de mots courants. */
    private static final String TEXTE_LONG = "Rendez-vous samedi soir au ponton pour la fête du port ! Apportez "
            + "du bois, du poisson et des torches : la mairie offre le pain. Les ingénieurs montrent le nouveau réseau "
            + "électrique, les médecins tiennent un poste de soins près de la plage et chacun peut donner son avis en mairie.";

    /** Un tableau tourné vers {@code face}, et le nom de son côté dans les prises. */
    private record Cote(String nom, Direction face, BlockPos maitresse) {
        /** Un point à {@code distance} blocs devant la face, à la hauteur {@code y}. */
        Vec3 devant(double distance, double y) {
            double d = 0.125 + distance;
            return new Vec3(maitresse.getX() + 0.5 + face.getStepX() * d, y,
                    maitresse.getZ() + 0.5 + face.getStepZ() * d);
        }
    }

    private static final Cote[] COTES = {
            new Cote("sud", Direction.SOUTH, new BlockPos(0, 0, -8)),
            new Cote("nord", Direction.NORTH, new BlockPos(0, 0, 6)),
            new Cote("est", Direction.EAST, new BlockPos(-10, 0, 0)),
            new Cote("ouest", Direction.WEST, new BlockPos(10, 0, 0))};

    private void tableauAnnonce(Atelier atelier) {
        Scene scene = atelier.scene("tableau-annonce")
                .serveur("quatre tableaux ; l'annonce la plus longue", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    for (Cote c : COTES) {
                        ((TownBoardBlock) EconomyRegistry.TOWN_BOARD.get()).placeWhole(lieu.monde(),
                                lieu.p(c.maitresse().getX(), 0, c.maitresse().getZ()), c.face());
                    }
                    Announcements.get(lieu.serveur()).resetForTests();
                    if (TreasuryAccount.get(lieu.serveur()).total() < 1_500L) {
                        ScenesEconomie.console(lieu.serveur(), "eco treasury give 1500 Fonds de la ville");
                    }
                    publier(lieu, TITRE_LONG, TEXTE_LONG);
                })
                .attendre("annonce reçue", () -> annonceRecue(TITRE_LONG));
        quatreCotes(scene, "annonce-longue");
        faceTresor(scene, COTES[0]);
        scene.serveur("l'annonce la plus courte", lieu -> publier(lieu, "Eau", "Coupée."))
                .attendre("annonce reçue", () -> annonceRecue("Eau"));
        quatreCotes(scene, "annonce-courte");
        String colle = "W".repeat(48);
        scene.serveur("des mots sans espace", lieu -> publier(lieu, colle, "x".repeat(280)))
                .attendre("annonce reçue", () -> annonceRecue(colle));
        faceAnnonce(scene, COTES[0], "annonce-sans-espace");
        scene.serveur("la plus longue de nouveau, au chat", lieu -> {
                    Announcements.get(lieu.serveur()).resetForTests();
                    publier(lieu, TITRE_LONG, TEXTE_LONG);
                })
                .attendre("annonce reçue", () -> annonceRecue(TITRE_LONG))
                .camera(COTES[0].devant(4.0, 1.6), COTES[0].devant(0.0, 1.1))
                .client("chat vidé et visible, pleine largeur", mc -> {
                    mc.gui.getChat().clearMessages(false);
                    ScenesEconomie.chatVisible(mc);
                    mc.options.chatWidth().set(1.0);
                    mc.options.chatHeightUnfocused().set(1.0);
                })
                .pause(500)
                .clicDroit(COTES[0].maitresse(), Direction.SOUTH)
                .attendre("réponse du tableau", () -> ScenesEconomie.cle("gui.oneforallsurvival.town_board.title"))
                .pause(1000)
                .prise("annonce-clic")
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement", lieu -> Announcements.get(lieu.serveur()).resetForTests());
    }

    private static void publier(Lieu lieu, String titre, String texte) {
        ScenesEconomie.console(lieu.serveur(), "townhall announce " + titre + " | " + texte);
        constat("annonce : titre " + titre.length() + " car., texte " + texte.length() + " car., dernière = "
                + Announcements.get(lieu.serveur()).latest().map(a -> a.title()).orElse("aucune"));
    }

    private static boolean annonceRecue(String titre) {
        TownFinances.Snapshot recu = TownFinancesCache.get();
        return recu != null && titre.equals(recu.announcementTitle());
    }

    private static void quatreCotes(Scene scene, String nom) {
        for (Cote c : COTES) {
            faceAnnonce(scene, c, nom + "-" + c.nom());
        }
    }

    /** La caméra à quatre blocs, puis la prise au début d'une fenêtre « Annonce » (dix secondes, horloge du client). */
    private static void faceAnnonce(Scene scene, Cote c, String prise) {
        scene.camera(c.devant(4.0, 1.6), c.devant(0.0, 1.1))
                .attendre("face « Annonce »", () -> debutDeFace(true))
                .prise(prise);
    }

    private static void faceTresor(Scene scene, Cote c) {
        scene.camera(c.devant(4.0, 1.6), c.devant(0.0, 1.1))
                .attendre("face « Trésor »", () -> debutDeFace(false))
                .prise("annonce-face-tresor");
    }

    private static boolean debutDeFace(boolean annonce) {
        long maintenant = Util.getMillis();
        return TownBoardRenderer.announcementFace(maintenant) == annonce
                && maintenant % TownBoardRenderer.FACE_MILLIS < 4_000L;
    }

    /** La mairie de briques, le trésor et le tableau ; Maelle, maire, devant. */
    static void mairieDecor(Lieu lieu) {
        ile(lieu);
        for (int x = -6; x <= 6; x++) {
            for (int y = 0; y <= 3; y++) {
                lieu.poser(x, y, -3, Blocks.STONE_BRICKS.defaultBlockState());
            }
            lieu.poser(x, 4, -3, Blocks.STONE_BRICK_SLAB.defaultBlockState());
        }
        lieu.poser(-5, 0, -1, Blocks.LANTERN.defaultBlockState());
        lieu.poser(5, 0, -1, Blocks.LANTERN.defaultBlockState());
        lieu.poser(TRESOR.getX(), 0, TRESOR.getZ(), face(EconomyRegistry.TREASURY.get()));
        ((TownBoardBlock) EconomyRegistry.TOWN_BOARD.get()).placeWhole(lieu.monde(),
                lieu.p(TABLEAU.getX(), 0, TABLEAU.getZ()), Direction.SOUTH);
        if (TreasuryAccount.get(lieu.serveur()).total() < 1_500L) {
            ScenesEconomie.console(lieu.serveur(), "eco treasury give 1500 Fonds de la ville");
        }
    }

    // --- la mairie et sa maire -------------------------------------------------------------------------------------

    private void mairie(Atelier atelier) {
        atelier.scene("mairie")
                .serveur("la mairie ; Maelle, citoyenne, nommée maire", lieu -> {
                    mairieDecor(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.figurant(lieu, MAELLE, new Vec3(2.6, 0, -0.8), 0F, true);
                    ScenesEconomie.console(lieu.serveur(), "role set " + MAELLE + " citoyen");
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + MAELLE);
                    constat("maire : " + dev.oneforallsurvival.role.RoleSavedData.get(lieu.serveur()).book().mayor());
                    // La nomination s'annonce toute seule : sans ce retrait, le tableau alternerait avec la face « Annonce ».
                    Announcements.get(lieu.serveur()).resetForTests();
                })
                .attendre("tableau sans annonce", () -> TownFinancesCache.get() != null
                        && !TownFinancesCache.get().hasAnnouncement())
                .client("noms au-dessus des têtes, rien d'autre", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements();
                    WikiStudio.reticule(false);
                    mc.gameRenderer.setRenderHand(false);
                })
                .camera(new Vec3(0.0, 2.1, 6.4), new Vec3(-0.2, 1.1, -1.5))
                .pause(1500)
                .repereMonde("maire", new Vec3(2.6, 2.25, -0.8))
                .repereBloc("tresor", TRESOR, 0.5, 1.0, 0.5)
                .repereBloc("tableau", TABLEAU, 0.5, 1.6, 0.9)
                .prise("mairie")
                .camera(new Vec3(1.9, 2.0, 1.7), new Vec3(2.6, 1.95, -0.8))
                .pause(1000)
                .prise("maire-nom")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("rangement", lieu -> {
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    ScenesEconomie.quitterFigurants();
                });
    }

    // --- nommer le maire -------------------------------------------------------------------------------------------

    private void nommer(Atelier atelier) {
        atelier.scene("nommer")
                .serveur("Maelle connectée, aucun maire ; retours de commande visibles", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, -2.0), 0F, true);
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    ScenesEconomie.retours(lieu.serveur(), true);
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .client("chat visible", ScenesEconomie::chatVisible)
                .client("/role mayor (personne)", mc -> mc.player.connection.sendCommand("role mayor"))
                .attendre("aucun maire", () -> ScenesEconomie.cle("command.oneforallsurvival.role.mayor.none"))
                .client("/role mayor set Maelle", mc -> mc.player.connection.sendCommand("role mayor set " + MAELLE))
                .attendre("Maelle maire", () -> ScenesEconomie.cle("command.oneforallsurvival.role.mayor.set"))
                .client("/role mayor", mc -> mc.player.connection.sendCommand("role mayor"))
                .attendre("qui est maire", () -> ScenesEconomie.cle("command.oneforallsurvival.role.mayor.show"))
                .client("/role mayor set Robin (remplace Maelle)", mc -> mc.player.connection.sendCommand("role mayor set "
                        + mc.player.getGameProfile().getName()))
                .attendre("remplacée", () -> ScenesEconomie.cle("command.oneforallsurvival.role.mayor.replaced"))
                .pause(1000)
                .echelle(3)
                .pause(500)
                .prise("nommer-chat")
                .echelle(2)
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement", lieu -> {
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    ScenesEconomie.retours(lieu.serveur(), false);
                    ScenesEconomie.quitterFigurants();
                });
    }

    // --- les réseaux : électricité et téléphone --------------------------------------------------------------------

    private void reseaux(Atelier atelier) {
        atelier.scene("reseaux")
                .serveur("Robin maire ; Lucas fournisseur ; Maelle opérateur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ServerPlayer robin = lieu.joueur();
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + robin.getGameProfile().getName());
                    ScenesEconomie.retours(lieu.serveur(), true);
                    JoueurDeTest lucas = ScenesEconomie.figurant(lieu, LUCAS, new Vec3(4.5, 0, 2.5), 90F, true);
                    ScenesEconomie.oublierFournisseur(lieu.serveur(), lucas.uuid());
                    ScenesEconomie.poserPar(lucas.joueur(), new ItemStack(GridRegistry.POWER_STATION_ITEM.get()),
                            lieu.p(3, -1, 0), Direction.UP);
                    var fonde = PowerStationBlock.found(lucas.joueur(), lieu.p(3, 0, 0), FOURNISSEUR);
                    PowerSuppliers r = PowerSuppliers.get(lieu.serveur());
                    PowerSupplier f = r.byFounder(lucas.uuid()).orElseThrow();
                    r.setNextPrice(f.id(), 18L);
                    r.setNextSubscription(f.id(), 10L);
                    constat("poste de Lucas : fondation " + fonde);
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(-3.5, 0, 2.5), 270F, true);
                    dev.oneforallsurvival.dev.OperateurDEssai.oublier(lieu.serveur(), maelle.uuid());
                    ScenesEconomie.poserPar(maelle.joueur(), new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()),
                            lieu.p(-3, -1, 0), Direction.UP);
                    var op = AntennaBlock.found(maelle.joueur(), lieu.p(-3, 0, 0), OPERATEUR);
                    constat("antenne de Maelle : fondation " + op + " ; opérateurs "
                            + PhoneOperators.get(lieu.serveur()).all().size());
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .client("chat visible, pleine largeur", mc -> {
                    ScenesEconomie.chatVisible(mc);
                    mc.options.chatWidth().set(1.0);
                })
                .client("/power suppliers", mc -> mc.player.connection.sendCommand("power suppliers"))
                .attendre("liste des fournisseurs", () -> ScenesEconomie.cle("command.oneforallsurvival.power.suppliers_title"))
                .client("/power cap 15", mc -> mc.player.connection.sendCommand("power cap 15"))
                .attendre("plafond réglé", () -> ScenesEconomie.cle("command.oneforallsurvival.power.cap_set"))
                .client("/power tax 5", mc -> mc.player.connection.sendCommand("power tax 5"))
                .attendre("taxe réglée", () -> ScenesEconomie.cle("command.oneforallsurvival.power.tax_set"))
                .pause(1000)
                .prise("reseaux-power")
                .client("chat vidé", mc -> mc.gui.getChat().clearMessages(false))
                .client("/operator list", mc -> mc.player.connection.sendCommand("operator list"))
                .attendre("liste des opérateurs", () -> ScenesEconomie.cle("command.oneforallsurvival.operator.list_title"))
                .client("/operator cap 40", mc -> mc.player.connection.sendCommand("operator cap 40"))
                .attendre("plafond du téléphone", () -> ScenesEconomie.cle("command.oneforallsurvival.operator.cap_set"))
                .pause(1000)
                .prise("reseaux-operator")
                .client("chat vidé", mc -> mc.gui.getChat().clearMessages(false))
                .client("/power remove (demande)", mc -> mc.player.connection.sendCommand("power remove \"" + FOURNISSEUR
                        + "\" Prix abusifs"))
                .attendre("demande de confirmation", () -> ScenesEconomie.cle("command.oneforallsurvival.power.remove_requested"))
                .pause(1000)
                .prise("reseaux-remove")
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement : réglages rendus, plus de maire", lieu -> {
                    ScenesEconomie.console(lieu.serveur(), "power cap 20");
                    ScenesEconomie.console(lieu.serveur(), "power tax 0");
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    ScenesEconomie.retours(lieu.serveur(), false);
                    ScenesEconomie.quitterFigurants();
                });
    }

    // --- sur le terrain : le motif aux panneaux, le registre, l'avis au fondateur (lot maire M3) -------------------

    private static final BlockPos POSTE_L = new BlockPos(3, 0, 0);
    private static final BlockPos ANTENNE_M = new BlockPos(-3, 0, 0);
    /** Un seul mot : la commande d'essai {@code fournisseurdessai abonner} ne prend pas d'espaces. */
    private static final String FOURNISSEUR_MOT = "Courant-Baie";
    private static final String ABONNEE = "Ines";

    /**
     * Robin, maire, chez Lucas (poste, une abonnée) puis chez Maelle (antenne) : le champ « Motif » sans texte, écrit,
     * les gestes joués pour de bon (couper, tarif), puis le registre.
     */
    private void terrain(Atelier atelier) {
        Scene scene = atelier.scene("terrain")
                .serveur("Robin maire ; Lucas fournisseur avec une abonnée ; Maelle opératrice", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + lieu.joueur().getGameProfile().getName());
                    ScenesEconomie.retours(lieu.serveur(), true);
                    JoueurDeTest lucas = ScenesEconomie.figurant(lieu, LUCAS, new Vec3(4.5, 0, 2.5), 90F, true);
                    ScenesEconomie.oublierFournisseur(lieu.serveur(), lucas.uuid());
                    ScenesEconomie.poserPar(lucas.joueur(), new ItemStack(GridRegistry.POWER_STATION_ITEM.get()),
                            lieu.p(3, -1, 0), Direction.UP);
                    constat("poste de Lucas : " + PowerStationBlock.found(lucas.joueur(), lieu.p(3, 0, 0), FOURNISSEUR_MOT));
                    lieu.poser(5, 0, 0, GridRegistry.METER.get().defaultBlockState().setValue(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                            Direction.WEST));
                    lieu.poser(5, 0, 2, GridRegistry.BREAKER.get().defaultBlockState().setValue(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                            Direction.WEST));
                    BlockPos compteur = lieu.p(5, 0, 0);
                    BlockPos disjoncteur = lieu.p(5, 0, 2);
                    ScenesEconomie.console(lieu.serveur(), "fournisseurdessai abonner " + FOURNISSEUR_MOT + " "
                            + compteur.getX() + " " + compteur.getY() + " " + compteur.getZ() + " "
                            + disjoncteur.getX() + " " + disjoncteur.getY() + " " + disjoncteur.getZ() + " " + ABONNEE);
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(-3.5, 0, 2.5), 270F, true);
                    dev.oneforallsurvival.dev.OperateurDEssai.oublier(lieu.serveur(), maelle.uuid());
                    ScenesEconomie.poserPar(maelle.joueur(), new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()),
                            lieu.p(-3, -1, 0), Direction.UP);
                    constat("antenne de Maelle : " + AntennaBlock.found(maelle.joueur(), lieu.p(-3, 0, 0), OPERATEUR));
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .client("chat visible, pleine largeur", mc -> {
                    ScenesEconomie.chatVisible(mc);
                    mc.options.chatWidth().set(1.0);
                })
                .regarder(POSTE_L, new Vec3(0.0, 0.8, 2.4))
                .ouvrirBloc(POSTE_L, Direction.SOUTH, PowerPanelScreen.class)
                .attendre("panneau du poste et abonnée", () -> ScenesEconomie.rangee(ABONNEE) != null
                        && ScenesEconomie.panneau().layout().reasonField() != null)
                .pause(800)
                .repereInterface("motif", mc -> ScenesEconomie.rect(ScenesEconomie.panneau().layout().reasonField(),
                        0.5, 2.0))
                .repereInterface("couper", mc -> ScenesEconomie.rect(ScenesEconomie.bouton(ABONNEE, 0), 0.5, 2.2))
                .prise("terrain-poste-vide")
                .client("motif écrit", mc -> ScenesEconomie.panneau().type("reason", "Plaintes de voisinage"))
                .pause(600)
                .prise("terrain-poste")
                .client("« Couper »", mc -> ScenesEconomie.cliquerRect(mc, ScenesEconomie.bouton(ABONNEE, 0)))
                .attendre("abonnée coupée", () -> ScenesEconomie.rangee(ABONNEE) != null
                        && ScenesEconomie.rangee(ABONNEE).cut())
                .pause(800)
                .fermer()
                .regarder(ANTENNE_M, new Vec3(0.3, 0.6, 2.4))
                .ouvrirBloc(ANTENNE_M, Direction.SOUTH, OperatorPanelScreen.class)
                .attendre("panneau de l'antenne", () -> ScenesTelephone.panneau() != null
                        && !ScenesTelephone.panneau().view().operatorId().isEmpty())
                .pause(600)
                .client("onglet Tarif", mc -> ScenesTelephone.cliquer(mc, ScenesTelephone.panneau()
                        .centreOf(OperatorPanelLayout.Tab.TARIFF, null, "")))
                .attendre("onglet Tarif", () -> ScenesTelephone.panneau() != null
                        && ScenesTelephone.panneau().tab() == OperatorPanelLayout.Tab.TARIFF)
                .pause(600)
                .client("champ du tarif", mc -> ScenesTelephone.cliquer(mc, ScenesTelephone.panneau()
                        .centreOf(null, null, "")))
                .client("tarif tapé", mc -> frapper(mc, "6"))
                .client("motif écrit", mc -> ScenesTelephone.panneau().typeReason("Prix abusifs au port"))
                .pause(600)
                .repereInterface("motif", mc -> {
                    var r = ScenesTelephone.disposition(ScenesTelephone.panneau()).reason();
                    return r == null ? null : new double[] {r.field().x() + r.field().w() * 0.5,
                            r.field().y() + r.field().h() + 9};
                })
                .prise("terrain-antenne")
                .client("« Fixer »", mc -> ScenesTelephone.cliquer(mc, ScenesTelephone.panneau()
                        .centreOf(null, OperatorActionPacket.Action.SET_TARIFF, "")))
                .pause(1200)
                .fermer()
                .pause(500)
                .client("chat haut, vidé", ScenesMaire::chatHaut)
                .client("/townhall log", mc -> mc.player.connection.sendCommand("townhall log"))
                .attendre("registre", () -> ScenesEconomie.cle("command.oneforallsurvival.townhall.log.header"))
                .pause(1000)
                .prise("terrain-registre");
        rangerChat(scene);
    }

    /**
     * L'avis que reçoit le fondateur : Maelle, maire, coupe le courant d'un client de Robin. Le geste lui-même est joué
     * à la scène « terrain » ; ici l'avis part de {@link FieldDecisions#record}, la fonction même du serveur.
     */
    private void terrainAvis(Atelier atelier) {
        Scene scene = atelier.scene("terrain-avis")
                .serveur("Maelle maire", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesEconomie.retours(lieu.serveur(), true);
                    ScenesEconomie.figurant(lieu, MAELLE, new Vec3(-3.5, 0, 2.5), 270F, true);
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + MAELLE);
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .pause(500)
                .client("chat visible, pleine largeur", mc -> {
                    ScenesEconomie.chatVisible(mc);
                    mc.options.chatWidth().set(1.0);
                    mc.gui.getChat().clearMessages(false);
                })
                .serveur("Maelle coupe le courant d'un client de Robin", lieu -> {
                    ServerPlayer maelle = lieu.serveur().getPlayerList().getPlayerByName(MAELLE);
                    FieldDecisions.record(maelle, FieldGesture.CUT, FOURNISSEUR, lieu.joueur().getUUID(), null,
                            ABONNEE, "Plaintes de voisinage");
                })
                .attendre("l'avis", () -> ScenesEconomie.cle("message.oneforallsurvival.townhall.field.cut"))
                .pause(1000)
                .prise("terrain-avis");
        rangerChat(scene);
    }

    // --- le bureau du maire (lot M2) : onglets, versement, taux, amendes, impôt -----------------------------------

    /**
     * Robin maire à son bureau, avec une ville qui a vécu : un fournisseur (Lucas), un opérateur (Maelle), des
     * mouvements au trésor. Chaque onglet est pris en image, puis les gestes qui ouvrent une fenêtre.
     */
    private void bureau(Atelier atelier) {
        Scene scene = atelier.scene("bureau")
                .serveur("la mairie ; Robin maire ; Lucas fournisseur ; Maelle opérateur", lieu -> {
                    mairieDecor(lieu);
                    ScenesEconomie.quitterFigurants();
                    ServerPlayer robin = lieu.joueur();
                    ScenesEconomie.console(lieu.serveur(), "role mayor set " + robin.getGameProfile().getName());
                    remettreLaVille(lieu);
                    TreasuryAccount.get(lieu.serveur()).setPosition(net.minecraft.core.GlobalPos.of(
                            lieu.monde().dimension(), lieu.p(TRESOR.getX(), 0, TRESOR.getZ())));
                    ScenesEconomie.console(lieu.serveur(), "eco treasury give 8400 Fonds de la ville");
                    JoueurDeTest lucas = ScenesEconomie.figurant(lieu, LUCAS, new Vec3(9.5, 0, 5.5), 90F, true);
                    ScenesEconomie.oublierFournisseur(lieu.serveur(), lucas.uuid());
                    ScenesEconomie.poserPar(lucas.joueur(), new ItemStack(GridRegistry.POWER_STATION_ITEM.get()),
                            lieu.p(8, -1, 4), Direction.UP);
                    constat("poste de Lucas : "
                            + PowerStationBlock.found(lucas.joueur(), lieu.p(8, 0, 4), FOURNISSEUR));
                    PowerSuppliers r = PowerSuppliers.get(lieu.serveur());
                    PowerSupplier f = r.byFounder(lucas.uuid()).orElseThrow();
                    r.setNextPrice(f.id(), 18L);
                    r.setNextSubscription(f.id(), 10L);
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(-8.5, 0, 5.5), 270F, true);
                    dev.oneforallsurvival.dev.OperateurDEssai.oublier(lieu.serveur(), maelle.uuid());
                    ScenesEconomie.poserPar(maelle.joueur(), new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()),
                            lieu.p(-8, -1, 4), Direction.UP);
                    constat("antenne de Maelle : "
                            + AntennaBlock.found(maelle.joueur(), lieu.p(-8, 0, 4), OPERATEUR));
                    robin.getInventory().clearContent();
                    robin.getInventory().setItem(9, new ItemStack(Coin.GOLD.item(), 12));
                    robin.getInventory().setItem(10, new ItemStack(Coin.SILVER.item(), 7));
                })
                .camera(new Vec3(TRESOR.getX() + 1.6, 1.8, 0.9), new Vec3(TRESOR.getX() + 0.4, 0.6, TRESOR.getZ()))
                .pause(1500)
                .repereBloc("bureau", TRESOR, 0.5, 1.0, 0.5)
                .prise("bureau-bloc")
                .regarder(TRESOR, new Vec3(0.0, 0.8, 2.3))
                .ouvrirBloc(TRESOR, Direction.SOUTH, TownHallScreen.class)
                .pause(800)
                .client("dépôt d'une pièce d'or", mc -> clicBureau(mc, "row.gold.1"))
                .pause(1500)
                .prise("bureau-tresor")
                .client("« Verser à un joueur »", mc -> clicBureau(mc, "pay"))
                .attendre("saisie", () -> Minecraft.getInstance().screen instanceof DeskFormScreen)
                .client("saisie remplie", mc -> remplir(mc, "name", MAELLE, "amount", "1500", "reason",
                        "réparation du quai"))
                .pause(800)
                .prise("bureau-verser")
                .client("« Confirmer »", ScenesMaire::confirmer)
                .attendre("confirmation", () -> Minecraft.getInstance().screen instanceof DeskConfirmScreen)
                .pause(600)
                .prise("bureau-verser-confirmer")
                .client("« Confirmer » le versement", ScenesMaire::confirmer)
                .attendre("retour au bureau", () -> Minecraft.getInstance().screen instanceof TownHallScreen)
                .pause(1200)
                .prise("bureau-verse")
                .client("onglet Taxes", mc -> clicBureau(mc, "tab.taxes"))
                .pause(1200)
                .prise("bureau-taxes")
                .client("changer la taxe des ventes", mc -> clicBureau(mc, "change.0"))
                .attendre("saisie", () -> Minecraft.getInstance().screen instanceof DeskFormScreen)
                .client("5 %", mc -> remplir(mc, "value", "5", "reason", "financer le port"))
                .pause(600)
                .prise("bureau-taux")
                .client("« Confirmer »", ScenesMaire::confirmer)
                .attendre("hausse à confirmer", () -> Minecraft.getInstance().screen instanceof DeskConfirmScreen)
                .pause(600)
                .prise("bureau-hausse")
                .client("« Confirmer » la hausse", ScenesMaire::confirmer)
                .attendre("retour au bureau", () -> Minecraft.getInstance().screen instanceof TownHallScreen)
                .pause(1200)
                .prise("bureau-taxes-demain")
                .client("changer l'impôt", mc -> clicBureau(mc, "change.3"))
                .attendre("saisie", () -> Minecraft.getInstance().screen instanceof DeskFormScreen)
                .client("2 %", mc -> remplir(mc, "value", "2", "reason", "entretien des quais"))
                .pause(600)
                .prise("bureau-impot")
                .client("« Confirmer »", ScenesMaire::confirmer)
                .attendre("hausse à confirmer", () -> Minecraft.getInstance().screen instanceof DeskConfirmScreen)
                .client("« Confirmer » la hausse", ScenesMaire::confirmer)
                .attendre("retour au bureau", () -> Minecraft.getInstance().screen instanceof TownHallScreen)
                .pause(800)
                .client("défiler jusqu'aux amendes", mc -> {
                    for (int i = 0; i < 12; i++) {
                        mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, -1.0);
                    }
                })
                .pause(800)
                .prise("bureau-amendes")
                .client("onglet Réseaux", mc -> clicBureau(mc, "tab.networks"))
                .pause(1200)
                // Lot M3 : le plafond du courant baissé d'ici (confirmation), l'en-tête dit « Demain : ».
                .client("« Plafond du courant »", mc -> clicBureau(mc, "cap.power"))
                .attendre("saisie du plafond", () -> Minecraft.getInstance().screen instanceof DeskFormScreen)
                .client("15 cuivres", mc -> remplir(mc, "value", "15", "reason", "prix trop hauts au port"))
                .client("« Confirmer »", ScenesMaire::confirmer)
                .attendre("baisse à confirmer", () -> Minecraft.getInstance().screen instanceof DeskConfirmScreen)
                .client("« Confirmer » la baisse", ScenesMaire::confirmer)
                .attendre("retour au bureau", () -> Minecraft.getInstance().screen instanceof TownHallScreen)
                .pause(1500)
                .prise("bureau-reseaux")
                .client("onglet Annonces", mc -> clicBureau(mc, "tab.announcements"))
                .pause(800)
                .client("annonce saisie", mc -> {
                    TownHallScreen b = (TownHallScreen) mc.screen;
                    b.mouseClicked(b.getGuiLeft() + 40, b.getGuiTop() + 35, 0);
                    frapper(mc, TITRE_PORT);
                    b.mouseClicked(b.getGuiLeft() + 40, b.getGuiTop() + 70, 0);
                    frapper(mc, TEXTE_PORT);
                })
                .pause(800)
                .prise("bureau-annonces")
                .client("« Publier »", mc -> clicBureau(mc, "publish"))
                .pause(1500)
                .prise("bureau-annonce-publiee")
                .client("onglet Registre", mc -> clicBureau(mc, "tab.record"))
                .pause(1200)
                .prise("bureau-registre")
                .fermer()
                .pause(500)
                .client("chat visible et vidé", mc -> {
                    ScenesEconomie.chatVisible(mc);
                    mc.gui.getChat().clearMessages(false);
                })
                .camera(new Vec3(0.5, 1.9, 4.0), new Vec3(0.5, 3.5, 14.0))
                .serveur("un minuit d'essai : l'impôt à 2 % est prélevé", lieu -> {
                    TownTaxes taxes = TownTaxes.get(lieu.serveur());
                    taxes.applyNext();
                    TownFines.get(lieu.serveur()).applyNext();
                    ScenesEconomie.console(lieu.serveur(), "eco give " + lieu.joueur().getGameProfile().getName()
                            + " 3000 captures du wiki");
                    TownLevy.midnight(lieu.serveur(), java.time.LocalDate.now(), System.currentTimeMillis());
                })
                .attendre("avis de l'impôt", () -> ScenesEconomie.cle("message.oneforallsurvival.townhall.levy"))
                .pause(1000)
                .prise("impot-chat")
                .client("chat masqué", ScenesEconomie::chatMasque)
                .serveur("rangement", lieu -> {
                    remettreLaVille(lieu);
                    ScenesEconomie.console(lieu.serveur(), "power cap 20");
                    ScenesEconomie.console(lieu.serveur(), "role mayor remove");
                    ScenesEconomie.quitterFigurants();
                });
    }

    private static void remettreLaVille(Lieu lieu) {
        TownTaxes.get(lieu.serveur()).resetForTests();
        TownFines.get(lieu.serveur()).resetForTests();
        TownLevyData.get(lieu.serveur()).resetForTests();
        Announcements.get(lieu.serveur()).resetForTests();
    }

    private static void clicBureau(Minecraft mc, String id) {
        int[] c = ((TownHallScreen) mc.screen).elementCenter(id)
                .orElseThrow(() -> new IllegalStateException("aucun élément " + id + " au bureau"));
        mc.screen.mouseClicked(c[0], c[1], 0);
        mc.screen.mouseReleased(c[0], c[1], 0);
    }

    /** Des paires champ, texte, dans une fenêtre de saisie du bureau. */
    private static void remplir(Minecraft mc, String... paires) {
        DeskFormScreen f = (DeskFormScreen) mc.screen;
        for (int i = 0; i + 1 < paires.length; i += 2) {
            f.write(paires[i], paires[i + 1]);
        }
    }

    private static void confirmer(Minecraft mc) {
        int[] c = mc.screen instanceof DeskFormScreen f ? f.buttonCenter("confirm")
                : ((DeskConfirmScreen) mc.screen).buttonCenter("confirm");
        mc.screen.mouseClicked(c[0], c[1], 0);
    }

    private static void frapper(Minecraft mc, String texte) {
        for (char c : texte.toCharArray()) {
            mc.screen.charTyped(c, 0);
        }
    }
}
