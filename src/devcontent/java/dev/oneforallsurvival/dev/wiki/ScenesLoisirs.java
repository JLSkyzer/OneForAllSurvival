package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.smoking.hookah.HookahBlock;
import dev.oneforallsurvival.smoking.hookah.HookahBlockEntity;
import dev.oneforallsurvival.smoking.hookah.HookahCharge;
import dev.oneforallsurvival.smoking.hookah.HookahRegistry;
import dev.oneforallsurvival.dev.FilmTournage;
import dev.oneforallsurvival.dev.JoueurDeTest;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le chapitre « Loisirs » du wiki : la chicha (features 124 à 128 et 139). Les trois modèles, leurs couleurs, la charge
 * par de vrais clics de Robin, des fumeurs simulés reliés à la grande chicha et un nuage de fumée.
 */
public final class ScenesLoisirs implements Chapitre {

    private static final BlockPos CENTRE = new BlockPos(0, 0, -1);

    @Override
    public String id() {
        return "loisirs";
    }

    @Override
    public void scenes(Atelier atelier) {
        atelier.scene("salon")
                .serveur("salon", lieu -> {
                    salon(lieu);
                    chicha(lieu, new BlockPos(-2, 0, -1), HookahRegistry.SINGLE.get(), null, false);
                    chicha(lieu, CENTRE, HookahRegistry.GRAND.get(), null, false);
                    chicha(lieu, new BlockPos(2, 0, -1), HookahRegistry.DOUBLE.get(), null, false);
                })
                .camera(new Vec3(0.5, 1.9, 2.6), new Vec3(0.5, 0.5, -0.5))
                .repereBloc("simple", new BlockPos(-2, 0, -1), 0.5, 0.95, 0.5)
                .repereBloc("grande", CENTRE, 0.5, 1.45, 0.5)
                .repereBloc("double", new BlockPos(2, 0, -1), 0.5, 0.95, 0.5)
                .prise("salon-hero");

        atelier.scene("couleurs")
                .serveur("couleurs", lieu -> {
                    salon(lieu);
                    DyeColor[] teintes = {DyeColor.RED, DyeColor.ORANGE, DyeColor.BLUE, DyeColor.PURPLE, DyeColor.BLACK};
                    for (int i = 0; i < teintes.length; i++) {
                        chicha(lieu, new BlockPos(2 * i - 4, 0, -1), i % 2 == 0 ? HookahRegistry.SINGLE.get()
                                : HookahRegistry.DOUBLE.get(), teintes[i], false);
                    }
                })
                .camera(new Vec3(0.5, 2.1, 3.6), new Vec3(0.5, 0.4, -0.5))
                .prise("couleurs-rangee");

        atelier.scene("charge")
                .serveur("charge", lieu -> {
                    salon(lieu);
                    chicha(lieu, CENTRE, HookahRegistry.GRAND.get(), null, false);
                    ServerPlayer robin = Scene.joueur(lieu.serveur());
                    robin.getInventory().setItem(0, tabac(2));
                    robin.getInventory().setItem(1, new ItemStack(Items.CHARCOAL));
                    robin.getInventory().selected = 0;
                })
                .camera(new Vec3(0.5, 1.9, 1.6), new Vec3(0.5, 0.55, -0.5))
                .client("barre et messages", ScenesLoisirs::barreEtMessage)
                .client("tabac en main", mc -> mc.player.getInventory().selected = 0)
                .pause(400)
                .clicDroit(CENTRE, Direction.SOUTH)
                .pause(300)
                .clicDroit(CENTRE, Direction.SOUTH)
                .pause(700)
                .prise("charge-tabac")
                .client("charbon en main", mc -> mc.player.getInventory().selected = 1)
                .pause(400)
                .clicDroit(CENTRE, Direction.SOUTH)
                .pause(900)
                .prise("charge-allumee");

        atelier.scene("fumeurs")
                .serveur("salon et fumeurs", lieu -> {
                    salon(lieu);
                    chicha(lieu, CENTRE, HookahRegistry.GRAND.get(), DyeColor.RED, true);
                    prendre(lieu, "Maelle", new Vec3(-1.6, 0, -0.5), -90F);
                    prendre(lieu, "Sacha", new Vec3(2.6, 0, -0.5), 90F);
                    prendre(lieu, "Noa", new Vec3(-0.9, 0, 1.2), -145F);
                    prendre(lieu, "Lena", new Vec3(1.9, 0, 1.2), 145F);
                })
                .camera(new Vec3(0.5, 3.0, 3.8), new Vec3(0.5, 0.7, -0.4))
                .pause(800)
                .prise("fumeurs-quatre")
                .serveur("refus", lieu -> {
                    ServerPlayer robin = Scene.joueur(lieu.serveur());
                    robin.getInventory().clearContent();
                })
                .camera(new Vec3(0.5, 1.9, 1.9), new Vec3(0.5, 0.6, -0.5))
                .client("barre et messages", ScenesLoisirs::barreEtMessage)
                .clicDroit(CENTRE, Direction.SOUTH)
                .pause(700)
                .prise("fumeurs-pris");

        atelier.scene("bouffee")
                .serveur("salon et fumeuse", lieu -> {
                    salon(lieu);
                    chicha(lieu, new BlockPos(-1, 0, -1), HookahRegistry.SINGLE.get(), DyeColor.BLUE, true);
                    prendre(lieu, "Maelle", new Vec3(1.3, 0, -0.4), 30F, new BlockPos(-1, 0, -1));
                })
                .camera(new Vec3(1.4, 1.7, 2.3), new Vec3(0.4, 0.9, -0.4))
                .serveur("elle aspire", lieu -> {
                    ServerPlayer m = ScenesEconomie.figurant("Maelle").joueur();
                    m.gameMode.useItem(m, m.serverLevel(), m.getMainHandItem(), InteractionHand.MAIN_HAND);
                })
                .pause(600)
                .prise("bouffee-aspire")
                .serveur("elle souffle", lieu -> {
                    ServerPlayer m = ScenesEconomie.figurant("Maelle").joueur();
                    for (int i = 0; i < 60; i++) {
                        m.doTick();
                    }
                    m.releaseUsingItem();
                })
                .pause(250)
                .prise("bouffee-nuage")
                .serveur("rangement", lieu -> ScenesEconomie.quitterFigurants());
    }

