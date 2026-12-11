package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DirectDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceItem;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Status;
import dev.oneforallsurvival.economy.invoice.InvoiceService;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.FineService;
import dev.oneforallsurvival.police.FineService.Outcome;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.townhall.TownFines;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les contraventions (lot P2, tâche 4) : un policier verbalise, l'amende est prélevée aussitôt au profit du trésor, sinon
 * elle reste due et repasse ; elle ne se paie qu'une fois, ou se note payée à la main ; un masqué n'est pas verbalisé.
 * Le trésor est partagé : chaque essai tient dans un seul tic et compare son solde avant et après.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ContraventionGameTests {

    private static final String LOT = "police_amende";
    private static final String LOT_2 = "police_amende_2";
    private static final String LOT_BAREME = "police_amende_bareme";

    /** Des coffres-forts notés à des endroits distincts, loin de ceux des autres essais. */
    private static int coffresPoses;

    private ContraventionGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_2)
    public static void apres2(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_BAREME)
    public static void apresBareme(ServerLevel level) {
        TownFines.get(level.getServer()).resetForTests();
        SoinsGameTests.apres(level);
    }

    private interface Corps {
        void run(SoinsGameTests.Scene s, JoueurDeTest police, JoueurDeTest suspect);
    }

    /** Un policier et un citoyen à deux blocs ; les amendes dues et les comptes sont rendus à la fin. */
    private static void essai(GameTestHelper helper, Corps corps) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest police = s.joueur("co_pol", RoleBook.POLICE_ROLE_ID, new Vec3(1.5, 1, 2.5));
        JoueurDeTest suspect = s.joueur("co_cit", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
        police.joueur().getInventory().clearContent();
        suspect.joueur().getInventory().clearContent();
        MinecraftServer serveur = helper.getLevel().getServer();
        try {
            corps.run(s, police, suspect);
        } finally {
            UUID u = suspect.uuid();
            for (Invoice i : amendes(serveur, u)) {
                InvoiceRegistry.get(serveur).cancel(i.id(), System.currentTimeMillis());
            }
            HeldGoods.get(serveur).takePending(u);
            SafeAccounts coffres = SafeAccounts.get(serveur);
            for (Coin coin : Coin.values()) {
                coffres.withdraw(u, coin, coffres.count(u, coin));
            }
            coffres.forgetSafePos(u);
            suspect.joueur().getInventory().clearContent();
            s.ranger();
        }
        helper.succeed();
    }

    private static List<Invoice> amendes(MinecraftServer serveur, UUID debiteur) {
        return InvoiceRegistry.get(serveur).owedBy(debiteur).stream().filter(i -> "fine".equals(i.payeeKind())).toList();
    }

    private static Invoice derniere(GameTestHelper helper, JoueurDeTest j) {
        List<Invoice> all = amendes(helper.getLevel().getServer(), j.uuid());
        helper.assertTrue(!all.isEmpty(), "aucune amende au registre");
        return all.get(all.size() - 1);
    }

    private static Status statut(GameTestHelper helper, Invoice f) {
        return InvoiceRegistry.get(helper.getLevel().getServer()).get(f.id()).map(Invoice::status).orElse(null);
    }

    private static long tresor(GameTestHelper helper) {
        return TreasuryAccount.get(helper.getLevel().getServer()).total();
    }

    private static List<PoliceAction> casier(GameTestHelper helper, UUID u) {
        return CriminalRecords.get(helper.getLevel().getServer()).lines(u).stream().map(CriminalRecords.Line::action)
                .toList();
    }

    /** Des pièces d'or (100 cuivres chacune) dans la première case. */
    private static void poches(JoueurDeTest j, int or) {
        j.joueur().getInventory().setItem(0, new ItemStack(Coin.GOLD.item(), or));
    }

    private static void coffre(GameTestHelper helper, UUID u, long or) {
        SafeAccounts comptes = SafeAccounts.get(helper.getLevel().getServer());
        int n = coffresPoses++;
        comptes.setSafePos(u, GlobalPos.of(Level.OVERWORLD, new BlockPos(1_200_000 + 16 * n, 64, 1_000_015)));
        comptes.deposit(u, Coin.GOLD, or);
    }

    private static long porte(JoueurDeTest j) {
        return CoinMath.valueOf(PlayerCoins.held(j.joueur()));
    }

    private static Outcome libre(JoueurDeTest police, JoueurDeTest suspect, String motif, long montant) {
        FineService.resetCooldown(police.uuid());
        return FineService.issue(police.joueur(), suspect.joueur(), "", motif, montant);
    }

    /** La case de l'inventaire de {@code j} qui porte la facture, ou -1. */
    private static int caseDe(JoueurDeTest j, UUID id) {
        for (int i = 0; i < j.joueur().getInventory().getContainerSize(); i++) {
            if (InvoiceItem.idOf(j.joueur().getInventory().getItem(i)).map(id::equals).orElse(false)) {
                return i;
            }
        }
        return -1;
    }

    @GameTest(template = "test/plancher", batch = LOT_BAREME)
    public static void leMontantDUnMotifVientDuBareme(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            TownFines bareme = TownFines.get(serveur);
            bareme.resetForTests();
            helper.assertTrue(bareme.amount("vol").orElse(-1L) == 500L, "barème de départ : vol à 500");
            Outcome r = FineService.issue(police.joueur(), suspect.joueur(), "vol", "Cadeau", 7L);
            helper.assertTrue(r == Outcome.DONE, "verbalisé : " + r);
            Invoice f = derniere(helper, suspect);
            helper.assertTrue(f.amount() == 500L && f.reason().equals("Contravention : Vol"),
                    "le montant et le libellé sont ceux du barème : " + f.amount() + " " + f.reason());
            helper.assertTrue(f.issuerName().equals("Trésor de la ville"), "créancier : " + f.issuerName());

            helper.assertTrue(bareme.setNext("vol", 800L), "nouveau montant pour demain");
            FineService.resetCooldown(police.uuid());
            FineService.issue(police.joueur(), suspect.joueur(), "vol", "", 0L);
            helper.assertTrue(derniere(helper, suspect).amount() == 500L, "l'ancien montant vaut jusqu'à minuit : "
                    + derniere(helper, suspect).amount());
            bareme.applyNext();
            FineService.resetCooldown(police.uuid());
            FineService.issue(police.joueur(), suspect.joueur(), "vol", "", 0L);
            helper.assertTrue(derniere(helper, suspect).amount() == 800L,
                    "le nouveau après minuit : " + derniere(helper, suspect).amount());

            FineService.resetCooldown(police.uuid());
            r = FineService.issue(police.joueur(), suspect.joueur(), "inconnu", "Texte", 10L);
            helper.assertTrue(r == Outcome.BAD_MOTIF && amendes(serveur, suspect.uuid()).size() == 3,
                    "motif absent du barème : " + r);
            bareme.resetForTests();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMotifLibreEstBorne(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            Outcome zero = libre(police, suspect, "Tags", 0L);
            Outcome trop = libre(police, suspect, "Tags", 1001L);
            Outcome vide = libre(police, suspect, " § ", 10L);
            helper.assertTrue(zero == Outcome.BAD_AMOUNT && trop == Outcome.BAD_AMOUNT && vide == Outcome.BAD_MOTIF,
                    "0, 1001 et motif vide : " + zero + " " + trop + " " + vide);
            helper.assertTrue(amendes(serveur, suspect.uuid()).isEmpty(), "aucune amende");
            Outcome r = libre(police, suspect, "§cTags sur la mairie", 1000L);
            helper.assertTrue(r == Outcome.DONE, "1000 accepté : " + r);
            helper.assertTrue(derniere(helper, suspect).reason().equals("Contravention : cTags sur la mairie"),
                    "§ nettoyé : " + derniere(helper, suspect).reason());
            r = FineService.issue(police.joueur(), suspect.joueur(), "", "Tags", 10L);
            helper.assertTrue(r == Outcome.TOO_SOON && amendes(serveur, suspect.uuid()).size() == 1,
                    "dix secondes entre deux : " + r);
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAmendeEstPreleveeAussitotAuProfitDuTresor(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            UUID u = suspect.uuid();
            poches(suspect, 3);
            long avant = tresor(helper);
            police.messagesRecus();
            helper.assertTrue(libre(police, suspect, "Tags", 200L) == Outcome.DONE, "verbalisé");
            Invoice f = derniere(helper, suspect);
            helper.assertTrue(statut(helper, f) == Status.PAID, "payée aussitôt : " + statut(helper, f));
            helper.assertTrue(porte(suspect) == 100L, "prise dans les poches : " + porte(suspect));
            helper.assertTrue(tresor(helper) == avant + 200L, "au trésor : " + (tresor(helper) - avant));
            TreasuryLedger.Line ligne = TreasuryAccount.get(helper.getLevel().getServer()).ledger().page(0).get(0);
            helper.assertTrue(ligne.kind() == TreasuryLedger.Kind.FINE && ligne.amount() == 200L, "ligne : " + ligne);
            helper.assertTrue(casier(helper, u).equals(List.of(PoliceAction.FINE, PoliceAction.FINE_PAID)),
                    "casier : " + casier(helper, u));
            var lignes = CriminalRecords.get(helper.getLevel().getServer()).lines(u);
            helper.assertTrue(lignes.get(0).text().endsWith("impayée") && lignes.get(1).text().endsWith(", payée"),
                    "impayée puis payée : " + lignes.get(0).text() + " / " + lignes.get(1).text());
            helper.assertTrue(police.messagesRecus().contains("message.oneforallsurvival.fine.paid_officer"),
                    "le policier voit « payée »");

            // Poches insuffisantes : le coffre-fort, même sans bloc chargé.
            coffre(helper, u, 5);
            helper.assertTrue(libre(police, suspect, "Tags", 400L) == Outcome.DONE, "seconde");
            helper.assertTrue(statut(helper, derniere(helper, suspect)) == Status.PAID, "payée du coffre");
            helper.assertTrue(tresor(helper) == avant + 600L, "au trésor : " + (tresor(helper) - avant));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansArgentElleResteDueEtRepasseAMinuit(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            long avant = tresor(helper);
            helper.assertTrue(libre(police, suspect, "Tags", 200L) == Outcome.DONE, "verbalisé");
            Invoice f = derniere(helper, suspect);
            helper.assertTrue(statut(helper, f) == Status.DUE && tresor(helper) == avant, "reste due");
            helper.assertTrue(casier(helper, suspect.uuid()).equals(List.of(PoliceAction.FINE)), "casier : impayée");
            helper.assertTrue(InvoiceRegistry.get(serveur).duePublic().stream().anyMatch(i -> i.id().equals(f.id())),
                    "parmi les factures présentées à minuit");
            coffre(helper, suspect.uuid(), 2);
            var r = DirectDebit.present(serveur, InvoiceRegistry.get(serveur), f, System.currentTimeMillis());
            helper.assertTrue(r == DirectDebit.Outcome.PAID_SAFE, "payée à la présentation suivante : " + r);
            helper.assertTrue(tresor(helper) == avant + 200L, "au trésor");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneAmendeNeSePaieQuUneFois(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            InvoiceRegistry registre = InvoiceRegistry.get(serveur);
            long avant = tresor(helper);
            helper.assertTrue(libre(police, suspect, "Tags", 200L) == Outcome.DONE, "verbalisé, sans argent");
            Invoice f = derniere(helper, suspect);
            int avis = caseDe(suspect, f.id());
            helper.assertTrue(avis >= 0, "avis en main");
            ItemStack copie = suspect.joueur().getInventory().getItem(avis).copy();
            suspect.joueur().getInventory().setItem(avis == 5 ? 6 : 5, new ItemStack(Coin.GOLD.item(), 4));
            var paye = InvoiceService.pay(suspect.joueur(), avis);
            helper.assertTrue(paye.name().startsWith("PAID_"), "payée avec l'avis : " + paye);
            var encore = DirectDebit.present(serveur, registre, f, System.currentTimeMillis());
            helper.assertTrue(encore == DirectDebit.Outcome.NOT_DUE, "minuit ne la reprend pas : " + encore);
            suspect.joueur().getInventory().setItem(8, copie);
            var deux = InvoiceService.pay(suspect.joueur(), 8);
            helper.assertTrue(deux == InvoiceService.PayResult.ALREADY_SETTLED, "la copie ne paie rien : " + deux);
            helper.assertTrue(!FineService.settleByHand(police.joueur(), f.shortId()), "plus due : pas à la main");
            helper.assertTrue(tresor(helper) == avant + 200L && porte(suspect) == 200L,
                    "un seul débit : trésor +" + (tresor(helper) - avant) + ", porté " + porte(suspect));

            // Débiteur absent : prélevé au coffre-fort, une seule fois.
            suspect.joueur().getInventory().clearContent();
            helper.assertTrue(libre(police, suspect, "Tags", 300L) == Outcome.DONE, "seconde");
            Invoice g = derniere(helper, suspect);
            suspect.quitter();
            coffre(helper, suspect.uuid(), 9);
            var absent = DirectDebit.present(serveur, registre, g, System.currentTimeMillis());
            var apres = DirectDebit.present(serveur, registre, g, System.currentTimeMillis());
            helper.assertTrue(absent == DirectDebit.Outcome.PAID_SAFE && apres == DirectDebit.Outcome.NOT_DUE,
                    "absent : " + absent + " puis " + apres);
            helper.assertTrue(tresor(helper) == avant + 500L
                    && SafeAccounts.get(serveur).total(suspect.uuid()) == 600L,
                    "débité une fois : " + SafeAccounts.get(serveur).total(suspect.uuid()));
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void unePayeeALaMainNEstPlusPrelevee(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            long avant = tresor(helper);
            helper.assertTrue(libre(police, suspect, "Tags", 200L) == Outcome.DONE, "verbalisé, sans argent");
            Invoice f = derniere(helper, suspect);
            police.composantsRecus();
            CasierGameTests.tape(police, 0, "police fine list " + CasierGameTests.pseudo(suspect.joueur()));
            helper.assertTrue(police.messagesRecus().contains("command.oneforallsurvival.police.fine.line"),
                    "la liste la montre");
            helper.assertTrue(!FineService.settleByHand(suspect.joueur(), f.shortId()), "pas par un citoyen");
            helper.assertTrue(!FineService.settleByHand(police.joueur(), "00000000"), "numéro inconnu");
            helper.assertTrue(statut(helper, f) == Status.DUE, "toujours due");
            CasierGameTests.tape(police, 0, "police fine paid " + f.shortId());
            helper.assertTrue(statut(helper, f) == Status.SETTLED_BY_HAND, "payée à la main : " + statut(helper, f));
            helper.assertTrue(casier(helper, suspect.uuid()).equals(List.of(PoliceAction.FINE,
                    PoliceAction.FINE_SETTLED)), "casier : " + casier(helper, suspect.uuid()));

            // Pas la première case : l'avis y est.
            suspect.joueur().getInventory().setItem(8, new ItemStack(Coin.GOLD.item(), 5));
            var r = DirectDebit.present(serveur, InvoiceRegistry.get(serveur), f, System.currentTimeMillis());
            helper.assertTrue(r == DirectDebit.Outcome.NOT_DUE, "plus prélevée : " + r);
            int avis = caseDe(suspect, f.id());
            helper.assertTrue(avis >= 0 && InvoiceService.pay(suspect.joueur(), avis)
                    == InvoiceService.PayResult.ALREADY_SETTLED, "ni payable avec l'avis");
            helper.assertTrue(porte(suspect) == 500L && tresor(helper) == avant, "aucune pièce n'a bougé");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void lAvisEstRemisAuContrevenant(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            helper.assertTrue(libre(police, suspect, "Tags", 200L) == Outcome.DONE, "verbalisé");
            Invoice f = derniere(helper, suspect);
            int avis = caseDe(suspect, f.id());
            helper.assertTrue(avis >= 0, "avis dans l'inventaire");
            helper.assertTrue(suspect.joueur().getInventory().getItem(avis).getHoverName().getString()
                    .equals(net.minecraft.network.chat.Component.translatable("item.oneforallsurvival.fine_notice")
                            .getString()), "nommé « Avis de contravention » : "
                    + suspect.joueur().getInventory().getItem(avis).getHoverName().getString());

            var inventaire = suspect.joueur().getInventory();
            for (int i = 0; i < inventaire.getContainerSize(); i++) {
                inventaire.setItem(i, new ItemStack(Items.STONE, 64));
            }
            helper.assertTrue(libre(police, suspect, "Tags", 100L) == Outcome.DONE, "inventaire plein");
            Invoice g = derniere(helper, suspect);
            helper.assertTrue(caseDe(suspect, g.id()) < 0, "pas de place");
            helper.assertTrue(HeldGoods.get(serveur).pendingFor(suspect.uuid()).items().stream()
                    .anyMatch(p -> InvoiceItem.idOf(p).map(g.id()::equals).orElse(false)), "l'avis attend");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void unMasqueNEstPasVerbalise(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            suspect.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation(OneForAllSurvival.MODID, "cagoule"))));
            poches(suspect, 5);
            long avant = tresor(helper);
            police.messagesRecus();
            Outcome r = libre(police, suspect, "Tags", 200L);
            helper.assertTrue(r == Outcome.MASKED, "refusé : " + r);
            helper.assertTrue(amendes(helper.getLevel().getServer(), suspect.uuid()).isEmpty()
                    && casier(helper, suspect.uuid()).isEmpty() && porte(suspect) == 500L && tresor(helper) == avant,
                    "rien ne s'écrit et rien ne bouge");
            helper.assertTrue(police.messagesRecus().contains("message.oneforallsurvival.fine.masked"), "dit");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void lesAmendesDuesSontPlafonnees(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            MinecraftServer serveur = helper.getLevel().getServer();
            for (int i = 0; i < EconomyConfig.invoiceMaxDuePerDebtor(); i++) {
                InvoiceRegistry.get(serveur).issuePublic("fine", "town", new UUID(0L, 1L), "Essai", suspect.uuid(),
                        CasierGameTests.pseudo(suspect.joueur()), 10L, "Contravention : Essai",
                        System.currentTimeMillis());
            }
            Outcome r = libre(police, suspect, "Tags", 10L);
            helper.assertTrue(r == Outcome.TOO_MANY, "au plafond des factures dues : " + r);
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void seuleLaPoliceVerbalise(GameTestHelper helper) {
        essai(helper, (s, police, suspect) -> {
            ServerPlayer agent = police.joueur();
            ServerPlayer cible = suspect.joueur();
            Outcome r = libre(suspect, police, "Tags", 10L);
            helper.assertTrue(r == Outcome.NOT_ALLOWED, "citoyen : " + r);
            r = libre(police, police, "Tags", 10L);
            helper.assertTrue(r == Outcome.NOT_ALLOWED, "soi-même : " + r);
            try {
                DownedState.put(cible, new DownedState(6000, helper.getLevel().getGameTime()));
                r = libre(police, suspect, "Tags", 10L);
                helper.assertTrue(r == Outcome.NOT_ALLOWED, "cible à terre : " + r);
                DownedState.clear(cible);
                DownedState.put(agent, new DownedState(6000, helper.getLevel().getGameTime()));
                r = libre(police, suspect, "Tags", 10L);
                helper.assertTrue(r == Outcome.NOT_ALLOWED, "policier à terre : " + r);
                helper.assertTrue(!FineService.settleByHand(agent, "00000000"), "ni solder à terre");
            } finally {
                for (ServerPlayer j : new ServerPlayer[] {agent, cible}) {
                    DownedState.clear(j);
                    MedicalEffects.remove(j, MedicalRegistry.DOWNED.get());
                    j.setForcedPose(null);
                }
            }
            Vec3 loin = helper.absoluteVec(new Vec3(7.5, 1, 7.5));
            cible.teleportTo(loin.x, loin.y, loin.z);
            r = libre(police, suspect, "Tags", 10L);
            helper.assertTrue(r == Outcome.TOO_FAR, "trop loin : " + r);
            helper.assertTrue(amendes(helper.getLevel().getServer(), cible.getUUID()).isEmpty()
                    && amendes(helper.getLevel().getServer(), agent.getUUID()).isEmpty(), "aucune amende");
        });
    }
}
