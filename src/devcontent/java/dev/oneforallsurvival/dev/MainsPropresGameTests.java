package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.soigner;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les mains propres (lot M4, tâche 6) : le geste au lavabo et au distributeur de gel (avec le pack ; sans lui, le bloc
 * d'essai du tag), et ce qu'elles changent au risque quand on soigne une plaie ouverte.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MainsPropresGameTests {

    private static final String LOT = "medecin_infection_mains";
    private static final ResourceLocation MAKESHIFT = new ResourceLocation("oneforallsurvival", "makeshift_bandage");

    private MainsPropresGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        InfectionDEssai.jamais();
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    private static void cliquer(GameTestHelper helper, ServerPlayer p, BlockPos ici) {
        BlockPos pos = helper.absolutePos(ici);
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leLavageDonneLesMainsPropres(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos ici = new BlockPos(5, 1, 5);
        try {
            ServerPlayer p = joueur(s, "ma_lave", RoleBook.DEFAULT_ROLE_ID, 4.5).joueur();
            List<Block> lavabos = new ArrayList<>(List.of(Blocks.LODESTONE));
            if (ModList.get().isLoaded("hospitals")) {
                for (String nom : new String[] {"scrub_sink", "hand_sanitiser_dispenser"}) {
                    lavabos.add(ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom)));
                }
            }
            for (Block bloc : lavabos) {
                helper.setBlock(ici, bloc);
                for (ItemStack main : new ItemStack[] {ItemStack.EMPTY, new ItemStack(Items.COBBLESTONE, 3)}) {
                    p.removeAllEffects();
                    dev.oneforallsurvival.medical.MedicalEffects.remove(p, MedicalRegistry.CLEAN_HANDS.get());
                    p.setItemInHand(InteractionHand.MAIN_HAND, main.copy());
                    cliquer(helper, p, ici);
                    MobEffectInstance propre = p.getEffect(MedicalRegistry.CLEAN_HANDS.get());
                    helper.assertTrue(propre != null
                            && propre.getDuration() == MedicalConfig.cleanHandsMinutes() * 1200,
                            "mains propres au " + bloc + " avec " + main);
                    helper.assertTrue(p.getMainHandItem().getCount() == main.getCount()
                            && helper.getBlockState(ici.above()).isAir(), "rien de posé au " + bloc);
                }
                p.removeAllEffects();
                helper.assertTrue(p.hasEffect(MedicalRegistry.CLEAN_HANDS.get()), "le lait ne salit pas");
            }
            dev.oneforallsurvival.medical.MedicalEffects.remove(p, MedicalRegistry.CLEAN_HANDS.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setShiftKeyDown(true);
            cliquer(helper, p, ici);
            p.setShiftKeyDown(false);
            helper.assertTrue(!p.hasEffect(MedicalRegistry.CLEAN_HANDS.get()), "accroupi : geste ordinaire");
        } finally {
            helper.setBlock(ici, Blocks.AIR);
            s.ranger();
        }
        helper.succeed();
    }

    /** Jet 0,05 : au-dessus de la chance de base (0,02), sous la chance des mains sales (0,06). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void desMainsSalesAugmententLeRisque(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = joueur(s, "ma_soi", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "ma_pat", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            InfectionService.useRolls(() -> 0.05);
            soignant.joueur().addEffect(new MobEffectInstance(MedicalRegistry.CLEAN_HANDS.get(), 6000));
            plaie(p, EnumPlayerPart.LEFT_ARM);
            soigner(helper, soignant, patient, EnumPlayerPart.LEFT_ARM, MAKESHIFT);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "mains propres");

            dev.oneforallsurvival.medical.MedicalEffects.remove(soignant.joueur(), MedicalRegistry.CLEAN_HANDS.get());
            plaie(p, EnumPlayerPart.RIGHT_ARM);
            soigner(helper, soignant, patient, EnumPlayerPart.RIGHT_ARM, MAKESHIFT);
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.RIGHT_ARM), "mains sales");

            // Sans plaie ouverte, les mains ne comptent pas.
            InfectionService.useRolls(() -> 0.0);
            dev.oneforallsurvival.medical.FirstAidBody.set(p, EnumPlayerPart.LEFT_LEG, 1f);
            soigner(helper, soignant, patient, EnumPlayerPart.LEFT_LEG, MAKESHIFT);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_LEG), "pas de plaie, pas d'infection");
        } finally {
            InfectionDEssai.jamais();
            s.ranger();
        }
        helper.succeed();
    }

    private static void plaie(ServerPlayer p, EnumPlayerPart part) {
        dev.oneforallsurvival.medical.FirstAidBody.set(p, part, 1f);
        BodyWounds.add(p, Wound.of(part, WoundKind.BLEED_LIGHT, p.server.overworld().getGameTime()));
    }
}
