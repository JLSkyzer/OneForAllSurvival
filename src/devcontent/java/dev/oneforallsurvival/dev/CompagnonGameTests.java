package dev.oneforallsurvival.dev;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.companion.CompanionEntity;
import dev.oneforallsurvival.companion.CompanionKind;
import dev.oneforallsurvival.companion.CompanionManager;
import dev.oneforallsurvival.companion.CompanionRegistry;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Les compagnons : bascule par commande, suivi du joueur, aucune prise aux dégâts, pas de compagnon sans joueur. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CompagnonGameTests {

    private static final AABB TOUT = new AABB(-30000, -64, -30000, 30000, 400, 30000);

    private CompagnonGameTests() {}

    private static List<CompanionEntity> compagnons(ServerLevel monde, ServerPlayer joueur, CompanionKind genre) {
        List<CompanionEntity> trouves = new java.util.ArrayList<>();
        trouves.addAll(monde.getEntities(CompanionRegistry.COMPANION.get(),
                c -> joueur.getUUID().equals(c.ownerId()) && c.kind() == genre && !c.isRemoved()));
        return trouves;
    }

    private static CommandSourceStack source(ServerPlayer joueur, int niveau) {
        return joueur.createCommandSourceStack().withPermission(niveau);
    }

    private static int lancer(ServerPlayer joueur, int niveau, String commande) throws CommandSyntaxException {
        return joueur.getServer().getCommands().getDispatcher().execute(commande, source(joueur, niveau));
    }

    @GameTest(template = "test/plancher", batch = "compagnon_bascule")
    public static void laCommandeFaitApparaitreEtDisparaitre(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        JoueurDeTest jt = JoueurDeTest.rejoindre(monde, "Capitaine", Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))));
        ServerPlayer joueur = jt.joueur();
        try {
            lancer(joueur, 2, "compagnon anya");
            helper.assertTrue(compagnons(monde, joueur, CompanionKind.ANYA).size() == 1, "un seul compagnon après la première commande");
            lancer(joueur, 2, "compagnon rudeus");
            helper.assertTrue(compagnons(monde, joueur, CompanionKind.RUDEUS).size() == 1, "un autre personnage s'ajoute au premier");
            helper.assertTrue(compagnons(monde, joueur, CompanionKind.ANYA).size() == 1, "le premier est toujours là");
            lancer(joueur, 2, "compagnon anya");
            helper.assertTrue(compagnons(monde, joueur, CompanionKind.ANYA).isEmpty(), "la deuxième commande le fait disparaître");
            helper.assertTrue(compagnons(monde, joueur, CompanionKind.RUDEUS).size() == 1, "l'autre reste");
            compagnons(monde, joueur, CompanionKind.RUDEUS).forEach(CompanionEntity::discard);
        } catch (CommandSyntaxException e) {
            helper.fail("commande refusée : " + e.getMessage());
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "compagnon_droits")
    public static void seulLeStaffPeutLaLancer(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        JoueurDeTest jt = JoueurDeTest.rejoindre(monde, "Passant", Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))));
        ServerPlayer joueur = jt.joueur();
        boolean refuse = false;
        try {
            lancer(joueur, 0, "compagnon roxy");
        } catch (CommandSyntaxException e) {
            refuse = true;
        }
        helper.assertTrue(refuse, "un joueur ordinaire n'a pas accès à /compagnon");
        helper.assertTrue(compagnons(monde, joueur, CompanionKind.ROXY).isEmpty(), "rien n'est apparu");
        try {
            helper.assertTrue(lancer(joueur, 2, "compagnon inconnu") == 0, "un nom inconnu est refusé sans rien créer");
            helper.assertTrue(lancer(joueur, 2, "compagnon ROXY") == 1, "le nom ne dépend pas des majuscules");
        } catch (CommandSyntaxException e) {
            helper.fail("commande refusée : " + e.getMessage());
        }
        compagnons(monde, joueur, CompanionKind.ROXY).forEach(CompanionEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "compagnon_cible")
    public static void laCommandePeutViserUnAutreJoueur(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        Vec3 depart = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        ServerPlayer staff = JoueurDeTest.rejoindre(monde, "Staff", depart).joueur();
        ServerPlayer cible = JoueurDeTest.rejoindre(monde, "Cible", depart).joueur();
        try {
            lancer(staff, 2, "compagnon sylphiette Cible");
        } catch (CommandSyntaxException e) {
            helper.fail("commande refusée : " + e.getMessage());
        }
        helper.assertTrue(compagnons(monde, cible, CompanionKind.SYLPHIETTE).size() == 1, "le compagnon suit le joueur visé");
        helper.assertTrue(compagnons(monde, staff, CompanionKind.SYLPHIETTE).isEmpty(), "pas celui qui a tapé la commande");
        compagnons(monde, cible, CompanionKind.SYLPHIETTE).forEach(CompanionEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "compagnon_degats")
    public static void rienNeLeBlesseNiNeLePousse(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        ServerPlayer joueur = JoueurDeTest.rejoindre(monde, "Cogneur",
                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)))).joueur();
        CompanionEntity c = CompanionManager.spawn(joueur, CompanionKind.RUDEUS);
        float avant = c.getHealth();
        helper.assertFalse(c.hurt(monde.damageSources().playerAttack(joueur), 10.0F), "un coup de joueur ne passe pas");
        helper.assertFalse(c.hurt(monde.damageSources().explosion(null, null), 50.0F), "une explosion non plus");
        helper.assertFalse(c.hurt(monde.damageSources().lava(), 50.0F), "ni la lave");
        helper.assertTrue(c.getHealth() == avant, "sa vie n'a pas bougé");
        helper.assertFalse(c.isPushable(), "on ne le pousse pas");
        helper.assertFalse(c.isPickable(), "on ne le vise pas");
        helper.assertTrue(c.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) == null,
                "il n'a aucune force d'attaque");
        c.discard();
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "compagnon_suivi", timeoutTicks = 400)
    public static void ilRejointSonJoueurQuandOnS_eloigne(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        ServerPlayer joueur = JoueurDeTest.rejoindre(monde, "Marcheur",
                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)))).joueur();
        CompanionEntity c = CompanionManager.spawn(joueur, CompanionKind.ANYA);
        helper.assertTrue(c.distanceTo(joueur) < 3.0F, "il apparaît à côté de son joueur");
        // le joueur part loin, d'un coup : le compagnon doit le rattraper (téléportation au-delà de 18 blocs)
        joueur.teleportTo(monde, joueur.getX() + 30, joueur.getY(), joueur.getZ(), joueur.getYRot(), 0.0F);
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(!c.isRemoved(), "il est toujours là");
            helper.assertTrue(c.distanceTo(joueur) < 8.0F, "il a rejoint son joueur : " + c.distanceTo(joueur) + " blocs");
            c.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = "compagnon_orphelin", timeoutTicks = 100)
    public static void sansSonJoueurIlDisparait(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        CompanionEntity c = CompanionRegistry.COMPANION.get().create(monde);
        c.setKind(CompanionKind.ROXY);
        c.setOwner(UUID.randomUUID());   // un joueur qui n'est pas en ligne
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        c.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        monde.addFreshEntity(c);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(c.isRemoved(), "un compagnon sans joueur en ligne s'en va");
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = "compagnon_memoire")
    public static void saSauvegardeGardeLePersonnageEtSonJoueur(GameTestHelper helper) {
        ServerLevel monde = helper.getLevel();
        ServerPlayer joueur = JoueurDeTest.rejoindre(monde, "Archiviste",
                Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)))).joueur();
        CompanionEntity c = CompanionManager.spawn(joueur, CompanionKind.SYLPHIETTE);
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        c.addAdditionalSaveData(tag);
        CompanionEntity relu = CompanionRegistry.COMPANION.get().create(monde);
        relu.readAdditionalSaveData(tag);
        helper.assertTrue(relu.kind() == CompanionKind.SYLPHIETTE, "le personnage revient");
        helper.assertTrue(joueur.getUUID().equals(relu.ownerId()), "le joueur revient");
        helper.assertTrue(Math.abs(relu.getDimensions(net.minecraft.world.entity.Pose.STANDING).height - CompanionKind.SYLPHIETTE.height()) < 1.0e-4F,
                "sa taille est celle du personnage");
        c.discard();
        helper.succeed();
    }
}
