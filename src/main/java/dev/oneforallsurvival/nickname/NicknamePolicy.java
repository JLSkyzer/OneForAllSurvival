package dev.oneforallsurvival.nickname;

import dev.oneforallsurvival.nickname.NicknameRules.Refusal;
import dev.oneforallsurvival.nickname.NicknameRules.Verdict;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les règles qui regardent les autres joueurs : surnom déjà porté, ressemblance à un vrai nom, délai entre deux
 * changements. Pures : le monde est donné en arguments.
 */
public final class NicknamePolicy {

    /** Les réglages (config serveur) : longueurs et délai en millisecondes. */
    public record Settings(int min, int max, long cooldownMillis) {}

    private NicknamePolicy() {}

    /**
     * @param who          le joueur dont le surnom change
     * @param requested    le texte demandé
     * @param staff        vrai pour l'équipe : ni délai ni règle de ressemblance (la forme et les doublons restent)
     * @param now          l'horloge, en millisecondes
     * @param realNameKeys les vrais noms connus, par clé de comparaison ({@link NicknameRules#key})
     */
    public static Verdict check(NicknameData data, UUID who, String requested, boolean staff, long now, Settings settings,
            Map<String, UUID> realNameKeys) {
        Verdict shape = NicknameRules.checkShape(requested, settings.min(), settings.max());
        if (!shape.ok()) {
            return shape;
        }
        String nickname = shape.nickname();
        Optional<String> current = data.nickname(who);
        if (current.isPresent() && current.get().equals(nickname)) {
            return refused(Refusal.SAME, "");
        }
        String key = NicknameRules.key(nickname);
        Optional<UUID> holder = data.ownerOfNickname(nickname);
        if (holder.isPresent() && !holder.get().equals(who)) {
            return refused(Refusal.TAKEN, "");
        }
        if (!staff) {
            UUID real = realNameKeys.get(key);
            // Son propre vrai nom est permis (autre casse ou accents) : il ne trompe personne.
            if (real != null && !real.equals(who)) {
                return refused(Refusal.REAL_NAME, "");
            }
            long since = now - data.changedAt(who);
            if (data.changedAt(who) > 0 && since < settings.cooldownMillis()) {
                return refused(Refusal.COOLDOWN, Long.toString(settings.cooldownMillis() - since));
            }
        }
        return shape;
    }

    private static Verdict refused(Refusal refusal, String argument) {
        return new Verdict(refusal, argument, "");
    }
}
