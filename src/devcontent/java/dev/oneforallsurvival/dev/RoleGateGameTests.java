package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La réserve de rôle généralisée (lot M1, tâche 1) : le médecin et tout rôle passent par {@link RoleGate#canDoWork},
 * qui refuse un faux joueur, laisse passer l'équipe (niveau 2) et garde à l'ingénieur ses droits d'avant.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RoleGateGameTests {

    private static final String LOT = "medecin_roles";

    /** Ce que l'essai a changé, rendu par {@link #ranger} (à la fin de l'essai, et après le lot s'il a échoué). */
    private static final List<Runnable> A_RENDRE = new ArrayList<>();

    private RoleGateGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        ranger();
    }

    private static void ranger() {
        for (int i = A_RENDRE.size() - 1; i >= 0; i--) {
            A_RENDRE.get(i).run();
        }
        A_RENDRE.clear();
    }

    /** Un joueur d'essai au rôle donné, rendu citoyen et déconnecté au rangement. */
    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        MinecraftServer serveur = helper.getLevel().getServer();
        String suffixe = Long.toString(System.nanoTime(), 36);
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(),
                nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5)),
                helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        UUID uuid = j.uuid();
        RoleBook livre = RoleSavedData.get(serveur).book();
        livre.assign(uuid, role);
        A_RENDRE.add(() -> {
            if (j.connecte()) {
                j.quitter();
            }
            RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
        });
        return j;
    }

    private static void equipe(GameTestHelper helper, JoueurDeTest j) {
        MinecraftServer serveur = helper.getLevel().getServer();
        serveur.getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(), 2, false));
        A_RENDRE.add(() -> serveur.getPlayerList().getOps().remove(j.joueur().getGameProfile()));
    }

    /**
     * Un faux joueur (déployeur, automate) au nom d'un médecin, même de l'équipe, n'est jamais médecin ; le vrai l'est ;
     * un citoyen est refusé avec le message du médecin, une seule fois par geste.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unFauxJoueurNEstJamaisMedecin(GameTestHelper helper) {
        try {
            JoueurDeTest medecin = joueur(helper, "rg_m", RoleBook.DOCTOR_ROLE_ID);
            equipe(helper, medecin);
            JoueurDeTest citoyen = joueur(helper, "rg_c", RoleBook.DEFAULT_ROLE_ID);
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(medecin.uuid(), "[Deployeur]"));
            helper.assertTrue(RoleGate.isDoctor(RoleSavedData.get(helper.getLevel().getServer()).book(), faux.getUUID()),
                    "le registre voit bien le rôle de médecin sous cet identifiant");
            helper.assertTrue(!RoleGate.canDoWork(faux, RoleBook.DOCTOR_ROLE_ID), "faux joueur : refusé");
            helper.assertTrue(!RoleGate.canDoDoctorWork(faux), "faux joueur : pas médecin");
            helper.assertTrue(!RoleGate.require(faux, RoleBook.DOCTOR_ROLE_ID, RoleGate.DOCTOR_ONLY_KEY),
                    "faux joueur : require refuse");
            helper.assertTrue(!RoleGate.canDoEngineerWork(faux), "faux joueur : pas ingénieur non plus");

            helper.assertTrue(RoleGate.canDoDoctorWork(medecin.joueur()), "le vrai médecin soigne");
            medecin.clesRecues();
            helper.assertTrue(RoleGate.requireDoctor(medecin.joueur()), "le vrai médecin passe");
            helper.assertTrue(!medecin.clesRecues().contains(RoleGate.DOCTOR_ONLY_KEY), "aucun refus pour lui");

            citoyen.clesRecues();
            helper.assertTrue(!RoleGate.canDoDoctorWork(citoyen.joueur()), "un citoyen ne soigne pas");
            helper.assertTrue(!RoleGate.requireDoctor(citoyen.joueur()), "un citoyen est refusé");
            List<String> cles = citoyen.clesRecues();
            helper.assertTrue(cles.stream().filter(RoleGate.DOCTOR_ONLY_KEY::equals).count() == 1,
                    "un refus, dit une fois : " + cles);
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /** L'équipe (niveau 2) fait le travail de tout rôle, médecin, ingénieur ou rôle créé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEquipeContourne(GameTestHelper helper) {
        try {
            JoueurDeTest membre = joueur(helper, "rg_e", RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!RoleGate.canDoDoctorWork(membre.joueur()), "avant : citoyen sans droit");
            equipe(helper, membre);
            helper.assertTrue(membre.joueur().hasPermissions(2), "niveau 2");
            helper.assertTrue(RoleGate.canDoDoctorWork(membre.joueur()), "l'équipe soigne");
            helper.assertTrue(RoleGate.canDoWork(membre.joueur(), "agriculteur"), "l'équipe fait le travail de l'agriculteur");
            helper.assertTrue(RoleGate.canDoEngineerWork(membre.joueur()), "l'équipe fait le travail de l'ingénieur");
            membre.clesRecues();
            helper.assertTrue(RoleGate.requireDoctor(membre.joueur()), "require laisse passer l'équipe");
            helper.assertTrue(membre.clesRecues().isEmpty(), "aucun refus");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /** Témoin : l'ingénieur, le citoyen et l'équipe gardent exactement leurs droits d'ingénierie d'avant. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lIngenieurGardeSesDroits(GameTestHelper helper) {
        try {
            JoueurDeTest ingenieur = joueur(helper, "rg_i", RoleBook.ENGINEER_ROLE_ID);
            JoueurDeTest citoyen = joueur(helper, "rg_c", RoleBook.DEFAULT_ROLE_ID);
            JoueurDeTest medecin = joueur(helper, "rg_m", RoleBook.DOCTOR_ROLE_ID);
            JoueurDeTest membre = joueur(helper, "rg_e", RoleBook.DEFAULT_ROLE_ID);
            equipe(helper, membre);
            helper.assertTrue(RoleGate.canDoEngineerWork(ingenieur.joueur()), "l'ingénieur travaille");
            helper.assertTrue(!RoleGate.canDoDoctorWork(ingenieur.joueur()), "l'ingénieur ne soigne pas");
            helper.assertTrue(!RoleGate.canDoEngineerWork(citoyen.joueur()), "le citoyen ne travaille pas");
            helper.assertTrue(!RoleGate.canDoEngineerWork(medecin.joueur()), "le médecin n'est pas ingénieur");
            helper.assertTrue(RoleGate.canDoEngineerWork(membre.joueur()), "l'équipe travaille");
            citoyen.clesRecues();
            helper.assertTrue(!RoleGate.requireEngineer(citoyen.joueur()), "le citoyen est refusé");
            List<String> cles = citoyen.clesRecues();
            helper.assertTrue(cles.stream().filter(RoleGate.ENGINEER_ONLY_KEY::equals).count() == 1
                    && !cles.contains(RoleGate.DOCTOR_ONLY_KEY), "le message de l'ingénieur, une fois : " + cles);
            helper.succeed();
        } finally {
            ranger();
        }
    }
}
