package dev.oneforallsurvival.phone;

import dev.oneforallsurvival.phone.net.PhoneBillingRules;
import dev.oneforallsurvival.phone.net.PhoneSims;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que l'écran du téléphone montre du réseau (lot T2), calculé par le serveur ({@code PhoneService}) et envoyé avec
 * chaque état ({@link PhoneStatePacket#net}). Le jeton d'une carte n'y est jamais : une carte n'y figure que par son
 * numéro formaté, le nom de son opérateur et ce qu'elle vaut.
 *
 * <p>Hors {@link PhoneStatePacket.Lock#UNLOCKED}, seuls {@link #sim} (grossier : aucune, non reconnue ou présente),
 * {@link #operator} et {@link #bars} restent ({@link #locked()}) : ni numéro, ni titulaire, ni cartes de
 * l'inventaire, ni opérateurs demandables, ni appli « Antenne » (ni montrée, ni ouvrable).
 *
 * <p>Lot T6 : {@link #plan}, l'abonnement de la ligne, n'est envoyé qu'au propriétaire déverrouillé.
 *
 * <p>Le serveur n'envoie jamais ce que {@link #decode} refuserait : le constructeur coupe les textes à
 * {@value #MAX_TEXT}, écarte les cartes d'une case hors de {@code 0..40}, coupe les listes à leurs bornes et ramène
 * les barres entre 0 et {@value #MAX_BARS}.
 *
 * @param sim ce que vaut la carte logée
 * @param operator le nom de l'opérateur de la ligne, vide sans ligne
 * @param bars les barres de signal, 0 à 4 (0 en mode avion)
 * @param number le numéro formaté ({@code 06 12 34 56 78}), vide sans ligne ou verrouillé
 * @param holder le titulaire de la carte, vide pour une carte sans nom, sans ligne ou verrouillé
 * @param founderApp l'icône de l'appli « Antenne » se montre-t-elle ? (le propriétaire, déverrouillé, qui fonde un
 *     opérateur, mode avion compris)
 * @param founderAppAvailable le serveur ouvrirait-il l'appli maintenant ({@code OperatorPanels.canOpenFromPhone}) ?
 *     Faux avec {@code founderApp} vrai : l'icône est grisée ; un toucher part quand même et reçoit {@code NO_NETWORK}
 * @param choices les cartes de l'inventaire de celui qui regarde, case par case ({@value #MAX_CHOICES} au plus)
 * @param requestable les opérateurs à qui demander une carte, avec leurs barres ({@value #MAX_REQUESTABLE} au plus)
 * @param plan l'abonnement de la ligne ; nul sans ligne, verrouillé ou pour un autre que le propriétaire
 */
public record PhoneNetView(PhoneSims.Validity sim, String operator, int bars, String number, String holder,
        boolean founderApp, boolean founderAppAvailable, List<PhoneSims.SimChoice> choices,
        List<OperatorChoice> requestable, @Nullable Plan plan) {

    /** Une vue sans abonnement. */
    public PhoneNetView(PhoneSims.Validity sim, String operator, int bars, String number, String holder,
            boolean founderApp, boolean founderAppAvailable, List<PhoneSims.SimChoice> choices,
            List<OperatorChoice> requestable) {
        this(sim, operator, bars, number, holder, founderApp, founderAppAvailable, choices, requestable, null);
    }

    /**
     * L'abonnement de la ligne (lot T6). Aucun identifiant n'y entre.
     *
     * @param regime facturée, prépayée ou gratuite, avec le fondateur en vigueur, comme à la clôture : c'est lui qu'un
     *        écran lit, jamais un titulaire vide
     * @param tariff le tarif du jour, en cuivres
     * @param nextTariff le tarif demandé pour demain, nul s'il ne change pas
     * @param unpaid les impayés de la carte, en cuivres
     * @param suspended la ligne est-elle suspendue ?
     */
    public record Plan(PhoneBillingRules.Regime regime, long tariff, @Nullable Long nextTariff, long unpaid,
            boolean suspended) {

        public Plan {
            Objects.requireNonNull(regime, "regime");
            if (tariff < 0L || unpaid < 0L || nextTariff != null && nextTariff < 0L) {
                throw new IllegalArgumentException("montant d'abonnement négatif");
            }
        }
    }

    /** Un opérateur à qui demander une carte : son identifiant (12 caractères hexadécimaux), son nom, ses barres ici. */
    public record OperatorChoice(String id, String name, int bars) {

        public OperatorChoice {
            id = clip(id);
            name = clip(name);
            bars = clampBars(bars);
        }
    }

    /** Borne de chaque texte sur le réseau ; un texte plus long est coupé à l'écriture de la vue. */
    public static final int MAX_TEXT = 32;
    /** Les cases d'un inventaire de joueur : 36, l'armure (4) et la seconde main. */
    public static final int MAX_CHOICES = 41;
    public static final int MAX_REQUESTABLE = 16;
    public static final int MAX_BARS = 4;

    /** Aucune carte, aucun signal, rien à proposer. */
    public static final PhoneNetView NONE = new PhoneNetView(PhoneSims.Validity.NONE, "", 0, "", "", false, false,
            List.of(), List.of());

    public PhoneNetView {
        sim = sim == null ? PhoneSims.Validity.NONE : sim;
        operator = clip(operator);
        bars = clampBars(bars);
        number = clip(number);
        holder = clip(holder);
        choices = choices == null ? List.of() : choices.stream()
                .filter(c -> c != null && c.validity() != null && c.slot() >= 0 && c.slot() < MAX_CHOICES)
                .limit(MAX_CHOICES)
                .toList();
        requestable = requestable == null ? List.of() : requestable.stream()
                .filter(o -> o != null)
                .limit(MAX_REQUESTABLE)
                .toList();
    }

    private static int clampBars(int bars) {
        return Math.max(0, Math.min(MAX_BARS, bars));
    }

    /** Un texte jamais nul et jamais plus long que {@link #MAX_TEXT} (un NBT forgé ne fait pas lever l'envoi). */
    static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
    }

    /**
     * Ce qu'un écran verrouillé montre : la carte, l'opérateur et les barres, rien d'autre. L'état de la carte y est
     * grossier : {@code NONE} (aucune) et {@code UNKNOWN} (non reconnue) restent, tout le reste ({@code ACTIVE},
     * {@code SUSPENDED}, {@code DEACTIVATED}) devient {@code ACTIVE}, à lire « présente » hors {@code UNLOCKED} : une
     * suspension ou une désactivation, décisions de l'opérateur, ne se lisent pas sans le code.
     *
     * <p>Limite acceptée (revue de la tâche 7) : l'opérateur et les barres restent ceux de la ligne, comme sur un vrai
     * téléphone ; une carte suspendue garde son opérateur à 0 barre, une désactivée n'a plus d'opérateur. Qui sait
     * qu'une antenne de cet opérateur couvre l'endroit peut en déduire que la ligne ne passe pas, pas pourquoi.
     */
    public PhoneNetView locked() {
        PhoneSims.Validity coarse = sim == PhoneSims.Validity.NONE || sim == PhoneSims.Validity.UNKNOWN
                ? sim : PhoneSims.Validity.ACTIVE;
        return new PhoneNetView(coarse, operator, bars, "", "", false, false, List.of(), List.of());
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(sim.ordinal());
        buf.writeUtf(operator, MAX_TEXT);
        buf.writeVarInt(bars);
        buf.writeUtf(number, MAX_TEXT);
        buf.writeUtf(holder, MAX_TEXT);
        buf.writeBoolean(founderApp);
        buf.writeBoolean(founderAppAvailable);
        buf.writeVarInt(choices.size());
        for (PhoneSims.SimChoice c : choices) {
            buf.writeVarInt(c.slot());
            buf.writeUtf(clip(c.number()), MAX_TEXT);
            buf.writeUtf(clip(c.operator()), MAX_TEXT);
            buf.writeByte(c.validity().ordinal());
        }
        buf.writeVarInt(requestable.size());
        for (OperatorChoice o : requestable) {
            buf.writeUtf(o.id(), MAX_TEXT);
            buf.writeUtf(o.name(), MAX_TEXT);
            buf.writeVarInt(o.bars());
        }
        buf.writeBoolean(plan != null);
        if (plan != null) {
            buf.writeByte(plan.regime().ordinal());
            buf.writeVarLong(plan.tariff());
            buf.writeBoolean(plan.nextTariff() != null);
            if (plan.nextTariff() != null) {
                buf.writeVarLong(plan.nextTariff());
            }
            buf.writeVarLong(plan.unpaid());
            buf.writeBoolean(plan.suspended());
        }
    }

    /** Relit une vue ; lève si une liste dépasse sa borne, si un texte est trop long ou si une valeur est hors plage. */
    public static PhoneNetView decode(FriendlyByteBuf buf) {
        PhoneSims.Validity sim = PhoneStatePacket.pick(PhoneSims.Validity.values(), buf.readUnsignedByte(), "sim");
        String operator = buf.readUtf(MAX_TEXT);
        int bars = bars(buf.readVarInt());
        String number = buf.readUtf(MAX_TEXT);
        String holder = buf.readUtf(MAX_TEXT);
        boolean founderApp = buf.readBoolean();
        boolean founderAppAvailable = buf.readBoolean();
        int n = count(buf.readVarInt(), MAX_CHOICES, "cartes");
        List<PhoneSims.SimChoice> choices = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int slot = buf.readVarInt();
            if (slot < 0 || slot >= MAX_CHOICES) {
                throw new DecoderException("case hors de l'inventaire : " + slot);
            }
            String num = buf.readUtf(MAX_TEXT);
            String op = buf.readUtf(MAX_TEXT);
            PhoneSims.Validity v = PhoneStatePacket.pick(PhoneSims.Validity.values(), buf.readUnsignedByte(), "carte");
            choices.add(new PhoneSims.SimChoice(slot, num, op, v));
        }
        int m = count(buf.readVarInt(), MAX_REQUESTABLE, "opérateurs");
        List<OperatorChoice> requestable = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            String id = buf.readUtf(MAX_TEXT);
            String name = buf.readUtf(MAX_TEXT);
            requestable.add(new OperatorChoice(id, name, bars(buf.readVarInt())));
        }
        Plan plan = null;
        if (buf.readBoolean()) {
            PhoneBillingRules.Regime regime = PhoneStatePacket.pick(PhoneBillingRules.Regime.values(),
                    buf.readUnsignedByte(), "régime");
            long tariff = amount(buf.readVarLong());
            Long nextTariff = buf.readBoolean() ? amount(buf.readVarLong()) : null;
            plan = new Plan(regime, tariff, nextTariff, amount(buf.readVarLong()), buf.readBoolean());
        }
        return new PhoneNetView(sim, operator, bars, number, holder, founderApp, founderAppAvailable, choices,
                requestable, plan);
    }

    private static long amount(long value) {
        if (value < 0L) {
            throw new DecoderException("montant négatif : " + value);
        }
        return value;
    }

    private static int bars(int value) {
        if (value < 0 || value > MAX_BARS) {
            throw new DecoderException("barres hors plage : " + value);
        }
        return value;
    }

    private static int count(int value, int max, String what) {
        if (value < 0 || value > max) {
            throw new DecoderException("trop de " + what + " : " + value);
        }
        return value;
    }
}
