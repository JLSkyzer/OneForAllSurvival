package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;

/**
 * La guérison passive (demande de Killian du 19/12/2026 : se soigner quasiment seul, sans RP dur). First Aid coupe la
 * régénération de Minecraft ({@code allowNaturalRegeneration = false}) : sans ce service, une partie entamée ne
 * remontait qu'avec un objet, un lit d'hôpital ou le soin du sommeil. Ici, chaque partie qui ne saigne pas et n'est
 * pas infectée regagne des points, lentement éveillé, plus vite allongé ou endormi, et pas juste après un coup, sans
 * jamais dépasser la moitié du maximum de la partie (réglage {@code regenCapFraction}). Une nuit dormie raccourcit la
 * consolidation des fractures ; elle ne guérit pas l'infection, qui exige un médecin. Les arrêts par le temps du
 * saignement léger et des fractures vivent dans leurs services.
 */
public final class NaturalHealing {

    private static final Map<ServerPlayer, Long> LAST_DAMAGE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> COUNTER = new WeakHashMap<>();

    private NaturalHealing() {}

    /** Note l'instant du dernier dégât qui n'est pas celui d'une blessure (saignement, infection). */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getSource().is(BleedingService.WOUND_DAMAGE)) {
            LAST_DAMAGE.put(player, player.serverLevel().getGameTime());
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            tick(player);
        }
    }

    /** Un tic d'un joueur connecté : au bout de l'intervalle, chaque partie permise regagne des points. */
    public static void tick(ServerPlayer player) {
        int seconds = MedicalConfig.regenSeconds();
        if (seconds <= 0 || !player.isAlive() || player.isSpectator() || DownedService.isDowned(player)) {
            return;
        }
        int interval = NaturalHealingRules.regenInterval(seconds, resting(player), MedicalConfig.regenRestFactor());
        int count = COUNTER.merge(player, 1, Integer::sum);
        if (count < interval) {
            return;
        }
        COUNTER.put(player, 0);
        step(player);
    }

    /** Oublie le compte et le dernier dégât d'un joueur (essais : repartir d'un joueur qui n'a rien subi). */
    public static void forget(ServerPlayer player) {
        COUNTER.remove(player);
        LAST_DAMAGE.remove(player);
    }

    /** Allongé ou endormi : au lit, y compris le lit d'hôpital. */
    static boolean resting(Player player) {
        return player.isSleeping();
    }

    /**
     * Un pas de régénération, si rien ne l'empêche ; rend le nombre de parties qui ont monté. Une partie au plafond
     * (moitié de son maximum par défaut), même déjà au-dessus, ne monte pas.
     */
    public static int step(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long since = now - LAST_DAMAGE.getOrDefault(player, Long.MIN_VALUE / 4);
        if (!NaturalHealingRules.mayRegenerate(since, MedicalConfig.regenCombatPauseSeconds(),
                player.getFoodData().getFoodLevel(), MedicalConfig.regenMinFood())) {
            return 0;
        }
        int healed = 0;
        double fraction = MedicalConfig.regenCapFraction();
        for (PartState part : FirstAidBody.parts(player)) {
            if (NaturalHealingRules.atRegenCap(part.current(), part.max(), fraction) || blocked(player, part)) {
                continue;
            }
            float next = NaturalHealingRules.regenerated(part.current(), part.max(), MedicalConfig.regenPoints(),
                    fraction);
            if (FirstAidBody.set(player, part.part(), next)) {
                healed++;
            }
        }
        return healed;
    }

    /** Une partie qui saigne ou est infectée ne régénère pas : d'abord la plaie. */
    private static boolean blocked(ServerPlayer player, PartState part) {
        for (Wound w : BodyWounds.of(player, part.part())) {
            WoundKind.Family family = w.kind().family();
            if (family == WoundKind.Family.BLEEDING || family == WoundKind.Family.INFECTION) {
                return true;
            }
        }
        return false;
    }

    /** Fin d'une nuit : ceux qui ont dormi assez voient leurs fractures avancer (jamais l'infection). */
    public static void onSleepFinished(SleepFinishedTimeEvent event) {
        for (Player player : event.getLevel().players()) {
            if (player instanceof ServerPlayer sp && player.isSleepingLongEnough()) {
                sleep(sp);
            }
        }
    }

    /** L'effet d'une nuit dormie sur un joueur (aussi appelé par les essais) : les fractures avancent. */
    public static void sleep(ServerPlayer player) {
        FractureService.sleep(player);
    }
}
