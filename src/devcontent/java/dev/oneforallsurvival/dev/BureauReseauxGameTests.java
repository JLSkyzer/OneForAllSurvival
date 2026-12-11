package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.townhall.desk.DeskAction.PHONE_CAP;
import static dev.oneforallsurvival.townhall.desk.DeskAction.POWER_CAP;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.grid.supplier.PowerBilling;
import dev.oneforallsurvival.grid.supplier.PowerClient;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDesk.Result;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import dev.oneforallsurvival.townhall.desk.TownDeskViews;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'onglet Réseaux du bureau (lot maire M3, tâche 3) : les clients raccordés et ceux qui attendent, le tarif de demain
 * tel que le plafond le laissera, les deux plafonds réglés de là, et le fondateur absent qui apprend qu'on l'a ramené.
 * Plafonds du serveur : un lot à lui, remis après.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BureauReseauxGameTests {

    private static final String LOT = "maire_reseaux";

    private static long plafondElec;
    private static Optional<Long> demainElec = Optional.empty();
    private static long plafondTel;
    private static Optional<Long> demainTel = Optional.empty();

    private BureauReseauxGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        MinecraftServer serveur = level.getServer();
        plafondElec = PowerSuppliers.get(serveur).priceCap();
        demainElec = PowerSuppliers.get(serveur).nextPriceCap();
        plafondTel = PhoneOperators.get(serveur).tariffCap();
        demainTel = PhoneOperators.get(serveur).nextTariffCap();
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        MinecraftServer serveur = level.getServer();
        plafonds(serveur, plafondElec, plafondTel);
        PowerSuppliers.get(serveur).resetNextCapAndTax(demainElec.orElse(null),
                PowerSuppliers.get(serveur).nextTaxPercent().orElse(null));
        PhoneOperators.get(serveur).resetNextTariffCap(demainTel.orElse(null));
    }

    /** Les deux plafonds en vigueur tout de suite. */
    private static void plafonds(MinecraftServer serveur, long courant, long forfait) {
        PowerSuppliers.get(serveur).setNextPriceCap(courant);
        PowerSuppliers.get(serveur).applyNextCapAndTax();
        PhoneOperators.get(serveur).setNextTariffCap(forfait);
        PhoneOperators.get(serveur).applyNextTariffs();
    }

    private static TownDeskView.Networks onglet(MinecraftServer serveur, int page) {
        return (TownDeskView.Networks) TownDeskViews.state(serveur, DeskTab.NETWORKS, page, "", null).view();
    }

    private static TownDeskView.Network reseau(MinecraftServer serveur, String nom) {
        TownDeskStatePacket premiere = TownDeskViews.state(serveur, DeskTab.NETWORKS, 0, "", null);
        for (int page = 0; page < premiere.pages(); page++) {
            for (TownDeskView.Network n : onglet(serveur, page).entries()) {
                if (n.name().equals(nom)) {
                    return n;
                }
            }
        }
        throw new IllegalStateException("réseau absent de l'onglet : " + nom);
    }

    private static TownDeskView.Setting plafond(MinecraftServer serveur, DeskAction action) {
        List<TownDeskView.Setting> caps = onglet(serveur, 0).caps();
        return caps.stream().filter(s -> s.action() == action).findFirst()
                .orElseThrow(() -> new IllegalStateException("plafond absent de l'onglet : " + action + " " + caps));
    }

    private static void raccorder(PowerSuppliers registre, PowerSupplier s, PowerClient.State etat) {
        registre.putClient(new PowerClient(UUID.randomUUID(), s.id(), UUID.randomUUID(), "rx", "rx", etat, 0L, 0L,
                Set.of(), false));
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void clientsRaccordesEtEnAttente(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            MinecraftServer serveur = e.serveur();
            PowerSuppliers elec = PowerSuppliers.get(serveur);
            PowerSupplier f = elec.found(UUID.randomUUID(), "rx", "Raccords " + e.sfx).supplier();
            raccorder(elec, f, PowerClient.State.ACTIVE);
            raccorder(elec, f, PowerClient.State.ACTIVE);
            raccorder(elec, f, PowerClient.State.AWAITING_ACCEPT);
            TownDeskView.Network courant = reseau(serveur, f.name());
            helper.assertTrue(courant.clients() == 2 && courant.pending() == 1,
                    "courant : 2 raccordés et 1 en attente : " + courant);

            JoueurDeTest patron = e.citoyen("rx_p");
            JoueurDeTest client = e.citoyen("rx_c");
            PhoneOperators tel = PhoneOperators.get(serveur);
            PhoneOperator op = tel.found(patron.uuid(), "rx", "Appels " + e.sfx, EconomyClock.now()).operator();
            PhoneSims.issueTo(patron.joueur(), op, client.uuid(), "rx_c", EconomyClock.now());
            helper.assertTrue(tel.request(op.id(), UUID.randomUUID(), "rx_d", EconomyClock.now()).isPresent(),
                    "demande de carte");
            TownDeskView.Network onde = reseau(serveur, op.name());
            helper.assertTrue(onde.clients() == 1 && onde.pending() == 1,
                    "téléphone : 1 carte active et 1 demande : " + onde);
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePrixRameneAuPlafondEstAnnonceDAvance(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            MinecraftServer serveur = e.serveur();
            plafonds(serveur, 20L, 20L);
            PowerSuppliers elec = PowerSuppliers.get(serveur);
            PhoneOperators tel = PhoneOperators.get(serveur);
            PowerSupplier cher = elec.found(UUID.randomUUID(), "rx", "Cher " + e.sfx).supplier();
            PowerSupplier baisse = elec.found(UUID.randomUUID(), "rx", "Baisse " + e.sfx).supplier();
            PowerSupplier juste = elec.found(UUID.randomUUID(), "rx", "Juste " + e.sfx).supplier();
            elec.setNextPrice(cher.id(), 8L);
            elec.setNextPrice(baisse.id(), 8L);
            elec.setNextPrice(juste.id(), 3L);
            for (PowerSupplier s : List.of(cher, baisse, juste)) {
                elec.closeSupplierDay(s.id(), 0L);
            }
            PhoneOperator op = tel.found(UUID.randomUUID(), "rx", "Forfait " + e.sfx, EconomyClock.now()).operator();
            helper.assertTrue(tel.setNextTariff(op.id(), 8L), "forfait posé");
            tel.applyNextTariffs();
            helper.assertTrue(elec.byId(cher.id()).orElseThrow().price() == 8L
                    && tel.byId(op.id()).orElseThrow().tariff() == 8L, "prix et forfait à 8");

            helper.assertTrue(reseau(serveur, cher.name()).nextPrice() == -1L, "rien d'annoncé avant la baisse");
            elec.setNextPriceCap(3L);
            tel.setNextTariffCap(3L);
            elec.setNextPrice(baisse.id(), 2L);
            helper.assertTrue(reseau(serveur, cher.name()).nextPrice() == 3L,
                    "8 sera ramené à 3 : " + reseau(serveur, cher.name()));
            helper.assertTrue(reseau(serveur, baisse.name()).nextPrice() == 2L,
                    "une baisse sous le plafond reste : " + reseau(serveur, baisse.name()));
            helper.assertTrue(reseau(serveur, juste.name()).nextPrice() == -1L,
                    "au plafond : rien ne change : " + reseau(serveur, juste.name()));
            helper.assertTrue(reseau(serveur, op.name()).nextPrice() == 3L,
                    "forfait ramené à 3 : " + reseau(serveur, op.name()));
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePlafondSeRegleDepuisReseaux(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            MinecraftServer serveur = e.serveur();
            plafonds(serveur, 20L, 20L);
            JoueurDeTest maire = e.maire("rx_m");
            e.ouvrirBureau(maire);
            helper.assertTrue(plafond(serveur, POWER_CAP).now() == 20L && plafond(serveur, POWER_CAP).next() == -1L,
                    "plafond du courant : " + plafond(serveur, POWER_CAP));
            helper.assertTrue(plafond(serveur, PHONE_CAP).now() == 20L && plafond(serveur, PHONE_CAP).next() == -1L,
                    "plafond du forfait : " + plafond(serveur, PHONE_CAP));

            String motif = "depuis les réseaux " + e.sfx;
            for (DeskAction action : new DeskAction[] {POWER_CAP, PHONE_CAP}) {
                long avant = e.dernier();
                helper.assertTrue(TownDesk.apply(maire.joueur(), action, "", 7L, "", "") != Result.DONE
                        && e.dernier() == avant, "sans motif, rien : " + action);
                Result r = TownDesk.apply(maire.joueur(), action, "", 7L, "", motif);
                helper.assertTrue(r == Result.DONE && e.dernier() == avant + 1, action + " : " + r);
                RecordSubject sujet = action == POWER_CAP ? RecordSubject.POWER_CAP : RecordSubject.PHONE_CAP;
                helper.assertTrue(e.tete().subject().equals(sujet.name()) && e.tete().after().equals("7")
                        && e.tete().reason().equals(motif), "registre : " + e.tete());
                helper.assertTrue(plafond(serveur, action).now() == 20L && plafond(serveur, action).next() == 7L,
                        "annoncé pour demain : " + plafond(serveur, action));
            }
            PowerSuppliers.get(serveur).applyNextCapAndTax();
            PhoneOperators.get(serveur).applyNextTariffs();
            for (DeskAction action : new DeskAction[] {POWER_CAP, PHONE_CAP}) {
                helper.assertTrue(plafond(serveur, action).now() == 7L && plafond(serveur, action).next() == -1L,
                        "en vigueur après la clôture : " + plafond(serveur, action));
            }
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leFondateurAbsentApprendQuOnARamene(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        PowerSuppliers elec = new PowerSuppliers();
        UUID absent = UUID.randomUUID();
        PowerSupplier f = elec.found(absent, "rx_absent", "Absent").supplier();
        elec.setNextPrice(f.id(), 8L);
        elec.closeSupplierDay(f.id(), 0L);
        elec.takeNotices(absent);
        elec.setNextPriceCap(3L);
        new PowerBilling(elec, InvoiceRegistry.load(new CompoundTag())).issue(serveur, LocalDate.of(2026, 6, 14),
                EconomyClock.now());
        helper.assertTrue(elec.byId(f.id()).orElseThrow().price() == 3L, "ramené à 3");
        List<String> avis = elec.takeNotices(absent).stream()
                .map(c -> c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString()).toList();
        helper.assertTrue(avis.contains(PowerPairing.MESSAGE + "price_capped"),
                "le fondateur absent le lira à sa connexion : " + avis);
        helper.succeed();
    }
}
