package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.substance.CharcoalItem;
import dev.oneforallsurvival.substance.DrugTestKind;
import dev.oneforallsurvival.substance.DrugTests;
import dev.oneforallsurvival.substance.Intoxication;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import dev.oneforallsurvival.substance.Substances;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Lot S4 des substances : dépistage de la police et charbon actif du médecin. */
@GameTestHolder("substances")
@PrefixGameTestTemplate(false)
public final class DepistageGameTests {

    private DepistageGameTests() {}

    private static JoueurDeTest join(GameTestHelper helper, String name, String role, double x) {
        Vec3 here = helper.absoluteVec(new Vec3(x, 2.0, 2.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), name, here);
        j.joueur().teleportTo(here.x, here.y, here.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        j.joueur().getInventory().clearContent();
        j.joueur().removeAllEffects();
        j.joueur().getPersistentData().remove(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        return j;
    }

    private static void leave(GameTestHelper helper, JoueurDeTest... players) {
        for (JoueurDeTest j : players) {
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            j.quitter();
        }
    }

    /** Le texte du dernier procès-verbal du sac. */
    private static String report(ServerPlayer police) {
        for (int i = police.getInventory().getContainerSize() - 1; i >= 0; i--) {
            ItemStack stack = police.getInventory().getItem(i);
            if (stack.is(Items.WRITTEN_BOOK)) {
                String text = stack.getTag().getList("pages", 8).getString(0);
                police.getInventory().setItem(i, ItemStack.EMPTY);
                return text;
            }
        }
        return "";
    }

    @GameTest(template = "test/plancher", batch = "depistage")
    public static void leDepistageLitCeQueLeServeurANote(GameTestHelper helper) {
        JoueurDeTest officer = join(helper, "S4Police", RoleBook.POLICE_ROLE_ID, 2.0);
        JoueurDeTest suspect = join(helper, "S4Suspect", RoleBook.DEFAULT_ROLE_ID, 3.0);
        ServerPlayer police = officer.joueur();
        ServerPlayer target = suspect.joueur();
        try {
            // Rien pris : toujours négatif.
            helper.assertTrue(DrugTests.test(police, target, DrugTestKind.SALIVA) == DrugTests.Outcome.ASKED, "demande");
            helper.assertTrue(DrugTests.answer(target, DrugTests.pendingCode(target), true), "acceptée");
            String clean = report(police);
            helper.assertTrue(clean.contains("herbe-songe : négatif") && clean.contains("poussière d'épave : négatif"),
                    "jamais de faux positif : " + clean);
            // Une dose : positive dans l'heure, négative après.
            long[] now = {System.currentTimeMillis()};
            dev.oneforallsurvival.economy.EconomyClock.setClock(() -> now[0]);
            try {
                Substances.sniff(target);
                Intoxication.drink(target, 2);
                DrugTests.test(police, target, DrugTestKind.SALIVA);
                DrugTests.answer(target, DrugTests.pendingCode(target), true);
                String dirty = report(police);
                helper.assertTrue(dirty.contains("poussière d'épave : positif") && dirty.contains("herbe-songe : négatif"),
                        "positif dans l'heure : " + dirty);
                DrugTests.test(police, target, DrugTestKind.BREATH);
                DrugTests.answer(target, DrugTests.pendingCode(target), true);
                String breath = report(police);
                helper.assertTrue(breath.contains("palier 2 sur 5"), "éthylotest : " + breath);
                now[0] += Substances.HOUR_MILLIS + 1;
                DrugTests.test(police, target, DrugTestKind.SALIVA);
                DrugTests.answer(target, DrugTests.pendingCode(target), true);
                helper.assertTrue(report(police).contains("poussière d'épave : négatif"), "négatif après une heure");
            } finally {
                dev.oneforallsurvival.economy.EconomyClock.reset();
            }
            helper.succeed();
        } finally {
            leave(helper, officer, suspect);
        }
    }

    private static boolean journal(GameTestHelper helper, ServerPlayer target, PoliceAction action) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .anyMatch(e -> e.action() == action && target.getUUID().equals(e.target()));
    }

    @GameTest(template = "test/plancher", batch = "depistage_refus")
    public static void leRefusSInscritEtUnMenottéNePeutPasRefuser(GameTestHelper helper) {
        JoueurDeTest officer = join(helper, "S4Police2", RoleBook.POLICE_ROLE_ID, 2.0);
        JoueurDeTest suspect = join(helper, "S4Refus", RoleBook.DEFAULT_ROLE_ID, 3.0);
        JoueurDeTest citizen = join(helper, "S4Citoyen", RoleBook.DEFAULT_ROLE_ID, 4.0);
        ServerPlayer police = officer.joueur();
        ServerPlayer target = suspect.joueur();
        try {
            helper.assertTrue(DrugTests.test(citizen.joueur(), target, DrugTestKind.BREATH)
                    == DrugTests.Outcome.NOT_POLICE, "un citoyen ne dépiste pas");
            target.teleportTo(police.getX() + 3, police.getY(), police.getZ());
            helper.assertTrue(DrugTests.test(police, target, DrugTestKind.BREATH) == DrugTests.Outcome.TOO_FAR,
                    "à moins de 2 blocs");
            target.teleportTo(police.getX() + 1, police.getY(), police.getZ());
            DrugTests.test(police, target, DrugTestKind.BREATH);
            DrugTests.answer(target, DrugTests.pendingCode(target), false);
            helper.assertTrue(journal(helper, target, PoliceAction.DRUG_TEST_REFUSED), "refus au journal");
            helper.assertTrue(report(police).isEmpty(), "aucun procès-verbal sur un refus");
            DrugTests.test(police, target, DrugTestKind.BREATH);
            DrugTests.expireNow(target);
            helper.assertTrue(DrugTests.pendingCode(target).isEmpty(), "le silence vaut refus");
            dev.oneforallsurvival.police.Restraint.write(target, new dev.oneforallsurvival.police.Restraint(
                    police.getUUID(), police.getGameProfile().getName(), 0L, new ItemStack(
                            dev.oneforallsurvival.police.PoliceRegistry.HANDCUFFS.get()), 0L));
            helper.assertTrue(DrugTests.test(police, target, DrugTestKind.BREATH) == DrugTests.Outcome.DONE,
                    "menotté : pas de refus possible");
            helper.assertTrue(report(police).contains("palier 0 sur 5"), "procès-verbal immédiat");
            dev.oneforallsurvival.police.Restraint.write(target, null);
            helper.succeed();
        } finally {
            leave(helper, officer, suspect, citizen);
        }
    }

    @GameTest(template = "test/plancher", batch = "depistage")
    public static void seulLeMédecinDonneLeCharbon(GameTestHelper helper) {
        JoueurDeTest doctor = join(helper, "S4Medecin", RoleBook.DOCTOR_ROLE_ID, 2.0);
        JoueurDeTest patient = join(helper, "S4Patient", RoleBook.DEFAULT_ROLE_ID, 3.0);
        JoueurDeTest citizen = join(helper, "S4Autre", RoleBook.DEFAULT_ROLE_ID, 4.0);
        ServerPlayer sick = patient.joueur();
        try {
            ItemStack dose = new ItemStack(SubstanceRegistry.ACTIVATED_CHARCOAL.get(), 2);
            helper.assertTrue(!CharcoalItem.give(doctor.joueur(), sick, dose) && dose.getCount() == 2,
                    "rien à soigner : rien n'est pris");
            Intoxication.drink(sick, 3);
            Substances.dream(sick, 3600);
            helper.assertTrue(!CharcoalItem.give(citizen.joueur(), sick, dose), "un citoyen ne le donne pas");
            helper.assertTrue(CharcoalItem.give(doctor.joueur(), sick, dose) && dose.getCount() == 1, "le médecin oui");
            helper.assertTrue(Intoxication.level(sick) == 0 && !sick.hasEffect(SubstanceRegistry.DREAM.get()),
                    "dégrisé");
            Intoxication.drink(sick, 1);
            helper.assertTrue(Intoxication.level(sick) == 1, "pris avant de boire, il n'empêche rien");
            helper.succeed();
        } finally {
            leave(helper, doctor, patient, citizen);
        }
    }
}
