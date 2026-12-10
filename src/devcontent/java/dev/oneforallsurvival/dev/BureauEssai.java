package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Le décor commun des essais du bureau du maire : une aire close, des joueurs, le bureau posé et ouvert par le vrai
 * clic. Maire, équipe, trésor (pièces et emplacement) sont rendus à la fermeture, même si l'essai échoue.
 */
final class BureauEssai implements AutoCloseable {

    static final BlockPos BUREAU = new BlockPos(1, 0, 1);
    private static final Vec3 JOUEUR = new Vec3(4.5, 0, 4.5);

    final GameTestHelper helper;
    final String sfx = ImpotGameTests.suffixe();
    private final List<JoueurDeTest> joueurs = new ArrayList<>();
    private final List<GameProfile> equipe = new ArrayList<>();
    private final List<UUID> uuids = new ArrayList<>();
    private final Optional<UUID> maireAvant;
    private final EnumMap<Coin, Long> soldeAvant;
    private final Optional<GlobalPos> bureauAvant;

    BureauEssai(GameTestHelper helper) {
        this.helper = helper;
        EtalStockGameTests.boite(helper);
        this.maireAvant = livre().mayor();
        this.soldeAvant = tresor().balance();
        this.bureauAvant = tresor().position();
        bureauAvant.ifPresent(tresor()::clearPosition);
    }

    MinecraftServer serveur() {
        return helper.getLevel().getServer();
    }

    RoleBook livre() {
        return RoleSavedData.get(serveur()).book();
    }

    TreasuryAccount tresor() {
        return TreasuryAccount.get(serveur());
    }

    TownRecord registre() {
        return TownRecord.get(serveur());
    }

    /** La dernière ligne du registre public. */
    TownRecord.Entry tete() {
        return registre().latest(1).get(0);
    }

    /** Le numéro de la dernière ligne du registre (0 s'il est vide) : il ne bouge pas sur un refus. */
    long dernier() {
        return registre().lastSeq();
    }

    JoueurDeTest citoyen(String court) {
        return citoyenNomme(court + "_" + sfx);
    }

    /** Un citoyen de ce nom exact (reconnexion, noms ambigus). */
    JoueurDeTest citoyenNomme(String nom) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
        revenirAuPoint(j);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        joueurs.add(j);
        uuids.add(j.uuid());
        EconomyLedger.get(serveur()).markStartingGiven(j.uuid());
        livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        return j;
    }

    void revenirAuPoint(JoueurDeTest j) {
        Vec3 ici = helper.absoluteVec(JOUEUR);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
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
        return j;
    }

    /** Le trésor ne tient plus que ces pièces d'or. */
    void tresorEnOr(long or) {
        TreasuryAccount compte = tresor();
        for (Coin coin : Coin.values()) {
            compte.remove(coin, compte.count(coin));
        }
        compte.add(Coin.GOLD, or);
    }

    /** L'équipe pose le bureau, puis chaque joueur de {@code ouvrants} l'ouvre par un vrai clic droit. */
    void ouvrirBureau(JoueurDeTest... ouvrants) {
        JoueurDeTest poseur = equipe("bu_pose");
        ServerPlayer p = poseur.joueur();
        helper.setBlock(BUREAU, Blocks.AIR);
        ItemStack pile = new ItemStack(EconomyRegistry.TREASURY_ITEM.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = helper.absolutePos(BUREAU.below());
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
        InteractionResult r = pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
        helper.assertTrue(r.consumesAction() && helper.getBlockState(BUREAU).is(EconomyRegistry.TREASURY.get()),
                "le bureau devait se poser : " + r);
        for (JoueurDeTest ouvrant : ouvrants) {
            ServerPlayer o = ouvrant.joueur();
            BlockPos abs = helper.absolutePos(BUREAU);
            BlockHitResult clic = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
            o.gameMode.useItemOn(o, o.serverLevel(), o.getItemInHand(InteractionHand.MAIN_HAND),
                    InteractionHand.MAIN_HAND, clic);
            helper.assertTrue(o.containerMenu instanceof TreasuryMenu, "le bureau s'ouvre pour " + o.getName());
        }
    }

    static long porte(JoueurDeTest j) {
        return EtalStockGameTests.valeurPortee(j);
    }

    static long valeur(EnumMap<Coin, Long> pieces) {
        return CoinMath.valueOf(pieces);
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
        helper.setBlock(BUREAU, Blocks.AIR);
        TreasuryAccount compte = tresor();
        compte.position().ifPresent(compte::clearPosition);
        bureauAvant.ifPresent(compte::setPosition);
        for (Coin coin : Coin.values()) {
            compte.remove(coin, compte.count(coin));
            compte.add(coin, soldeAvant.get(coin));
        }
        EtalStockGameTests.boite(helper);
    }
}