    /** L'île, puis un salon de bois : plancher, mur du fond et tapis. */
    private static void salon(Lieu lieu) {
        ScenesEconomie.quitterFigurants();
        ile(lieu);
        for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 4; z++) {
                lieu.poser(x, -1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            for (int y = 0; y <= 3; y++) {
                lieu.poser(x, y, -3, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            }
        }
    }

    private static void chicha(Lieu lieu, BlockPos rel, Block bloc, DyeColor couleur, boolean allumee) {
        lieu.poser(rel.getX(), rel.getY(), rel.getZ(), bloc.defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        BlockPos p = lieu.p(rel.getX(), rel.getY(), rel.getZ());
        if (!(lieu.monde().getBlockEntity(p) instanceof HookahBlockEntity be)) {
            throw new IllegalStateException("pas de chicha en " + p);
        }
        if (couleur != null) {
            be.setColor(couleur);
        }
        if (allumee) {
            HookahBlock chicha = (HookahBlock) bloc;
            be.setCharge(new HookahCharge(chicha.kind().tobacco(), true, chicha.kind().puffs()));
        }
    }

    private static void prendre(Lieu lieu, String nom, Vec3 rel, float yaw) {
        prendre(lieu, nom, rel, yaw, CENTRE);
    }

    /** Un joueur simulé, debout, qui prend un tuyau par un vrai clic droit main vide. */
    private static void prendre(Lieu lieu, String nom, Vec3 rel, float yaw, BlockPos chicha) {
        JoueurDeTest j = ScenesEconomie.figurant(lieu, nom, new Vec3(rel.x, rel.y, rel.z), yaw, true);
        ServerPlayer p = j.joueur();
        BlockPos pos = lieu.p(chicha.getX(), chicha.getY(), chicha.getZ());
        p.gameMode.useItemOn(p, p.serverLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
        if (!p.getMainHandItem().is(HookahRegistry.HOSE.get())) {
            throw new IllegalStateException(nom + " n'a pas pris de tuyau");
        }
    }

    private static ItemStack tabac(int n) {
        return new ItemStack(ForgeRegistries.ITEMS
                .getValue(new ResourceLocation("oneforallsurvival", "shisha_tobacco")), n);
    }

    private static void barreEtMessage(Minecraft mc) {
        WikiStudio.fermerEcran(mc);
        WikiStudio.ath(mc, true);
        WikiStudio.elements(VanillaGuiOverlay.HOTBAR, VanillaGuiOverlay.RECORD_OVERLAY);
        WikiStudio.reticule(false);
    }
}
