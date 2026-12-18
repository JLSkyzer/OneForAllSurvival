package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.substance.SubstanceRegistry;
import dev.oneforallsurvival.smoking.hookah.HookahBlock;
import dev.oneforallsurvival.smoking.hookah.HookahRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Film « tabac, alcool et drogues » (chicha comprise), à deux vrais clients : mode {@code duo-film-loisirs} du banc
 * ({@code deux-clients.ps1 -Mode duo-film-loisirs}). Le client a monte les scènes par la console, joue les gestes par de
 * vrais clics et filme avec une caméra détachée ; le client b est le second fumeur et filme son propre point de vue.
 * Chaque client écrit des images à 30 par seconde dans {@code <dossier>/film} et les repères des plans dans
 * {@code plans.csv} ; titres et montage se font hors du jeu ({@code tools/film-loisirs-montage.py}). Développement
 * seulement.
 */
final class FilmLoisirs {

    /** Ce que le plan montre de l'interface. CINE : rien ; POV : la main, la barre d'objets et la barre d'action. */
    private enum Hud { CINE, POV, TCHAT }

    private static FilmPrise film;
    private static boolean tourne;
    private static Hud hud = Hud.POV;

    private static ArmorStand camera;
    private static Vec3 camDe;
    private static Vec3 camA;
    private static Vec3 cibleDe;
    private static Vec3 cibleA;
    private static long camDebutNs;
    private static double camDuree;

    private static BlockPos o;
    private static String nomA;
    private static String nomB;
    private static String accepter = "";
    private static ItemStack proces = ItemStack.EMPTY;

    private FilmLoisirs() {}

