package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le socle des blessures durables (lot M4, tâche 1) : l'état d'un joueur se sauve et se relit du disque, s'efface à la
 * mort, suit un clone sans mort, se guérit par {@code /medical cure} (équipe seule), et une ancienne sauvegarde ou une
 * donnée abîmée ne casse rien.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BlessuresSocleGameTests {

    private static final String LOT = "medecin_blessures";

    private BlessuresSocleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /** Un saignement et une fracture au bras, une infection au torse, les deux saignements restants ailleurs. */
    private static List<Wound> blesser(GameTestHelper helper, ServerPlayer p) {
        long now = helper.getLevel().getGameTime();
        List<Wound> wounds = List.of(new Wound(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, now, 4, 2),
                Wound.of(EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE, now),
                Wound.of(EnumPlayerPart.BODY, WoundKind.INFECTION, now));
        for (Wound w : wounds) {
            helper.assertTrue(BodyWounds.add(p, w), "ajouté : " + w);
        }
        return wounds;
    }

    private static void commande(GameTestHelper helper, String ligne) {
        var serveur = helper.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(), ligne);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unEtatSeSauveEtSeRelit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "bs_sauve", 2.5, 2.5);
            ServerPlayer p = j.joueur();
            List<Wound> wounds = blesser(helper, p);
            helper.assertTrue(BodyWounds.get(p).equals(wounds), "lus : " + BodyWounds.get(p));
            helper.assertTrue(BodyWounds.of(p, EnumPlayerPart.LEFT_ARM).size() == 2, "deux états au bras");
            String nom = p.getGameProfile().getName();
            j.quitter();
            JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new Vec3(2.5, 1, 2.5)), false, x -> {});
            try {
                List<Wound> relus = BodyWounds.get(retour.joueur());
                helper.assertTrue(relus.equals(wounds), "relus du disque : " + relus);
            } finally {
                BodyWounds.clear(retour.joueur());
                retour.quitter();
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMortEffaceTout(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "bs_mort", 2.5, 2.5).joueur();
            blesser(helper, p);
            commande(helper, "kill " + p.getGameProfile().getName());
            helper.assertTrue(p.isDeadOrDying(), "mort par /kill");
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "plus rien : " + BodyWounds.get(p));
            // Ce que le joueur qui réapparaît reçoit : la recopie des données persistantes.
            var neuf = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), p.getGameProfile());
            neuf.restoreFrom(p, false);
            helper.assertTrue(BodyWounds.get(neuf).isEmpty(), "rien après la réapparition : " + BodyWounds.get(neuf));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEtatSuitLeJoueurAuClone(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "bs_clone", 2.5, 2.5).joueur();
            List<Wound> wounds = blesser(helper, p);
            // Un clone sans mort (retour de l'End).
            var neuf = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), p.getGameProfile());
            neuf.restoreFrom(p, true);
            helper.assertTrue(BodyWounds.get(neuf).equals(wounds), "suit : " + BodyWounds.get(neuf));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCommandeDeLEquipeGuerit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "bs_cure", 2.5, 2.5);
            ServerPlayer p = j.joueur();
            String nom = p.getGameProfile().getName();
            List<Wound> wounds = blesser(helper, p);
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    p.createCommandSourceStack().withSuppressedOutput(), "medical cure " + nom);
            helper.assertTrue(BodyWounds.get(p).equals(wounds), "niveau 0 refusé : " + BodyWounds.get(p));
            commande(helper, "medical cure " + nom + " saignement");
            helper.assertTrue(BodyWounds.get(p).equals(wounds.subList(1, 3)), "saignement seul : " + BodyWounds.get(p));
            commande(helper, "medical cure " + nom + " infection");
            helper.assertTrue(BodyWounds.get(p).equals(wounds.subList(1, 2)), "puis infection : " + BodyWounds.get(p));
            commande(helper, "medical cure " + nom + " fracture");
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "puis fracture : " + BodyWounds.get(p));
            blesser(helper, p);
            commande(helper, "medical cure " + nom + " tout");
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "tout : " + BodyWounds.get(p));
            blesser(helper, p);
            commande(helper, "medical cure " + nom);
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "sans précision : " + BodyWounds.get(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneAncienneSauvegardeNEstPasCassee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "bs_vieux", 2.5, 2.5);
            ServerPlayer p = j.joueur();
            // Clé absente : le joueur d'avant M4.
            CompoundTag persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            persisted.remove(BodyWounds.KEY);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "clé absente : vide");
            helper.assertTrue(BodyWounds.remove(p, w -> true) == 0, "rien à retirer");
            // Une entrée inconnue (version future) et une entrée juste.
            CompoundTag inconnu = new CompoundTag();
            inconnu.putString("part", "TAIL");
            inconnu.putString("kind", "PLAGUE");
            CompoundTag juste = new CompoundTag();
            juste.putString("part", "LEFT_LEG");
            juste.putString("kind", "FRACTURE");
            ListTag liste = new ListTag();
            liste.add(inconnu);
            liste.add(juste);
            persisted.put(BodyWounds.KEY, liste);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
            String nom = p.getGameProfile().getName();
            j.quitter();
            JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new Vec3(2.5, 1, 2.5)), false, x -> {});
            try {
                List<Wound> relus = BodyWounds.get(retour.joueur());
                helper.assertTrue(relus.size() == 1 && relus.get(0).kind() == WoundKind.FRACTURE, "relus : " + relus);
                BodyWounds.clear(retour.joueur());
            } finally {
                retour.quitter();
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
