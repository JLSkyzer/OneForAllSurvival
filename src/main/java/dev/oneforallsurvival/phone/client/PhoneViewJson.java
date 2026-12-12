package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.Lock;
import dev.oneforallsurvival.phone.net.PhoneSims;
import java.util.function.LongFunction;

/**
 * La vue passée à {@code window.phone.render} (contrat de {@code html/phone/phone.js}) : {@code session}, {@code lock}
 * ({@code "SETUP"}, {@code "LOCKED"} ou {@code "UNLOCKED"}), {@code battery}, {@code serverMillis},
 * {@code zoneOffsetSeconds}, {@code wallpaper}, {@code airplane}, {@code faceId} (retours d'essai du 27/11 : Face ID
 * actif, vue déverrouillée du propriétaire seulement), {@code owner}, {@code ownerName},
 * {@code attemptsLeft}, {@code lockoutSeconds}, {@code last} (nom de {@link PhoneStatePacket.Result}),
 * {@code echoUnread} (lot T5 : mentions d'Écho non vues, 0 hors déverrouillé), {@code shadowNew} (lot T5 : un message
 * d'Ombre attend, faux hors déverrouillé), {@code apps} (lot T5, tâche 12 : les identifiants des applis installées, vide
 * hors déverrouillé) et, depuis le lot
 * T2, {@code net} : {@code {sim, operator, bars, number, holder, founderApp, founderAppAvailable, choices: [{slot,
 * number, operator, validity}], requestable: [{id, name, bars}]}} ({@code sim} et {@code validity} : noms de
 * {@link PhoneSims.Validity} ; {@code founderApp} : l'icône « Antenne » se montre ; {@code founderAppAvailable} : le
 * serveur l'ouvrirait, sinon la page la grise). Lot T6 : {@code net.plan} = {@code {regime, tariff, tariffText,
 * nextTariff, nextTariffText, unpaid, unpaidText, suspended}} (les deux {@code next*} nuls si le tarif ne change pas) ou
 * {@code null} sans ligne et hors déverrouillé ; {@code regime} au nom de
 * {@code PhoneBillingRules.Regime}, jamais déduit d'un titulaire vide.
 *
 * <p>Hors {@link Lock#UNLOCKED}, rien du propriétaire ni des réglages, même si le paquet en portait ; la vue réseau y
 * est réduite une seconde fois ({@link PhoneNetView#locked()} : la page ne croit pas le paquet sur parole) et n'a ni
 * {@code number} ni {@code holder} : seuls l'état grossier de la carte ({@code NONE}, {@code UNKNOWN}, ou
 * {@code ACTIVE} à lire « présente »), l'opérateur et les barres restent, sans cartes, sans opérateurs, sans appli.
 */
public final class PhoneViewJson {

    private PhoneViewJson() {}

    /** La vue, montants formatés par le jeu (la langue du joueur, les coupures réglées par le serveur). */
    public static JsonObject toJson(PhoneStatePacket state) {
        return toJson(state, amount -> CoinMath.format(amount).getString());
    }

    /** La vue, montants formatés par {@code coins} (essais). */
    public static JsonObject toJson(PhoneStatePacket state, LongFunction<String> coins) {
        boolean unlocked = state.lock() == Lock.UNLOCKED;
        JsonObject v = new JsonObject();
        v.addProperty("session", state.session());
        v.addProperty("lock", state.lock().name());
        v.addProperty("battery", state.battery());
        v.addProperty("serverMillis", state.serverMillis());
        v.addProperty("zoneOffsetSeconds", state.zoneOffsetSeconds());
        v.addProperty("wallpaper", state.wallpaper());
        v.addProperty("airplane", unlocked && state.airplane());
        v.addProperty("faceId", unlocked && state.owner() && state.faceId());
        v.addProperty("owner", unlocked && state.owner());
        v.addProperty("ownerName", unlocked ? state.ownerName() : "");
        v.addProperty("attemptsLeft", state.attemptsLeft());
        v.addProperty("lockoutSeconds", state.lockoutSeconds());
        v.addProperty("last", state.last().name());
        v.add("net", net(unlocked ? state.net() : state.net().locked(), unlocked, coins));
        // Lot T5 : la pastille d'Écho (mentions non vues), vue déverrouillée seulement.
        v.addProperty("echoUnread", unlocked ? state.home().echoUnread() : 0);
        v.addProperty("shadowNew", unlocked && state.home().shadowNew());
        // Lot T5, tâche 12 : les applis de l'App Store que le serveur dit installées, seules à paraître sur l'accueil.
        JsonArray apps = new JsonArray();
        if (unlocked) {
            state.home().apps().forEach(app -> apps.add(app.id()));
        }
        v.add("apps", apps);
        // Lot Maire M4 : l'appli Mairie posée d'office ne se désinstalle pas.
        v.addProperty("mayorApp", unlocked && state.home().mayorApp());
        return v;
    }

    private static JsonObject net(PhoneNetView n, boolean unlocked, LongFunction<String> coins) {
        JsonObject o = new JsonObject();
        o.addProperty("sim", n.sim().name());
        o.addProperty("operator", n.operator());
        o.addProperty("bars", n.bars());
        if (unlocked) {
            o.addProperty("number", n.number());
            o.addProperty("holder", n.holder());
        }
        o.addProperty("founderApp", unlocked && n.founderApp());
        o.addProperty("founderAppAvailable", unlocked && n.founderAppAvailable());
        JsonArray choices = new JsonArray();
        JsonArray requestable = new JsonArray();
        if (unlocked) {
            for (PhoneSims.SimChoice c : n.choices()) {
                JsonObject card = new JsonObject();
                card.addProperty("slot", c.slot());
                card.addProperty("number", c.number());
                card.addProperty("operator", c.operator());
                card.addProperty("validity", c.validity().name());
                choices.add(card);
            }
            for (PhoneNetView.OperatorChoice op : n.requestable()) {
                JsonObject r = new JsonObject();
                r.addProperty("id", op.id());
                r.addProperty("name", op.name());
                r.addProperty("bars", op.bars());
                requestable.add(r);
            }
        }
        o.add("choices", choices);
        o.add("requestable", requestable);
        o.add("plan", unlocked && n.plan() != null ? plan(n.plan(), coins) : JsonNull.INSTANCE);
        return o;
    }

    /** L'abonnement de la ligne (lot T6) ; {@code nextTariff} et son texte nuls si le tarif ne change pas. */
    private static JsonObject plan(PhoneNetView.Plan plan, LongFunction<String> coins) {
        JsonObject o = new JsonObject();
        o.addProperty("regime", plan.regime().name());
        o.addProperty("tariff", plan.tariff());
        o.addProperty("tariffText", coins.apply(plan.tariff()));
        if (plan.nextTariff() == null) {
            o.add("nextTariff", JsonNull.INSTANCE);
            o.add("nextTariffText", JsonNull.INSTANCE);
        } else {
            o.addProperty("nextTariff", plan.nextTariff());
            o.addProperty("nextTariffText", coins.apply(plan.nextTariff()));
        }
        o.addProperty("unpaid", plan.unpaid());
        o.addProperty("unpaidText", coins.apply(plan.unpaid()));
        o.addProperty("suspended", plan.suspended());
        return o;
    }
}
