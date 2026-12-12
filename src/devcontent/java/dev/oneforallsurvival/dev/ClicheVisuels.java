package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Le cliché de radiographie à l'écran (lot M5, tâche 4, {@code -PwithPack -PsoinShots -PsoinShotsCliche}) : l'objet en
 * main, son icône dans l'inventaire et son infobulle (nom, date, une ligne par fracture, la cachée en rouge), aux deux
 * tailles : 1280 x 720 et la plus petite interface (fenêtre 640 x 480, échelle 2 : 320 x 240).
 */
final class ClicheVisuels {

    private ClicheVisuels() {}

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    static void composer() {
        pas(0.5, "langue", mc -> {
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        deroule("1280x720", 1280, 720);
        deroule("320x240", 640, 480);
    }

    private static void deroule(String t, int largeur, int hauteur) {
        pas(0.5, t + " préparer", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            serveur(mc, (serveur, joueur) -> {
                ItemStack cliche = new ItemStack(HospitalRegistry.CLICHE.get());
                new ClicheData("Robin", serveur.overworld().getDayTime(), System.currentTimeMillis(), List.of(
                        new Mark("left_arm", Kind.FRACTURE, true),
                        new Mark("right_leg", Kind.OPEN_FRACTURE, false),
                        new Mark("left_foot", Kind.FRACTURE, false))).writeTo(cliche);
                joueur.getInventory().setItem(1, cliche);
                joueur.inventoryMenu.broadcastChanges();
            });
        });
        pas(0.8, t + " tenir le cliché", mc -> {
            if (!mc.player.getInventory().getItem(1).is(HospitalRegistry.CLICHE.get())) {
                SoinShots.echec(t + " cliché", "le cliché n'est pas arrivé");
            }
            mc.player.getInventory().selected = 1;
            mc.player.setXRot(60f);
        });
        pas(0.8, t + " image en main", mc -> SoinShots.capturer(mc, t + "-a-main", "le cliché en main"));
        pas(0.3, t + " inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.5, t + " survoler le cliché", mc -> {
            if (mc.screen instanceof InventoryScreen e) {
                var s = e.getMenu().slots.get(37);
                SoinShots.souris(mc, e.getGuiLeft() + s.x + 8, e.getGuiTop() + s.y + 8);
            } else {
                SoinShots.echec(t + " inventaire", "l'inventaire ne s'est pas ouvert");
            }
        });
        pas(0.5, t + " image infobulle", mc -> {
            SoinShots.capturer(mc, t + "-b-infobulle", "infobulle du cliché : nom, date, trois fractures");
            mc.setScreen(null);
            mc.player.getInventory().selected = 0;
        });
    }
}
