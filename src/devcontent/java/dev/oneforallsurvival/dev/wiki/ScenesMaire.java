package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesElectricite.face;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.client.TownBoardRenderer;
import dev.oneforallsurvival.economy.client.TownFinancesCache;
import dev.oneforallsurvival.economy.town.TownBoardBlock;
import dev.oneforallsurvival.economy.town.TownFinances;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.townhall.Announcements;
import net.minecraft.Util;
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
        tableauAnnonce(atelier);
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
                })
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
}