    static void composer(Minecraft mc) {
        if (TelephoneShots.serveur() == null || TelephoneShots.autre().isEmpty()) {
            TelephoneShots.echec("duo-film-loisirs", "le film se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        boolean a = TelephoneShots.roleA();
        String moi = TelephoneShots.nomJoueur(mc);
        nomA = a ? moi : TelephoneShots.autre();
        nomB = a ? TelephoneShots.autre() : moi;
        try {
            film = new FilmPrise(mc.gameDirectory.toPath().resolve(TelephoneShots.dossier()).resolve("film"), false);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        ecouter();
        pas("fl-pret", () -> {
            mc.options.cloudStatus().set(CloudStatus.OFF);
            mc.options.bobView().set(false);
            mc.options.fov().set(70);
            TelephoneShots.poser((a ? "a" : "b") + "_pret");
        }, 3);
        if (a) {
            attendre("b_pret");
            scenarioA(mc);
        } else {
            scenarioB(mc);
        }
        pas("fl-fin", () -> {
            fin(mc);
        }, 2);
    }

    // --- Prise de vues --------------------------------------------------------------------------------------------

    private static void ecouter() {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent e) -> {
            if (film == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (e.phase == TickEvent.Phase.START) {
                animer();
                if (mc.level != null) {
                    mc.getToasts().clear();
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (TickEvent.RenderTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && film != null && tourne && Minecraft.getInstance().level != null) {
                film.capturer(Minecraft.getInstance(), "", "", null, false);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre e) -> {
            if (film == null) {
                return;
            }
            String id = e.getOverlay().id().toString();
            boolean garde = id.equals("oneforallsurvival:substance_vision") || id.equals("minecraft:hotbar")
                    || id.equals("minecraft:item_name") || id.equals("minecraft:record_overlay")
                    || id.equals("minecraft:title_text")
                    || hud == Hud.TCHAT && id.equals("minecraft:chat_panel");
            if (!garde) {
                e.setCanceled(true);
            }
        });
        // Les pseudos, géants de près, ne restent que sur les points de vue des joueurs.
        MinecraftForge.EVENT_BUS.addListener((RenderNameTagEvent e) -> {
            if (film != null && hud == Hud.CINE) {
                e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientChatReceivedEvent e) -> {
            for (var part : e.getMessage().toFlatList()) {
                var clic = part.getStyle().getClickEvent();
                if (clic != null && clic.getValue().startsWith("/depistage accepter ")) {
                    accepter = clic.getValue().substring(1);
                }
            }
        });
    }

    private static void animer() {
        if (camera == null) {
            return;
        }
        double t = Math.min(1.0, (System.nanoTime() - camDebutNs) / 1e9 / camDuree);
        double k = t * t * (3 - 2 * t);
        // Moitié linéaire, moitié adoucie : le travelling ne s'arrête jamais tout à fait avant la coupe.
        k = (k + t) / 2;
        Vec3 p = camDe.lerp(camA, k);
        Vec3 cible = cibleDe.lerp(cibleA, k);
        Vec3 d = cible.subtract(p);
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        double y = p.y - camera.getEyeHeight();
        camera.setPos(p.x, y, p.z);
        camera.xo = camera.xOld = p.x;
        camera.yo = camera.yOld = y;
        camera.zo = camera.zOld = p.z;
        camera.setYRot(lacet);
        camera.yRotO = lacet;
        camera.setXRot(tangage);
        camera.xRotO = tangage;
        camera.setYHeadRot(lacet);
        camera.yHeadRotO = lacet;
    }

    private static Vec3 v(double[] d) {
        return new Vec3(o.getX() + d[0], o.getY() + d[1], o.getZ() + d[2]);
    }

    /** Caméra détachée, sans interface, qui glisse de {@code de} à {@code a} ; positions relatives à la scène. */
    private static void cine(Minecraft mc, double[] de, double[] a, double[] cibleD, double[] cibleF, int fov, double s) {
        if (camera == null) {
            camera = new ArmorStand(mc.level, 0, 0, 0);
            camera.setNoGravity(true);
            camera.setInvisible(true);
        }
        camDe = v(de);
        camA = v(a);
        cibleDe = v(cibleD);
        cibleA = v(cibleF);
        camDebutNs = System.nanoTime();
        camDuree = s;
        hud = Hud.CINE;
        mc.options.hideGui = true;
        mc.options.fov().set(fov);
        animer();
        mc.setCameraEntity(camera);
    }

    /** Retour aux yeux du joueur, avec sa main. */
    private static void pov(Minecraft mc, int fov) {
        hud = Hud.POV;
        mc.options.hideGui = false;
        mc.options.fov().set(fov);
        mc.setCameraEntity(mc.player);
    }

    private static void plan(String nom) {
        film.plan(nom, nom);
        tourne = true;
    }

    private static void coupe() {
        tourne = false;
        film.couper();
    }

    private static void fin(Minecraft mc) {
        coupe();
        pov(mc, 70);
        mc.options.hideGui = false;
        TelephoneShots.journal("film : " + film.images() + " images, " + film.copies() + " recopiées");
        film.terminer("");
        film = null;
    }

    // --- Pas du banc ----------------------------------------------------------------------------------------------

    private static int numero;

    private static void pas(String nom, Runnable action, double secondes) {
        TelephoneShots.pas(nom, action, () -> TelephoneShots.attendu(secondes), secondes + 30, null);
    }

    private static void fais(Runnable action, double secondes) {
        pas("fl-" + (++numero), action, secondes);
    }

    private static void jusqua(Runnable action, BooleanSupplier fini, double delai) {
        TelephoneShots.pas("fl-" + (++numero), action, fini, delai, null);
    }

    private static void pause(double secondes) {
        fais(() -> {}, secondes);
    }

    private static void pose(String drapeau) {
        fais(() -> TelephoneShots.poser(drapeau), 0.05);
    }

    private static void attendre(String drapeau) {
        TelephoneShots.attendreDrapeau("fl-att-" + drapeau, drapeau, 500);
    }

    private static void rcon(String... commandes) {
        for (String c : commandes) {
            String r = E2eReseau.rcon(c);
            TelephoneShots.journal("rcon " + c + " -> " + r);
        }
    }

    private static String xyz(int x, int y, int z) {
        return (o.getX() + x) + " " + (o.getY() + y) + " " + (o.getZ() + z);
    }

    private static String rel(double x, double y, double z) {
        return (o.getX() + x) + " " + (o.getY() + y) + " " + (o.getZ() + z);
    }

    private static void bloc(int x, int y, int z, String etat) {
        rcon("setblock " + xyz(x, y, z) + " " + etat);
    }

    private static void remplir(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        rcon("fill " + xyz(x1, y1, z1) + " " + xyz(x2, y2, z2) + " " + etat);
    }

    private static BlockPos p(int x, int y, int z) {
        return o.offset(x, y, z);
    }

    private static void tp(String nom, double x, double y, double z, int lacet, int tangage) {
        rcon("tp " + nom + " " + rel(x, y, z) + " " + lacet + " " + tangage);
    }

    private static void regarder(Minecraft mc, float lacet, float tangage) {
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static void viser(Minecraft mc, double x, double y, double z) {
        TelephoneShots.viserPoint(mc, new Vec3(o.getX() + x, o.getY() + y, o.getZ() + z));
    }

    private static void viserAutre(Minecraft mc, double dy) {
        Player autre = TelephoneShots.lAutre(mc);
        if (autre != null) {
            TelephoneShots.viserPoint(mc, autre.position().add(0, dy, 0));
        }
    }

    private static void clic(Minecraft mc, BlockPos pos, Direction face) {
        Vec3 point = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    private static void aspire(Minecraft mc, boolean oui) {
        mc.options.keyUse.setDown(oui);
        if (oui) {
            utiliser(mc);
        }
    }

    /** Le clic droit sur l'objet tenu : sans le viseur, que la caméra détachée déplace avec elle. */
    private static void utiliser(Minecraft mc) {
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
    }

    private static void surAutre(Minecraft mc) {
        Player autre = TelephoneShots.lAutre(mc);
        if (autre != null) {
            mc.gameMode.interact(mc.player, autre, InteractionHand.MAIN_HAND);
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private static void main(Minecraft mc, int slot) {
        mc.player.getInventory().selected = slot;
    }

    private static Item item(String id) {
        ResourceLocation r = id.contains(":") ? new ResourceLocation(id) : new ResourceLocation("oneforallsurvival", id);
        return ForgeRegistries.ITEMS.getValue(r);
    }

    private static void donner(String nom, String slot, String objet) {
        rcon("item replace entity " + nom + " " + slot + " with "
                + (objet.contains(":") ? objet : "oneforallsurvival:" + objet));
    }

    /** Maj+clic sur la première case de l'inventaire du joueur (dans le menu ouvert) qui porte cet objet. */
    private static void majClic(Minecraft mc, String id) {
        var menu = mc.player.containerMenu;
        for (var slot : menu.slots) {
            if (slot.container == mc.player.getInventory() && slot.getItem().is(item(id))) {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE, mc.player);
                return;
            }
        }
        TelephoneShots.journal("majClic : pas de " + id + " dans le menu");
    }

    /** Prend la pile de la case {@code hotbar}, en pose un par case de la grille, et rend le reste (établi). */
    private static void grille(Minecraft mc, int hotbar, int... cases) {
        var menu = mc.player.containerMenu;
        int source = 37 + hotbar;
        mc.gameMode.handleInventoryMouseClick(menu.containerId, source, 0, ClickType.PICKUP, mc.player);
        for (int c : cases) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, c, 1, ClickType.PICKUP, mc.player);
        }
        mc.gameMode.handleInventoryMouseClick(menu.containerId, source, 0, ClickType.PICKUP, mc.player);
    }

    private static boolean ecran(Minecraft mc) {
        return mc.screen instanceof AbstractContainerScreen<?>;
    }

    // --- Décors ---------------------------------------------------------------------------------------------------

    private static void preparerDecor(Minecraft mc) {
        fais(() -> {
            BlockPos ici = mc.player.blockPosition();
            o = ici;
            TelephoneShots.journal("origine " + o.toShortString());
            rcon("deop " + nomA, "deop " + nomB, "difficulty peaceful", "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule randomTickSpeed 0",
                    "gamerule doTileDrops true", "weather clear", "time set 6000", "kill @e[type=item]",
                    "gamemode survival " + nomA, "gamemode survival " + nomB,
                    "role set " + nomA + " citoyen", "role set " + nomB + " citoyen",
                    "clear " + nomA, "clear " + nomB, "effect clear " + nomA, "effect clear " + nomB,
                    "setworldspawn " + xyz(0, 0, 40));
            // Sol d'herbe et ciel dégagé autour de toute la scène.
            for (int x = -40; x < 48; x += 22) {
                remplir(x, 0, -28, x + 21, 6, 30, "minecraft:air");
                remplir(x, -1, -28, x + 21, -1, 30, "minecraft:grass_block");
            }
            salon();
        }, 3);
    }

    /** Le salon à chicha : plancher, mur de chêne noir qui fait ressortir la fumée, lanternes, tapis. */
    private static void salon() {
        remplir(-7, -1, -5, 7, -1, 4, "minecraft:spruce_planks");
        remplir(-7, 0, -5, 7, 3, -5, "minecraft:dark_oak_planks");
        remplir(-7, 4, -5, 7, 4, -5, "minecraft:dark_oak_slab");
        for (int x : new int[] {-7, -4, 4, 7}) {
            remplir(x, 0, -4, x, 2, -4, "minecraft:dark_oak_fence");
            bloc(x, 3, -4, "minecraft:lantern");
        }
        for (int x : new int[] {-5, -2, 2, 5}) {
            bloc(x, 2, -5, "minecraft:shroomlight");
        }
        remplir(-6, 0, -4, -5, 0, -2, "minecraft:red_carpet");
        remplir(5, 0, -4, 6, 0, -2, "minecraft:red_carpet");
        bloc(-6, 0, 1, "minecraft:potted_fern");
        bloc(6, 0, 1, "minecraft:potted_fern");
        bloc(-7, 0, -3, "minecraft:barrel[facing=up]");
        bloc(7, 0, -3, "minecraft:barrel[facing=up]");
    }

    private static void rangee(String simple, String double_, String grande) {
        String[] noms = {"hookah", "double_hookah", "grand_hookah"};
        String[] couleurs = {simple, double_, grande};
        for (int i = 0; i < 3; i++) {
            int x = -2 + 2 * i;
            bloc(x, 0, -3, "minecraft:air");
            bloc(x, 0, -3, "oneforallsurvival:" + noms[i] + "[facing=south]"
                    + (couleurs[i].isEmpty() ? "" : "{color:\"" + couleurs[i] + "\"}"));
        }
    }

    private static void viderRangee() {
        for (int x : new int[] {-2, 0, 2}) {
            bloc(x, 0, -3, "minecraft:air");
        }
    }

    // --- Scénario du client a -------------------------------------------------------------------------------------

    private static void scenarioA(Minecraft mc) {
        pause(6);
        preparerDecor(mc);
        pause(2);
        chichaModeles(mc);
        chichaCharge(mc);
        chichaDeux(mc);
        chichaGrande(mc);
        plantes(mc);
        sechageEtRoulage(mc);
        fumer(mc);
        songe(mc);
        alcool(mc);
        fabrication(mc);
        ivresse(mc);
        poussiere(mc);
        depistage(mc);
        charbon(mc);
        finale(mc);
        pose("x_fin");
    }

    private static void chichaModeles(Minecraft mc) {
        fais(() -> {
            tp(nomA, 0.5, 0, 6.5, 180, 10);
            tp(nomB, 9.5, 0, 6.5, 180, 10);
            rangee("", "", "");
        }, 2);
        fais(() -> {
            cine(mc, d(-2.9, 1.5, -0.7), d(1.9, 1.5, -0.7), d(-1.9, 0.6, -2.5), d(2.5, 0.8, -2.5), 55, 7);
            plan("modeles-travelling");
        }, 7);
        fais(() -> {
            cine(mc, d(0.5, 1.8, 1.2), d(0.5, 1.6, 0.4), d(0.5, 0.7, -2.5), d(0.5, 0.7, -2.5), 60, 4);
            plan("modeles-ensemble");
        }, 4);
        fais(FilmLoisirs::coupe, 0.2);
        fais(() -> rangee("red", "blue", "yellow"), 1);
        fais(() -> {
            cine(mc, d(-0.3, 1.6, -0.1), d(1.3, 1.6, -0.1), d(0.1, 0.6, -2.5), d(0.9, 0.6, -2.5), 62, 9);
            plan("couleurs");
        }, 1.8);
        fais(() -> rangee("light_blue", "purple", "black"), 1.8);
        fais(() -> rangee("pink", "lime", "orange"), 1.8);
        fais(() -> rangee("white", "green", "magenta"), 1.8);
        fais(() -> rangee("cyan", "red", "brown"), 1.8);
        fais(() -> {
            coupe();
            viderRangee();
        }, 0.3);
    }

    /** Pose et chargement de la chicha à deux tuyaux par de vrais clics, vus par les yeux de a puis de près. */
    private static void chichaCharge(Minecraft mc) {
        fais(() -> {
            donner(nomA, "hotbar.0", "double_hookah");
            rcon("item replace entity " + nomA + " hotbar.1 with oneforallsurvival:shisha_tobacco 4",
                    "item replace entity " + nomA + " hotbar.2 with minecraft:charcoal 4");
            tp(nomA, 2.2, 0, -0.5, 90, 38);
            tp(nomB, -1.2, 0, 3.5, 180, 10);
        }, 2);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            regarder(mc, 90, 38);
            plan("pose-pov");
        }, 2);
        fais(() -> clic(mc, p(0, -1, -1), Direction.UP), 2.2);
        fais(() -> {
            var etat = mc.level.getBlockState(p(0, 0, -1));
            TelephoneShots.verifier("fl-pose", etat.getBlock() == HookahRegistry.DOUBLE.get(), "posée : " + etat);
            viser(mc, 0.5, 0.45, -0.5);
            main(mc, 1);
            plan("tabac-pov");
        }, 1.5);
        fais(() -> clic(mc, p(0, 0, -1), Direction.EAST), 1.8);
        fais(() -> clic(mc, p(0, 0, -1), Direction.EAST), 2.0);
        fais(() -> {
            main(mc, 2);
            plan("charbon-pov");
        }, 1.2);
        fais(() -> clic(mc, p(0, 0, -1), Direction.EAST), 2.8);
        fais(() -> {
            TelephoneShots.verifier("fl-allumee", mc.level.getBlockState(p(0, 0, -1)).getValue(HookahBlock.LIT),
                    "braise : " + mc.level.getBlockState(p(0, 0, -1)));
            cine(mc, d(1.0, 1.7, 1.0), d(0.8, 1.45, 0.45), d(0.5, 0.7, -0.5), d(0.5, 0.85, -0.5), 40, 4);
            plan("braise");
        }, 4);
        fais(FilmLoisirs::coupe, 0.2);
    }

    private static final double[] LARGE_DE = d(0.2, 1.8, 2.9);
    private static final double[] LARGE_A = d(0.8, 1.7, 2.5);
    private static final double[] CENTRE = d(0.5, 1.1, -0.5);

    /** Deux joueurs sur la chicha à deux tuyaux : prise, bouffées, gros plans et les deux points de vue. */
    private static void chichaDeux(Minecraft mc) {
        fais(() -> {
            rcon("clear " + nomA, "clear " + nomB);
            tp(nomA, 2.0, 0, -0.5, 90, 8);
            tp(nomB, -1.0, 0, -0.5, -90, 8);
        }, 2);
        fais(() -> {
            main(mc, 8);
            regarder(mc, 90, 25);
            cine(mc, LARGE_DE, LARGE_A, CENTRE, CENTRE, 52, 8);
            plan("prise-large");
        }, 1.2);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 1.6);
        fais(() -> regarder(mc, 90, 0), 0.2);
        pose("a_pris");
        attendre("b_pris");
        pause(2);
        // a aspire, puis souffle vers b.
        fais(() -> {
            coupe();
            cine(mc, d(0.4, 1.9, 2.4), d(0.9, 1.75, 2.1), CENTRE, d(0.6, 1.35, -0.5), 50, 9);
            plan("bouffee-a");
        }, 0.8);
        fais(() -> aspire(mc, true), 3.6);
        fais(() -> aspire(mc, false), 4.0);
        pose("b_a_toi");
        fais(() -> {
            coupe();
            cine(mc, d(0.9, 1.9, 2.4), d(0.2, 1.75, 2.1), CENTRE, d(0.3, 1.35, -0.5), 50, 9);
            plan("bouffee-b");
        }, 0.8);
        pose("b_aspire");
        attendre("b_souffle");
        pause(3.5);
        // Gros plan sur la braise pendant que les deux aspirent.
        fais(() -> {
            coupe();
            cine(mc, d(1.05, 1.45, 0.55), d(0.85, 1.35, 0.3), d(0.5, 0.9, -0.5), d(0.5, 0.92, -0.5), 34, 4.5);
            plan("braise-aspiration");
        }, 0.5);
        fais(() -> {
            aspire(mc, true);
            TelephoneShots.poser("deux_aspire");
        }, 3.6);
        fais(() -> {
            coupe();
            cine(mc, d(0.5, 1.75, 2.6), d(0.5, 1.95, 3.2), CENTRE, d(0.5, 1.5, -0.5), 55, 6);
            plan("deux-nuages");
        }, 0.8);
        fais(() -> {
            aspire(mc, false);
            TelephoneShots.poser("deux_souffle");
        }, 5);
        // Gros plans sur les visages, de trois quarts.
        fais(() -> {
            coupe();
            cine(mc, d(0.4, 1.75, 0.95), d(0.25, 1.7, 0.75), d(2.0, 1.55, -0.5), d(1.85, 1.55, -0.5), 34, 6);
            regarder(mc, 90, -6);
            plan("visage-a");
        }, 0.5);
        fais(() -> aspire(mc, true), 2.4);
        fais(() -> aspire(mc, false), 3.5);
        fais(FilmLoisirs::coupe, 0.2);
        // Le point de vue de b sur a, puis celui de a sur b.
        fais(() -> rcon("effect clear " + nomA, "effect clear " + nomB), 0.5);
        pose("a_pov_b");
        attendre("b_pov_pret");
        fais(() -> regarder(mc, 90, -4), 1.2);
        fais(() -> aspire(mc, true), 3.4);
        fais(() -> aspire(mc, false), 3.5);
        pose("a_souffle");
        attendre("b_pov_fini");
        fais(() -> {
            pov(mc, 70);
            viserAutre(mc, 1.35);
            plan("pov-a-voit-b");
        }, 1.5);
        pose("a_regarde");
        attendre("b_souffle_2");
        pause(3.5);
        fais(() -> {
            coupe();
            main(mc, 0);
        }, 1.5);
        pose("a_rendu");
        attendre("b_rendu");
    }

    private static void chichaGrande(Minecraft mc) {
        fais(() -> {
            bloc(0, 0, -1, "minecraft:air");
            bloc(0, 0, -1, "oneforallsurvival:grand_hookah[facing=south]{color:\"purple\"}");
            rcon("item replace entity " + nomA + " hotbar.1 with oneforallsurvival:shisha_tobacco 4",
                    "item replace entity " + nomA + " hotbar.2 with minecraft:charcoal 4",
                    "effect clear " + nomA, "effect clear " + nomB, "time set 18000");
            tp(nomA, 2.1, 0, -0.5, 90, 20);
            tp(nomB, -1.1, 0, -0.5, -90, 5);
        }, 2);
        fais(() -> {
            main(mc, 1);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 0.6);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 0.6);
        fais(() -> {
            main(mc, 2);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 1.0);
        fais(() -> {
            rcon("clear " + nomA);
            main(mc, 8);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 1.0);
        fais(() -> regarder(mc, 90, 0), 0.2);
        pose("g_pris_a");
        attendre("g_pris_b");
        fais(() -> {
            cine(mc, d(-1.4, 2.3, 2.7), d(2.4, 2.1, 2.7), d(0.5, 1.1, -0.8), d(0.5, 1.2, -0.8), 55, 14);
            plan("grande-nuit");
        }, 1.5);
        fais(() -> {
            aspire(mc, true);
            TelephoneShots.poser("g_aspire");
        }, 3.4);
        fais(() -> {
            aspire(mc, false);
            TelephoneShots.poser("g_souffle");
        }, 4.0);
        fais(() -> {
            aspire(mc, true);
            TelephoneShots.poser("g_aspire_2");
        }, 3.4);
        fais(() -> {
            aspire(mc, false);
            TelephoneShots.poser("g_souffle_2");
        }, 4.0);
        fais(() -> {
            coupe();
            main(mc, 0);
        }, 1.0);
        pose("g_rendu");
        attendre("g_rendu_b");
        fais(() -> {
            rcon("effect clear " + nomA, "effect clear " + nomB, "time set 6000");
            bloc(0, 0, -1, "minecraft:air");
        }, 1);
    }

    private static void plantes(Minecraft mc) {
        fais(() -> {
            tp(nomB, -20.5, 0, 20.5, 0, 0);
            tp(nomA, 16.5, 0, 6.5, 180, 25);
            // Alcôve ombragée du champignon : le toit et les murs d'abord, le champignon en dernier.
            remplir(18, 0, -2, 21, 3, -2, "minecraft:stone_bricks");
            remplir(21, 0, -1, 21, 3, 0, "minecraft:mossy_stone_bricks");
            remplir(18, 3, -1, 20, 3, 0, "minecraft:stone_brick_slab");
            bloc(19, -1, 0, "minecraft:mossy_stone_bricks");
            bloc(13, 0, 0, "oneforallsurvival:wild_tobacco");
            bloc(15, 0, 0, "oneforallsurvival:wild_dreamherb");
            bloc(17, 0, 0, "oneforallsurvival:wild_coffee");
            bloc(19, 0, 0, "oneforallsurvival:ruin_mushroom");
        }, 2);
        fais(() -> {
            cine(mc, d(12.6, 1.3, 2.6), d(19.0, 1.3, 2.6), d(13.3, 0.4, 0.4), d(19.4, 0.4, 0.4), 45, 9);
            plan("plantes-sauvages");
        }, 9);
        fais(() -> {
            coupe();
            remplir(13, -1, 9, 18, -1, 11, "minecraft:farmland[moisture=7]");
            remplir(19, -1, 9, 19, -1, 11, "minecraft:water");
            String[] cultures = {"tobacco_crop", "dreamherb_crop", "coffee_crop"};
            for (int z = 0; z < 3; z++) {
                for (int age = 0; age < 4; age++) {
                    var max = maxAge(cultures[z]);
                    bloc(14 + age, 0, 11 - z, "oneforallsurvival:" + cultures[z] + "[age=" + age * max / 3 + "]");
                }
            }
        }, 1.5);
        fais(() -> {
            tp(nomA, 16.5, 0, 15.5, 180, 25);
            cine(mc, d(12.8, 2.4, 14.2), d(18.4, 2.1, 13.6), d(15.3, 0.2, 10.4), d(16.4, 0.2, 10.4), 45, 8);
            plan("cultures");
        }, 8);
        fais(() -> {
            coupe();
            tp(nomA, 18.2, 0, 13.3, 162, 32);
        }, 1.5);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            viser(mc, 17.5, 0.5, 11.5);
            plan("recolte-pov");
        }, 1.5);
        fais(() -> {
            mc.gameMode.startDestroyBlock(p(17, 0, 11), Direction.SOUTH);
            mc.player.swing(InteractionHand.MAIN_HAND);
        }, 1.2);
        fais(() -> tp(nomA, 17.6, 0, 12.0, 180, 45), 2.0);
        fais(FilmLoisirs::coupe, 0.2);
    }

    private static int maxAge(String culture) {
        var bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("oneforallsurvival", culture));
        return ((net.minecraft.world.level.block.CropBlock) bloc).getMaxAge();
    }

    private static void alimenter() {
        rcon("data merge block " + xyz(16, 0, -11) + " {energy:3000}");
    }

    private static void sechageEtRoulage(Minecraft mc) {
        fais(() -> {
            rcon("clear " + nomA,
                    "item replace entity " + nomA + " hotbar.0 with oneforallsurvival:tobacco_leaf 6");
            remplir(13, -1, -12, 21, -1, -8, "minecraft:spruce_planks");
            remplir(13, 0, -12, 21, 2, -12, "minecraft:stripped_oak_wood");
            bloc(16, 0, -11, "oneforallsurvival:dryer[facing=south]");
            alimenter();
            bloc(18, 0, -11, "minecraft:crafting_table");
            bloc(14, 0, -11, "minecraft:barrel[facing=up]");
            bloc(20, 0, -11, "minecraft:lantern");
            tp(nomA, 16.5, 0, -9.3, 180, 30);
        }, 2);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            viser(mc, 16.5, 0.6, -10.5);
            plan("sechoir-pov");
        }, 2.0);
        jusqua(() -> clic(mc, p(16, 0, -11), Direction.SOUTH), () -> ecran(mc), 5);
        pause(1.2);
        fais(FilmLoisirs::alimenter, 0.2);
        fais(() -> majClic(mc, "tobacco_leaf"), 4.0);
        fais(() -> {
            coupe();
            mc.player.closeContainer();
        }, 1);
        fais(FilmLoisirs::alimenter, 0.2);
        fais(() -> {
            cine(mc, d(17.6, 1.6, -9.2), d(16.9, 1.4, -9.7), d(16.5, 0.6, -10.6), d(16.5, 0.6, -10.6), 45, 4);
            plan("sechoir-marche");
        }, 4);
        fais(FilmLoisirs::coupe, 0.2);
        for (int i = 0; i < 6; i++) {
            fais(FilmLoisirs::alimenter, 5);
        }
        fais(() -> {
            pov(mc, 70);
            viser(mc, 16.5, 0.6, -10.5);
        }, 0.5);
        jusqua(() -> clic(mc, p(16, 0, -11), Direction.SOUTH), () -> ecran(mc), 5);
        fais(() -> plan("sechoir-fini"), 3.0);
        fais(() -> {
            coupe();
            mc.player.closeContainer();
            rcon("clear " + nomA,
                    "item replace entity " + nomA + " hotbar.0 with oneforallsurvival:dried_tobacco 6",
                    "item replace entity " + nomA + " hotbar.1 with minecraft:paper 1",
                    "item replace entity " + nomA + " hotbar.2 with minecraft:sugar 1");
            tp(nomA, 18.5, 0, -9.3, 180, 35);
        }, 2);
        fais(() -> viser(mc, 18.5, 0.9, -10.5), 0.3);
        jusqua(() -> clic(mc, p(18, 0, -11), Direction.SOUTH), () -> ecran(mc), 5);
        fais(() -> plan("rouler-cigarette"), 1.0);
        fais(() -> grille(mc, 0, 1), 0.8);
        fais(() -> grille(mc, 1, 2), 1.5);
        fais(() -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 0, 0,
                ClickType.QUICK_MOVE, mc.player), 1.5);
        fais(() -> plan("rouler-cigare"), 0.6);
        fais(() -> grille(mc, 0, 1), 0.6);
        fais(() -> grille(mc, 0, 2), 0.6);
        fais(() -> grille(mc, 0, 3), 1.5);
        fais(() -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 0, 0,
                ClickType.QUICK_MOVE, mc.player), 1.5);
        fais(() -> plan("tabac-a-chicha"), 0.6);
        fais(() -> grille(mc, 0, 1), 0.6);
        fais(() -> grille(mc, 0, 2), 0.6);
        fais(() -> grille(mc, 2, 3), 1.5);
        fais(() -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 0, 0,
                ClickType.QUICK_MOVE, mc.player), 1.8);
        fais(() -> {
            coupe();
            mc.player.closeContainer();
        }, 0.5);
    }

    private static void fumer(Minecraft mc) {
        fais(() -> {
            rcon("clear " + nomA, "effect clear " + nomA);
            donner(nomA, "hotbar.0", "cigarette");
            donner(nomA, "hotbar.1", "cigar");
            donner(nomA, "hotbar.2", "pipe");
            donner(nomA, "weapon.offhand", "minecraft:flint_and_steel");
            tp(nomA, -0.8, 0, -1.5, -90, 0);
            tp(nomB, 3.8, 0, -1.5, 90, 0);
        }, 2);
        String[] noms = {"cigarette", "cigare", "pipe"};
        for (int i = 0; i < 3; i++) {
            int slot = i;
            if (i == 2) {
                fais(() -> {
                    main(mc, 2);
                    donner(nomA, "weapon.offhand", "dried_tobacco");
                }, 1.0);
                fais(() -> utiliser(mc), 1.0);
                fais(() -> donner(nomA, "weapon.offhand", "minecraft:flint_and_steel"), 0.8);
            }
            fais(() -> {
                main(mc, slot);
                regarder(mc, -90, -70);
            }, 0.8);
            fais(() -> utiliser(mc), 0.8);
            fais(() -> {
                regarder(mc, -90, -6);
                double[] cible = d(-0.4, 1.5, -1.5);
                if (slot == 0) {
                    cine(mc, d(0.0, 1.75, 0.7), d(0.3, 1.7, 0.3), cible, cible, 42, 7);
                } else if (slot == 1) {
                    cine(mc, d(1.0, 1.65, -0.2), d(0.7, 1.65, -0.5), d(-0.8, 1.55, -1.5), d(-0.8, 1.55, -1.5), 45, 7);
                } else {
                    cine(mc, d(0.6, 1.9, 1.0), d(-0.6, 1.8, 0.9), cible, cible, 45, 7);
                }
                plan("fumer-" + noms[slot]);
            }, 0.8);
            fais(() -> aspire(mc, true), 2.8);
            fais(() -> aspire(mc, false), 3.2);
            fais(FilmLoisirs::coupe, 0.2);
        }
        fais(() -> rcon("effect clear " + nomA, "clear " + nomA), 0.5);
    }

    private static void songe(Minecraft mc) {
        fais(() -> {
            rcon("effect clear " + nomA, "clear " + nomA);
            donner(nomA, "hotbar.0", "dream_roll");
            donner(nomA, "weapon.offhand", "minecraft:flint_and_steel");
            donner(nomA, "hotbar.1", "dreamherb_cake");
            jardin();
            tp(nomA, -19.5, 0, 8.5, 180, 8);
        }, 2.5);
        fais(() -> {
            main(mc, 0);
            regarder(mc, 180, -70);
        }, 0.8);
        fais(() -> utiliser(mc), 0.8);
        fais(() -> {
            regarder(mc, 180, 0);
            cine(mc, d(-17.6, 1.7, 6.4), d(-18.0, 1.65, 6.9), d(-19.5, 1.5, 8.5), d(-19.5, 1.5, 8.5), 42, 7);
            plan("roule");
        }, 0.6);
        fais(() -> aspire(mc, true), 2.6);
        fais(() -> aspire(mc, false), 3.0);
        fais(() -> {
            coupe();
            main(mc, 1);
            regarder(mc, 180, 8);
        }, 1);
        fais(() -> {
            pov(mc, 70);
            plan("gateau-pov");
        }, 1.0);
        fais(() -> {
            mc.options.keyUse.setDown(true);
            utiliser(mc);
        }, 2.2);
        fais(() -> {
            mc.options.keyUse.setDown(false);
            coupe();
            rcon("effect clear " + nomA, "effect give " + nomA + " oneforallsurvival:dream 180 0");
            main(mc, 8);
        }, 2.5);
        fais(() -> {
            pov(mc, 80);
            regarder(mc, 150, 6);
            plan("songe-pov");
        }, 0.2);
        // Un panoramique lent dans le jardin, puis quelques pas.
        for (int i = 0; i < 60; i++) {
            int n = i;
            fais(() -> regarder(mc, 150 + n, 6), 0.1);
        }
        fais(() -> {
            regarder(mc, 180, 6);
            mc.options.keyUp.setDown(true);
        }, 1.2);
        fais(() -> mc.options.keyUp.setDown(false), 1.0);
        fais(() -> {
            coupe();
            rcon("effect clear " + nomA, "clear " + nomA, "clear " + nomB, "role set " + nomB + " medecin");
            donner(nomB, "hotbar.0", "activated_charcoal");
            tp(nomA, 0.5, 0, 0.0, 180, 8);
            tp(nomB, 0.5, 0, -1.9, 0, 8);
        }, 2.5);
        pose("s_pret");
        attendre("s_sobre");
        fais(() -> rcon("role set " + nomB + " citoyen", "clear " + nomB), 0.5);
    }

    private static void jardin() {
        String[] fleurs = {"poppy", "dandelion", "cornflower", "allium", "azure_bluet", "orange_tulip", "pink_tulip",
                "oxeye_daisy", "blue_orchid", "lily_of_the_valley"};
        for (int x = -27; x <= -13; x++) {
            for (int z = -2; z <= 6; z++) {
                if (x != -20 && (x * 7 + z * 3 & 3) != 0) {
                    bloc(x, 0, z, "minecraft:" + fleurs[Math.floorMod(x * 3 + z * 5, fleurs.length)]);
                }
            }
        }
        remplir(-20, -1, -4, -20, -1, 10, "minecraft:dirt_path");
        String[] laines = {"red", "orange", "yellow", "lime", "light_blue", "purple"};
        for (int i = 0; i < 6; i++) {
            int x = -27 + i * 3 - (i > 2 ? -1 : 0);
            remplir(x, 0, -5, x, 3, -5, "minecraft:" + laines[i] + "_wool");
        }
        for (int z = -3; z <= 5; z += 4) {
            bloc(-22, 0, z, "minecraft:oak_fence");
            bloc(-22, 1, z, "minecraft:lantern");
            bloc(-18, 0, z, "minecraft:oak_fence");
            bloc(-18, 1, z, "minecraft:lantern");
        }
    }

    private static void alcool(Minecraft mc) {
        fais(() -> {
            rcon("effect clear " + nomA, "clear " + nomA, "clear " + nomB,
                    "item replace entity " + nomA + " hotbar.0 with minecraft:wheat 8",
                    "item replace entity " + nomA + " hotbar.1 with minecraft:water_bucket");
            remplir(13, -1, -22, 21, -1, -18, "minecraft:spruce_planks");
            remplir(13, 0, -22, 21, 2, -22, "minecraft:dark_oak_planks");
            bloc(15, 0, -21, "oneforallsurvival:fermenting_barrel");
            bloc(13, 0, -21, "minecraft:barrel[facing=south]");
            bloc(21, 0, -21, "minecraft:lantern");
            tp(nomA, 15.5, 0, -19.2, 180, 30);
        }, 2);
        fais(() -> viser(mc, 15.5, 0.6, -20.5), 0.3);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            plan("tonneau-pov");
        }, 1.5);
        jusqua(() -> clic(mc, p(15, 0, -21), Direction.SOUTH), () -> ecran(mc), 5);
        pause(1.0);
        fais(() -> majClic(mc, "minecraft:wheat"), 1.0);
        fais(() -> majClic(mc, "minecraft:water_bucket"), 3.5);
        fais(() -> {
            coupe();
            mc.player.closeContainer();
        }, 0.5);
    }

    private static void fabrication(Minecraft mc) {
        fais(() -> {
            rcon("clear " + nomA,
                    "item replace entity " + nomA + " hotbar.0 with oneforallsurvival:cane_must 2",
                    "item replace entity " + nomA + " hotbar.1 with oneforallsurvival:dried_ruin_mushroom 3",
                    "item replace entity " + nomA + " hotbar.2 with minecraft:gunpowder 1",
                    "item replace entity " + nomA + " hotbar.3 with minecraft:sugar 1");
            bloc(17, 0, -21, "minecraft:campfire[lit=true,facing=south]");
            bloc(17, 1, -21, "oneforallsurvival:still[facing=south]");
            tp(nomA, 17.5, 0, -18.9, 180, 0);
        }, 2);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            viser(mc, 17.5, 1.45, -20.5);
            plan("alambic-pov");
        }, 1.8);
        fais(() -> clic(mc, p(17, 1, -21), Direction.SOUTH), 3.0);
        fais(() -> {
            coupe();
            tp(nomA, 23.5, 0, -19.0, 90, 0);
        }, 1.5);
        fais(() -> {
            cine(mc, d(18.9, 2.1, -18.9), d(16.6, 2.0, -18.8), d(17.5, 1.0, -20.5), d(17.5, 1.1, -20.5), 45, 6);
            plan("alambic");
        }, 6);
        fais(() -> {
            coupe();
            // Le labo, en plein air, bien loin de l'alambic.
            bloc(26, 0, -16, "oneforallsurvival:clandestine_lab[facing=south]");
            tp(nomA, 26.5, 0, -14.0, 180, 30);
        }, 2);
        fais(() -> {
            pov(mc, 70);
            main(mc, 1);
            viser(mc, 26.5, 0.8, -15.5);
            plan("labo-pov");
        }, 1.2);
        fais(() -> clic(mc, p(26, 0, -16), Direction.SOUTH), 1.6);
        fais(() -> main(mc, 2), 0.6);
        fais(() -> clic(mc, p(26, 0, -16), Direction.SOUTH), 1.6);
        fais(() -> main(mc, 3), 0.6);
        fais(() -> clic(mc, p(26, 0, -16), Direction.SOUTH), 2.5);
        fais(() -> {
            coupe();
            tp(nomA, 30.5, 0, -10.0, 135, 10);
        }, 8);
        fais(() -> {
            cine(mc, d(28.4, 2.0, -13.6), d(27.6, 2.2, -13.0), d(26.5, 1.0, -15.5), d(26.5, 1.8, -15.5), 50, 6);
            plan("labo-fumee");
        }, 6);
        fais(() -> {
            coupe();
            tp(nomA, 32.5, 0, 8.0, 160, -10);
        }, 8);
        fais(() -> {
            cine(mc, d(33.5, 5.0, 12.0), d(32.0, 6.0, 9.0), d(26.5, 4.0, -15.5), d(26.5, 4.5, -15.5), 60, 6);
            plan("labo-de-loin");
        }, 6);
        fais(() -> {
            coupe();
            bloc(26, 0, -16, "minecraft:air");
        }, 0.5);
    }

    private static void ivresse(Minecraft mc) {
        fais(() -> {
            rcon("effect clear " + nomA, "clear " + nomA, "clear " + nomB);
            donner(nomB, "hotbar.0", "rum");
            donner(nomA, "hotbar.0", "rum");
            tp(nomA, -19.5, 0, 8.5, 180, 0);
            tp(nomB, -19.5, 0, 4.5, 0, 0);
        }, 2.5);
        fais(() -> {
            cine(mc, d(-17.9, 1.75, 5.6), d(-18.4, 1.7, 5.9), d(-19.5, 1.45, 4.5), d(-19.5, 1.45, 4.5), 42, 7);
            plan("boire");
        }, 1.0);
        pose("i_bois");
        attendre("i_bu");
        pause(1.0);
        fais(FilmLoisirs::coupe, 0.2);
        fais(() -> tp(nomB, -25.5, 0, 9.5, -90, 0), 1.0);
        for (int palier = 2; palier <= 4; palier += 1) {
            int n = palier;
            fais(() -> {
                rcon("effect clear " + nomA + " oneforallsurvival:drunk",
                        "effect give " + nomA + " oneforallsurvival:drunk " + n * 120 + " 0",
                        "effect clear " + nomA + " minecraft:nausea");
                tp(nomA, -19.5, 0, 9.0, 180, 4);
            }, 2.0);
            fais(() -> {
                pov(mc, 70);
                main(mc, 8);
                regarder(mc, 180, 4);
                plan("ivresse-" + n);
                mc.options.keyUp.setDown(true);
            }, n == 4 ? 2.6 : 2.2);
            fais(() -> mc.options.keyUp.setDown(false), n == 4 ? 2.0 : 1.0);
            fais(FilmLoisirs::coupe, 0.3);
        }
        // b regarde a tituber.
        fais(() -> tp(nomA, -19.5, 0, 3.0, 0, 0), 1.0);
        pose("i_regarde");
        attendre("i_pret");
        fais(() -> {
            regarder(mc, 0, 0);
            mc.options.keyUp.setDown(true);
        }, 2.0);
        fais(() -> {
            mc.options.keyUp.setDown(false);
            regarder(mc, 0, 0);
        }, 4.0);
        pose("i_vu");
        attendre("i_vu_b");
        // Un verre de trop : le malaise.
        fais(() -> {
            tp(nomA, -19.5, 0, 8.5, 180, -5);
            main(mc, 0);
        }, 1.5);
        fais(() -> {
            pov(mc, 70);
            regarder(mc, 180, -5);
            plan("malaise");
        }, 0.6);
        jusqua(() -> {
            mc.options.keyUse.setDown(true);
            utiliser(mc);
        }, () -> mc.player.hasEffect(SubstanceRegistry.BLACKOUT.get()), 20);
        fais(() -> mc.options.keyUse.setDown(false), 2.5);
        fais(() -> {
            coupe();
            rcon("effect clear " + nomA, "clear " + nomA, "clear " + nomB);
        }, 1.5);
    }

    private static void poussiere(Minecraft mc) {
        fais(() -> {
            donner(nomA, "hotbar.0", "wreck_dust");
            tp(nomA, -19.5, 0, 14.5, 180, 0);
        }, 2);
        fais(() -> {
            pov(mc, 70);
            main(mc, 0);
            regarder(mc, 180, 0);
            plan("poussiere-pov");
        }, 1.5);
        fais(() -> utiliser(mc), 1.5);
        fais(() -> {
            mc.options.keyUp.setDown(true);
            mc.player.setSprinting(true);
        }, 2.4);
        fais(() -> {
            mc.options.keyUp.setDown(false);
            coupe();
            rcon("effect clear " + nomA, "effect give " + nomA + " oneforallsurvival:wreck_crash 12 0");
            tp(nomA, -19.5, 0, 14.5, 180, 25);
        }, 1.5);
        fais(() -> {
            regarder(mc, 180, 25);
            plan("descente-pov");
            mc.options.keyUp.setDown(true);
        }, 3.5);
        fais(() -> {
            mc.options.keyUp.setDown(false);
            coupe();
            rcon("effect clear " + nomA, "clear " + nomA);
        }, 0.5);
    }

    private static void depistage(Minecraft mc) {
        fais(() -> {
            rcon("role set " + nomA + " policier", "effect clear " + nomB,
                    "effect give " + nomB + " oneforallsurvival:drunk 240 0", "clear " + nomB);
            donner(nomA, "hotbar.0", "breathalyzer");
            tp(nomA, 0.5, 0, 0.0, 180, 8);
            tp(nomB, 0.5, 0, -1.9, 0, 8);
        }, 2.5);
        attendre("d_libre");
        fais(() -> {
            main(mc, 0);
            viserAutre(mc, 1.3);
            cine(mc, d(3.0, 1.9, 1.0), d(2.6, 1.8, 0.6), d(0.5, 1.3, -1.0), d(0.5, 1.3, -1.0), 45, 5);
            plan("depistage");
        }, 2.0);
        fais(() -> surAutre(mc), 2.0);
        fais(FilmLoisirs::coupe, 0.2);
        pose("d_demande");
        attendre("d_accepte");
        jusqua(() -> {}, () -> {
            for (ItemStack s : mc.player.getInventory().items) {
                if (s.is(Items.WRITTEN_BOOK)) {
                    proces = s.copy();
                    return true;
                }
            }
            return false;
        }, 10);
        fais(() -> {
            pov(mc, 70);
            mc.setScreen(new BookViewScreen(new BookViewScreen.WrittenBookAccess(proces)));
        }, 0.5);
        fais(() -> plan("proces-verbal"), 4.0);
        fais(() -> {
            coupe();
            mc.setScreen(null);
            rcon("effect clear " + nomB);
        }, 0.5);
    }

    private static void charbon(Minecraft mc) {
        fais(() -> {
            rcon("role set " + nomA + " medecin", "clear " + nomA,
                    "effect give " + nomB + " oneforallsurvival:drunk 480 0");
            donner(nomA, "hotbar.0", "activated_charcoal");
            tp(nomA, 0.5, 0, 0.0, 180, 8);
            tp(nomB, 0.5, 0, -1.9, 0, 0);
        }, 2.5);
        pose("c_pret");
        attendre("c_filme");
        fais(() -> {
            main(mc, 0);
            viserAutre(mc, 1.2);
        }, 2.0);
        fais(() -> surAutre(mc), 0.5);
        pose("c_donne");
        attendre("c_vu");
    }

    private static void finale(Minecraft mc) {
        fais(() -> {
            rcon("clear " + nomA, "clear " + nomB, "role set " + nomA + " citoyen", "effect clear " + nomB,
                    "time set 12600");
            rangee("red", "light_blue", "purple");
            bloc(0, 0, -1, "oneforallsurvival:double_hookah[facing=east]{color:\"orange\"}");
            rcon("item replace entity " + nomA + " hotbar.1 with oneforallsurvival:shisha_tobacco 4",
                    "item replace entity " + nomA + " hotbar.2 with minecraft:charcoal 4");
            tp(nomA, 2.0, 0, -0.5, 90, 20);
            tp(nomB, -1.0, 0, -0.5, -90, 5);
        }, 2.5);
        fais(() -> {
            main(mc, 1);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 0.5);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 0.5);
        fais(() -> {
            main(mc, 2);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 0.8);
        fais(() -> {
            rcon("clear " + nomA);
            main(mc, 8);
            clic(mc, p(0, 0, -1), Direction.SOUTH);
        }, 1.0);
        fais(() -> regarder(mc, 90, -3), 0.2);
        pose("f_pris_a");
        attendre("f_pris_b");
        fais(() -> {
            aspire(mc, true);
            TelephoneShots.poser("f_aspire");
        }, 3.0);
        fais(() -> {
            cine(mc, d(0.5, 1.8, 2.4), d(0.5, 3.0, 6.5), d(0.5, 1.2, -0.8), d(0.5, 1.2, -0.8), 55, 8);
            plan("final");
        }, 1.0);
        fais(() -> {
            aspire(mc, false);
            TelephoneShots.poser("f_souffle");
        }, 7.0);
        fais(FilmLoisirs::coupe, 0.5);
    }

    private static double[] d(double x, double y, double z) {
        return new double[] {x, y, z};
    }

    // --- Scénario du client b -------------------------------------------------------------------------------------

    private static void scenarioB(Minecraft mc) {
        fais(() -> TelephoneShots.journal("b attend"), 0.1);
        // Chicha à deux tuyaux.
        attendre("a_pris");
        fais(() -> {
            pov(mc, 70);
            o = mc.level.getSharedSpawnPos().offset(0, 0, -40);
            main(mc, 8);
            regarder(mc, -90, 25);
        }, 0.6);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 1.2);
        fais(() -> regarder(mc, -90, 0), 0.3);
        pose("b_pris");
        attendre("b_a_toi");
        attendre("b_aspire");
        fais(() -> aspire(mc, true), 3.6);
        fais(() -> aspire(mc, false), 0.3);
        pose("b_souffle");
        attendre("deux_aspire");
        fais(() -> aspire(mc, true), 0.1);
        attendre("deux_souffle");
        fais(() -> aspire(mc, false), 0.5);
        attendre("a_pov_b");
        fais(() -> {
            viserAutre(mc, 1.35);
            plan("pov-b-voit-a");
        }, 0.5);
        pose("b_pov_pret");
        attendre("a_souffle");
        pause(0.5);
        fais(FilmLoisirs::coupe, 0.3);
        pose("b_pov_fini");
        attendre("a_regarde");
        fais(() -> {
            viserAutre(mc, 1.4);
        }, 0.3);
        fais(() -> aspire(mc, true), 3.4);
        fais(() -> aspire(mc, false), 0.5);
        pose("b_souffle_2");
        attendre("a_rendu");
        fais(() -> main(mc, 0), 1.0);
        pose("b_rendu");

        // La grande, de nuit.
        attendre("g_pris_a");
        fais(() -> {
            main(mc, 8);
            regarder(mc, -90, 20);
        }, 0.5);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 1.0);
        fais(() -> regarder(mc, -90, -5), 0.3);
        pose("g_pris_b");
        attendre("g_aspire");
        fais(() -> aspire(mc, true), 0.1);
        attendre("g_souffle");
        fais(() -> aspire(mc, false), 0.3);
        attendre("g_aspire_2");
        fais(() -> aspire(mc, true), 0.1);
        attendre("g_souffle_2");
        fais(() -> aspire(mc, false), 0.3);
        attendre("g_rendu");
        fais(() -> main(mc, 0), 1.0);
        pose("g_rendu_b");

        // Après l'herbe-songe : b dégrise a, gâteau compris.
        attendre("s_pret");
        fais(() -> {
            main(mc, 0);
            viserAutre(mc, 1.2);
        }, 1.5);
        fais(() -> surAutre(mc), 1.0);
        pose("s_sobre");

        // Boire.
        attendre("i_bois");
        fais(() -> {
            main(mc, 0);
            regarder(mc, 0, -8);
        }, 0.8);
        fais(() -> {
            mc.options.keyUse.setDown(true);
            utiliser(mc);
        }, 2.0);
        fais(() -> {
            mc.options.keyUse.setDown(false);
            utiliser(mc);
            mc.options.keyUse.setDown(true);
        }, 2.0);
        fais(() -> mc.options.keyUse.setDown(false), 0.3);
        pose("i_bu");

        // b regarde a tituber.
        attendre("i_regarde");
        fais(() -> {
            rcon("effect clear " + nomB);
            tp(nomB, -19.5, 0, 15.5, 180, 4);
        }, 1.5);
        fais(() -> {
            viserAutre(mc, 1.0);
            plan("pov-b-voit-a-tituber");
        }, 0.3);
        pose("i_pret");
        for (int i = 0; i < 60; i++) {
            fais(() -> viserAutre(mc, 1.0), 0.1);
        }
        attendre("i_vu");
        fais(FilmLoisirs::coupe, 0.3);
        pose("i_vu_b");

        // Dépistage : la demande dans le tchat de b.
        fais(() -> mc.gui.getChat().clearMessages(false), 0.2);
        pose("d_libre");
        attendre("d_demande");
        jusqua(() -> {
            viserAutre(mc, 1.45);
            hud = Hud.TCHAT;
        }, () -> !accepter.isEmpty(), 20);
        fais(() -> plan("depistage-demande"), 3.0);
        fais(() -> mc.player.connection.sendCommand(accepter), 1.5);
        fais(() -> {
            coupe();
            hud = Hud.POV;
        }, 0.3);
        pose("d_accepte");

        // Charbon actif : la vue de b se redresse.
        attendre("c_pret");
        fais(() -> {
            mc.gui.getChat().clearMessages(false);
            viserAutre(mc, 1.45);
        }, 1.0);
        fais(() -> plan("charbon-pov"), 0.5);
        pose("c_filme");
        attendre("c_donne");
        pause(4.0);
        fais(FilmLoisirs::coupe, 0.3);
        pose("c_vu");

        // Le dernier nuage.
        attendre("f_pris_a");
        fais(() -> {
            main(mc, 8);
            regarder(mc, -90, 25);
        }, 0.5);
        fais(() -> clic(mc, p(0, 0, -1), Direction.SOUTH), 1.0);
        fais(() -> regarder(mc, -90, -3), 0.3);
        pose("f_pris_b");
        attendre("f_aspire");
        fais(() -> aspire(mc, true), 0.1);
        attendre("f_souffle");
        fais(() -> aspire(mc, false), 0.3);
        attendre("x_fin");
    }
}
