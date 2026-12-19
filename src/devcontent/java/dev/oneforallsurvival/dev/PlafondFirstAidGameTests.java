package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.CapabilityExtendedHealthSystem;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.healing.ItemHealing;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le soin ciblé avec les vrais objets (lot M1, tâche 3) : le pansement de First Aid posé sur soi par son propre écran
 * s'arrête au plafond des premiers secours (fait F5 : guérisseur retiré) ; un objet de Medical Remedies soigne la
 * partie choisie de la valeur convertie du relevé F7, et plus aucun soin vanilla réparti au hasard. First Aid est
 * obligatoire (les deux passes) ; Medical Remedies n'est chargé qu'avec le pack.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PlafondFirstAidGameTests {

    private static final String LOT = "medecin_plafond";
    private static final float EPS = 1e-4f;

    private PlafondFirstAidGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /**
     * Pansement de First Aid (4 soins de 1 point) posé sur un bras à 1 : le modèle tiqué de quoi finir le pansement,
     * le bras monte jusqu'à 4 (100 %, plus de plafond depuis le 19/12) et le pansement s'achève. Un bras déjà à 3,5
     * monte aussi jusqu'à 4 sans jamais baisser.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPansementDeFirstAidSurSoiMontePartieJusquAuMaximum(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = s.joueur("pf_j", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
            ServerPlayer p = j.joueur();
            AbstractPlayerDamageModel model = p.getCapability(CapabilityExtendedHealthSystem.INSTANCE).orElseThrow(
                    () -> new IllegalStateException("pas de modèle First Aid"));
            ItemStack bandage = SoinsReservesGameTests.pile(new ResourceLocation("firstaid", "bandage"), 1);
            ItemHealing objet = (ItemHealing) bandage.getItem();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 3.5f);
            model.LEFT_ARM.activeHealer = objet.createNewHealer(bandage);
            model.RIGHT_ARM.activeHealer = objet.createNewHealer(bandage);
            // Le tic du serveur appelle enforceFirstAidCap après le tic des joueurs ; le joueur d'essai n'est pas tiqué.
            for (int i = 0; i < 4 * 400 + 40; i++) {
                model.tick(p.level(), p);
                TreatmentService.enforceFirstAidCap(p);
                float bras = FirstAidBody.part(p, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
                helper.assertTrue(bras <= 4f + EPS, "bras gauche au-delà du maximum au tic " + i + " : " + bras);
            }
            List<PartState> parts = FirstAidBody.parts(p);
            float gauche = FirstAidBody.part(p, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
            float droit = FirstAidBody.part(p, EnumPlayerPart.RIGHT_ARM).orElseThrow().current();
            helper.assertTrue(Math.abs(gauche - 4f) < EPS, "bras gauche plein (4) : " + parts);
            helper.assertTrue(Math.abs(droit - 4f) < EPS, "bras droit de 3,5 à 4 : aucune baisse : " + parts);
            helper.assertTrue(model.LEFT_ARM.activeHealer == null && model.RIGHT_ARM.activeHealer == null,
                    "pansements retirés");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /**
     * Un vrai bandage de Medical Remedies sur soi : le soin ciblé s'ouvre (l'objet ne commence pas son usage), la jambe
     * gauche choisie monte de 2,4 points (12 points de vie vanilla convertis), aucune autre partie ne bouge, la pile perd
     * un exemplaire à la fin.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unObjetDeMedicalRemediesSoigneLaPartie(GameTestHelper helper) {
        if (!ModList.get().isLoaded("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("pf_j", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        ResourceLocation bandages = new ResourceLocation("marbledsfirstaid", "bandages");
        var avant = new java.util.concurrent.atomic.AtomicReference<List<PartState>>();
        helper.startSequence()
                .thenExecute(() -> {
                    ServerPlayer p = j.joueur();
                    FirstAidBody.set(p, EnumPlayerPart.LEFT_LEG, 0f);
                    FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 1f);
                    avant.set(SoinsGameTests.autres(j, EnumPlayerPart.LEFT_LEG));
                    SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(bandages, 3));
                    j.soinsOuvertsRecus();
                    SoinsReservesGameTests.utiliser(p);
                    helper.assertTrue(!p.isUsingItem(), "Medical Remedies ne commence pas son usage");
                    var ouverts = j.soinsOuvertsRecus();
                    helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).useTicks() == 30
                            && ouverts.get(0).parts().size() == 8, "soin ouvert sur soi : " + ouverts);
                    helper.assertTrue(TreatmentService.choose(p, j.uuid(), EnumPlayerPart.LEFT_LEG,
                            InteractionHand.MAIN_HAND, bandages), "le soin part");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        float jambe = SoinsGameTests.vie(j, EnumPlayerPart.LEFT_LEG);
                        helper.assertTrue(Math.abs(jambe - 2.4f) < EPS, "jambe gauche 0 → 2,4 : " + jambe);
                        helper.assertTrue(SoinsGameTests.autres(j, EnumPlayerPart.LEFT_LEG).equals(avant.get()),
                                "aucune autre partie ne bouge : " + FirstAidBody.parts(j.joueur()));
                        helper.assertTrue(j.joueur().getMainHandItem().getCount() == 2,
                                "un bandage consommé : " + j.joueur().getMainHandItem());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
