package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoLinks;
import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import dev.oneforallsurvival.casino.CasinoSelection;
import dev.oneforallsurvival.casino.CasinoShopMenu;
import dev.oneforallsurvival.casino.CasinoShopPacket;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.CasinoVaultActionPacket;
import dev.oneforallsurvival.casino.CasinoVaultBlock;
import dev.oneforallsurvival.casino.CasinoVaultItem;
import dev.oneforallsurvival.casino.CasinoVaultMenu;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinActions;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le casino, lot C1 (cahier du casino, section 8) : coffre, jetons, PNJ vendeur et racheteur, statut, registre et alerte de
 * trésorerie, éprouvés avec les vrais paquets et les vrais joueurs de test. Chaque essai crée son propre casino (nom neuf).
 *
 * <p>Deux essais touchent un état global et ont chacun leur lot : l'alerte (maire nommé, rendu en fin d'essai) et le
 * rappel groupé (horloge de l'économie injectée, rendue après).
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class CasinoGameTests {

    static final String LOT = "casino_c1";
    private static final String LOT_ALERTE = "casino_c1_alerte";
    private static final String LOT_HORLOGE = "casino_c1_horloge";
    private static final String REFUS = "message.oneforallsurvival.casino.alert.refused";
    private static final String RAPPEL = "message.oneforallsurvival.casino.alert.reminder";
    private static final String RETABLIE = "message.oneforallsurvival.casino.alert.recovered";
    static final BlockPos COFFRE = new BlockPos(1, 0, 1);
    static final Vec3 JOUEUR = new Vec3(4.5, 0, 4.5);
    private static final Vec3 PNJ = new Vec3(3.5, 0, 1.5);

    private CasinoGameTests() {}

    @BeforeBatch(batch = LOT_HORLOGE)
    public static void avantHorloge(ServerLevel level) {
        EconomyClock.reset();
    }

    @AfterBatch(batch = LOT_HORLOGE)
    public static void apresHorloge(ServerLevel level) {
        EconomyClock.reset();
    }

    static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    private static UUID uuidDe(String nom) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + nom).getBytes(StandardCharsets.UTF_8));
    }

    /** Une pièce de pièces, un casino, un coffre posé par l'équipe : tout est rendu en fin d'essai. */
    static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx = suffixe();
        final String casino = "Casino " + sfx;
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<GameProfile> equipe = new ArrayList<>();
        private final List<UUID> uuids = new ArrayList<>();
        private final Optional<UUID> maireAvant;

        Essai(GameTestHelper helper) {
            this.helper = helper;
            for (int x = 0; x <= 7; x++) {
                for (int z = 0; z <= 7; z++) {
                    boolean bord = x == 0 || x == 7 || z == 0 || z == 7;
                    helper.setBlock(new BlockPos(x, -1, z), Blocks.STONE);
                    for (int y = 0; y <= 3; y++) {
                        helper.setBlock(new BlockPos(x, y, z), bord ? Blocks.STONE : Blocks.AIR);
                    }
                    helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
                }
            }
            helper.setBlock(new BlockPos(4, 4, 4), Blocks.GLOWSTONE);
            for (Entity reste : helper.getLevel().getEntities((Entity) null, new AABB(
                    helper.absolutePos(new BlockPos(0, -1, 0)), helper.absolutePos(new BlockPos(8, 8, 8))).inflate(1.0D),
                    en -> !(en instanceof ServerPlayer))) {
                reste.discard();
            }
            this.maireAvant = RoleSavedData.get(serveur()).book().mayor();
            comptes().create(casino);
        }

        MinecraftServer serveur() {
            return helper.getLevel().getServer();
        }

        CasinoAccounts comptes() {
            return CasinoAccounts.get(serveur());
        }

        RoleBook livre() {
            return RoleSavedData.get(serveur()).book();
        }

        JoueurDeTest citoyen(String court) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), court + "_" + sfx, helper.absoluteVec(JOUEUR));
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            uuids.add(j.uuid());
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            return j;
        }

        JoueurDeTest equipe(String court) {
            JoueurDeTest j = citoyen(court);
            serveur().getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(), 4, false));
            equipe.add(j.joueur().getGameProfile());
            helper.assertTrue(j.joueur().hasPermissions(2), "le joueur de l'équipe doit être opérateur");
            return j;
        }

        JoueurDeTest gerant(String court) {
            JoueurDeTest j = citoyen(court);
            helper.assertTrue(comptes().addManager(j.uuid(), casino) instanceof CasinoAccounts.AddManager.Ok,
                    "le statut casino devait être accordé");
            return j;
        }

        JoueurDeTest maire(String court) {
            JoueurDeTest j = citoyen(court);
            livre().appointMayor(j.uuid());
            return j;
        }

        /** Pose le coffre avec cet objet, par {@code poseur} ; rend le résultat. */
        InteractionResult poser(JoueurDeTest poseur, ItemStack pile) {
            ServerPlayer p = poseur.joueur();
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            BlockPos sol = helper.absolutePos(COFFRE.below());
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
            return pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
        }

        void coffrePose(JoueurDeTest chef) {
            InteractionResult r = poser(chef, CasinoVaultItem.of(casino));
            helper.assertTrue(r.consumesAction() && helper.getBlockState(COFFRE).is(CasinoRegistry.VAULT.get()),
                    "le coffre devait se poser : " + r);
            helper.assertTrue(comptes().position(casino).isPresent(), "l'emplacement du coffre doit être noté");
        }

        CasinoNpcEntity pnj(int genre) {
            return CasinoNpcEntity.spawn(helper.getLevel(), helper.absoluteVec(PNJ), 0.0F, genre, casino);
        }

        /** Le joueur clique le PNJ : l'écran d'échange s'ouvre. */
        CasinoShopMenu ouvrir(JoueurDeTest j, CasinoNpcEntity pnj) {
            InteractionResult r = pnj.interact(j.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(r.consumesAction() && j.joueur().containerMenu instanceof CasinoShopMenu,
                    "l'écran du PNJ devait s'ouvrir : " + r);
            return (CasinoShopMenu) j.joueur().containerMenu;
        }

        void donnerPieces(JoueurDeTest j, long cuivres) {
            PlayerCoins.giveOrDrop(j.joueur(), CoinMath.decompose(cuivres));
        }

        long pieces(JoueurDeTest j) {
            return SafeAccounts.saturatedValue(PlayerCoins.held(j.joueur()));
        }

        void donnerJetons(JoueurDeTest j, int un, int cinq, int vingtCinq) {
            if (un > 0) {
                j.joueur().getInventory().add(new ItemStack(ChipValue.ONE.item(), un));
            }
            if (cinq > 0) {
                j.joueur().getInventory().add(new ItemStack(ChipValue.FIVE.item(), cinq));
            }
            if (vingtCinq > 0) {
                j.joueur().getInventory().add(new ItemStack(ChipValue.TWENTY_FIVE.item(), vingtCinq));
            }
        }

        long jetons(JoueurDeTest j) {
            return CasinoTrade.held(j.joueur()).entrySet().stream()
                    .mapToLong(en -> en.getKey().units() * en.getValue()).sum();
        }

        CasinoLedger.Line tete() {
            return comptes().ledger(casino).page(0).get(0);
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
            for (JoueurDeTest j : joueurs) {
                CasinoSelection.clear(j.uuid());
                if (j.connecte()) {
                    j.quitter();
                }
            }
            for (UUID uuid : uuids) {
                livre().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            }
            helper.setBlock(COFFRE, Blocks.AIR);
            for (Entity reste : helper.getLevel().getEntities((Entity) null, new AABB(
                    helper.absolutePos(new BlockPos(0, -1, 0)), helper.absolutePos(new BlockPos(8, 8, 8))).inflate(1.0D),
                    en -> !(en instanceof ServerPlayer))) {
                reste.discard();
            }
        }
    }

    // --- Achat de jetons ----------------------------------------------------------------------------

    /** Cahier : l'achat paie exactement le prix dans le coffre, et le registre l'écrit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAchatPayeLePrixExactAuCoffre(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("ca_chef");
            JoueurDeTest client = e.citoyen("ca_client");
            e.coffrePose(chef);
            CasinoNpcEntity vendeur = e.pnj(CasinoNpcEntity.VENDOR);
            e.donnerPieces(client, 400L);
            CasinoShopMenu menu = e.ouvrir(client, vendeur);
            // 3 + 1 x 5 + 1 x 25 = 33 unités de jeton : 330 cuivres au prix de 10.
            var sortie = CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(vendeur.getId(), 3, 1, 1));
            helper.assertTrue(sortie.isPresent() && sortie.get().result() == CasinoTrade.Result.DONE, "achat : " + sortie);
            helper.assertTrue(e.comptes().total(e.casino) == 330L,
                    "le coffre doit gagner 330 cuivres, vu " + e.comptes().total(e.casino));
            helper.assertTrue(e.pieces(client) == 70L, "il reste 70 cuivres au client, vu " + e.pieces(client));
            helper.assertTrue(e.jetons(client) == 33L, "33 unités de jeton attendues, vu " + e.jetons(client));
            CasinoLedger.Line ligne = e.tete();
            helper.assertTrue(ligne.kind() == CasinoLedger.Kind.SALE && ligne.amount() == 330L
                    && client.uuid().equals(ligne.actor()), "ligne SALE de 330 attendue : " + ligne);
            helper.assertTrue(e.comptes().sold(e.casino) == 33L && e.comptes().circulationUnits(e.casino) == 33L,
                    "33 unités vendues et en circulation");
            helper.assertTrue(menu.lastResult() == CasinoTrade.Result.DONE.ordinal() + 1,
                    "le résultat est rendu à l'écran");
            helper.succeed();
        }
    }

    /** Cahier : sans assez de pièces, l'achat ne prend rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAchatSansAssezDePiecesNePrendRien(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cs_chef");
            JoueurDeTest client = e.citoyen("cs_client");
            e.coffrePose(chef);
            CasinoNpcEntity vendeur = e.pnj(CasinoNpcEntity.VENDOR);
            e.donnerPieces(client, 10L);
            e.ouvrir(client, vendeur);
            int lignes = e.comptes().ledger(e.casino).size();
            var sortie = CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(vendeur.getId(), 5, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get().result() == CasinoTrade.Result.NO_COINS,
                    "NO_COINS attendu : " + sortie);
            helper.assertTrue(e.pieces(client) == 10L && e.jetons(client) == 0L, "rien n'est pris ni donné");
            helper.assertTrue(e.comptes().total(e.casino) == 0L && e.comptes().ledger(e.casino).size() == lignes,
                    "coffre et registre intacts");
            helper.succeed();
        }
    }

    // --- Rachat -------------------------------------------------------------------------------------

    /** Cahier : un rachat paie du coffre au prix de vente. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unRachatPayeAuPrixDeVente(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cr_chef");
            JoueurDeTest client = e.citoyen("cr_client");
            e.coffrePose(chef);
            e.comptes().add(e.casino, Coin.GOLD, 5);
            CasinoNpcEntity racheteur = e.pnj(CasinoNpcEntity.BUYER);
            e.donnerJetons(client, 0, 2, 1); // 25 + 2 x 5 = 35 unités = 350 cuivres
            e.ouvrir(client, racheteur);
            var sortie = CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(racheteur.getId(), 0, 2, 1));
            helper.assertTrue(sortie.isPresent() && sortie.get().result() == CasinoTrade.Result.DONE,
                    "rachat : " + sortie);
            helper.assertTrue(e.comptes().total(e.casino) == 150L,
                    "le coffre perd exactement 350 : 150 attendu, vu " + e.comptes().total(e.casino));
            helper.assertTrue(e.pieces(client) == 350L && e.jetons(client) == 0L,
                    "350 cuivres reçus et plus de jetons : " + e.pieces(client) + " / " + e.jetons(client));
            helper.assertTrue(e.tete().kind() == CasinoLedger.Kind.BUYBACK && e.tete().amount() == 350L,
                    "ligne BUYBACK de 350");
            helper.assertTrue(e.comptes().redeemed(e.casino) == 35L, "35 unités rachetées");
            helper.succeed();
        }
    }

    /**
     * Cahier : un rachat que le coffre ne peut pas payer est annulé en entier ; il prévient les gérants, le maire et
     * l'équipe en ligne, un gérant absent le lit à sa connexion, un simple citoyen n'est pas prévenu.
     */
    @GameTest(template = "test/plancher", batch = LOT_ALERTE, timeoutTicks = 200)
    public static void unRachatImpayableEstAnnuleEtPrevientLesResponsables(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("ci_chef");
            JoueurDeTest gerant = e.gerant("ci_gerant");
            JoueurDeTest maire = e.maire("ci_maire");
            JoueurDeTest client = e.citoyen("ci_client");
            String absent = "ci_absent_" + e.sfx;
            helper.assertTrue(e.comptes().addManager(uuidDe(absent), e.casino) instanceof CasinoAccounts.AddManager.Ok,
                    "gérant absent");
            e.coffrePose(chef);
            e.comptes().add(e.casino, Coin.SILVER, 10); // 100 cuivres
            CasinoNpcEntity racheteur = e.pnj(CasinoNpcEntity.BUYER);
            e.donnerJetons(client, 0, 0, 2); // 50 unités = 500 cuivres
            CasinoShopMenu menu = e.ouvrir(client, racheteur);
            chef.clesRecues();
            gerant.clesRecues();
            maire.clesRecues();
            client.clesRecues();
            var sortie = CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(racheteur.getId(), 0, 0, 2));
            helper.assertTrue(sortie.isPresent() && sortie.get().result() == CasinoTrade.Result.REFUSED,
                    "REFUSED attendu : " + sortie);
            helper.assertTrue(menu.lastResult() == CasinoTrade.Result.REFUSED.ordinal() + 1,
                    "le refus est rendu à l'écran");
            helper.assertTrue(e.comptes().total(e.casino) == 100L && e.jetons(client) == 50L && e.pieces(client) == 0L,
                    "annulé en entier : coffre 100, jetons gardés, aucune pièce versée");
            helper.assertTrue(e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.REFUSED, 1).size() == 1,
                    "ligne REFUSED");
            helper.assertTrue(chef.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "l'équipe est prévenue une fois");
            helper.assertTrue(gerant.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "le gérant est prévenu une fois");
            helper.assertTrue(maire.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "le maire est prévenu une fois");
            helper.assertTrue(client.clesRecues().stream().noneMatch(REFUS::equals), "le citoyen n'est pas prévenu");
            helper.assertTrue(e.comptes().pendingNotices(uuidDe(absent)) == 1, "un avis est gardé pour le gérant absent");
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), absent, helper.absoluteVec(JOUEUR));
            try {
                helper.assertTrue(e.comptes().pendingNotices(revenu.uuid()) == 0, "l'avis est rendu une fois");
                helper.assertTrue(revenu.composantsALaConnexion().stream().anyMatch(c -> c.getContents()
                        instanceof net.minecraft.network.chat.contents.TranslatableContents t && REFUS.equals(t.getKey())),
                        "le gérant lit l'alerte à sa connexion : " + revenu.composantsALaConnexion());
            } finally {
                revenu.quitter();
            }
            helper.succeed();
        }
    }

    /** Cahier : dix refus de suite donnent une alerte, puis un rappel groupé ; « rétablie » quand le coffre couvre. */
    @GameTest(template = "test/plancher", batch = LOT_HORLOGE, timeoutTicks = 200)
    public static void dixRefusDonnentUneAlertePuisUnRappelGroupe(GameTestHelper helper) {
        long[] heure = {1_000_000L};
        EconomyClock.setClock(() -> heure[0]);
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("ch_chef");
            JoueurDeTest client = e.citoyen("ch_client");
            e.coffrePose(chef);
            e.comptes().add(e.casino, Coin.SILVER, 10);
            CasinoNpcEntity racheteur = e.pnj(CasinoNpcEntity.BUYER);
            e.donnerJetons(client, 0, 0, 2);
            e.ouvrir(client, racheteur);
            chef.clesRecues();
            for (int i = 0; i < 10; i++) {
                heure[0] += 1_000L;
                CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(racheteur.getId(), 0, 0, 2));
            }
            List<String> cles = chef.clesRecues();
            helper.assertTrue(cles.stream().filter(REFUS::equals).count() == 1 && cles.stream().noneMatch(RAPPEL::equals),
                    "dix refus : une seule alerte, pas de rappel : " + cles);
            CasinoAlerts.remind(helper.getLevel().getServer());
            helper.assertTrue(chef.clesRecues().stream().noneMatch(RAPPEL::equals), "pas de rappel avant 10 minutes");
            heure[0] += 10L * 60_000L;
            CasinoAlerts.remind(helper.getLevel().getServer());
            CasinoAlerts.remind(helper.getLevel().getServer());
            helper.assertTrue(chef.clesRecues().stream().filter(RAPPEL::equals).count() == 1,
                    "un seul rappel groupé");
            // Le coffre couvre de nouveau : un seul message de fin.
            e.comptes().add(e.casino, Coin.GOLD, 5);
            CasinoAlerts.evaluate(helper.getLevel().getServer(), e.casino);
            CasinoAlerts.evaluate(helper.getLevel().getServer(), e.casino);
            helper.assertTrue(chef.clesRecues().stream().filter(RETABLIE::equals).count() == 1,
                    "« trésorerie rétablie » une fois");
            helper.assertTrue(e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.RECOVERED, 5).size() == 1,
                    "ligne RECOVERED au registre");
            helper.succeed();
        } finally {
            EconomyClock.reset();
        }
    }

    // --- Droits et pose -----------------------------------------------------------------------------

    /** Cahier : sans le statut on n'ouvre pas le coffre, et seule l'équipe le casse. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeCasseEtLesGerantsOuvrent(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cd_chef");
            JoueurDeTest gerant = e.gerant("cd_gerant");
            JoueurDeTest citoyen = e.citoyen("cd_citoyen");
            e.coffrePose(chef);
            BlockPos abs = helper.absolutePos(COFFRE);
            helper.assertTrue(!CasinoVaultBlock.open(citoyen.joueur(), abs)
                    && !(citoyen.joueur().containerMenu instanceof CasinoVaultMenu), "le citoyen n'ouvre pas le coffre");
            helper.assertTrue(CasinoVaultBlock.open(gerant.joueur(), abs)
                    && gerant.joueur().containerMenu instanceof CasinoVaultMenu, "le gérant ouvre le coffre");
            helper.assertTrue(CasinoVaultBlock.open(chef.joueur(), abs)
                    && chef.joueur().containerMenu instanceof CasinoVaultMenu, "l'équipe ouvre le coffre");
            var etat = helper.getBlockState(COFFRE);
            for (JoueurDeTest sansDroit : List.of(citoyen, gerant)) {
                helper.assertTrue(CasinoRules.moveRefusal(sansDroit.joueur()) != null,
                        "ni citoyen ni gérant ne déplacent le coffre");
                helper.assertTrue(etat.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), abs) == 0.0F,
                        "dureté infinie pour eux");
                BlockEvent.BreakEvent evenement = new BlockEvent.BreakEvent(helper.getLevel(), abs, etat,
                        sansDroit.joueur());
                CasinoVaultBlock.onBreak(evenement);
                helper.assertTrue(evenement.isCanceled(),
                        "le bris est annulé pour " + sansDroit.joueur().getName().getString());
            }
            helper.assertTrue(CasinoRules.moveRefusal(chef.joueur()) == null
                    && etat.getDestroyProgress(chef.joueur(), helper.getLevel(), abs) > 0.0F, "l'équipe casse");
            BlockEvent.BreakEvent permis = new BlockEvent.BreakEvent(helper.getLevel(), abs, etat, chef.joueur());
            CasinoVaultBlock.onBreak(permis);
            helper.assertTrue(!permis.isCanceled(), "le bris de l'équipe n'est pas annulé");
            helper.succeed();
        }
    }

    /** Cahier : un PNJ ne naît pas sans coffre relié. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPnjNeNaitPasSansCoffreRelie(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cp_chef");
            ServerPlayer p = chef.joueur();
            AABB zone = new AABB(helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(8, 4, 8)));
            String commande = "casino pnj vendeur \"" + e.casino + "\"";
            e.serveur().getCommands().performPrefixedCommand(p.createCommandSourceStack(), commande);
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(CasinoNpcEntity.class, zone).isEmpty(),
                    "sans coffre posé, aucun PNJ ne doit naître");
            e.coffrePose(chef);
            e.serveur().getCommands().performPrefixedCommand(p.createCommandSourceStack(), commande);
            List<CasinoNpcEntity> nes = helper.getLevel().getEntitiesOfClass(CasinoNpcEntity.class, zone);
            helper.assertTrue(nes.size() == 1 && e.casino.equals(nes.get(0).casino())
                    && nes.get(0).kind() == CasinoNpcEntity.VENDOR,
                    "avec un coffre posé, un vendeur naît relié à ce casino : " + nes);
            helper.succeed();
        }
    }

    /** Signalé le 22/12 : on pouvait tuer les PNJ du casino. Ni un joueur (même en créatif) ni /kill ne les emportent. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPnjDuCasinoNeSeTuePas(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("ck_chef");
            JoueurDeTest client = e.citoyen("ck_client");
            e.coffrePose(chef);
            CasinoNpcEntity pnj = e.pnj(CasinoNpcEntity.VENDOR);
            float vie = pnj.getHealth();
            ServerPlayer survie = client.joueur();
            survie.attack(pnj);
            pnj.hurt(helper.getLevel().damageSources().playerAttack(survie), 1000.0F);
            ServerPlayer creatif = chef.joueur();
            creatif.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            creatif.attack(pnj);
            pnj.hurt(helper.getLevel().damageSources().playerAttack(creatif), 1000.0F);
            pnj.hurt(helper.getLevel().damageSources().genericKill(), 1000.0F);
            pnj.hurt(helper.getLevel().damageSources().explosion(null, null), 1000.0F);
            helper.assertTrue(pnj.isAlive() && pnj.getHealth() == vie,
                    "le PNJ doit rester intact : vie " + pnj.getHealth() + " sur " + vie + ", en vie " + pnj.isAlive());
            helper.succeed();
        }
    }

    /** Signalé le 22/12 : les PNJ gardaient leur orientation (face à un mur) au lieu de suivre le joueur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPnjSeTourneVersLeJoueur(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cr_chef");
            JoueurDeTest client = e.citoyen("cr_client");
            e.coffrePose(chef);
            CasinoNpcEntity pnj = e.pnj(CasinoNpcEntity.VENDOR);
            // Le PNJ naît tourné vers le sud (lacet 0) ; le joueur se tient à l'est : il doit regarder vers l'est (-90).
            client.joueur().moveTo(pnj.getX() + 5.0D, pnj.getY(), pnj.getZ(), 0.0F, 0.0F);
            for (int i = 0; i < 12; i++) {
                pnj.tick();
            }
            float ecart = net.minecraft.util.Mth.degreesDifferenceAbs(pnj.getYRot(), -90.0F);
            helper.assertTrue(ecart < 2.0F, "le PNJ doit faire face au joueur (-90), vu " + pnj.getYRot());
            helper.assertTrue(net.minecraft.util.Mth.degreesDifferenceAbs(pnj.getYHeadRot(), -90.0F) < 2.0F,
                    "la tête aussi : " + pnj.getYHeadRot());
            // Le joueur passe à l'ouest : le PNJ se retourne.
            client.joueur().moveTo(pnj.getX() - 5.0D, pnj.getY(), pnj.getZ(), 0.0F, 0.0F);
            for (int i = 0; i < 12; i++) {
                pnj.tick();
            }
            helper.assertTrue(net.minecraft.util.Mth.degreesDifferenceAbs(pnj.getYRot(), 90.0F) < 2.0F,
                    "le PNJ doit suivre le joueur à l'ouest (90), vu " + pnj.getYRot());
            helper.succeed();
        }
    }

    /** Cahier : liaison à la pose (statut, sélection de l'équipe, ou refus) et règles de pose du coffre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laLiaisonEtLaPoseSuiventLesRegles(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cl_chef");
            JoueurDeTest gerant = e.gerant("cl_gerant");
            JoueurDeTest citoyen = e.citoyen("cl_citoyen");
            // Pose du coffre : le citoyen et un objet sans casino sont refusés ; un seul coffre vivant par casino.
            helper.assertTrue(!e.poser(citoyen, CasinoVaultItem.of(e.casino)).consumesAction()
                    && !helper.getBlockState(COFFRE).is(CasinoRegistry.VAULT.get()), "le citoyen ne pose pas de coffre");
            helper.assertTrue(!e.poser(chef, new ItemStack(CasinoRegistry.VAULT_ITEM.get())).consumesAction()
                    && !helper.getBlockState(COFFRE).is(CasinoRegistry.VAULT.get()),
                    "un coffre sans casino ne se pose pas");
            e.coffrePose(chef);
            ItemStack second = CasinoVaultItem.of(e.casino);
            ServerPlayer p = chef.joueur();
            p.setItemInHand(InteractionHand.MAIN_HAND, second);
            BlockPos sol = helper.absolutePos(COFFRE.east().below());
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
            second.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, second, tir));
            helper.assertTrue(!helper.getBlockState(COFFRE.east()).is(CasinoRegistry.VAULT.get()),
                    "pas de second coffre vivant");
            // Liaison : statut, équipe sans statut (sélection), citoyen.
            CasinoLinks.Link lien = CasinoLinks.resolve(gerant.joueur());
            helper.assertTrue(lien.casino().filter(e.casino::equals).isPresent(),
                    "le gérant est relié à son casino : " + lien);
            lien = CasinoLinks.resolve(chef.joueur());
            helper.assertTrue(!lien.linked() && lien.refusalKey().endsWith("select_first"),
                    "l'équipe doit d'abord retenir un coffre : " + lien);
            helper.assertTrue(CasinoVaultBlock.select(chef.joueur(), helper.absolutePos(COFFRE)),
                    "accroupi + clic droit retient le coffre");
            lien = CasinoLinks.resolve(chef.joueur());
            helper.assertTrue(lien.casino().filter(e.casino::equals).isPresent(),
                    "l'équipe est reliée au coffre retenu : " + lien);
            lien = CasinoLinks.resolve(citoyen.joueur());
            helper.assertTrue(!lien.linked() && lien.refusalKey().endsWith("no_status"),
                    "le citoyen n'a pas le statut : " + lien);
            helper.succeed();
        }
    }

    /** Casser puis reposer le coffre : le contenu vit dans le compte du casino, le bloc redonne son objet nommé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leContenuSurvitAuCoffreCasse(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cc_chef");
            e.coffrePose(chef);
            e.comptes().add(e.casino, Coin.GOLD, 2);
            BlockPos abs = helper.absolutePos(COFFRE);
            helper.getLevel().destroyBlock(abs, true, chef.joueur());
            helper.assertTrue(!helper.getBlockState(COFFRE).is(CasinoRegistry.VAULT.get()), "le coffre est cassé");
            helper.assertTrue(e.comptes().position(e.casino).isEmpty(), "l'emplacement est effacé");
            helper.assertTrue(e.comptes().total(e.casino) == 200L, "le contenu reste dans le compte du casino");
            helper.assertTrue(e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.REMOVED, 1).size() == 1,
                    "ligne REMOVED");
            ItemStack objet = ItemStack.EMPTY;
            for (ItemEntity tombe : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(2.0D))) {
                if (tombe.getItem().getItem() == CasinoRegistry.VAULT_ITEM.get()) {
                    objet = tombe.getItem();
                }
            }
            helper.assertTrue(!objet.isEmpty() && e.casino.equals(CasinoVaultItem.casinoOf(objet)),
                    "le coffre redonne son objet, nommé du casino : " + objet);
            InteractionResult r = e.poser(chef, objet.copy());
            helper.assertTrue(r.consumesAction() && e.comptes().position(e.casino).isPresent()
                    && e.comptes().total(e.casino) == 200L, "reposé : même casino, même contenu");
            // Ce qu'écrit le monde se relit à l'identique : contenu, emplacement, registre.
            CasinoAccounts relu = CasinoAccounts.load(e.comptes().save(new net.minecraft.nbt.CompoundTag()));
            helper.assertTrue(relu.total(e.casino) == 200L && relu.position(e.casino).equals(e.comptes().position(e.casino))
                    && relu.ledger(e.casino).size() == e.comptes().ledger(e.casino).size(),
                    "le compte du casino se relit à l'identique après sauvegarde");
            helper.succeed();
        }
    }

    /** L'écran du coffre : un gérant dépose par le vrai paquet, le registre l'écrit ; un citoyen est refusé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCoffreSeDeposeParLePaquet(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("cv_chef");
            JoueurDeTest gerant = e.gerant("cv_gerant");
            JoueurDeTest citoyen = e.citoyen("cv_citoyen");
            e.coffrePose(chef);
            BlockPos abs = helper.absolutePos(COFFRE);
            e.donnerPieces(gerant, 250L);
            helper.assertTrue(CasinoVaultBlock.open(gerant.joueur(), abs), "le gérant ouvre le coffre");
            CoinActions.Result r = CasinoVaultActionPacket.apply(gerant.joueur(),
                    new CasinoVaultActionPacket(abs, CoinRequest.depositAll()));
            helper.assertTrue(r == CoinActions.Result.DONE && e.comptes().total(e.casino) == 250L,
                    "dépôt de 250 cuivres : " + r + " / " + e.comptes().total(e.casino));
            helper.assertTrue(e.tete().kind() == CasinoLedger.Kind.DEPOSIT && e.tete().amount() == 250L,
                    "ligne DEPOSIT de 250");
            e.donnerPieces(citoyen, 100L);
            CoinActions.Result refus = CasinoVaultActionPacket.apply(citoyen.joueur(),
                    new CasinoVaultActionPacket(abs, CoinRequest.depositAll()));
            helper.assertTrue(refus == CoinActions.Result.NOT_ALLOWED && e.comptes().total(e.casino) == 250L,
                    "le citoyen est refusé : " + refus);
            helper.succeed();
        }
    }
}
