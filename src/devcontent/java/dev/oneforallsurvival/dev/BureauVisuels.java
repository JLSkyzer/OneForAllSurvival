package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.payroll.Payroll;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.client.DeskConfirmScreen;
import dev.oneforallsurvival.townhall.client.DeskFormScreen;
import dev.oneforallsurvival.townhall.client.TownHallScreen;
import java.time.LocalDate;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Les images du bureau du maire (lot M2, tâches 4 et 5), {@code -PsoinShots -PsoinShotsBureau} : chaque onglet vide
 * puis plein (40 lignes, noms longs), la saisie et la confirmation, en 1280 x 720 puis dans la plus petite interface
 * (320 x 240). Les gestes passent par les vrais clics et la vraie saisie de l'écran.
 */
final class BureauVisuels {

    private BureauVisuels() {}

    private static final String LONG = "Maximilien_Delac";

    private static void etape(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    static void composer() {
        // En français, la langue la plus longue (en mémoire seulement).
        etape(0.5, "langue", mc -> {
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        bloc();
        passe("1280x720", 1280, 720, 2, true);
        passe("320x240", 640, 480, 2, false);
        passe("echelle4", 1920, 1040, 4, false);
        anglais("en320x240", 640, 480, 2);
    }

    /** L'onglet Réseaux et ses confirmations en anglais, dans la plus petite interface. */
    private static void anglais(String t, int largeur, int hauteur, int echelle) {
        etape(0.5, t + " langue", mc -> {
            mc.setScreen(null);
            mc.getLanguageManager().setSelected("en_us");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle);
            mc.resizeDisplay();
        });
        etape(1.0, t + " ouvrir le bureau", BureauVisuels::ouvrir);
        onglet(t, "networks");
        image(t, "j-reseaux", "réseaux en anglais");
        plafonds(t);
        responsable(t);
        etape(0.3, t + " fermer", mc -> mc.player.closeContainer());
    }

    /** Le plafond du courant puis celui du forfait, baissés depuis Réseaux : la confirmation, puis annuler. */
    private static void plafonds(String t) {
        for (String bouton : new String[] {"cap.power", "cap.phone"}) {
            etape(0.3, t + " " + bouton, mc -> clic(mc, t, bouton));
            etape(0.5, t + " saisir " + bouton, mc -> {
                if (mc.screen instanceof DeskFormScreen f) {
                    f.write("value", "1");
                    f.write("reason", "les prix du port sont trop hauts");
                    int[] c = f.buttonCenter("confirm");
                    f.mouseClicked(c[0], c[1], 0);
                } else {
                    SoinShots.echec(t + " " + bouton, "pas de saisie : " + mc.screen);
                }
            });
            image(t, "k-" + bouton + "-confirmation", "baisse d'un plafond : la confirmation");
            etape(0.3, t + " annuler " + bouton, mc -> {
                if (mc.screen instanceof DeskConfirmScreen c) {
                    int[] b = c.buttonCenter("cancel");
                    c.mouseClicked(b[0], b[1], 0);
                } else {
                    SoinShots.echec(t + " " + bouton, "pas de confirmation : " + mc.screen);
                }
            });
        }
    }

    /** Le changement de responsable demande sa confirmation ; annulé. */
    private static void responsable(String t) {
        etape(0.3, t + " responsable", mc -> clic(mc, t, "owner.0"));
        etape(0.5, t + " saisir le responsable", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                f.write("name", "Anne_Kerbrat");
                f.write("reason", "le fondateur a quitté l'île");
                int[] c = f.buttonCenter("confirm");
                f.mouseClicked(c[0], c[1], 0);
            } else {
                SoinShots.echec(t + " responsable", "pas de saisie : " + mc.screen);
            }
        });
        image(t, "k-responsable-confirmation", "changement de responsable : la confirmation");
        etape(0.3, t + " annuler le responsable", mc -> {
            if (mc.screen instanceof DeskConfirmScreen c) {
                int[] b = c.buttonCenter("cancel");
                c.mouseClicked(b[0], b[1], 0);
            } else {
                SoinShots.echec(t + " responsable", "pas de confirmation : " + mc.screen);
            }
        });
    }

