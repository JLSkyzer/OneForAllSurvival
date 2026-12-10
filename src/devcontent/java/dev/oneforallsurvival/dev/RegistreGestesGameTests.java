package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.grid.supplier.PowerCommands;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les gestes existants du maire et de l'équipe s'inscrivent au registre public (lot M1, tâche 2) : taxes, plafonds,
 * tarifs, fondateurs, suppressions, nomination du maire, injection et retrait de l'équipe sur le trésor.
 *
 * <p>Chaque essai tient dans un seul appel et lit les <b>lignes de tête</b> du registre du serveur (jamais un compte :
 * le registre n'est jamais vidé) ; un refus se prouve par le numéro de la dernière ligne, qui ne bouge pas. Maire,
 * équipe, plafonds et taxes du lendemain, fournisseurs, opérateurs et solde du trésor sont rendus en fin d'essai.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RegistreGestesGameTests {

    private static final String LOT_A = "maire_gestes";
    private static final String LOT_B = "maire_gestes_b";
    private static final Vec3 JOUEUR = new Vec3(3.5, 0, 3.5);

    private RegistreGestesGameTests() {}

    private static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    private static String q(String nom) {
        return "\"" + nom + "\"";
    }

    /** Joueurs, rôles, équipe, maire, plafonds, taxes, fournisseurs, opérateurs et trésor : tout est rendu. */
    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx = suffixe();
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<GameProfile> equipe = new ArrayList<>();
        private final List<UUID> uuids = new ArrayList<>();
        private final Optional<UUID> maireAvant;
        private final Optional<Long> plafondElecAvant;
        private final Optional<Integer> taxeElecAvant;
        private final Optional<Long> plafondTelAvant;
        private final Optional<Integer> taxeTelAvant;
        private EnumMap<Coin, Long> soldeAvant;

        Essai(GameTestHelper helper) {
            this.helper = helper;
            for (int x = 0; x <= 7; x++) {
                for (int z = 0; z <= 7; z++) {
                    helper.setBlock(new BlockPos(x, -1, z), Blocks.STONE);
                }
            }
            this.maireAvant = RoleSavedData.get(serveur()).book().mayor();
            this.plafondElecAvant = elec().nextPriceCap();
            this.taxeElecAvant = elec().nextTaxPercent();
            this.plafondTelAvant = tel().nextTariffCap();
            this.taxeTelAvant = tel().nextTaxPercent();
        }

        MinecraftServer serveur() {
            return helper.getLevel().getServer();
        }

        PowerSuppliers elec() {
            return PowerSuppliers.get(serveur());
        }

        PhoneOperators tel() {
            return PhoneOperators.get(serveur());
        }

        RoleBook livre() {
            return RoleSavedData.get(serveur()).book();
        }

        TownRecord registre() {
            return TownRecord.get(serveur());
        }

        /** La ligne de tête du registre du serveur. */
        TownRecord.Entry tete() {
            return registre().latest(1).get(0);
        }

        String nom(String court) {
            return court + "_" + sfx;
        }

        JoueurDeTest citoyen(String court) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom(court), helper.absoluteVec(JOUEUR));
            Vec3 ici = helper.absoluteVec(JOUEUR);
            j.joueur().teleportTo(ici.x, ici.y, ici.z);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            uuids.add(j.uuid());
            EconomyLedger.get(serveur()).markStartingGiven(j.uuid());
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!j.joueur().hasPermissions(2), "le joueur d'essai ne doit pas être de l'équipe");
            return j;
        }

        JoueurDeTest maire(String court) {
            JoueurDeTest j = citoyen(court);
            livre().appointMayor(j.uuid());
            return j;
        }

        JoueurDeTest equipe(String court) {
            JoueurDeTest j = citoyen(court);
            serveur().getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(), 4, false));
            equipe.add(j.joueur().getGameProfile());
            helper.assertTrue(j.joueur().hasPermissions(2), "le joueur de l'équipe doit être opérateur");
            return j;
        }

        PowerSupplier fournisseur(JoueurDeTest fondateur, String court) {
            PowerSuppliers.Result r = elec().found(fondateur.uuid(), fondateur.joueur().getGameProfile().getName(),
                    nom(court));
            helper.assertTrue(r.founded(), "fondation de " + court + " : " + r.status());
            return r.supplier();
        }

        PhoneOperator operateur(JoueurDeTest fondateur, String court) {
            PhoneOperators.Result r = tel().found(fondateur.uuid(), fondateur.joueur().getGameProfile().getName(),
                    nom(court), EconomyClock.now());
            helper.assertTrue(r.founded(), "fondation de " + court + " : " + r.status());
            return r.operator();
        }

        /** Le solde du trésor sera rendu tel quel en fin d'essai. */
        TreasuryAccount garderTresor() {
            if (soldeAvant == null) {
                soldeAvant = tresor().balance();
            }
            return tresor();
        }

        TreasuryAccount tresor() {
            return TreasuryAccount.get(serveur());
        }

        int commande(JoueurDeTest j, String commande) {
            return serveur().getCommands().performPrefixedCommand(j.joueur().createCommandSourceStack(), commande);
        }

        int console(String commande) {
            return serveur().getCommands().performPrefixedCommand(serveur().createCommandSourceStack(), commande);
        }

        @Override
        public void close() {
            for (GameProfile profil : equipe) {
                serveur().getPlayerList().getOps().remove(profil);
            }
            if (maireAvant.isPresent()) {
                livre().appointMayor(maireAvant.get());
            } else {
                livre().removeMayor();
            }
            elec().resetNextCapAndTax(plafondElecAvant.orElse(null), taxeElecAvant.orElse(null));
            tel().resetNextTariffCap(plafondTelAvant.orElse(null));
            tel().resetNextTax(taxeTelAvant.orElse(null));
            for (JoueurDeTest j : joueurs) {
                if (j.connecte()) {
                    j.quitter();
                }
            }
            for (UUID uuid : uuids) {
                livre().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
                elec().byFounder(uuid).ifPresent(s -> {
                    s.till().forEach((coin, n) -> elec().withdraw(s.id(), coin, n));
                    elec().removeIfEmpty(s.id());
                });
                OperateurDEssai.oublier(serveur(), uuid);
            }
            if (soldeAvant != null) {
                TreasuryAccount tresor = tresor();
                for (Coin coin : Coin.values()) {
                    long diff = soldeAvant.get(coin) - tresor.count(coin);
                    if (diff < 0L) {
                        tresor.remove(coin, -diff);
                    } else if (diff > 0L) {
                        tresor.add(coin, diff);
                    }
                }
            }
        }
    }

    private static void ligne(GameTestHelper helper, TownRecord.Entry e, RecordSubject sujet, String cible, String avant,
            String apres, String motif, RecordAuthor.Kind auteur) {
        helper.assertTrue(e.subject().equals(sujet.name()) && e.target().equals(cible) && e.before().equals(avant)
                && e.after().equals(apres) && e.reason().equals(motif) && e.author().kind() == auteur,
                "ligne attendue " + sujet + " « " + cible + " » " + avant + " → " + apres + " (" + motif + ") " + auteur
                        + ", vue : " + RecordText.line(e) + " / " + e.author());
    }

    // ---------------------------------------------------------------------------------------------
    // Lot A
    // ---------------------------------------------------------------------------------------------

    /** Une taxe au motif donné : la ligne dit le sujet, « avant » et « après », le motif, et le maire en est l'auteur. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void uneTaxeAuMotifEntreAuRegistre(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("rg_tx");
            String nomMaire = maire.joueur().getGameProfile().getName();
            int avantElec = e.elec().nextTaxPercent().orElse(e.elec().taxPercent());
            int avantTel = e.tel().nextTaxPercent().orElse(e.tel().taxPercent());
            String motifElec = "financer le port " + e.sfx;
            helper.assertTrue(e.commande(maire, "power tax 5 " + motifElec) == 1, "le maire fixe la taxe d'électricité");
            TownRecord.Entry elec = e.tete();
            ligne(helper, elec, RecordSubject.POWER_TAX, "", Integer.toString(avantElec), "5", motifElec,
                    RecordAuthor.Kind.MAYOR);
            helper.assertTrue(nomMaire.equals(elec.author().name()) && maire.uuid().equals(elec.author().id()),
                    "le maire est nommé par son pseudo : " + elec.author());
            String texte = RecordText.line(elec);
            helper.assertTrue(texte.contains("Maire " + nomMaire) && texte.contains("Taxe sur l'électricité : "
                    + avantElec + " % → 5 % (dès demain)") && texte.contains("Motif : " + motifElec),
                    "la ligne se lit en clair : " + texte);

            String motifTel = "réseau du nord " + e.sfx;
            helper.assertTrue(e.commande(maire, "operator tax 7 " + motifTel) == 1, "et celle du téléphone");
            ligne(helper, e.tete(), RecordSubject.PHONE_TAX, "", Integer.toString(avantTel), "7", motifTel,
                    RecordAuthor.Kind.MAYOR);
            helper.succeed();
        }
    }

    /** Sans motif : la ligne est écrite quand même, au motif vide, et le dit. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void sansMotifLaLigneLeDit(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("rg_sm");
            int avant = e.elec().nextTaxPercent().orElse(e.elec().taxPercent());
            helper.assertTrue(e.commande(maire, "power tax 3") == 1, "la forme sans motif reste valable");
            TownRecord.Entry ligne = e.tete();
            ligne(helper, ligne, RecordSubject.POWER_TAX, "", Integer.toString(avant), "3", "", RecordAuthor.Kind.MAYOR);
            helper.assertTrue(RecordText.line(ligne).endsWith("(sans motif)"), "dit : " + RecordText.line(ligne));
            helper.assertTrue(e.elec().nextTaxPercent().equals(Optional.of(3)), "l'effet est le même sans motif");
            helper.succeed();
        }
    }

    /** Plafond, prix, abonnement et fondateur d'un fournisseur d'électricité : une ligne chacun. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void lesReglagesDeLElectriciteSInscrivent(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("rg_el");
            JoueurDeTest fondateur = e.citoyen("rg_el_f");
            JoueurDeTest repreneur = e.citoyen("rg_el_r");
            PowerSupplier s = e.fournisseur(fondateur, "Courant");
            String nomRepreneur = repreneur.joueur().getGameProfile().getName();

            long plafondAvant = e.elec().nextPriceCap().orElse(e.elec().priceCap());
            helper.assertTrue(e.commande(maire, "power cap 9 plafond " + e.sfx) == 1, "plafond");
            ligne(helper, e.tete(), RecordSubject.POWER_CAP, "", Long.toString(plafondAvant), "9", "plafond " + e.sfx,
                    RecordAuthor.Kind.MAYOR);

            helper.assertTrue(e.commande(maire, "power set " + q(s.name()) + " price 4 prix " + e.sfx) == 1, "prix");
            ligne(helper, e.tete(), RecordSubject.POWER_PRICE, s.name(), "0", "4", "prix " + e.sfx,
                    RecordAuthor.Kind.MAYOR);
            helper.assertTrue(e.commande(maire, "power set " + q(s.name()) + " price 2") == 1, "second prix");
            ligne(helper, e.tete(), RecordSubject.POWER_PRICE, s.name(), "4", "2", "", RecordAuthor.Kind.MAYOR);

            helper.assertTrue(e.commande(maire, "power set " + q(s.name()) + " subscription 6 abonnement " + e.sfx) == 1,
                    "abonnement");
            ligne(helper, e.tete(), RecordSubject.POWER_SUBSCRIPTION, s.name(), "0", "6", "abonnement " + e.sfx,
                    RecordAuthor.Kind.MAYOR);

            helper.assertTrue(e.commande(maire, "power owner " + q(s.name()) + " " + nomRepreneur + " relève " + e.sfx)
                    == 1, "fondateur");
            ligne(helper, e.tete(), RecordSubject.POWER_OWNER, s.name(), s.founderName(), nomRepreneur,
                    "relève " + e.sfx, RecordAuthor.Kind.MAYOR);
            helper.succeed();
        }
    }

    /** Plafond, tarif et fondateur d'un opérateur de téléphone : une ligne chacun. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void lesReglagesDuTelephoneSInscrivent(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("rg_te");
            JoueurDeTest fondateur = e.citoyen("rg_te_f");
            JoueurDeTest repreneur = e.citoyen("rg_te_r");
            PhoneOperator op = e.operateur(fondateur, "Reseau");
            String nomRepreneur = repreneur.joueur().getGameProfile().getName();

            long plafondAvant = e.tel().nextTariffCap().orElse(e.tel().tariffCap());
            helper.assertTrue(e.commande(maire, "operator cap 8 plafond " + e.sfx) == 1, "plafond");
            ligne(helper, e.tete(), RecordSubject.PHONE_CAP, "", Long.toString(plafondAvant), "8", "plafond " + e.sfx,
                    RecordAuthor.Kind.MAYOR);

            helper.assertTrue(e.commande(maire, "operator set " + q(op.name()) + " tariff 3 tarif " + e.sfx) == 1,
                    "tarif");
            ligne(helper, e.tete(), RecordSubject.PHONE_TARIFF, op.name(), "0", "3", "tarif " + e.sfx,
                    RecordAuthor.Kind.MAYOR);

            helper.assertTrue(e.commande(maire, "operator owner " + q(op.name()) + " " + nomRepreneur) == 1, "fondateur");
            ligne(helper, e.tete(), RecordSubject.PHONE_OWNER, op.name(), op.founderName(), nomRepreneur, "",
                    RecordAuthor.Kind.MAYOR);
            helper.succeed();
        }
    }

    /**
     * Un refus n'écrit rien : citoyen, faux joueur au nom du maire, taux hors borne, plafond négatif, motif piégé,
     * fournisseur ou opérateur inconnu. La dernière ligne ne bouge pas, et l'effet n'a pas eu lieu.
     */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void unRefusNEcritRien(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest citoyen = e.citoyen("rg_rf_c");
            JoueurDeTest maire = e.maire("rg_rf_m");
            e.registre().add(new RecordAuthor(UUID.randomUUID(), "Robin", RecordAuthor.Kind.MAYOR),
                    RecordSubject.SALES_TAX, "", "0", "1", 0L, null, "", "témoin " + e.sfx, EconomyClock.now());
            long dernier = e.registre().lastSeq();
            Optional<Integer> taxeElec = e.elec().nextTaxPercent();

            helper.assertTrue(e.commande(citoyen, "power tax 5 intrus") == 0, "le citoyen est refusé");
            helper.assertTrue(e.commande(citoyen, "operator cap 5 intrus") == 0, "le citoyen aussi au téléphone");
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(maire.uuid(), "[Automate]"));
            CommandSourceStack sourceFausse = faux.createCommandSourceStack();
            helper.assertTrue(PowerCommands.setTax(sourceFausse, e.elec(), 5, "faux")
                    == PowerCommands.Result.NOT_ALLOWED, "un faux joueur au nom du maire est refusé");
            helper.assertTrue(OperatorCommands.setTax(sourceFausse, e.tel(), 5, "faux")
                    == OperatorCommands.Result.NOT_ALLOWED, "au téléphone aussi");
            helper.assertTrue(e.commande(maire, "power tax 99 trop haut") == 0, "taux hors borne");
            helper.assertTrue(e.commande(maire, "power tax -1") == 0, "taux négatif");
            helper.assertTrue(e.commande(maire, "operator tax 99 trop haut") == 0, "taux hors borne du téléphone");
            helper.assertTrue(e.commande(maire, "power cap -1 négatif") == 0, "plafond négatif");
            helper.assertTrue(PowerCommands.setTax(maire.joueur().createCommandSourceStack(), e.elec(), 5,
                    "motif § piégé") == PowerCommands.Result.BAD_REASON, "motif avec « § » refusé");
            helper.assertTrue(OperatorCommands.setCap(maire.joueur().createCommandSourceStack(), e.tel(), 5L,
                    "x".repeat(500)) == OperatorCommands.Result.BAD_REASON, "motif trop long refusé");
            helper.assertTrue(e.commande(maire, "power set \"Inconnu " + e.sfx + "\" price 1") == 0,
                    "fournisseur inconnu");
            helper.assertTrue(e.commande(maire, "operator set \"Inconnu " + e.sfx + "\" tariff 1") == 0,
                    "opérateur inconnu");
            helper.assertTrue(e.registre().lastSeq() == dernier
                    && e.tete().reason().equals("témoin " + e.sfx), "aucune ligne écrite : " + RecordText.line(e.tete()));
            helper.assertTrue(e.elec().nextTaxPercent().equals(taxeElec), "et aucun effet sur la taxe");

            // Témoin : le même geste accepté écrit bien une ligne.
            helper.assertTrue(e.commande(maire, "power tax 5 accepté") == 1, "témoin accepté");
            helper.assertTrue(e.registre().lastSeq() == dernier + 1, "le témoin écrit exactement une ligne");
            helper.succeed();
        }
    }

    /** La suppression ne s'inscrit qu'à la confirmation, au motif donné à la demande. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void laSuppressionSInscritALaConfirmation(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("rg_su");
            JoueurDeTest fondateurTel = e.citoyen("rg_su_t");
            JoueurDeTest fondateurElec = e.citoyen("rg_su_e");
            PhoneOperator op = e.operateur(fondateurTel, "Fermer");
            PowerSupplier s = e.fournisseur(fondateurElec, "Eteint");
            e.registre().add(RecordAuthor.system(), RecordSubject.SALES_TAX, "", "0", "1", 0L, null, "",
                    "témoin " + e.sfx, EconomyClock.now());
            long dernier = e.registre().lastSeq();

            helper.assertTrue(e.commande(maire, "operator remove " + q(op.name()) + " fraude " + e.sfx) == 1,
                    "la demande est armée");
            helper.assertTrue(e.commande(maire, "power remove " + q(s.name()) + " abandon " + e.sfx) == 1,
                    "la demande d'électricité aussi");
            helper.assertTrue(e.registre().lastSeq() == dernier, "une demande n'écrit rien");

            helper.assertTrue(e.commande(maire, "operator remove " + q(op.name()) + " confirm") == 1,
                    "confirmation du téléphone");
            ligne(helper, e.tete(), RecordSubject.PHONE_REMOVE, op.name(), "", "", "fraude " + e.sfx,
                    RecordAuthor.Kind.MAYOR);
            helper.assertTrue(e.registre().lastSeq() == dernier + 1 && e.tel().byId(op.id()).isEmpty(),
                    "une ligne, et l'opérateur est parti");
            helper.assertTrue(e.commande(maire, "power remove " + q(s.name()) + " confirm") == 1,
                    "confirmation de l'électricité");
            ligne(helper, e.tete(), RecordSubject.POWER_REMOVE, s.name(), "", "", "abandon " + e.sfx,
                    RecordAuthor.Kind.MAYOR);
            helper.assertTrue(e.registre().lastSeq() == dernier + 2 && e.elec().byId(s.id()).isEmpty(),
                    "une ligne de plus, et le fournisseur est parti");
            // Une seconde confirmation n'a plus rien à confirmer : rien d'écrit.
            helper.assertTrue(e.commande(maire, "operator remove " + q(op.name()) + " confirm") == 0
                    && e.registre().lastSeq() == dernier + 2, "plus rien à confirmer, rien d'écrit");
            helper.succeed();
        }
    }

    /** Sans joueur (console) ou joueur de l'équipe : l'auteur est « l'équipe du serveur », sans nom à l'affichage. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void lEquipeEstNommeeEquipe(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest equipe = e.equipe("rg_eq");
            int avant = e.elec().nextTaxPercent().orElse(e.elec().taxPercent());
            helper.assertTrue(e.console("power tax 4 console " + e.sfx) == 1, "la console règle la taxe");
            TownRecord.Entry parConsole = e.tete();
            ligne(helper, parConsole, RecordSubject.POWER_TAX, "", Integer.toString(avant), "4", "console " + e.sfx,
                    RecordAuthor.Kind.STAFF);
            helper.assertTrue(parConsole.author().name().isEmpty() && parConsole.author().id() == null,
                    "console : sans nom : " + parConsole.author());
            helper.assertTrue(RecordText.line(parConsole).contains("Équipe du serveur"), "dit : "
                    + RecordText.line(parConsole));

            helper.assertTrue(e.commande(equipe, "power tax 6 équipe " + e.sfx) == 1, "un joueur de l'équipe aussi");
            TownRecord.Entry parEquipe = e.tete();
            ligne(helper, parEquipe, RecordSubject.POWER_TAX, "", "4", "6", "équipe " + e.sfx, RecordAuthor.Kind.STAFF);
            helper.assertTrue(!RecordText.line(parEquipe).contains(equipe.joueur().getGameProfile().getName()),
                    "le pseudo du membre de l'équipe n'est jamais affiché : " + RecordText.line(parEquipe));
            helper.succeed();
        }
    }

    /** Nommer puis retirer un maire : deux lignes, avec l'ancien et le nouveau nom. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void nommerUnMaireSInscrit(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest equipe = e.equipe("rg_nm");
            JoueurDeTest futur = e.citoyen("rg_nm_f");
            String nom = futur.joueur().getGameProfile().getName();
            e.livre().removeMayor();
            helper.assertTrue(e.commande(equipe, "role mayor set @a[name=" + nom + "] élu " + e.sfx) == 1, "nomination");
            TownRecord.Entry nomme = e.tete();
            ligne(helper, nomme, RecordSubject.MAYOR_APPOINTED, nom, "", nom, "élu " + e.sfx, RecordAuthor.Kind.STAFF);
            helper.assertTrue(RecordText.line(nomme).contains("Nomination du maire : " + nom), "dit : "
                    + RecordText.line(nomme));
            helper.assertTrue(e.livre().isMayor(futur.uuid()), "l'effet a bien eu lieu");

            long dernier = e.registre().lastSeq();
            helper.assertTrue(e.commande(equipe, "role mayor set @a[name=" + nom + "]") == 0 && e.registre().lastSeq() == dernier,
                    "nommer le maire en titre : refusé, rien d'écrit");
            helper.assertTrue(e.commande(equipe, "role mayor remove") == 1, "retrait");
            ligne(helper, e.tete(), RecordSubject.MAYOR_REMOVED, nom, nom, "", "", RecordAuthor.Kind.STAFF);
            helper.assertTrue(e.registre().lastSeq() == dernier + 1 && e.livre().mayor().isEmpty(),
                    "une ligne de plus, plus de maire");
            helper.assertTrue(e.commande(equipe, "role mayor remove") == 0 && e.registre().lastSeq() == dernier + 1,
                    "rien à retirer : refusé, rien d'écrit");
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Lot B
    // ---------------------------------------------------------------------------------------------

    /** L'équipe injecte puis retire de l'argent au trésor par la commande : deux lignes, le refus n'en écrit pas. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void injectionEtRetraitDeLEquipe(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest equipe = e.equipe("rg_in");
            e.garderTresor();
            helper.assertTrue(e.commande(equipe, "eco treasury give 500 renfort " + e.sfx) == 1, "injection");
            TownRecord.Entry injection = e.tete();
            ligne(helper, injection, RecordSubject.TREASURY_INJECT, "", "", "", "renfort " + e.sfx,
                    RecordAuthor.Kind.STAFF);
            helper.assertTrue(injection.amount() == 500L, "montant : " + injection.amount());
            helper.assertTrue(RecordText.line(injection).contains("Injection de l'équipe dans le trésor : 500 cuivres"),
                    "dit : " + RecordText.line(injection));

            helper.assertTrue(e.commande(equipe, "eco treasury take 200 correction " + e.sfx) == 1, "retrait");
            TownRecord.Entry retrait = e.tete();
            ligne(helper, retrait, RecordSubject.TREASURY_TAKE, "", "", "", "correction " + e.sfx,
                    RecordAuthor.Kind.STAFF);
            helper.assertTrue(retrait.amount() == 200L && retrait.seq() == injection.seq() + 1L,
                    "montant et ordre : " + RecordText.line(retrait));

            long dernier = e.registre().lastSeq();
            long trop = e.tresor().total() + 1L;
            helper.assertTrue(e.commande(equipe, "eco treasury take " + trop + " trop") == 0
                    && e.registre().lastSeq() == dernier, "retrait impossible : refusé, rien d'écrit");
            JoueurDeTest citoyen = e.citoyen("rg_in_c");
            helper.assertTrue(e.commande(citoyen, "eco treasury give 1 intrus") == 0
                    && e.registre().lastSeq() == dernier, "un citoyen ne touche pas au trésor : rien d'écrit");
            helper.succeed();
        }
    }
}
