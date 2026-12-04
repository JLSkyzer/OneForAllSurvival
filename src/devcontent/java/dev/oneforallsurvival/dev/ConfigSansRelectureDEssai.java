package dev.oneforallsurvival.dev;

import com.electronwill.nightconfig.core.file.FileWatcher;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Sur le serveur de GameTest seulement, les configurations serveur du mod ne se relisent plus quand leur fichier change.
 * Les essais règlent une valeur puis la rendent dans le même tick ; le guetteur de fichiers de Forge, sur son propre
 * fil, relisait alors une version dépassée et remettait en mémoire la valeur d'essai.
 *
 * <p>Le guet reste posé avec une action vide : le retirer ferait échouer le retrait que Forge refait à l'arrêt.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ConfigSansRelectureDEssai {

    private static final Logger LOGGER = LogUtils.getLogger();

    private ConfigSansRelectureDEssai() {}

    /** Les configurations serveur sont chargées et guettées avant cet événement, les essais viennent après. */
    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof GameTestServer)) {
            return; // en jeu, la relecture à chaud reste celle de Forge
        }
        int n = 0;
        for (ModConfig config : ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.SERVER)) {
            if ("oneforallsurvival".equals(config.getModId())) {
                try {
                    FileWatcher.defaultInstance().setWatch(config.getFullPath(), () -> {});
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                n++;
            }
        }
        LOGGER.info("Essais : {} configurations serveur ne se relisent plus", n);
    }
}