    /** Le meuble lui-même (tâche 6) : les quatre orientations contre un mur, de près, de dos, en main, à l'inventaire. */
    private static void bloc() {
        etape(0.5, "bloc scène", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            SoinShots.patientLoin(mc);
            SoinShots.surLeServeur(mc, joueur -> {
                var monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, SCENE, 0);
                for (int x = SCENE - 6; x <= SCENE + 18; x++) {
                    for (int z = -8; z <= 6; z++) {
                        monde.setBlockAndUpdate(new BlockPos(x, sol - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
                        for (int y = 0; y < 4; y++) {
                            monde.setBlockAndUpdate(new BlockPos(x, sol + y, z),
                                    z == 1 && y < 2 ? Blocks.BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                Direction[] faces = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
                for (int i = 0; i < faces.length; i++) {
                    monde.setBlockAndUpdate(new BlockPos(SCENE + i * 3, sol, 0), EconomyRegistry.TREASURY.get()
                            .defaultBlockState().setValue(TreasuryBlock.FACING, faces[i]));
                }
                joueur.getInventory().clearContent();
                joueur.teleportTo(monde, SCENE + 5.0, sol, -4.0, 0f, 22f);
            });
        });
        image("bloc", "a-orientations", "contre un mur : nord, est, sud, ouest (de droite à gauche)");
        deVue("b-pres", "de près, tiroirs vers le joueur", SCENE + 1.4, -1.3, 32f, 38f);
        deVue("c-profil", "de profil : bureau tourné vers l'est", SCENE + 2.0, -1.0, -50f, 36f);
        deVue("d-dos", "de dos : bureau tourné vers le sud", SCENE + 6.5, -1.3, 0f, 38f);
        etape(0.5, "bloc en main", mc -> SoinShots.surLeServeur(mc, joueur -> {
            joueur.getInventory().selected = 0;
            joueur.getInventory().setItem(0, new ItemStack(EconomyRegistry.TREASURY_ITEM.get()));
            joueur.getInventory().setItem(13, new ItemStack(EconomyRegistry.TREASURY_ITEM.get()));
        }));
        image("bloc", "e-en-main", "l'objet en main");
        etape(0.5, "bloc inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        image("bloc", "f-inventaire", "l'objet à l'inventaire et dans la barre");
        etape(0.3, "bloc fermer", mc -> mc.setScreen(null));
    }

    private static final int SCENE = 40;

    private static void deVue(String nom, String quoi, double x, double z, float lacet, float tangage) {
        etape(0.5, "bloc vue " + nom, mc -> SoinShots.surLeServeur(mc, joueur -> {
            var monde = joueur.serverLevel();
            int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, SCENE, -6);
            joueur.teleportTo(monde, x, sol, z, lacet, tangage);
        }));
        image("bloc", nom, quoi);
    }

    private static void passe(String t, int largeur, int hauteur, int echelle, boolean premiere) {
        etape(0.5, t + " fenêtre", mc -> {
            mc.setScreen(null);
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            SoinShots.patientLoin(mc);
            SoinShots.surLeServeur(mc, joueur -> {
                RoleSavedData.get(joueur.server).book().appointMayor(joueur.getUUID());
                joueur.getInventory().clearContent();
                joueur.getInventory().add(new ItemStack(Items.BREAD, 12));
                for (int i = 9; i < 36; i += 4) {
                    joueur.getInventory().setItem(i, new ItemStack(Items.OAK_LOG, 32));
                }
            });
        });
        if (premiere) {
            // Un monde tout neuf : le serveur rattrape son retard avant d'ouvrir quoi que ce soit.
            etape(25.0, t + " laisser le serveur rattraper", mc -> { });
        }
        etape(1.0, t + " ouvrir le bureau", BureauVisuels::ouvrir);
        if (premiere) {
            vides(t);
            etape(0.5, t + " remplir", mc -> SoinShots.surLeServeur(mc, BureauVisuels::remplir));
            etape(1.0, t + " rouvrir", mc -> mc.player.closeContainer());
            etape(1.0, t + " rouvrir le bureau", BureauVisuels::ouvrir);
        }
        if (premiere) {
            reseauVide(t);
        }
        tresor(t);
        taxes(t);
        reseaux(t, premiere);
        annonces(t);
        registre(t);
        etape(0.3, t + " fermer", mc -> mc.player.closeContainer());
    }

    private static void ouvrir(Minecraft mc) {
        SoinShots.surLeServeur(mc, joueur -> {
            var monde = joueur.serverLevel();
            int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            BlockPos pos = TreasuryAccount.get(joueur.server).position().map(GlobalPos::pos)
                    .orElse(new BlockPos(2, sol, 0));
            monde.setBlockAndUpdate(pos, EconomyRegistry.TREASURY.get().defaultBlockState());
            TreasuryAccount.get(joueur.server).setPosition(GlobalPos.of(monde.dimension(), pos));
            joueur.teleportTo(monde, pos.getX() - 1.5, pos.getY(), pos.getZ() + 0.5, -90f, 20f);
            if (!TreasuryBlock.open(joueur, pos)) {
                SoinShots.echec("ouvrir", "le bureau ne s'ouvre pas");
            }
        });
    }

    private static void remplir(ServerPlayer joueur) {
        var serveur = joueur.server;
        TreasuryAccount compte = TreasuryAccount.get(serveur);
        compte.add(Coin.GOLD, 9_999);
        compte.add(Coin.RUBY, 100_000);
        long now = System.currentTimeMillis();
        TownRecord registre = TownRecord.get(serveur);
        RecordAuthor maire = new RecordAuthor(joueur.getUUID(), joueur.getGameProfile().getName(),
                RecordAuthor.Kind.MAYOR);
        TreasuryLedger.Kind[] sortes = {TreasuryLedger.Kind.SPEND, TreasuryLedger.Kind.DEPOSIT,
                TreasuryLedger.Kind.TAX, TreasuryLedger.Kind.POWER_TAX, TreasuryLedger.Kind.STAFF_TAKE,
                TreasuryLedger.Kind.SALARY_PAID, TreasuryLedger.Kind.PHONE_TAX, TreasuryLedger.Kind.LEVY};
        for (int i = 0; i < 40; i++) {
            String motif = i % 3 == 0 ? "reconstruction complète du ponton nord après la tempête, planches, clous et "
                    + "main-d'œuvre des charpentiers du port" : "prime du port n° " + i;
            compte.note(new TreasuryLedger.Line(now - (40 - i) * 60_000L, joueur.getUUID(), LONG, sortes[i % 8],
                    i % 5 == 0 ? 123_456_789L : 250L + i, motif));
            registre.add(maire, i % 2 == 0 ? RecordSubject.TREASURY_SPEND : RecordSubject.SALES_TAX,
                    i % 2 == 0 ? LONG : "", i % 2 == 0 ? "" : "0", i % 2 == 0 ? "" : Integer.toString(i % 20),
                    i % 2 == 0 ? 12_500L : 0L, null,
                    i % 2 == 0 ? LONG : "", motif, now - (40 - i) * 60_000L);
        }
        Payroll paie = Payroll.get(serveur);
        LocalDate jour = LocalDate.of(2026, 1, 5);
        paie.credit(joueur.getUUID(), LONG, jour, "medecin", 36_000L, 1_000_000L, 36_000L);
        paie.closeDay(jour);
        Announcements annonces = Announcements.get(serveur);
        for (int i = 0; i < 2; i++) {
            annonces.publish(maire, "Assemblée extraordinaire au phare, samedi " + i,
                    "Tous les habitants sont attendus au pied du phare pour parler de la nouvelle digue, du prix du "
                            + "courant et des tours de garde de nuit. Apportez de quoi manger : la séance sera longue "
                            + "et le maire ne répétera pas.", EconomyClock.now() - 100_000L * (i + 1));
        }
    }

    // --- Gestes ----------------------------------------------------------------------------------------------------

    private static TownHallScreen bureau(Minecraft mc, String t) {
        if (mc.screen instanceof TownHallScreen s) {
            return s;
        }
        SoinShots.echec(t, "le bureau n'est pas à l'écran : " + mc.screen);
        return null;
    }

    private static void clic(Minecraft mc, String t, String id) {
        clic(mc, t, id, 0);
    }

    /** {@code bouton} 1 : clic droit (retrait d'une coupure). */
    private static void clic(Minecraft mc, String t, String id, int bouton) {
        TownHallScreen s = bureau(mc, t);
        if (s == null) {
            return;
        }
        var c = s.elementCenter(id);
        if (c.isEmpty()) {
            SoinShots.echec(t + " " + id, "élément absent");
            return;
        }
        s.mouseClicked(c.get()[0], c.get()[1], bouton);
        s.mouseReleased(c.get()[0], c.get()[1], bouton);
        SoinShots.souris(mc, 2, 2);
    }

    private static void image(String t, String nom, String quoi) {
        etape(0.2, t + " écarter", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.8, t + " image " + nom, mc -> SoinShots.capturer(mc, t + "-" + nom, quoi));
    }

    private static void onglet(String t, String nom) {
        etape(0.5, t + " onglet " + nom, mc -> clic(mc, t, "tab." + nom));
    }

    private static void taper(Minecraft mc, String texte) {
        for (char c : texte.toCharArray()) {
            mc.screen.charTyped(c, 0);
        }
    }

    // --- Les onglets -----------------------------------------------------------------------------------------------

    private static void vides(String t) {
        image(t, "a-tresor-vide", "trésor vide, aucun mouvement");
        onglet(t, "announcements");
        image(t, "a-annonces-vide", "aucune annonce");
        etape(0.5, t + " saisir une annonce", mc -> {
            TownHallScreen s = bureau(mc, t);
            if (s == null) {
                return;
            }
            var c = s.elementCenter("publish").orElseThrow();
            // Les champs sont sous le titre : un clic dans chacun, puis la frappe.
            int left = s.getGuiLeft();
            int top = s.getGuiTop();
            s.mouseClicked(left + 40, top + 35, 0);
            taper(mc, "Marché du samedi");
            s.mouseClicked(left + 40, top + 70, 0);
            taper(mc, "Le marché ouvre au port à midi. Venez avec vos pièces et vos paniers.");
            // La touche d'inventaire dans un champ ne ferme pas le bureau.
            s.keyPressed(GLFW.GLFW_KEY_E, 0, 0);
            if (mc.screen != s) {
                SoinShots.echec(t + " touche E", "le bureau s'est fermé en pleine saisie");
            }
            SoinShots.journal("bouton publier en " + c[0] + "," + c[1]);
        });
        image(t, "b-annonces-saisie", "une annonce saisie au clavier");
        etape(0.3, t + " publier", mc -> clic(mc, t, "publish"));
        image(t, "b-annonces-publiee", "l'annonce publiée, champs vidés, « Fait. »");
        onglet(t, "record");
        image(t, "a-registre", "registre : la seule annonce");
        onglet(t, "treasury");
    }

    private static void tresor(String t) {
        image(t, "c-tresor-plein", "trésor plein : salaires dus, mouvements");
        etape(0.3, t + " survol mouvement", mc -> {
            TownHallScreen s = bureau(mc, t);
            if (s != null) {
                SoinShots.souris(mc, s.getGuiLeft() + 220, s.getGuiTop() + 151);
            }
        });
        etape(0.8, t + " image bulle", mc -> SoinShots.capturer(mc, t + "-c-tresor-bulle", "bulle d'un mouvement"));
        etape(0.3, t + " verser", mc -> clic(mc, t, "pay"));
        etape(0.8, t + " début du nom", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                f.write("name", "I");
            } else {
                SoinShots.echec(t + " verser", "pas de saisie : " + mc.screen);
            }
        });
        image(t, "d-verser-propositions", "saisie : propositions de noms");
        etape(0.3, t + " remplir la saisie", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                f.write("name", SoinShots.patient.joueur().getGameProfile().getName());
                f.write("amount", "123456");
                f.write("reason", "prime exceptionnelle pour la réparation du ponton nord après la tempête");
            }
        });
        image(t, "d-verser-rempli", "saisie remplie, aperçu du montant");
        etape(0.3, t + " confirmer la saisie", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                int[] c = f.buttonCenter("confirm");
                f.mouseClicked(c[0], c[1], 0);
            }
        });
        image(t, "d-verser-confirmation", "confirmation du versement");
        long[] avant = new long[1];
        etape(0.3, t + " verser pour de bon", mc -> {
            avant[0] = TreasuryAccount.get(mc.getSingleplayerServer()).total();
            if (mc.screen instanceof DeskConfirmScreen c) {
                int[] ok = c.buttonCenter("confirm");
                c.mouseClicked(ok[0], ok[1], 0);
            } else {
                SoinShots.echec(t + " confirmation", "pas de confirmation : " + mc.screen);
            }
        });
        image(t, "d-verse", "versement fait");
        etape(0.3, t + " trésor débité", mc -> {
            long apres = TreasuryAccount.get(mc.getSingleplayerServer()).total();
            SoinShots.journal(String.format(Locale.ROOT, "%s trésor %d -> %d", t, avant[0], apres));
            if (apres != avant[0] - 123456L) {
                SoinShots.echec(t + " versement", "trésor " + avant[0] + " -> " + apres);
            }
        });
        etape(0.3, t + " motif du retrait", mc -> clic(mc, t, "row.gold.10", 1));
        image(t, "e-retrait-motif", "le retrait demande son motif");
        etape(0.3, t + " annuler le motif", mc -> {
            if (mc.screen instanceof dev.oneforallsurvival.economy.client.TreasuryReasonScreen s) {
                s.onClose();
            } else {
                SoinShots.echec(t + " retrait", "pas de demande de motif : " + mc.screen);
            }
        });
    }

    /** Avant tout remplissage de réseaux (fait au premier passage) : l'état vide. */
    private static void reseauVide(String t) {
        // Le bureau vient d'être rouvert après le remplissage, le serveur peut avoir des secondes de retard.
        etape(25.0, t + " attendre le bureau", mc -> bureau(mc, t));
        onglet(t, "networks");
        image(t, "h-reseaux-vide", "aucun fournisseur ni opérateur");
        etape(0.3, t + " fonder les réseaux", mc -> SoinShots.surLeServeur(mc, BureauVisuels::reseau));
        onglet(t, "treasury");
    }

    private static void reseau(ServerPlayer joueur) {
        var serveur = joueur.server;
        var elec = dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(serveur);
        var tel = dev.oneforallsurvival.phone.net.PhoneOperators.get(serveur);
        for (int i = 0; i < 30; i++) {
            elec.found(java.util.UUID.randomUUID(), LONG,
                    i == 0 ? "Compagnie Électrique Sud" : "Courant numéro " + i);
        }
        for (int i = 0; i < 10; i++) {
            tel.found(java.util.UUID.randomUUID(), LONG, i == 0 ? "Les Ondes du Phare Nord" : "Ondes " + i,
                    EconomyClock.now());
        }
        var premier = elec.all().iterator().next();
        // Des raccordés et des compteurs en attente, une carte demandée : « clients (+n en attente) ».
        for (int i = 0; i < 3; i++) {
            elec.putClient(new dev.oneforallsurvival.grid.supplier.PowerClient(java.util.UUID.randomUUID(),
                    premier.id(), java.util.UUID.randomUUID(), LONG, "poste",
                    i < 2 ? dev.oneforallsurvival.grid.supplier.PowerClient.State.ACTIVE
                            : dev.oneforallsurvival.grid.supplier.PowerClient.State.AWAITING_ACCEPT,
                    0L, 0L, java.util.Set.of(), false));
        }
        elec.setNextPrice(premier.id(), 123_456L);
        elec.setNextSubscription(premier.id(), 999_999L);
    }

    private static void taxes(String t) {
        onglet(t, "taxes");
        image(t, "i-taxes", "réglages et amendes");
        etape(0.3, t + " changer", mc -> clic(mc, t, "change.0"));
        etape(0.5, t + " saisir le taux", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                f.write("value", "4");
                f.write("reason", "payer la réparation du ponton");
            } else {
                SoinShots.echec(t + " changer", "pas de saisie : " + mc.screen);
            }
        });
        image(t, "i-taxes-saisie", "saisie d'un taux");
        etape(0.3, t + " confirmer le taux", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                int[] c = f.buttonCenter("confirm");
                f.mouseClicked(c[0], c[1], 0);
            }
        });
        etape(0.5, t + " confirmation de la hausse", mc -> {
            var taxes = dev.oneforallsurvival.townhall.TownTaxes.get(mc.getSingleplayerServer());
            boolean hausse = taxes.nextSalesPercent().orElse(taxes.salesPercent()) < 4;
            if (hausse && !(mc.screen instanceof DeskConfirmScreen)) {
                SoinShots.echec(t + " hausse", "pas de confirmation : " + mc.screen);
            }
        });
        image(t, "i-taxes-confirmation", "confirmation d'une hausse (premier passage)");
        etape(0.3, t + " accepter la hausse", mc -> {
            if (mc.screen instanceof DeskConfirmScreen c) {
                int[] ok = c.buttonCenter("confirm");
                c.mouseClicked(ok[0], ok[1], 0);
            }
        });
        image(t, "i-taxes-annonce", "valeur du lendemain affichée");
        etape(0.3, t + " taux annoncé", mc -> {
            var next = dev.oneforallsurvival.townhall.TownTaxes.get(mc.getSingleplayerServer()).nextSalesPercent();
            if (!next.equals(java.util.Optional.of(4))) {
                SoinShots.echec(t + " taxe", "demain : " + next);
            }
        });
        etape(0.3, t + " défiler les amendes", mc -> {
            TownHallScreen s = bureau(mc, t);
            for (int i = 0; s != null && i < 40; i++) {
                s.mouseScrolled(s.getGuiLeft() + 100, s.getGuiTop() + 100, -1);
            }
        });
        image(t, "i-taxes-bas", "bas de la liste : les amendes");
        onglet(t, "treasury");
    }

    private static void reseaux(String t, boolean premiere) {
        onglet(t, "networks");
        image(t, "j-reseaux", "réseaux : noms longs, valeurs du lendemain");
        etape(0.3, t + " survol réseau", mc -> {
            TownHallScreen s = bureau(mc, t);
            if (s != null) {
                SoinShots.souris(mc, s.getGuiLeft() + 40, s.getGuiTop() + 62);
            }
        });
        etape(0.8, t + " image bulle réseau", mc -> SoinShots.capturer(mc, t + "-j-reseaux-bulle", "ligne en entier"));
        etape(0.3, t + " prix", mc -> clic(mc, t, "price.0"));
        image(t, "j-reseaux-prix", "saisie d'un prix");
        etape(0.3, t + " fermer le prix", mc -> mc.screen.onClose());
        etape(0.3, t + " supprimer", mc -> clic(mc, t, "remove.1"));
        etape(0.5, t + " motif de suppression", mc -> {
            if (mc.screen instanceof DeskFormScreen f) {
                f.write("reason", "fraude au compteur");
                int[] c = f.buttonCenter("confirm");
                f.mouseClicked(c[0], c[1], 0);
            } else {
                SoinShots.echec(t + " supprimer", "pas de saisie : " + mc.screen);
            }
        });
        image(t, "j-reseaux-suppression", "second temps de la suppression");
        int[] avant = new int[1];
        etape(0.3, t + " confirmer la suppression", mc -> {
            avant[0] = dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(mc.getSingleplayerServer()).all().size();
            if (mc.screen instanceof DeskConfirmScreen c) {
                int[] b = c.buttonCenter(premiere ? "confirm" : "cancel");
                c.mouseClicked(b[0], b[1], 0);
            } else {
                SoinShots.echec(t + " suppression", "pas de confirmation : " + mc.screen);
            }
        });
        image(t, "j-reseaux-apres", "après la suppression (annulée aux passages suivants)");
        etape(0.3, t + " compte", mc -> {
            int apres = dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(mc.getSingleplayerServer()).all().size();
            SoinShots.journal(t + " fournisseurs " + avant[0] + " -> " + apres);
            if (apres != avant[0] - (premiere ? 1 : 0)) {
                SoinShots.echec(t + " suppression", avant[0] + " -> " + apres);
            }
        });
        etape(0.3, t + " page suivante", mc -> clic(mc, t, "next"));
        image(t, "j-reseaux-page2", "réseaux, page 2");
        plafonds(t);
        responsable(t);
        onglet(t, "treasury");
    }

    private static void annonces(String t) {
        onglet(t, "announcements");
        image(t, "f-annonces-pleines", "annonces précédentes, titres et textes longs");
    }

    private static void registre(String t) {
        onglet(t, "record");
        image(t, "g-registre-page1", "registre, 40 lignes, page 1");
        // Hors de l'onglet Trésor, aucune case n'est allumée (ni dessinée ni cliquable) ; au Trésor, les 36.
        etape(0.2, t + " cases éteintes", mc -> cases(mc, t, 0));
        etape(0.3, t + " molette", mc -> {
            TownHallScreen s = bureau(mc, t);
            if (s != null) {
                for (int i = 0; i < 12; i++) {
                    s.mouseScrolled(s.getGuiLeft() + 150, s.getGuiTop() + 100, -1);
                }
            }
        });
        image(t, "g-registre-defile", "registre défilé jusqu'en bas");
        etape(0.3, t + " page suivante", mc -> clic(mc, t, "next"));
        image(t, "g-registre-page2", "registre, page 2");
        etape(0.3, t + " survol d'une case éteinte", mc -> {
            TownHallScreen s = bureau(mc, t);
            if (s != null) {
                // La première case de la barre d'action, éteinte à cet onglet : ni objet ni bulle.
                SoinShots.souris(mc, s.getGuiLeft() + 16, s.getGuiTop() + 217);
            }
        });
        etape(0.8, t + " image case éteinte", mc -> SoinShots.capturer(mc, t + "-g-registre-case",
                "souris sur une case d'inventaire éteinte"));
        onglet(t, "treasury");
        etape(0.5, t + " cases rallumées", mc -> cases(mc, t, 36));
    }

    private static void cases(Minecraft mc, String t, int attendu) {
        TownHallScreen s = bureau(mc, t);
        if (s == null) {
            return;
        }
        long allumees = s.getMenu().slots.stream().filter(net.minecraft.world.inventory.Slot::isActive).count();
        SoinShots.journal(t + " onglet " + s.tab() + " : " + allumees + " case(s) allumée(s)");
        if (allumees != attendu) {
            SoinShots.echec(t + " cases " + s.tab(), allumees + " case(s) allumée(s), attendu " + attendu);
        }
    }
}
