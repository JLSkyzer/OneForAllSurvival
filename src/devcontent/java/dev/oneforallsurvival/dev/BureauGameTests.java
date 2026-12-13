package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.townhall.desk.DeskAction.ANNOUNCE;
import static dev.oneforallsurvival.townhall.desk.DeskAction.FINE;
import static dev.oneforallsurvival.townhall.desk.DeskAction.OPERATOR_OWNER;
import static dev.oneforallsurvival.townhall.desk.DeskAction.OPERATOR_REMOVE_ASK;
import static dev.oneforallsurvival.townhall.desk.DeskAction.OPERATOR_REMOVE_CONFIRM;
import static dev.oneforallsurvival.townhall.desk.DeskAction.OPERATOR_TARIFF;
import static dev.oneforallsurvival.townhall.desk.DeskAction.PAY_PLAYER;
import static dev.oneforallsurvival.townhall.desk.DeskAction.PHONE_CAP;
import static dev.oneforallsurvival.townhall.desk.DeskAction.PHONE_TAX;
import static dev.oneforallsurvival.townhall.desk.DeskAction.POWER_CAP;
import static dev.oneforallsurvival.townhall.desk.DeskAction.POWER_TAX;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SALES_TAX;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SUPPLIER_OWNER;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SUPPLIER_PRICE;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SUPPLIER_REMOVE_ASK;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SUPPLIER_REMOVE_CONFIRM;
import static dev.oneforallsurvival.townhall.desk.DeskAction.SUPPLIER_SUBSCRIPTION;
import static dev.oneforallsurvival.townhall.desk.DeskAction.WEALTH_TAX;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import dev.oneforallsurvival.grid.supplier.PowerClient;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimCardItem;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDesk.Result;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import dev.oneforallsurvival.townhall.desk.TownDeskViews;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.economy.EconomyConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les gestes du bureau du maire côté serveur (lot M2, tâche 3) : le droit (bureau ouvert et valide), le motif, chaque
 * réglage et sa ligne au registre, la suppression en deux temps, l'annonce. Taux, plafonds, barème et annonces sont ceux
 * du serveur : un lot à lui, des essais qui tiennent dans leur tic.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BureauGameTests {

    private static final String LOT = "maire_bureau";

    private static Optional<Long> plafondElec = Optional.empty();
    private static Optional<Integer> taxeElec = Optional.empty();
    private static Optional<Long> plafondTel = Optional.empty();
    private static Optional<Integer> taxeTel = Optional.empty();

    private BureauGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        MinecraftServer serveur = level.getServer();
        plafondElec = PowerSuppliers.get(serveur).nextPriceCap();
        taxeElec = PowerSuppliers.get(serveur).nextTaxPercent();
        plafondTel = PhoneOperators.get(serveur).nextTariffCap();
        taxeTel = PhoneOperators.get(serveur).nextTaxPercent();
        neuf(serveur);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        MinecraftServer serveur = level.getServer();
        PowerSuppliers.get(serveur).resetNextCapAndTax(plafondElec.orElse(null), taxeElec.orElse(null));
        PhoneOperators.get(serveur).resetNextTariffCap(plafondTel.orElse(null));
        PhoneOperators.get(serveur).resetNextTax(taxeTel.orElse(null));
        neuf(serveur);
    }

    private static void neuf(MinecraftServer serveur) {
        TownTaxes.get(serveur).resetForTests();
        TownFines.get(serveur).resetForTests();
        Announcements.get(serveur).resetForTests();
    }

    private static Result agir(JoueurDeTest j, DeskAction action, String cible, long valeur, String texte,
            String motif) {
        return TownDesk.apply(j.joueur(), action, cible, valeur, texte, motif);
    }

    private static Result agir(JoueurDeTest j, DeskAction action, String cible, long valeur, String motif) {
        return agir(j, action, cible, valeur, "", motif);
    }

    private static void refuse(GameTestHelper helper, BureauEssai e, JoueurDeTest j, Result attendu, String cas) {
        long ligne = e.dernier();
        long solde = e.tresor().total();
        Result taxe = agir(j, SALES_TAX, "", 5, "motif " + e.sfx);
        Result prime = agir(j, PAY_PLAYER, j.joueur().getGameProfile().getName(), 10, "motif " + e.sfx);
        helper.assertTrue(taxe == attendu && prime == attendu, cas + " : " + taxe + ", " + prime);
        helper.assertTrue(e.dernier() == ligne && e.tresor().total() == solde, cas + " : rien d'écrit ni de versé");
        helper.assertTrue(TownTaxes.get(e.serveur()).nextSalesPercent().isEmpty(), cas + " : taxe inchangée");
    }

    /** Sans menu, grade retiré, à 9 blocs, bureau non noté, faux joueur : refus, rien au registre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unGesteSansBureauOuvertEstRefuse(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("br_m");
            e.tresorEnOr(10L);
            refuse(helper, e, maire, Result.NOT_OPEN, "sans menu");
            e.ouvrirBureau(maire);
            e.livre().removeMayor();
            refuse(helper, e, maire, Result.NOT_ALLOWED, "grade retiré, écran resté ouvert");
            e.livre().appointMayor(maire.uuid());

            Vec3 loin = helper.absoluteVec(new Vec3(10.5, 0, 1.5));
            maire.joueur().teleportTo(loin.x, loin.y, loin.z);
            helper.assertTrue(maire.joueur().containerMenu instanceof TreasuryMenu, "l'écran est resté ouvert");
            refuse(helper, e, maire, Result.NOT_OPEN, "à 9 blocs");
            e.revenirAuPoint(maire);

            GlobalPos note = e.tresor().position().orElseThrow();
            e.tresor().clearPosition(note);
            refuse(helper, e, maire, Result.NOT_OPEN, "bureau non noté");
            e.tresor().setPosition(note);

            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(UUID.randomUUID(), "br_f_" + e.sfx));
            BlockPos bureau = helper.absolutePos(BureauEssai.BUREAU);
            faux.setPos(bureau.getX() + 0.5, bureau.getY(), bureau.getZ() + 1.5);
            e.livre().appointMayor(faux.getUUID());
            faux.containerMenu = new TreasuryMenu(99, faux.getInventory(), bureau, e.tresor());
            long ligne = e.dernier();
            Result r = TownDesk.apply(faux, SALES_TAX, "", 5, "", "motif " + e.sfx);
            faux.containerMenu = faux.inventoryMenu;
            helper.assertTrue(r == Result.NOT_ALLOWED && e.dernier() == ligne, "faux joueur : " + r);

            // Le même geste, bureau ouvert et en place : il passe.
            e.livre().appointMayor(maire.uuid());
            helper.assertTrue(agir(maire, SALES_TAX, "", 5, "motif " + e.sfx) == Result.DONE, "bureau en règle");
            neuf(e.serveur());
            helper.succeed();
        }
    }

    /** Vide, blanc, porteur d'une mise en forme, trop long ou absent : refus, rien d'écrit, sauf pour l'annonce. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMotifEstObligatoire(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("mo_m");
            e.tresorEnOr(10L);
            e.ouvrirBureau(maire);
            long ligne = e.dernier();
            long solde = e.tresor().total();
            for (DeskAction action : DeskAction.values()) {
                // La réimpression d'un mandat n'écrit rien au registre : pas de motif.
                if (action == ANNOUNCE || action == DeskAction.WARRANT_COPY) {
                    continue;
                }
                for (String motif : new String[] {null, "", "   ", "a§b", "x".repeat(300)}) {
                    Result r = agir(maire, action, "rien", 1, motif);
                    helper.assertTrue(r == Result.BAD_REASON, action + " avec « " + motif + " » : " + r);
                }
            }
            helper.assertTrue(e.dernier() == ligne && e.tresor().total() == solde, "rien d'écrit ni de versé");
            helper.assertTrue(TownTaxes.get(e.serveur()).nextWealthPercent().isEmpty(), "aucun taux demandé");
            helper.succeed();
        }
    }

    private static void inscrit(GameTestHelper helper, BureauEssai e, long avant, Result r, RecordSubject sujet,
            String apres, String motif) {
        helper.assertTrue(r == Result.DONE, sujet + " : " + r);
        TownRecord.Entry ligne = e.tete();
        helper.assertTrue(ligne.seq() == avant + 1 && ligne.subject().equals(sujet.name())
                && ligne.after().equals(apres) && ligne.reason().equals(motif), sujet + " : " + ligne);
    }

    /** Chaque réglage de taxe, de plafond et d'amende agit au lendemain et s'inscrit une fois. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueReglageAgitEtSInscrit(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("re_m");
            e.ouvrirBureau(maire);
            MinecraftServer serveur = e.serveur();
            TownTaxes taxes = TownTaxes.get(serveur);
            PowerSuppliers elec = PowerSuppliers.get(serveur);
            PhoneOperators tel = PhoneOperators.get(serveur);
            String motif = "réglage " + e.sfx;

            long n = e.dernier();
            inscrit(helper, e, n, agir(maire, SALES_TAX, "", 4, motif), RecordSubject.SALES_TAX, "4", motif);
            helper.assertTrue(taxes.nextSalesPercent().equals(Optional.of(4)) && taxes.salesPercent() == 0, "ventes");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, WEALTH_TAX, "", 1, motif), RecordSubject.WEALTH_TAX, "1", motif);
            helper.assertTrue(taxes.nextWealthPercent().equals(Optional.of(1)), "impôt");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, POWER_TAX, "", 3, motif), RecordSubject.POWER_TAX, "3", motif);
            helper.assertTrue(elec.nextTaxPercent().equals(Optional.of(3)), "électricité");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, PHONE_TAX, "", 2, motif), RecordSubject.PHONE_TAX, "2", motif);
            helper.assertTrue(tel.nextTaxPercent().equals(Optional.of(2)), "téléphone");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, POWER_CAP, "", 17, motif), RecordSubject.POWER_CAP, "17", motif);
            helper.assertTrue(elec.nextPriceCap().equals(Optional.of(17L)), "plafond électricité");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, PHONE_CAP, "", 9, motif), RecordSubject.PHONE_CAP, "9", motif);
            helper.assertTrue(tel.nextTariffCap().equals(Optional.of(9L)), "plafond téléphone");
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, FINE, "vol", 800, motif), RecordSubject.FINE_SCALE, "800", motif);
            helper.assertTrue(TownFines.get(serveur).amount("vol").orElse(-1L) == 500L, "amende inchangée aujourd'hui");

            n = e.dernier();
            helper.assertTrue(agir(maire, SALES_TAX, "", 99, motif) == Result.BAD_VALUE, "hors borne");
            helper.assertTrue(agir(maire, SALES_TAX, "", 4_294_967_297L, motif) == Result.BAD_VALUE, "hors d'un entier");
            helper.assertTrue(agir(maire, FINE, "inconnu", 5, motif) == Result.NOT_FOUND, "motif inconnu");
            helper.assertTrue(e.dernier() == n, "un refus n'écrit rien");
            helper.succeed();
        }
    }

    /**
     * Fournisseur et opérateur : prix, abonnement, tarif et fondateur au bureau ; la suppression attend sa confirmation,
     * puis les compteurs ne facturent plus, les cartes SIM sont désactivées et chacun est prévenu.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laSuppressionDemandeSaConfirmation(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("su_m");
            JoueurDeTest patron = e.citoyen("su_p");
            JoueurDeTest repreneur = e.citoyen("su_r");
            JoueurDeTest client = e.citoyen("su_c");
            e.ouvrirBureau(maire);
            MinecraftServer serveur = e.serveur();
            PowerSuppliers elec = PowerSuppliers.get(serveur);
            PhoneOperators tel = PhoneOperators.get(serveur);
            String motif = "fraude " + e.sfx;
            String nomPatron = patron.joueur().getGameProfile().getName();
            String nomRepreneur = repreneur.joueur().getGameProfile().getName();
            String nomClient = client.joueur().getGameProfile().getName();

            PowerSupplier f = elec.found(patron.uuid(), nomPatron, "Volt " + e.sfx).supplier();
            helper.assertTrue(f != null, "fournisseur fondé");
            UUID compteur = UUID.randomUUID();
            elec.putClient(new PowerClient(compteur, f.id(), client.uuid(), nomClient, nomClient,
                    PowerClient.State.ACTIVE, 0L, 0L, Set.of(), false));
            long n = e.dernier();
            inscrit(helper, e, n, agir(maire, SUPPLIER_PRICE, f.name(), 5, motif), RecordSubject.POWER_PRICE, "5",
                    motif);
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, SUPPLIER_SUBSCRIPTION, f.name(), 7, motif),
                    RecordSubject.POWER_SUBSCRIPTION, "7", motif);
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, SUPPLIER_OWNER, f.name(), 0, nomRepreneur, motif),
                    RecordSubject.POWER_OWNER, nomRepreneur, motif);

            helper.assertTrue(agir(maire, SUPPLIER_REMOVE_CONFIRM, f.name(), 0, motif) == Result.NOT_FOUND,
                    "confirmer sans demande est refusé");
            n = e.dernier();
            helper.assertTrue(agir(maire, SUPPLIER_REMOVE_ASK, f.name(), 0, motif) == Result.DONE, "demande");
            helper.assertTrue(elec.byId(f.id()).isPresent() && elec.clientOf(compteur).isPresent()
                    && e.dernier() == n, "la demande seule ne fait rien");
            client.clesRecues();
            repreneur.clesRecues();
            helper.assertTrue(agir(maire, SUPPLIER_REMOVE_CONFIRM, f.name(), 0, motif) == Result.DONE, "confirmée");
            helper.assertTrue(elec.byId(f.id()).isEmpty() && elec.clientOf(compteur).isEmpty(),
                    "fournisseur parti, le compteur ne facture plus");
            helper.assertTrue(e.tete().subject().equals(RecordSubject.POWER_REMOVE.name())
                    && e.tete().reason().equals(motif), "registre : " + e.tete());
            helper.assertTrue(client.clesRecues().contains("message.oneforallsurvival.power.supplier_removed_client"),
                    "client prévenu");
            helper.assertTrue(repreneur.clesRecues()
                    .contains("message.oneforallsurvival.power.supplier_removed_founder"), "fondateur prévenu");

            PhoneOperator op = tel.found(patron.uuid(), nomPatron, "Ondes " + e.sfx, EconomyClock.now()).operator();
            helper.assertTrue(op != null, "opérateur fondé");
            UUID sim = SimCardItem.simId(PhoneSims.issueTo(patron.joueur(), op, client.uuid(), nomClient,
                    EconomyClock.now()).orElseThrow()).orElseThrow();
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, OPERATOR_TARIFF, op.name(), 3, motif), RecordSubject.PHONE_TARIFF, "3",
                    motif);
            n = e.dernier();
            inscrit(helper, e, n, agir(maire, OPERATOR_OWNER, op.name(), 0, nomRepreneur, motif),
                    RecordSubject.PHONE_OWNER, nomRepreneur, motif);
            helper.assertTrue(agir(maire, OPERATOR_REMOVE_CONFIRM, op.name(), 0, motif) == Result.NOT_FOUND,
                    "confirmer sans demande est refusé");
            helper.assertTrue(agir(maire, OPERATOR_REMOVE_ASK, op.name(), 0, motif) == Result.DONE, "demande");
            helper.assertTrue(tel.byId(op.id()).isPresent()
                    && tel.card(sim).map(SimCard::state).orElse(null) == SimCard.State.ACTIVE,
                    "la demande seule ne fait rien");
            repreneur.clesRecues();
            client.clesRecues();
            helper.assertTrue(agir(maire, OPERATOR_REMOVE_CONFIRM, op.name(), 0, motif) == Result.DONE, "confirmée");
            helper.assertTrue(tel.byId(op.id()).isEmpty()
                    && tel.card(sim).map(SimCard::state).orElse(null) == SimCard.State.DEACTIVATED,
                    "opérateur parti, SIM désactivée");
            helper.assertTrue(e.tete().subject().equals(RecordSubject.PHONE_REMOVE.name()), "registre : " + e.tete());
            helper.assertTrue(repreneur.clesRecues().contains("message.oneforallsurvival.operator.removed_founder"),
                    "fondateur prévenu");
            helper.assertTrue(client.clesRecues().contains("message.oneforallsurvival.operator.removed_holder"),
                    "titulaire prévenu");
            helper.succeed();
        }
    }

    private static List<TownDeskView.Network> toutLeReseau(MinecraftServer serveur) {
        List<TownDeskView.Network> out = new ArrayList<>();
        TownDeskStatePacket premiere = TownDeskViews.state(serveur, DeskTab.NETWORKS, 0, "", null);
        for (int page = 0; page < premiere.pages(); page++) {
            TownDeskStatePacket p = TownDeskViews.state(serveur, DeskTab.NETWORKS, page, "", null);
            out.addAll(((TownDeskView.Networks) p.view()).entries());
        }
        return out;
    }

    private static TownDeskView.Setting reglage(MinecraftServer serveur, DeskAction action, String cible) {
        TownDeskView.Taxes taxes = (TownDeskView.Taxes) TownDeskViews.state(serveur, DeskTab.TAXES, 0, "", null).view();
        return taxes.settings().stream().filter(s -> s.action() == action && s.target().equals(cible)).findFirst()
                .orElseThrow(() -> new IllegalStateException("réglage absent : " + action + " " + cible));
    }

    /**
     * L'instantané des onglets Taxes et Réseaux : pour chaque réglage la valeur, celle de demain et la borne ; pour
     * chaque fournisseur et opérateur son fondateur, ses clients et ses tarifs, par pages.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lInstantaneDitCeQuiEstEnVigueur(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("in_m");
            e.ouvrirBureau(maire);
            MinecraftServer serveur = e.serveur();
            String motif = "instantané " + e.sfx;
            PowerSuppliers elec = PowerSuppliers.get(serveur);
            PhoneOperators tel = PhoneOperators.get(serveur);

            TownDeskView.Setting ventes = reglage(serveur, SALES_TAX, "");
            helper.assertTrue(ventes.now() == 0 && ventes.next() == -1
                    && ventes.max() == EconomyConfig.salesTaxMaxPercent(), "ventes avant : " + ventes);
            helper.assertTrue(agir(maire, SALES_TAX, "", 4, motif) == Result.DONE, "taxe");
            helper.assertTrue(agir(maire, FINE, "vol", 800, motif) == Result.DONE, "amende");
            helper.assertTrue(agir(maire, POWER_CAP, "", 17, motif) == Result.DONE, "plafond");
            ventes = reglage(serveur, SALES_TAX, "");
            helper.assertTrue(ventes.now() == 0 && ventes.next() == 4 && ventes.effective() == 4, "ventes : " + ventes);
            TownDeskView.Setting vol = reglage(serveur, FINE, "vol");
            helper.assertTrue(vol.now() == 500 && vol.next() == 800 && !vol.label().isEmpty()
                    && vol.max() == EconomyConfig.fineMaxAmount(), "amende : " + vol);
            TownDeskView.Setting plafond = reglage(serveur, POWER_CAP, "");
            helper.assertTrue(plafond.now() == elec.priceCap() && plafond.next() == 17
                    && plafond.label().equals(Long.toString(EconomyConfig.powerPriceUnitFe())), "plafond : " + plafond);
            TownDeskView.Setting fortune = reglage(serveur, WEALTH_TAX, "");
            helper.assertTrue(fortune.label().equals(Long.toString(EconomyConfig.wealthTaxExemption())),
                    "part exemptée de l'impôt : " + fortune);
            for (DeskAction action : new DeskAction[] {POWER_TAX, PHONE_TAX, PHONE_CAP}) {
                reglage(serveur, action, "");
            }
            TownDeskView.Taxes taxes = (TownDeskView.Taxes) TownDeskViews.state(serveur, DeskTab.TAXES, 0, "", null)
                    .view();
            helper.assertTrue(taxes.settings().size() == 6 + TownFines.get(serveur).motifs().size(),
                    "six réglages et chaque motif : " + taxes.settings().size());

            JoueurDeTest patron = e.citoyen("in_p");
            String nomPatron = patron.joueur().getGameProfile().getName();
            PowerSupplier f = elec.found(patron.uuid(), nomPatron, "Watt " + e.sfx).supplier();
            UUID compteur = UUID.randomUUID();
            elec.putClient(new PowerClient(compteur, f.id(), maire.uuid(), "in", "in", PowerClient.State.ACTIVE, 0L, 0L,
                    Set.of(), false));
            helper.assertTrue(agir(maire, SUPPLIER_PRICE, f.name(), 5, motif) == Result.DONE, "prix");
            PhoneOperator op = tel.found(patron.uuid(), nomPatron, "Onde " + e.sfx, EconomyClock.now()).operator();
            List<String> autres = new ArrayList<>();
            for (int i = 0; i < TownDeskView.NETWORKS_PER_PAGE; i++) {
                autres.add(elec.found(UUID.randomUUID(), "fondateur" + i, "Page " + i + " " + e.sfx).supplier().id());
            }

            List<TownDeskView.Network> tout = toutLeReseau(serveur);
            int total = elec.all().size() + tel.all().size();
            TownDeskStatePacket premiere = TownDeskViews.state(serveur, DeskTab.NETWORKS, 0, "", null);
            helper.assertTrue(tout.size() == total && premiere.pages() >= 2
                    && ((TownDeskView.Networks) premiere.view()).total() == total, "pages : " + tout.size() + "/" + total);
            helper.assertTrue(TownDeskViews.state(serveur, DeskTab.NETWORKS, 99, "", null).page()
                    == premiere.pages() - 1, "page bornée");
            TownDeskView.Network courant = tout.stream().filter(n -> n.name().equals(f.name())).findFirst()
                    .orElseThrow();
            helper.assertTrue(courant.power() && courant.founder().equals(nomPatron) && courant.clients() == 1
                    && courant.price() == f.price() && courant.nextPrice() == 5
                    && courant.subscription() == f.subscription(), "courant : " + courant);
            TownDeskView.Network onde = tout.stream().filter(n -> n.name().equals(op.name())).findFirst().orElseThrow();
            helper.assertTrue(!onde.power() && onde.founder().equals(nomPatron) && onde.price() == op.tariff()
                    && onde.nextPrice() == -1 && onde.subscription() == -1, "téléphone : " + onde);

            elec.removeClient(compteur);
            elec.removeIfEmpty(f.id());
            autres.forEach(elec::removeIfEmpty);
            agir(maire, OPERATOR_REMOVE_ASK, op.name(), 0, motif);
            agir(maire, OPERATOR_REMOVE_CONFIRM, op.name(), 0, motif);
            helper.assertTrue(elec.byId(f.id()).isEmpty() && tel.byId(op.id()).isEmpty(), "rangé");
            helper.succeed();
        }
    }

    /** Titre de 48 caractères et texte de 280 : publiée et inscrite ; un de plus : refusée ; aucun motif demandé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAnnonceLongueSePublie(GameTestHelper helper) {
        neuf(helper.getLevel().getServer());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("an_m");
            JoueurDeTest lecteur = e.citoyen("an_l");
            e.ouvrirBureau(maire);
            Announcements annonces = Announcements.get(e.serveur());
            String titre = "T".repeat(48);
            String texte = "a".repeat(280);
            long n = e.dernier();
            helper.assertTrue(agir(maire, ANNOUNCE, titre + "T", 0, texte, "") == Result.BAD_VALUE, "titre de 49");
            helper.assertTrue(agir(maire, ANNOUNCE, titre, 0, texte + "a", "") == Result.BAD_VALUE, "texte de 281");
            helper.assertTrue(e.dernier() == n, "refus : rien d'écrit");
            lecteur.textesRecus();
            helper.assertTrue(agir(maire, ANNOUNCE, titre, 0, texte, null) == Result.DONE, "publiée");
            helper.assertTrue(annonces.latest().map(a -> a.title().equals(titre) && a.text().equals(texte))
                    .orElse(false), "gardée entière");
            helper.assertTrue(e.tete().subject().equals(RecordSubject.ANNOUNCEMENT.name())
                    && e.tete().reason().equals(texte), "registre : " + e.tete());
            helper.assertTrue(lecteur.textesRecus().stream().anyMatch(t -> t.contains(titre) && t.contains(texte)),
                    "lue au chat");
            helper.succeed();
        }
    }
}
