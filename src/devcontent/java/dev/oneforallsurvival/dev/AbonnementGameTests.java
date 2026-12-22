package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import dev.oneforallsurvival.economy.debit.DirectDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Status;
import dev.oneforallsurvival.economy.payroll.Payroll;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.grid.supplier.PowerBilling;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.AntennaLoad;
import dev.oneforallsurvival.phone.net.AntennaRecord;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.OperatorDay;
import dev.oneforallsurvival.phone.net.PhoneBilling;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimCardItem;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'abonnement du téléphone (lot T6, tâche 2, feature 92) : à minuit, une facture publique par carte active à titulaire
 * nommé (ni SIM sans nom, ni carte du fondateur du moment), au tarif du jour qui se clôt, un jour où le réseau a
 * tourné ; prélevée vers la caisse de l'opérateur moins la taxe téléphone, versée au trésor.
 *
 * <p>Horloge fixe : chaque clôture passe une heure choisie ({@code minuit(jour) + 1 min}) à
 * {@link DailyDebit#closeDueDays} sur un registre de factures détaché ; les clôtures et créanciers d'essai sont
 * installés le temps d'un essai (tout se passe dans le même tic), puis ceux du serveur sont remis, et encore à la fin du
 * lot. La consommation du jour d'une antenne est notée au registre ({@code noteTick}). Les opérateurs sont sur un
 * registre à part, sauf quand l'essai a besoin de celui du serveur (carte glissée dans un téléphone, avis de connexion).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AbonnementGameTests {

    private static final String LOT_MINUIT = "telephone_t6_minuit";
    private static final String LOT_REGIME = "telephone_t6_regime";
    private static final String LOT_IMPAYES = "telephone_t6_impayes";

    private static final Vec3 POS_A = new Vec3(2.5, 0, 4.5);
    private static final Vec3 POS_B = new Vec3(5.5, 0, 4.5);
    private static final Vec3 POS_F = new Vec3(3.5, 0, 2.5);

    /** Un jour quelconque, au milieu de l'année (pas de changement d'heure autour). */
    private static final LocalDate J = LocalDate.of(2026, 6, 14);
    private static final long MINUTE = 60_000L;

    private static final String MSG = "message.oneforallsurvival.operator.";

    private static final List<Essai> OUVERTS = new ArrayList<>();
    private static int coffresPoses;

    private AbonnementGameTests() {}

    @AfterBatch(batch = LOT_MINUIT)
    public static void apresMinuit(ServerLevel level) {
        apres();
    }

    @AfterBatch(batch = LOT_REGIME)
    public static void apresRegime(ServerLevel level) {
        apres();
    }

    @AfterBatch(batch = LOT_IMPAYES)
    public static void apresImpayes(ServerLevel level) {
        apres();
    }

    /** Un essai rouge laisse tout ouvert : rangé ici, clôtures et créanciers du serveur remis dans tous les cas. */
    static void apres() {
        for (Essai e : new ArrayList<>(OUVERTS)) {
            e.close();
        }
        remettre();
    }

    private static void remettre() {
        OperatorDay.install(OperatorDay.SERVER);
        PhoneBilling.install(PhoneBilling.SERVER);
        PowerBilling.install(PowerBilling.SERVER);
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Le jour de départ des essais, plus {@code n} jours. */
    static LocalDate jour(int n) {
        return J.plusDays(n);
    }

    static long minuit(LocalDate jour) {
        return EconomyCalendar.boundaryAfter(jour, EconomyCalendar.configuredZone(), EconomyConfig.payHour());
    }

    /** Ce qu'un essai a ouvert : tout est rendu à la fermeture, même si l'essai a échoué. */
    static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final MinecraftServer serveur;
        final PhoneOperators operateurs;
        final InvoiceRegistry factures;
        final PhoneBilling facturation;
        private final boolean surLeServeur;
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<UUID> comptes = new ArrayList<>();
        private final List<UUID> antennes = new ArrayList<>();
        private final Set<UUID> telephones = new HashSet<>();
        private final EnumMap<Coin, Long> tresorAvant;
        private boolean ferme;

        /**
         * @param surLeServeur les opérateurs sur le registre du serveur (carte glissée, avis de connexion)
         * @param facturesDuServeur les factures sur le registre du serveur (avis de prélèvement à la connexion) : à ne
         *        jamais passer à {@code closeDueDays}
         */
        Essai(GameTestHelper helper, boolean surLeServeur, boolean facturesDuServeur) {
            this.helper = helper;
            this.serveur = helper.getLevel().getServer();
            this.surLeServeur = surLeServeur;
            this.operateurs = surLeServeur ? PhoneOperators.get(serveur) : new PhoneOperators();
            this.factures = facturesDuServeur ? InvoiceRegistry.get(serveur) : InvoiceRegistry.load(new CompoundTag());
            this.facturation = new PhoneBilling(operateurs, factures);
            this.tresorAvant = TreasuryAccount.get(serveur).balance();
            OUVERTS.add(this);
            PowerBilling.install(new PowerBilling(new PowerSuppliers(), InvoiceRegistry.load(new CompoundTag())));
            PhoneBilling.install(facturation);
            OperatorDay.install(new OperatorDay(operateurs, facturation));
        }

        JoueurDeTest joueur(String court, Vec3 position) {
            String suffixe = Long.toString(System.nanoTime(), 36);
            String nom = court + "_" + suffixe.substring(Math.max(0, suffixe.length() - (15 - court.length())));
            UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nom).getBytes(StandardCharsets.UTF_8));
            comptes.add(uuid);
            EconomyLedger.get(serveur).markStartingGiven(uuid);
            if (surLeServeur) {
                OperateurDEssai.oublier(serveur, uuid);
            }
            return connecter(nom, position, true);
        }

        JoueurDeTest connecter(String nom, Vec3 position, boolean vider) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(position), vider, p -> {});
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            return j;
        }

        static String nom(JoueurDeTest j) {
            return j.joueur().getGameProfile().getName();
        }

        /** Un opérateur fondé au registre par ce joueur (sans antenne ni tarif). */
        PhoneOperator fonder(JoueurDeTest fondateur) {
            String nomJoueur = nom(fondateur);
            PhoneOperators.Result fonde = operateurs.found(fondateur.uuid(), nomJoueur,
                    "Abo " + nomJoueur.substring(Math.max(0, nomJoueur.length() - 11)), EconomyClock.now());
            helper.assertTrue(fonde.founded(), "fondation : " + fonde.status());
            return fonde.operator();
        }

        /** Une antenne au registre pour cet opérateur. */
        void antenne(PhoneOperator op) {
            UUID antenne = UUID.randomUUID();
            operateurs.putAntenna(new AntennaRecord(antenne, op.id(), helper.getLevel().dimension(),
                    helper.absolutePos(new BlockPos(1, 1, 1)), EconomyClock.now(), false, 0L, 0L, 0L, null));
            antennes.add(antenne);
        }

        /** Un opérateur de {@code fondateur}, une antenne, et ce tarif en vigueur (plafond du maire à 100 hors serveur). */
        PhoneOperator operateur(JoueurDeTest fondateur, long tarif) {
            PhoneOperator op = fonder(fondateur);
            antenne(op);
            if (surLeServeur) {
                // Le tarif entre en vigueur par la clôture de la veille : rien à facturer, tout était à 0.
                helper.assertTrue(operateurs.setNextTariff(op.id(), tarif), "tarif " + tarif);
                factures.setLastDebitDay(J.minusDays(2));
                helper.assertTrue(clore(J.minusDays(1)) == 1, "clôture de la veille");
            } else {
                operateurs.setNextTariffCap(100L);
                operateurs.applyNextTariffs();
                if (tarif > 0L) {
                    helper.assertTrue(operateurs.setNextTariff(op.id(), tarif), "tarif " + tarif);
                    operateurs.applyNextTariffs();
                }
                factures.setLastDebitDay(J.minusDays(1));
            }
            helper.assertTrue(op(op).tariff() == tarif && factures.duePublic().isEmpty(),
                    "tarif de départ, aucune facture : " + op(op));
            return op(op);
        }

        PhoneOperator op(PhoneOperator op) {
            return operateurs.byId(op.id()).orElseThrow();
        }

        SimCard carte(PhoneOperator op, @Nullable JoueurDeTest titulaire) {
            return operateurs.issue(op.id(), titulaire == null ? null : titulaire.uuid(),
                    titulaire == null ? "" : nom(titulaire), RandomSource.create(), EconomyClock.now());
        }

        /** La carte glissée dans un téléphone neuf que {@code porteur} tient en main (registre du serveur). */
        void glisser(PhoneOperator op, SimCard carte, JoueurDeTest porteur) {
            ItemStack phone = new ItemStack(PhoneRegistry.PHONE.get());
            PhoneItem.store(phone, PhoneConfig.capacity());
            telephones.add(PhoneItem.ensurePhoneId(phone));
            porteur.joueur().setItemInHand(InteractionHand.MAIN_HAND, phone);
            ItemStack tenu = porteur.joueur().getItemInHand(InteractionHand.MAIN_HAND);
            porteur.joueur().getInventory().setItem(9, SimCardItem.create(carte, op.name()));
            PhoneSims.Insert r = PhoneSims.insert(porteur.joueur(), tenu, 9);
            helper.assertTrue(r == PhoneSims.Insert.DONE, "insertion : " + r);
            helper.assertTrue(PhoneSims.check(serveur, tenu) == PhoneSims.Validity.ACTIVE, "la ligne est active");
        }

        /** Les antennes de l'essai consomment : le réseau a tourné aujourd'hui. */
        void tourner() {
            for (UUID antenne : antennes) {
                operateurs.noteTick(antenne, true, helper.getLevel().getGameTime(), 46,
                        new AntennaLoad.Breakdown(40, 6, 0));
            }
        }

        /** Clôt jusqu'au jour {@code jour} compris, à minuit plus une minute. */
        int clore(LocalDate jour) {
            return DailyDebit.closeDueDays(serveur, factures, new Payroll(), minuit(jour) + MINUTE);
        }

        /** Les factures d'abonnement dont ce joueur est le débiteur, de la plus ancienne à la plus récente. */
        List<Invoice> factures(JoueurDeTest debiteur) {
            List<Invoice> out = new ArrayList<>(factures.owedBy(debiteur.uuid()));
            out.removeIf(f -> !PhoneBilling.KIND.equals(f.payeeKind()));
            out.sort((a, b) -> Long.compare(a.issuedAt(), b.issuedAt()));
            return out;
        }

        Status statut(Invoice f) {
            return factures.get(f.id()).map(Invoice::status).orElse(null);
        }

        long caisse(PhoneOperator op) {
            return CoinMath.valueOf(operateurs.till(op.id()));
        }

        long tresor() {
            return TreasuryAccount.get(serveur).total() - CoinMath.valueOf(tresorAvant);
        }

        void donner(JoueurDeTest j, int cuivres) {
            j.joueur().getInventory().add(new ItemStack(Coin.COPPER.item(), cuivres));
        }

        static long porte(JoueurDeTest j) {
            return CoinMath.valueOf(PlayerCoins.held(j.joueur()));
        }

        /** Tout ce qu'a ce joueur en ligne : sur lui, en attente, au coffre-fort. */
        long avoir(JoueurDeTest j) {
            return porte(j) + CoinMath.valueOf(HeldGoods.get(serveur).pendingCoins(j.uuid()))
                    + SafeAccounts.get(serveur).total(j.uuid());
        }

        void coffreFort(UUID joueur, long contenu) {
            int n;
            synchronized (AbonnementGameTests.class) {
                n = coffresPoses++;
            }
            SafeAccounts coffres = SafeAccounts.get(serveur);
            coffres.setSafePos(joueur, GlobalPos.of(Level.OVERWORLD, new BlockPos(2_100_000 + 16 * n, 64, 2_100_015)));
            coffres.deposit(joueur, Coin.COPPER, contenu);
        }

        @Override
        public void close() {
            if (ferme) {
                return;
            }
            ferme = true;
            OUVERTS.remove(this);
            remettre();
            for (JoueurDeTest j : joueurs) {
                if (j.connecte()) {
                    j.joueur().getInventory().clearContent();
                    j.quitter();
                }
            }
            for (Invoice f : factures.duePublic()) {
                if (comptes.contains(f.debtor())) {
                    factures.cancel(f.id(), EconomyClock.now());
                }
            }
            HeldGoods held = HeldGoods.get(serveur);
            SafeAccounts coffres = SafeAccounts.get(serveur);
            for (UUID uuid : comptes) {
                held.takePending(uuid);
                for (Coin coin : Coin.values()) {
                    coffres.withdraw(uuid, coin, coffres.count(uuid, coin));
                }
                coffres.forgetSafePos(uuid);
                if (surLeServeur) {
                    PhoneOperators.get(serveur).takeNotices(uuid);
                    OperateurDEssai.oublier(serveur, uuid);
                }
            }
            PhoneData donnees = PhoneData.get(serveur);
            telephones.forEach(donnees::erase);
            // Le trésor revient à son état d'avant l'essai.
            TreasuryAccount tresor = TreasuryAccount.get(serveur);
            for (Coin coin : Coin.values()) {
                long plus = tresor.count(coin) - tresorAvant.getOrDefault(coin, 0L);
                if (plus > 0L) {
                    tresor.remove(coin, plus);
                }
            }
        }
    }

    interface Corps {
        void run(Essai essai);
    }

    private static void essai(GameTestHelper helper, boolean surLeServeur, boolean facturesDuServeur, Corps corps) {
        try (Essai essai = new Essai(helper, surLeServeur, facturesDuServeur)) {
            corps.run(essai);
        }
        helper.succeed();
    }

    static void essai(GameTestHelper helper, Corps corps) {
        essai(helper, false, false, corps);
    }

    private static int combien(List<String> cles, String cle) {
        return Collections.frequency(cles, cle);
    }

    /** Les lignes du journal ajoutées depuis {@code avant} (le journal est plafonné : on repère son ancienne tête). */
    private static List<EconomyLedger.Entry> nouvelles(EconomyLedger journal, List<EconomyLedger.Entry> avant) {
        List<EconomyLedger.Entry> lignes = journal.entries(0);
        int ancienne = avant.isEmpty() ? -1 : lignes.indexOf(avant.get(0));
        return List.copyOf(lignes.subList(0, ancienne < 0 ? lignes.size() : ancienne));
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_t6_minuit
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void minuitPreleveEtVerseALaCaisseMoinsLaTaxe(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_min_f", POS_F);
            JoueurDeTest a = e.joueur("ab_min_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.operateurs.setNextTaxPercent(20);
            e.operateurs.applyNextTax();
            SimCard carte = e.carte(op, a);
            e.donner(a, 15);
            EconomyLedger journal = EconomyLedger.get(e.serveur);
            long payes = journal.phoneBillsPaid();
            long total = journal.phonePaidTotal();
            long taxes = journal.totalTransferred(MoneyTransfer.PHONE_TAX);
            a.messagesRecus();

            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            List<Invoice> emises = e.factures(a);
            helper.assertTrue(emises.size() == 1, "une facture : " + emises);
            Invoice facture = emises.get(0);
            helper.assertTrue(facture.status() == Status.PAID && facture.amount() == 10L
                    && facture.issuer().equals(f.uuid()), "payée, 10, au nom du fondateur : " + facture);
            PhoneBilling.Ref ref = PhoneBilling.ref(facture).orElseThrow();
            helper.assertTrue(ref.operatorId().equals(op.id()) && ref.simId().equals(carte.simId())
                    && ref.taxPercent() == 20 && ref.day().equals(J) && ref.tariff() == 10L
                    && ref.number().equals(carte.number()) && ref.operatorName().equals(op.name()), "référence : " + ref);
            helper.assertTrue(DirectDebit.describe(facture).getContents() instanceof TranslatableContents motif
                    && motif.getKey().equals(MSG + "bill"), "motif traduit chez le client");
            helper.assertTrue(Essai.porte(a) == 5L && e.caisse(op) == 8L && e.tresor() == 2L,
                    "abonné " + Essai.porte(a) + ", caisse " + e.caisse(op) + ", trésor " + e.tresor());
            TreasuryLedger.Line ligne = TreasuryAccount.get(e.serveur).ledger().page(0).get(0);
            helper.assertTrue(ligne.kind() == TreasuryLedger.Kind.PHONE_TAX && ligne.amount() == 2L
                    && a.uuid().equals(ligne.actor()), "ligne du trésor : " + ligne);
            helper.assertTrue(journal.phoneBillsPaid() == payes + 1 && journal.phonePaidTotal() == total + 10L
                    && journal.totalTransferred(MoneyTransfer.PHONE_TAX) == taxes + 2L, "registre de l'économie");
            helper.assertTrue(combien(a.messagesRecus(), DirectDebit.MESSAGE + "paid.held") == 1, "avis de prélèvement");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void leTarifFactureEstCeluiDuJourClos(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_tar_f", POS_F);
            JoueurDeTest a = e.joueur("ab_tar_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.carte(op, a);
            e.donner(a, 50);
            helper.assertTrue(e.operateurs.setNextTariff(op.id(), 30L), "30 pour demain");
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).size() == 1 && e.factures(a).get(0).amount() == 10L,
                    "le jour clos au tarif du jour : " + e.factures(a));
            helper.assertTrue(e.op(op).tariff() == 30L, "puis le tarif du lendemain entre en vigueur");
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(e.factures(a).stream().mapToLong(Invoice::amount).sum() == 40L
                    && Essai.porte(a) == 10L, "10 puis 30 : " + e.factures(a));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void laTaxeEstFigeeALEmission(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_fig_f", POS_F);
            JoueurDeTest a = e.joueur("ab_fig_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.carte(op, a);
            helper.assertTrue(e.operateurs.taxPercent() == 0, "départ à 0 %");
            e.operateurs.setNextTaxPercent(20);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            Invoice facture = e.factures(a).get(0);
            helper.assertTrue(e.statut(facture) == Status.DUE, "sans pièces : due");
            helper.assertTrue(PhoneBilling.ref(facture).orElseThrow().taxPercent() == 0
                    && e.operateurs.taxPercent() == 20, "facturé à la taxe du jour clos, puis 20 % en vigueur");
            e.donner(a, 10);
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos, réseau arrêté");
            helper.assertTrue(e.statut(facture) == Status.PAID && e.factures(a).size() == 1, "payée la nuit suivante");
            helper.assertTrue(e.tresor() == 0L && e.caisse(op) == 10L,
                    "rien au trésor pour elle : trésor " + e.tresor() + ", caisse " + e.caisse(op));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void uneCarteSuspendueAMinuitNePaiePas(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_sus_f", POS_F);
            JoueurDeTest a = e.joueur("ab_sus_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            SimCard carte = e.carte(op, a);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).size() == 1, "une facture : " + e.factures(a));
            Invoice due = e.factures(a).get(0);
            helper.assertTrue(e.statut(due) == Status.DUE, "sans pièces : due");
            helper.assertTrue(e.operateurs.setState(carte.simId(), SimCard.State.SUSPENDED), "suspendue avant minuit");
            e.donner(a, 25);
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(e.factures(a).size() == 1, "aucune facture nouvelle : " + e.factures(a));
            helper.assertTrue(e.statut(due) == Status.PAID && Essai.porte(a) == 15L && e.caisse(op) == 10L,
                    "la facture d'avant est encore présentée et payée : " + e.statut(due));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void tarifNulCarteDesactiveeOuSansReseauSansFacture(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest gratuit = e.joueur("ab_nul_g", POS_F);
            JoueurDeTest payant = e.joueur("ab_nul_p", POS_F);
            JoueurDeTest a = e.joueur("ab_nul_a", POS_A);
            JoueurDeTest b = e.joueur("ab_nul_b", POS_B);
            JoueurDeTest c = e.joueur("ab_nul_c", POS_B);
            PhoneOperator dix = e.operateur(payant, 10L);
            PhoneOperator zero = e.fonder(gratuit);
            e.antenne(zero);
            e.carte(zero, a);
            SimCard desactivee = e.carte(dix, b);
            helper.assertTrue(e.operateurs.setState(desactivee.simId(), SimCard.State.DEACTIVATED), "désactivée");
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures.duePublic().isEmpty(),
                    "ni tarif nul, ni carte désactivée : " + e.factures.duePublic());
            e.carte(dix, c);
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos, aucune antenne n'a consommé");
            helper.assertTrue(e.factures.duePublic().isEmpty(), "réseau arrêté : " + e.factures.duePublic());
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(2)) == 1, "J + 2 clos");
            helper.assertTrue(e.factures(c).size() == 1 && e.factures.duePublic().size() == 1,
                    "témoin : réseau en marche, la carte active est facturée : " + e.factures.duePublic());
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void unRefusPrevientLesDeuxPartiesUneSeuleFois(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_ref_f", POS_F);
            JoueurDeTest a = e.joueur("ab_ref_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.carte(op, a);
            EconomyLedger journal = EconomyLedger.get(e.serveur);
            List<EconomyLedger.Entry> avant = List.copyOf(journal.entries(0));
            a.messagesRecus();
            f.messagesRecus();
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).size() == 1, "une facture : " + e.factures(a));
            Invoice facture = e.factures(a).get(0);
            helper.assertTrue(e.statut(facture) == Status.DUE && e.factures.refusals(facture.id()) == 1, "refusée");
            helper.assertTrue(combien(a.messagesRecus(), DirectDebit.MESSAGE + "refused") == 1, "le débiteur");
            helper.assertTrue(combien(f.messagesRecus(), MSG + "founder_unpaid") == 1, "le fondateur");
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(e.factures.refusals(facture.id()) == 2, "second refus compté");
            helper.assertTrue(a.messagesRecus().isEmpty() && f.messagesRecus().isEmpty(), "aucun second avis");
            long refus = nouvelles(journal, avant).stream()
                    .filter(l -> l.kind().equals(EconomyLedger.KIND_DEBIT_REFUSED)).count();
            helper.assertTrue(refus == 1, "une seule ligne debit.refused : " + refus);
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void rattrapageUneFactureParJourAuPlus(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_rat_f", POS_F);
            JoueurDeTest a = e.joueur("ab_rat_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.carte(op, a);
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(2)) == 3, "trois jours manqués clos");
            helper.assertTrue(e.factures(a).size() == 1
                    && PhoneBilling.ref(e.factures(a).get(0)).orElseThrow().day().equals(J),
                    "seul le jour où le réseau a tourné : " + e.factures(a));
            helper.assertTrue(e.clore(J.plusDays(2)) == 0 && e.factures(a).size() == 1, "même instant : rien");
            e.tourner();
            helper.assertTrue(e.clore(J.minusDays(2)) == 0 && e.factures(a).size() == 1, "horloge qui recule : rien");
            // /eco salary resetday : les jours déjà émis sont présentés de nouveau, jamais refacturés.
            DailyDebit.rewindTo(e.factures, J);
            helper.assertTrue(e.clore(J.plusDays(2)) == 3 && e.factures(a).size() == 1,
                    "après remise à l'heure : présentation seule : " + e.factures(a));
            helper.assertTrue(e.clore(J.plusDays(3)) == 1 && e.factures(a).size() == 2,
                    "témoin : le jour suivant est facturé : " + e.factures(a));
            helper.assertTrue(e.factures(a).stream().map(x -> PhoneBilling.ref(x).orElseThrow().day())
                    .collect(Collectors.toSet()).equals(Set.of(J, J.plusDays(3))),
                    "jamais deux factures du même jour : " + e.factures(a));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_MINUIT)
    public static void caissePleineRendLeMontantEtLaFactureResteDue(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_ple_f", POS_F);
            JoueurDeTest a = e.joueur("ab_ple_a", POS_A);
            JoueurDeTest b = e.joueur("ab_ple_b", POS_B);
            PhoneOperator op = e.operateur(f, 10L);
            e.operateurs.setNextTaxPercent(20);
            e.operateurs.applyNextTax();
            e.carte(op, a);
            e.carte(op, b);
            e.donner(a, 20);
            e.donner(b, 20);
            // La caisse pleine en cuivres : les 8 à verser n'entrent pas.
            long remplissage = e.operateurs.tillRoom(op.id(), Coin.COPPER);
            e.operateurs.deposit(op.id(), Coin.COPPER, remplissage);
            long caisse = e.caisse(op);
            EconomyLedger journal = EconomyLedger.get(e.serveur);
            long publics = journal.totalTransferred(MoneyTransfer.PUBLIC_BILL);
            long payes = journal.phoneBillsPaid();
            f.messagesRecus();
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            List<Invoice> dues = e.factures.duePublic();
            helper.assertTrue(dues.size() == 2, "les deux factures restent dues : " + dues);
            helper.assertTrue(e.avoir(a) == 20L && e.avoir(b) == 20L, "abonnés rendus : " + e.avoir(a) + " / "
                    + e.avoir(b));
            helper.assertTrue(e.caisse(op) == caisse && e.tresor() == 0L, "caisse et trésor inchangés : "
                    + (e.caisse(op) - caisse) + " / " + e.tresor());
            helper.assertTrue(journal.totalTransferred(MoneyTransfer.PUBLIC_BILL) == publics
                    && journal.phoneBillsPaid() == payes, "rien noté au registre");
            helper.assertTrue(combien(f.messagesRecus(), MSG + "till_full") == 1,
                    "un seul avis au fondateur pour les deux factures");
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(combien(f.messagesRecus(), MSG + "till_full") == 1, "un avis à la nuit suivante");

            // Caisse vidée, trésor plein en cuivres : la taxe (2) n'entre pas.
            helper.assertTrue(e.operateurs.withdraw(op.id(), Coin.COPPER, remplissage), "caisse vidée");
            TreasuryAccount tresor = TreasuryAccount.get(e.serveur);
            tresor.add(Coin.COPPER, tresor.room(Coin.COPPER));
            long plein = tresor.total();
            helper.assertTrue(e.clore(J.plusDays(2)) == 1, "J + 2 clos");
            helper.assertTrue(e.factures.duePublic().size() == 2 && e.caisse(op) == 0L && tresor.total() == plein
                    && e.avoir(a) == 20L && e.avoir(b) == 20L, "trésor plein : rien ne bouge, total conservé");

            // L'opérateur supprimé entre l'émission et le prélèvement : annulées, aucune pièce ne bouge.
            helper.assertTrue(e.operateurs.remove(op.id()), "opérateur retiré");
            helper.assertTrue(e.clore(J.plusDays(3)) == 1, "J + 3 clos");
            helper.assertTrue(dues.stream().allMatch(x -> e.statut(x) == Status.CANCELLED) && tresor.total() == plein
                    && e.avoir(a) == 20L && e.avoir(b) == 20L, "annulées, rien ne bouge");
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_t6_regime
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void uneSimSansNomNEstJamaisFacturee(GameTestHelper helper) {
        essai(helper, true, false, e -> {
            JoueurDeTest f = e.joueur("ab_ano_f", POS_F);
            JoueurDeTest b = e.joueur("ab_ano_b", POS_B);
            PhoneOperator op = e.operateur(f, 10L);
            e.glisser(op, e.carte(op, null), b);
            e.donner(b, 40);
            long caisse = e.caisse(op);
            for (int i = 0; i < 3; i++) {
                e.tourner();
                helper.assertTrue(e.clore(J.plusDays(i)) == 1, "nuit " + i);
            }
            helper.assertTrue(e.factures.duePublic().isEmpty() && e.factures(b).isEmpty() && e.factures(f).isEmpty(),
                    "aucune facture : " + e.factures.duePublic() + e.factures(b) + e.factures(f));
            helper.assertTrue(Essai.porte(b) == 40L && e.caisse(op) == caisse, "rien n'a bougé");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void lesCartesDuFondateurSontGratuites(GameTestHelper helper) {
        essai(helper, true, false, e -> {
            JoueurDeTest f = e.joueur("ab_fon_f", POS_F);
            JoueurDeTest a = e.joueur("ab_fon_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            e.glisser(op, e.carte(op, f), f);
            e.carte(op, a);
            e.donner(f, 40);
            e.donner(a, 40);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(f).isEmpty() && Essai.porte(f) == 40L, "carte du fondateur : gratuite");
            helper.assertTrue(e.factures(a).size() == 1 && Essai.porte(a) == 30L, "témoin : l'abonné, la même nuit");
            // La mairie confie l'opérateur à l'abonné : le régime se relit à la clôture suivante, sur les mêmes cartes.
            helper.assertTrue(e.operateurs.setFounder(op.id(), a.uuid(), Essai.nom(a)), "fondateur changé");
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(e.factures(a).size() == 1 && e.factures(f).size() == 1,
                    "le nouveau fondateur ne paie plus, l'ancien paie : " + e.factures(a) + e.factures(f));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void unFondateurPaieLaCarteDUnAutreOperateur(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest a = e.joueur("ab_aut_a", POS_A);
            JoueurDeTest b = e.joueur("ab_aut_b", POS_B);
            e.operateur(a, 7L);
            PhoneOperator deB = e.operateur(b, 10L);
            e.carte(deB, a);
            e.donner(a, 40);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).size() == 1 && e.factures(a).get(0).issuer().equals(b.uuid())
                    && e.factures(a).get(0).amount() == 10L, "facturé par l'opérateur de la carte : " + e.factures(a));
            helper.assertTrue(Essai.porte(a) == 30L && e.caisse(deB) == 10L, "versé à sa caisse");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void unAbonneAbsentPaieSurSonAttenteEtSonCoffre(GameTestHelper helper) {
        // Registre de factures du serveur : c'est lui que lit la connexion. Émission et présentation directes, sans
        // toucher au dernier jour clos du serveur.
        essai(helper, false, true, e -> {
            JoueurDeTest f = e.joueur("ab_abs_f", POS_F);
            JoueurDeTest a = e.joueur("ab_abs_a", POS_A);
            String nomA = Essai.nom(a);
            LocalDate dernier = e.factures.lastDebitDay();
            PhoneOperator op = e.fonder(f);
            e.antenne(op);
            helper.assertTrue(e.operateurs.setNextTariff(op.id(), 10L), "tarif 10");
            e.operateurs.applyNextTariffs();
            e.carte(op, a);
            EnumMap<Coin, Long> attente = new EnumMap<>(Coin.class);
            attente.put(Coin.COPPER, 4L);
            HeldGoods.get(e.serveur).addCoins(a.uuid(), attente);
            // Ni l'attente (4) ni le coffre-fort (8) ne suffisent seuls : l'une puis l'autre.
            e.coffreFort(a.uuid(), 8L);
            a.quitter();
            e.tourner();
            List<Invoice> emises = e.facturation.issueDay(e.serveur, J, EconomyClock.now());
            helper.assertTrue(emises.size() == 1, "une facture : " + emises);
            DirectDebit.Outcome issue = DirectDebit.present(e.serveur, e.factures, emises.get(0), EconomyClock.now());
            helper.assertTrue(issue == DirectDebit.Outcome.PAID_MIXED, "attente puis coffre-fort : " + issue);
            helper.assertTrue(HeldGoods.get(e.serveur).pendingCoins(a.uuid()).isEmpty()
                    && SafeAccounts.get(e.serveur).total(a.uuid()) == 2L && e.caisse(op) == 10L,
                    "4 de l'attente, 6 du coffre-fort");
            helper.assertTrue(Objects.equals(dernier, e.factures.lastDebitDay()),
                    "le dernier jour clos du serveur n'a pas bougé");
            JoueurDeTest revenu = e.connecter(nomA, POS_A, false);
            helper.assertTrue(combien(revenu.messagesALaConnexion(), DirectDebit.MESSAGE + "paid.mixed") == 1,
                    "l'avis « prélevée » à son retour : " + revenu.messagesALaConnexion());
            revenu.quitter();
            JoueurDeTest encore = e.connecter(nomA, POS_A, false);
            helper.assertTrue(combien(encore.messagesALaConnexion(), DirectDebit.MESSAGE + "paid.mixed") == 0,
                    "une seule fois");
        });
    }

    /**
     * Un impayé refusé à minuit (rien sur lui à ce moment) est représenté dès que ses pièces le couvrent, à sa
     * connexion : il n'attend pas le minuit suivant, et un impayé qu'il ne couvre toujours pas ne compte aucun refus de
     * plus.
     */
    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void unImpayeEstRepresenteALaConnexionQuandLePorteMonnaieLeCouvre(GameTestHelper helper) {
        essai(helper, false, true, e -> {
            JoueurDeTest f = e.joueur("ab_ret_f", POS_F);
            JoueurDeTest a = e.joueur("ab_ret_a", POS_A);
            PhoneOperator op = e.fonder(f);
            e.antenne(op);
            helper.assertTrue(e.operateurs.setNextTariff(op.id(), 10L), "tarif 10");
            e.operateurs.applyNextTariffs();
            e.carte(op, a);
            e.tourner();
            List<Invoice> emises = e.facturation.issueDay(e.serveur, J, EconomyClock.now());
            helper.assertTrue(emises.size() == 1, "une facture : " + emises);
            Invoice facture = emises.get(0);
            DirectDebit.Outcome refus = DirectDebit.present(e.serveur, e.factures, facture, EconomyClock.now());
            helper.assertTrue(refus == DirectDebit.Outcome.REFUSED && e.factures.refusals(facture.id()) == 1,
                    "refusée à minuit : " + refus);
            helper.assertTrue(DirectDebit.retryDue(a.joueur(), e.factures, EconomyClock.now()) == 0
                    && e.factures.refusals(facture.id()) == 1, "toujours rien : aucun refus de plus");
            e.donner(a, 15);
            a.messagesRecus();
            helper.assertTrue(DirectDebit.retryDue(a.joueur(), e.factures, EconomyClock.now()) == 1,
                    "payée à la connexion");
            helper.assertTrue(e.statut(facture) == Status.PAID && Essai.porte(a) == 5L && e.caisse(op) == 10L,
                    "abonné " + Essai.porte(a) + ", caisse " + e.caisse(op));
            helper.assertTrue(combien(a.messagesRecus(), DirectDebit.MESSAGE + "paid.held") == 1, "avis de prélèvement");
        });
    }

    /**
     * Une carte suspendue pour impayé se réactive quand son titulaire règle l'impayé par le téléphone (paiement
     * tout ou rien avec les pièces portées) ; sans assez de pièces rien ne change.
     */
    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void payerSonImpayeReactiveLaCarteSuspendue(GameTestHelper helper) {
        essai(helper, false, true, e -> {
            JoueurDeTest f = e.joueur("ab_pay_f", POS_F);
            JoueurDeTest a = e.joueur("ab_pay_a", POS_A);
            PhoneOperator op = e.fonder(f);
            e.antenne(op);
            helper.assertTrue(e.operateurs.setNextTariff(op.id(), 10L), "tarif 10");
            e.operateurs.applyNextTariffs();
            SimCard carte = e.carte(op, a);
            e.tourner();
            List<Invoice> emises = e.facturation.issueDay(e.serveur, J, EconomyClock.now());
            helper.assertTrue(emises.size() == 1, "une facture : " + emises);
            Invoice facture = emises.get(0);
            helper.assertTrue(DirectDebit.present(e.serveur, e.factures, facture, EconomyClock.now())
                    == DirectDebit.Outcome.REFUSED, "refusée à minuit");
            helper.assertTrue(e.operateurs.setState(carte.simId(), SimCard.State.SUSPENDED), "suspendue");
            helper.assertTrue(e.facturation.unpaid(e.serveur, carte) == 10L, "10 dus");

            helper.assertTrue(e.facturation.payUnpaid(a.joueur(), carte) == PhoneBilling.PayOutcome.CANNOT_PAY,
                    "rien sur lui");
            helper.assertTrue(e.operateurs.card(carte.simId()).orElseThrow().state() == SimCard.State.SUSPENDED
                    && e.statut(facture) == Status.DUE, "rien n'a changé");

            e.donner(a, 15);
            a.messagesRecus();
            helper.assertTrue(e.facturation.payUnpaid(a.joueur(), carte) == PhoneBilling.PayOutcome.PAID, "payé");
            helper.assertTrue(e.statut(facture) == Status.PAID && Essai.porte(a) == 5L && e.caisse(op) == 10L,
                    "abonné " + Essai.porte(a) + ", caisse " + e.caisse(op));
            helper.assertTrue(e.operateurs.card(carte.simId()).orElseThrow().state() == SimCard.State.ACTIVE,
                    "carte réactivée");
            helper.assertTrue(e.facturation.payUnpaid(a.joueur(), carte) == PhoneBilling.PayOutcome.NOTHING_DUE,
                    "plus rien à payer");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_REGIME)
    public static void leFondateurAbsentApprendLeRefusASaConnexion(GameTestHelper helper) {
        essai(helper, true, false, e -> {
            JoueurDeTest f = e.joueur("ab_loi_f", POS_F);
            JoueurDeTest a = e.joueur("ab_loi_a", POS_A);
            String nomF = Essai.nom(f);
            PhoneOperator op = e.operateur(f, 10L);
            e.carte(op, a);
            f.quitter();
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).size() == 1 && e.statut(e.factures(a).get(0)) == Status.DUE, "refusée");
            JoueurDeTest revenu = e.connecter(nomF, POS_F, true);
            helper.assertTrue(combien(revenu.messagesALaConnexion(), MSG + "founder_unpaid") == 1,
                    "le fondateur l'apprend à sa connexion : " + revenu.messagesALaConnexion());
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_t6_impayes
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT_IMPAYES)
    public static void changerDeFondateurBasculeLesCartesGratuites(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest a = e.joueur("ab_own_a", POS_A);
            JoueurDeTest b = e.joueur("ab_own_b", POS_B);
            PhoneOperator op = e.operateur(a, 10L);
            e.operateurs.setNextTaxPercent(20);
            e.operateurs.applyNextTax();
            e.carte(op, a);
            SimCard deB = e.carte(op, b);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.factures(a).isEmpty() && e.factures(b).size() == 1, "seul l'abonné est facturé");
            Invoice due = e.factures(b).get(0);
            helper.assertTrue(e.statut(due) == Status.DUE, "sans pièces : due");
            // Un témoin au registre du serveur : un geste qui annulerait là serait vu aussi.
            InvoiceRegistry serveur = InvoiceRegistry.get(e.serveur);
            Invoice temoin = serveur.issuePublic(PhoneBilling.KIND, due.payeeRef(), a.uuid(), Essai.nom(a), b.uuid(),
                    Essai.nom(b), 10L, "témoin", EconomyClock.now());
            try {
                helper.assertTrue(OperatorCommands.setOwner(e.serveur.createCommandSourceStack(), e.operateurs,
                        op.name(), Essai.nom(b)) == OperatorCommands.Result.DONE, "la mairie confie l'opérateur à B");
                helper.assertTrue(e.statut(due) == Status.DUE && e.factures(b).size() == 1 && e.factures(a).isEmpty(),
                        "au changement : ni émission, ni annulation : " + e.factures(a) + e.factures(b));
                helper.assertTrue(serveur.get(temoin.id()).orElseThrow().status() == Status.DUE,
                        "au changement : rien d'annulé au registre du serveur non plus");
            } finally {
                serveur.cancel(temoin.id(), EconomyClock.now());
            }
            e.donner(a, 10);
            e.donner(b, 10);
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            helper.assertTrue(e.factures(b).size() == 1 && e.statut(due) == Status.PAID,
                    "plus de facture pour B ; l'ancienne, présentée, est payée : " + e.factures(b));
            helper.assertTrue(e.factures(a).size() == 1 && e.factures(a).get(0).status() == Status.PAID,
                    "la carte de l'ancien fondateur est facturée : " + e.factures(a));
            helper.assertTrue(Essai.porte(a) == 0L && Essai.porte(b) == 0L && e.caisse(op) == 16L && e.tresor() == 4L,
                    "vers la caisse moins la taxe : caisse " + e.caisse(op) + ", trésor " + e.tresor());
            helper.assertTrue(e.facturation.unpaid(e.serveur, deB) == 0L, "plus d'impayé");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_IMPAYES)
    public static void lesImpayesSontParCarte(GameTestHelper helper) {
        essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_car_f", POS_F);
            JoueurDeTest g = e.joueur("ab_car_g", POS_F);
            JoueurDeTest a = e.joueur("ab_car_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            PhoneOperator autre = e.operateur(g, 7L);
            SimCard une = e.carte(op, a);
            SimCard deux = e.carte(op, a);
            SimCard ailleurs = e.carte(autre, a);
            // 17 cuivres : une carte de l'opérateur et celle de l'autre, ou les deux cartes à 10 moins une.
            e.donner(a, 10);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            List<Invoice> payees = e.factures(a).stream().filter(x -> x.status() == Status.PAID).toList();
            helper.assertTrue(e.factures(a).size() == 3 && payees.size() == 1, "une seule payée : " + e.factures(a));
            PhoneBilling.Ref payee = PhoneBilling.ref(payees.get(0)).orElseThrow();
            java.util.Map<UUID, Long> attendu = new java.util.HashMap<>();
            java.util.Map<UUID, Long> ailleursAttendu = new java.util.HashMap<>();
            for (Invoice due : e.factures(a)) {
                PhoneBilling.Ref r = PhoneBilling.ref(due).orElseThrow();
                if (due.status() == Status.DUE) {
                    (r.operatorId().equals(op.id()) ? attendu : ailleursAttendu).put(r.simId(), due.amount());
                }
            }
            helper.assertTrue(!attendu.containsKey(payee.simId()) && !attendu.isEmpty(), "attendu : " + attendu);
            helper.assertTrue(e.facturation.unpaidByCard(e.serveur, op.id()).equals(attendu),
                    "par carte : " + e.facturation.unpaidByCard(e.serveur, op.id()) + " / " + attendu);
            helper.assertTrue(e.facturation.unpaidByCard(e.serveur, autre.id()).equals(ailleursAttendu),
                    "l'autre opérateur à part : " + ailleursAttendu);
            for (SimCard carte : List.of(une, deux)) {
                helper.assertTrue(e.facturation.unpaid(e.serveur, carte) == attendu.getOrDefault(carte.simId(), 0L),
                        "montant de la carte " + carte.number());
            }
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos, sans pièces");
            for (SimCard carte : List.of(une, deux)) {
                helper.assertTrue(e.facturation.unpaid(e.serveur, carte) == attendu.getOrDefault(carte.simId(), 0L) + 10L,
                        "une nuit de plus sur la carte " + carte.number() + " : "
                                + e.facturation.unpaid(e.serveur, carte));
            }
            helper.assertTrue(e.facturation.unpaid(e.serveur, ailleurs)
                    == ailleursAttendu.getOrDefault(ailleurs.simId(), 0L) + 7L, "celle de l'autre opérateur");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_IMPAYES)
    public static void remplacerLaCarteGardeSesImpayes(GameTestHelper helper) {
        essai(helper, true, false, e -> {
            JoueurDeTest f = e.joueur("ab_rem_f", POS_F);
            JoueurDeTest a = e.joueur("ab_rem_a", POS_A);
            PhoneOperator op = e.operateur(f, 10L);
            SimCard carte = e.carte(op, a);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            helper.assertTrue(e.facturation.unpaid(e.serveur, carte) == 10L, "impayé de la carte");
            helper.assertTrue(PhoneSims.replaceCard(f.joueur(), carte.simId()).isPresent(), "carte remplacée");
            SimCard neuve = e.operateurs.card(carte.simId()).orElseThrow();
            helper.assertTrue(e.facturation.unpaid(e.serveur, neuve) == 10L
                    && e.facturation.unpaidByCard(e.serveur, op.id()).equals(java.util.Map.of(carte.simId(), 10L)),
                    "l'impayé suit la ligne : " + e.facturation.unpaidByCard(e.serveur, op.id()));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_IMPAYES)
    public static void supprimerLOperateurAnnuleSesFacturesDues(GameTestHelper helper) {
        // Registre de factures du serveur : c'est celui de la commande. Émission directe, sans présentation.
        essai(helper, false, true, e -> {
            JoueurDeTest f = e.joueur("ab_sup_f", POS_F);
            JoueurDeTest g = e.joueur("ab_sup_g", POS_F);
            JoueurDeTest a = e.joueur("ab_sup_a", POS_A);
            PhoneOperator op = e.fonder(f);
            PhoneOperator autre = e.fonder(g);
            for (PhoneOperator o : List.of(op, autre)) {
                e.antenne(o);
                helper.assertTrue(e.operateurs.setNextTariff(o.id(), 10L), "tarif 10");
            }
            e.operateurs.applyNextTariffs();
            SimCard carte = e.carte(op, a);
            e.carte(autre, a);
            e.tourner();
            e.facturation.issueDay(e.serveur, J, EconomyClock.now());
            e.facturation.issueDay(e.serveur, J.plusDays(1), EconomyClock.now());
            List<Invoice> siennes = e.factures(a).stream().filter(x -> x.status() == Status.DUE
                    && PhoneBilling.ref(x).orElseThrow().operatorId().equals(op.id())).toList();
            helper.assertTrue(siennes.size() == 2, "deux factures dues : " + e.factures(a));
            e.donner(a, 25);
            e.operateurs.deposit(op.id(), Coin.COPPER, 5L);
            long tresor = e.tresor();
            a.messagesRecus();
            CommandSourceStack console = e.serveur.createCommandSourceStack();
            helper.assertTrue(OperatorCommands.requestRemove(console, e.operateurs, op.name(), "faillite",
                    EconomyClock.now()) == OperatorCommands.Result.REQUESTED, "demande");
            helper.assertTrue(OperatorCommands.confirmRemove(console, e.operateurs, op.name(), EconomyClock.now())
                    == OperatorCommands.Result.DONE, "supprimé");
            helper.assertTrue(siennes.stream().allMatch(x -> e.statut(x) == Status.CANCELLED),
                    "annulées : " + e.factures(a));
            helper.assertTrue(e.factures(a).stream().filter(x -> x.status() == Status.DUE).count() == 2
                    && e.facturation.unpaidByCard(e.serveur, autre.id()).size() == 1,
                    "celles de l'autre opérateur restent dues : " + e.factures(a));
            List<Component> avis = a.composantsRecus().stream()
                    .filter(c -> cle(c, MSG + "removed_holder_bills")).toList();
            helper.assertTrue(avis.size() == 1 && String.valueOf(((TranslatableContents) avis.get(0).getContents())
                    .getArgs()[2]).equals("2"), "le débiteur apprend le nombre : " + avis);
            helper.assertTrue(Essai.porte(a) == 25L && e.avoir(f) == 5L && e.tresor() == tresor
                    && e.operateurs.card(carte.simId()).orElseThrow().state() == SimCard.State.DEACTIVATED,
                    "aucune pièce bougée hors la caisse, rendue au fondateur : " + Essai.porte(a) + " / " + e.avoir(f));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_IMPAYES)
    public static void leFondateurRetrouveSesImpayesALaConnexion(GameTestHelper helper) {
        essai(helper, true, false, e -> {
            JoueurDeTest f = e.joueur("ab_rap_f", POS_F);
            JoueurDeTest a = e.joueur("ab_rap_a", POS_A);
            JoueurDeTest b = e.joueur("ab_rap_b", POS_B);
            String nomF = Essai.nom(f);
            PhoneOperator op = e.operateur(f, 10L);
            // Plus de factures par nuit que la file des avis d'un absent n'en garde : un avis par facture chasserait les
            // autres.
            for (int i = 0; i < PhoneOperators.MAX_NOTICES; i++) {
                e.carte(op, a);
            }
            e.carte(op, b);
            f.quitter();
            e.operateurs.addNotice(f.uuid(), Component.translatable(MSG + "owner_new", op.name(), "témoin"));
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            e.tourner();
            helper.assertTrue(e.clore(J.plusDays(1)) == 1, "J + 1 clos");
            int dues = 2 * (PhoneOperators.MAX_NOTICES + 1);
            helper.assertTrue(e.factures.duePublic().size() == dues, "refus : " + e.factures.duePublic().size());
            JoueurDeTest revenu = e.connecter(nomF, POS_F, true);
            List<Component> recus = revenu.composantsALaConnexion();
            helper.assertTrue(recus.stream().filter(c -> cle(c, MSG + "founder_unpaid")).count() == 1,
                    "un seul avis de refus gardé pour l'absent : " + recus);
            helper.assertTrue(recus.stream().filter(c -> cle(c, MSG + "owner_new")).count() == 1,
                    "l'avis plus ancien n'est pas chassé de la file : " + recus);
            List<Component> rappel = recus.stream().filter(c -> cle(c, MSG + "founder_unpaid_summary")).toList();
            helper.assertTrue(rappel.size() == 1, "une ligne de rappel : " + recus);
            Object[] args = ((TranslatableContents) rappel.get(0).getContents()).getArgs();
            helper.assertTrue(String.valueOf(args[0]).equals(op.name()) && String.valueOf(args[1]).equals(String.valueOf(dues))
                    && args[2] instanceof Component total && total.getString().equals(CoinMath.format(10L * dues).getString()),
                    "opérateur, nombre, total : " + rappel.get(0));
            revenu.quitter();
            for (Invoice due : e.factures.duePublic()) {
                e.factures.cancel(due.id(), EconomyClock.now());
            }
            JoueurDeTest encore = e.connecter(nomF, POS_F, true);
            helper.assertTrue(combien(encore.messagesALaConnexion(), MSG + "founder_unpaid_summary") == 0,
                    "plus d'impayé : plus de rappel");
        });
    }

    private static boolean cle(Component c, String cle) {
        return c.getContents() instanceof TranslatableContents t && t.getKey().equals(cle);
    }
}
