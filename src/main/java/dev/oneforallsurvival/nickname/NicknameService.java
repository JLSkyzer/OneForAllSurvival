package dev.oneforallsurvival.nickname;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.nickname.NicknameRules.Verdict;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.slf4j.Logger;

/**
 * Les surnoms côté serveur : lire, poser, retirer, et faire suivre le nom affiché (chat, plaque, liste des joueurs).
 * Un surnom ne touche jamais au profil du joueur : son vrai nom reste celui des journaux du serveur.
 */
public final class NicknameService {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean cacheWarned;

    private NicknameService() {}

    /** L'horloge du délai : le temps réel, en millisecondes (le délai court aussi serveur arrêté). */
    public static long now() {
        return System.currentTimeMillis();
    }

    /** Les données du monde ; vide tant que le monde principal n'existe pas (démarrage). */
    public static Optional<NicknameSavedData> saved(MinecraftServer server) {
        if (server == null || server.overworld() == null) {
            return Optional.empty();
        }
        return Optional.of(NicknameSavedData.get(server));
    }

    public static Optional<String> nicknameOf(MinecraftServer server, UUID player) {
        return saved(server).flatMap(s -> s.data().nickname(player));
    }

    /**
     * Les vrais noms connus par clé de comparaison : les joueurs vus (index du monde) et ceux du cache des profils du
     * serveur, lu tel quel (jamais {@code GameProfileCache.get(String)}, qui interroge le réseau et invente un profil
     * hors ligne).
     */
    public static Map<String, UUID> realNameKeys(MinecraftServer server) {
        Map<String, UUID> keys = new HashMap<>();
        for (GameProfile profile : cachedProfiles(server)) {
            keys.put(NicknameRules.key(profile.getName()), profile.getId());
        }
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            keys.put(NicknameRules.key(online.getGameProfile().getName()), online.getUUID());
        }
        saved(server).ifPresent(s -> keys.putAll(s.data().realNameKeys()));
        return keys;
    }

    @SuppressWarnings("unchecked")
    private static Iterable<GameProfile> cachedProfiles(MinecraftServer server) {
        GameProfileCache cache = server.getProfileCache();
        if (cache == null) {
            return java.util.List.of();
        }
        try {
            Map<String, Object> byName = ObfuscationReflectionHelper.getPrivateValue(GameProfileCache.class, cache, "f_10966_");
            if (byName == null || byName.isEmpty()) {
                return java.util.List.of();
            }
            Method profile = ObfuscationReflectionHelper.findMethod(byName.values().iterator().next().getClass(), "m_11028_");
            java.util.List<GameProfile> out = new java.util.ArrayList<>();
            for (Object info : java.util.List.copyOf(byName.values())) {
                out.add((GameProfile) profile.invoke(info));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!cacheWarned) {
                cacheWarned = true;
                LOGGER.warn("Surnoms : cache des profils illisible, seuls les joueurs vus par le monde sont reconnus", e);
            }
            return java.util.List.of();
        }
    }

    /** Le vrai nom d'un joueur : connecté, vu, ou dans le cache des profils ; sinon son identifiant. */
    public static String realNameOf(MinecraftServer server, UUID player) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        Optional<String> seen = saved(server).flatMap(s -> s.data().realName(player));
        if (seen.isPresent()) {
            return seen.get();
        }
        for (GameProfile profile : cachedProfiles(server)) {
            if (profile.getId().equals(player)) {
                return profile.getName();
            }
        }
        return player.toString();
    }

    /** Le joueur dont c'est le vrai nom (clé de comparaison), s'il est connu. */
    public static Optional<UUID> playerByRealName(MinecraftServer server, String name) {
        return Optional.ofNullable(realNameKeys(server).get(NicknameRules.key(name)));
    }

    /**
     * Pose un surnom. {@code staff} : ni délai ni règle de ressemblance. Rend le verdict ; le surnom est posé si
     * {@code ok()}.
     */
    public static Verdict trySet(MinecraftServer server, UUID who, String requested, boolean staff) {
        NicknameSavedData saved = NicknameSavedData.get(server);
        NicknameData data = saved.data();
        Verdict verdict = NicknamePolicy.check(data, who, requested, staff, now(), NicknameConfig.settings(),
                realNameKeys(server));
        if (verdict.ok()) {
            data.set(who, verdict.nickname(), now(), !staff);
            saved.changed();
            changed(server, who, verdict.nickname());
        }
        return verdict;
    }

    /** Retire le surnom. Faux s'il n'y en avait pas. */
    public static boolean reset(MinecraftServer server, UUID who) {
        NicknameSavedData saved = NicknameSavedData.get(server);
        if (!saved.data().reset(who)) {
            return false;
        }
        saved.changed();
        changed(server, who, "");
        return true;
    }

    /** Note le vrai nom d'un joueur qui se connecte (index des noms vus). */
    public static void noteLogin(ServerPlayer player) {
        saved(player.server).ifPresent(s -> {
            s.data().noteRealName(player.getUUID(), player.getGameProfile().getName());
            if (s.data().takeDirty()) {
                s.changed();
            }
        });
    }

    /** Le nom affiché suit tout de suite : joueur concerné, liste des joueurs, et copie des clients. */
    private static void changed(MinecraftServer server, UUID who, String nickname) {
        ServerPlayer online = server.getPlayerList().getPlayer(who);
        if (online != null) {
            online.refreshDisplayName();
            online.refreshTabListName();
        }
        NicknameNetwork.sendToAll(new NicknameSyncPacket(false, Map.of(who, nickname)));
    }

    /** À la connexion : tous les surnoms au nouveau venu, le sien aux autres. */
    public static void sendOnLogin(ServerPlayer player) {
        Optional<NicknameSavedData> saved = saved(player.server);
        if (saved.isEmpty()) {
            return;
        }
        Map<UUID, String> all = saved.get().data().allNicknames();
        NicknameNetwork.send(player, new NicknameSyncPacket(true, all));
        String mine = all.get(player.getUUID());
        if (mine != null) {
            for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
                if (other != player) {
                    NicknameNetwork.send(other, new NicknameSyncPacket(false, Map.of(player.getUUID(), mine)));
                }
            }
            // Le nom en cache de ce joueur a pu être lu avant que tout soit en place.
            player.refreshDisplayName();
            player.refreshTabListName();
        }
    }
}
