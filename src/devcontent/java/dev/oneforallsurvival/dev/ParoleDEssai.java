package dev.oneforallsurvival.dev;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Développement seulement : faire « parler » un vrai joueur dans Simple Voice Chat sans micro, pour le banc à deux
 * clients (cagoule). {@code /e2evoix parler <nom> <ms>} ouvre un canal d'entité sur ce joueur et y envoie une tonalité
 * (440 Hz, trames de 20 ms) : Simple Voice Chat l'envoie aux clients proches comme la voix de ce joueur
 * ({@code PlayerSoundPacket} dont l'expéditeur est l'identifiant de l'entité, lu par javap sur 2.6.22), donc l'icône de
 * parole et les addons (Voice Physics) le voient parler. Ce n'est pas le chemin du micro (non prouvé ici).
 */
@ForgeVoicechatPlugin
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ParoleDEssai implements VoicechatPlugin {

    private static final Logger LOG = LogUtils.getLogger();
    private static final int ECHANTILLONS = 960; // 20 ms à 48 kHz
    private static volatile VoicechatServerApi api;

    @Override
    public String getPluginId() {
        return "oneforallsurvival_parole_essai";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> {
            api = e.getVoicechat();
            LOG.info("[parole-essai] serveur vocal prêt");
        });
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("e2evoix").requires(s -> s.hasPermission(4))
                .then(Commands.literal("parler")
                        .then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("ms", IntegerArgumentType.integer(20, 60_000))
                                        .executes(ctx -> parler(ctx.getSource(), StringArgumentType.getString(ctx, "nom"),
                                                IntegerArgumentType.getInteger(ctx, "ms")))))));
    }

    private static int parler(CommandSourceStack source, String nom, int ms) {
        VoicechatServerApi a = api;
        ServerPlayer p = source.getServer().getPlayerList().getPlayerByName(nom);
        if (a == null || p == null) {
            source.sendSuccess(() -> Component.literal("PAROLE_ABSENT api=" + (a != null) + " joueur=" + (p != null)), false);
            return 0;
        }
        EntityAudioChannel canal = a.createEntityAudioChannel(UUID.randomUUID(), a.fromEntity(p));
        if (canal == null) {
            source.sendSuccess(() -> Component.literal("PAROLE_ABSENT canal"), false);
            return 0;
        }
        canal.setDistance(32f);
        Thread fil = new Thread(() -> {
            OpusEncoder codeur = a.createEncoder();
            short[] trame = new short[ECHANTILLONS];
            long debut = System.nanoTime();
            int n = 0;
            try {
                while ((System.nanoTime() - debut) / 1_000_000L < ms) {
                    for (int i = 0; i < ECHANTILLONS; i++) {
                        double t = (n * ECHANTILLONS + i) / 48_000.0;
                        // Très bas (≈ −44 dB) : le banc tourne la nuit sur les haut-parleurs du PC ; l'icône de parole
                        // vient de l'arrivée des paquets, pas du volume.
                        trame[i] = (short) (Math.sin(2 * Math.PI * 440 * t) * 200);
                    }
                    canal.send(codeur.encode(trame));
                    n++;
                    long cible = debut + n * 20_000_000L;
                    long reste = cible - System.nanoTime();
                    if (reste > 0) {
                        Thread.sleep(reste / 1_000_000L, (int) (reste % 1_000_000L));
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                canal.flush();
                codeur.close();
                LOG.info("[parole-essai] {} : {} trames envoyées", nom, n);
            }
        }, "parole-essai-" + nom);
        fil.setDaemon(true);
        fil.start();
        source.sendSuccess(() -> Component.literal("PAROLE_OK nom=" + nom + " ms=" + ms), false);
        return 1;
    }
}
