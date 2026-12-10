package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinActions.Result;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'alerte de dépense du trésor (lot M1, tâche 2) : une dépense au moins égale au seuil, ou qui le fait franchir au
 * total du jour d'un même auteur, inscrit sa ligne {@code TREASURY_SPEND} au registre public et prévient l'équipe
 * connectée (une seule fois), jamais un citoyen ; un seuil à 0 coupe l'alerte.
 *
 * <p>Le seuil de la configuration et l'emplacement du trésor sont globaux : lot à eux, {@code @BeforeBatch} règle le
 * seuil à 1 000 cuivres et range l'emplacement noté, {@code @AfterBatch} rend l'un et l'autre. Les essais lisent les
 * lignes de tête du registre du serveur (jamais un compte) ; chaque auteur d'essai a un nom neuf.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AlerteDepenseGameTests {

    private static final String LOT = "maire_alerte";
    private static final String LOT_2 = "maire_alerte_2";
    private static final String LOT_3 = "maire_alerte_3";
    private static final String LOT_4 = "maire_alerte_4";
    private static final String ALERTE = "message.oneforallsurvival.townhall.spend_alert";
    private static final BlockPos A = new BlockPos(1, 0, 1);
    private static final Vec3 JOUEUR = new Vec3(4.5, 0, 4.5);

    @Nullable
    private static GlobalPos emplacementAvant;
    @Nullable
    private static Long seuilAvant;

    private AlerteDepenseGameTests() {}

    @SuppressWarnings("unchecked")
    private static ForgeConfigSpec.ConfigValue<Long> reglageSeuil() {
        Object valeur = EconomyConfig.SPEC.getValues().get("treasurySpendAlert");
        if (!(valeur instanceof ForgeConfigSpec.ConfigValue<?>)) {
            throw new IllegalStateException("réglage treasurySpendAlert introuvable : " + valeur);
        }
        return (ForgeConfigSpec.ConfigValue<Long>) valeur;
    }

    private static void ranger(ServerLevel level) {
        TreasuryAccount tresor = TreasuryAccount.get(level.getServer());
        emplacementAvant = tresor.position().orElse(null);
        tresor.position().ifPresent(tresor::clearPosition);
        seuilAvant = EconomyConfig.treasurySpendAlert();
        reglageSeuil().set(1_000L);
    }

    private static void rendre(ServerLevel level) {
        TreasuryAccount tresor = TreasuryAccount.get(level.getServer());
        tresor.position().ifPresent(tresor::clearPosition);
        if (emplacementAvant != null) {
            tresor.setPosition(emplacementAvant);
            emplacementAvant = null;
        }
        if (seuilAvant != null) {
            reglageSeuil().set(seuilAvant);
            seuilAvant = null;
        }
    }

    // Un seul essai par lot : tous posent « le » trésor du serveur, dont l'emplacement noté est unique.
    @BeforeBatch(batch = LOT)
    public static void avant1(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres1(ServerLevel level) {
        rendre(level);
    }

    @BeforeBatch(batch = LOT_2)
    public static void avant2(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_2)
    public static void apres2(ServerLevel level) {
        rendre(level);
    }

    @BeforeBatch(batch = LOT_3)
    public static void avant3(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_3)
    public static void apres3(ServerLevel level) {
        rendre(level);
    }

    @BeforeBatch(batch = LOT_4)
    public static void avant4(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_4)
    public static void apres4(ServerLevel level) {
        rendre(level);
    }

    private static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    /** Joueurs, rôles, équipe, maire et solde du trésor : tout est rendu en fin d'essai. */
    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx = suffixe();
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<GameProfile> equipe = new ArrayList<>();
        private final List<UUID> uuids = new ArrayList<>();
        private final Optional<UUID> maireAvant;
        private final EnumMap<Coin, Long> soldeAvant;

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
            for (Entity reste : helper.getLevel().getEntities((Entity) null, new net.minecraft.world.phys.AABB(
                    helper.absolutePos(new BlockPos(0, -1, 0)), helper.absolutePos(new BlockPos(8, 8, 8))).inflate(1.0D),
                    en -> !(en instanceof ServerPlayer))) {
                reste.discard();
            }
            this.maireAvant = RoleSavedData.get(serveur()).book().mayor();
            this.soldeAvant = tresor().balance();
        }

        MinecraftServer serveur() {
            return helper.getLevel().getServer();
        }

        TreasuryAccount tresor() {
            return TreasuryAccount.get(serveur());
        }

        RoleBook livre() {
            return RoleSavedData.get(serveur()).book();
        }

        TownRecord registre() {
            return TownRecord.get(serveur());
        }

        JoueurDeTest citoyen(String court) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), court + "_" + sfx, helper.absoluteVec(JOUEUR));
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            uuids.add(j.uuid());
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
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

        /** Pose le trésor (par un joueur) puis l'ouvre pour {@code ouvrants} ; or en caisse pour {@code or} pièces. */
        void tresorPret(JoueurDeTest poseur, int or, JoueurDeTest... ouvrants) {
            tresor().add(Coin.GOLD, or);
            tresor().add(Coin.SILVER, 200L);
            ServerPlayer p = poseur.joueur();
            ItemStack pile = new ItemStack(EconomyRegistry.TREASURY_ITEM.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            BlockPos sol = helper.absolutePos(A.below());
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
            InteractionResult r = pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
            helper.assertTrue(r.consumesAction() && helper.getBlockState(A).is(EconomyRegistry.TREASURY.get()),
                    "le trésor devait se poser : " + r);
            for (JoueurDeTest ouvrant : ouvrants) {
                ServerPlayer o = ouvrant.joueur();
                BlockPos abs = helper.absolutePos(A);
                BlockHitResult clic = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
                o.gameMode.useItemOn(o, o.serverLevel(), o.getItemInHand(InteractionHand.MAIN_HAND),
                        InteractionHand.MAIN_HAND, clic);
                helper.assertTrue(o.containerMenu instanceof TreasuryMenu, "le trésor s'ouvre pour " + o.getName());
            }
        }

        /** Retire {@code nombre} pièces (1, 10 ou 64 : les boutons de l'écran) par le vrai paquet. */
        Result retirer(JoueurDeTest j, Coin coin, int nombre, String motif) {
            return TreasuryActionPacket.apply(j.joueur(),
                    new TreasuryActionPacket(helper.absolutePos(A), CoinRequest.withdraw(coin, nombre), motif));
        }

        TownRecord.Entry tete() {
            return registre().latest(1).get(0);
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
                if (j.connecte()) {
                    j.quitter();
                }
            }
            for (UUID uuid : uuids) {
                livre().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            }
            helper.setBlock(A, Blocks.AIR);
            TreasuryAccount tresor = tresor();
            tresor.position().ifPresent(tresor::clearPosition);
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

    private static long avis(JoueurDeTest j) {
        return j.clesRecues().stream().filter(ALERTE::equals).count();
    }

    /**
     * Le maire retire 1 000 cuivres (le seuil) par le vrai paquet : ligne {@code TREASURY_SPEND} au registre, bénéficiaire
     * lui-même ; l'équipe connectée est prévenue, le citoyen et le maire ne le sont pas.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneGrosseDepensePrevientLEquipe(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("al_chef");
            JoueurDeTest maire = e.maire("al_maire");
            JoueurDeTest citoyen = e.citoyen("al_citoyen");
            e.tresorPret(chef, 12, maire);
            chef.clesRecues();
            citoyen.clesRecues();
            maire.clesRecues();
            String motif = "pont du nord " + e.sfx;
            { Result r = e.retirer(maire, Coin.GOLD, 10, motif); helper.assertTrue(r == Result.DONE, "retrait de 1 000 cuivres" + " : " + r); }

            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.subject().equals(RecordSubject.TREASURY_SPEND.name()) && ligne.amount() == 1_000L
                    && ligne.reason().equals(motif) && maire.uuid().equals(ligne.beneficiary())
                    && ligne.beneficiaryName().equals(maire.joueur().getGameProfile().getName())
                    && ligne.author().kind() == RecordAuthor.Kind.MAYOR && maire.uuid().equals(ligne.author().id()),
                    "ligne de dépense : " + ligne + " " + ligne.author());
            helper.assertTrue(avis(chef) == 1, "l'équipe connectée est prévenue une fois");
            helper.assertTrue(avis(citoyen) == 0 && avis(maire) == 0, "ni le citoyen ni le maire");
            helper.succeed();
        }
    }

    /** 640 puis 640 du même auteur le même jour : un seul avis, à la seconde dépense qui franchit le seuil. */
    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void uneDepenseDecoupeePrevientUneFois(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("al_d_chef");
            JoueurDeTest maire = e.maire("al_d_maire");
            e.tresorPret(chef, 15, maire);
            chef.clesRecues();
            { Result r = e.retirer(maire, Coin.SILVER, 64, "première " + e.sfx); helper.assertTrue(r == Result.DONE, "640 cuivres" + " : " + r); }
            helper.assertTrue(avis(chef) == 0, "640 : sous le seuil, rien");
            helper.assertTrue(e.registre().spentToday(maire.uuid(), dev.oneforallsurvival.economy.EconomyClock.now())
                    == 640L, "le total du jour se relit du registre");
            { Result r = e.retirer(maire, Coin.SILVER, 64, "seconde " + e.sfx); helper.assertTrue(r == Result.DONE, "640 cuivres de plus" + " : " + r); }
            helper.assertTrue(avis(chef) == 1, "le total passe 1 000 (1 280) : un avis");
            { Result r = e.retirer(maire, Coin.GOLD, 1, "troisième " + e.sfx); helper.assertTrue(r == Result.DONE, "100 cuivres de plus" + " : " + r); }
            helper.assertTrue(avis(chef) == 0, "déjà franchi : pas un second avis");
            helper.assertTrue(e.tete().amount() == 100L, "chaque dépense a sa ligne : " + e.tete());
            helper.succeed();
        }
    }

    /** Deux auteurs différents ne s'additionnent pas : 640 de l'un, 640 de l'autre, aucun avis. */
    @GameTest(template = "test/plancher", batch = LOT_3)
    public static void lesDepensesDeDeuxAuteursNeSAdditionnentPas(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("al_x_chef");
            JoueurDeTest maire = e.maire("al_x_maire");
            e.tresorPret(chef, 12, maire, chef);
            chef.clesRecues();
            { Result r = e.retirer(chef, Coin.SILVER, 64, "équipe " + e.sfx); helper.assertTrue(r == Result.DONE, "640 par l'équipe" + " : " + r); }
            { Result r = e.retirer(maire, Coin.SILVER, 64, "maire " + e.sfx); helper.assertTrue(r == Result.DONE, "640 par le maire" + " : " + r); }
            helper.assertTrue(avis(chef) == 0, "chacun sous le seuil : aucun avis");
            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.author().kind() == RecordAuthor.Kind.MAYOR && ligne.amount() == 640L,
                    "la ligne du maire : " + ligne);
            helper.succeed();
        }
    }

    /** Un seuil à 0 coupe l'alerte : la dépense s'inscrit quand même. */
    @GameTest(template = "test/plancher", batch = LOT_4)
    public static void seuilCoupeAucunAvis(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.equipe("al_z_chef");
            JoueurDeTest maire = e.maire("al_z_maire");
            e.tresorPret(chef, 12, maire);
            chef.clesRecues();
            reglageSeuil().set(0L);
            try {
                { Result r = e.retirer(maire, Coin.GOLD, 10, "sans alerte " + e.sfx); helper.assertTrue(r == Result.DONE, "retrait de 1 000" + " : " + r); }
            } finally {
                reglageSeuil().set(1_000L);
            }
            helper.assertTrue(avis(chef) == 0, "seuil à 0 : aucun avis");
            helper.assertTrue(e.tete().amount() == 1_000L && e.tete().subject().equals(RecordSubject.TREASURY_SPEND.name()),
                    "la ligne est écrite : " + e.tete());
            helper.succeed();
        }
    }
}
