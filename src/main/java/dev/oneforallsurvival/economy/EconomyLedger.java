package dev.oneforallsurvival.economy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * Le registre de l'économie, unique pour le serveur (données du monde principal) : le total créé par source, le
 * total détruit par cause, le total transféré par genre, les lignes du journal (les plus anciennes effacées au-delà de
 * {@link EconomyConfig#ledgerMaxLines()}, jamais les totaux) et les joueurs qui ont reçu leur somme de départ.
 * Ne se touche que depuis le fil du serveur.
 */
public final class EconomyLedger extends SavedData {

    public static final String KEY = "oneforallsurvival_economy";
    /** Lignes par page de {@link #entries(int)}. */
    public static final int PAGE_SIZE = 10;
    /** Longueur maximale du motif gardé. */
    public static final int MAX_REASON = 200;

    /**
     * Une ligne du journal. {@code kind} vaut {@link MoneySource#kind()} ou {@link MoneySink#kind()}
     * ({@code created.staff}, {@code destroyed.fire}) ; {@code epochMillis} est l'heure réelle.
     */
    public record Entry(long epochMillis, @Nullable UUID author, long amount, String kind, String reason) {}

    private final long[] created = new long[MoneySource.values().length];
    private final long[] destroyed = new long[MoneySink.values().length];
    /** Transferts entre personnes : ni créés ni détruits, ils ne comptent pas dans {@link #inCirculation()}. */
    private final long[] transferred = new long[MoneyTransfer.values().length];
    /** Du plus ancien au plus récent. */
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private final Set<UUID> startingGiven = new HashSet<>();
    /** Morts qui ont donné du butin. */
    private long lootKills;
    /** Butin total par joueur crédité, en cuivres. */
    private final Map<UUID, Long> lootByPlayer = new HashMap<>();
    /** Butin total par palier de la table, en cuivres. */
    private final Map<String, Long> lootByTier = new HashMap<>();
    /** Réclamations de quêtes payées. */
    private long questClaims;
    /** Récompenses de quêtes par joueur, en cuivres. */
    private final Map<UUID, Long> questByPlayer = new HashMap<>();
    /** Récompenses de quêtes par modèle (ou événement), en cuivres. */
    private final Map<String, Long> questByTemplate = new HashMap<>();
    /** Prélèvements de factures publiques refusés (aucune pièce n'a bougé). */
    private long refusedDebits;

    /** Genre de la ligne du journal d'un prélèvement refusé (rien n'est créé, détruit ni transféré). */
    public static final String KIND_DEBIT_REFUSED = "debit.refused";

    /**
     * Genres des lignes du journal des gestes du maire et de l'équipe sur l'électricité (lot E6, tâche 6) : rien n'est
     * créé, détruit ni transféré par ces lignes ; le montant est le réglage en cuivres (plafond, prix, abonnement), la
     * caisse versée au fondateur (suppression), ou 0.
     */
    public static final String KIND_POWER_CAP = "power.cap";
    public static final String KIND_POWER_TAX = "power.tax";
    public static final String KIND_POWER_PRICE = "power.price";
    public static final String KIND_POWER_SUBSCRIPTION = "power.subscription";
    public static final String KIND_POWER_OWNER = "power.owner";
    public static final String KIND_POWER_REMOVE = "power.remove";

    /**
     * Genres des lignes du journal des gestes du maire et de l'équipe sur les opérateurs du téléphone (lot T2, tâche
     * 11 ; taxe : lot T6), comme ceux de l'électricité : le montant est le réglage en cuivres (plafond, tarif), la caisse
     * versée au fondateur (suppression), ou 0.
     */
    public static final String KIND_PHONE_CAP = "phone.cap";
    public static final String KIND_PHONE_TARIFF = "phone.tariff";
    public static final String KIND_PHONE_OWNER = "phone.owner";
    public static final String KIND_PHONE_REMOVE = "phone.remove";
    public static final String KIND_PHONE_TAX = "phone.tax";

    /** Factures d'électricité payées (prélevées ou réglées par l'objet), et leur total en cuivres. */
    private long electricityBills;
    private long electricityTotal;
    /** Abonnements du téléphone payés, et leur total en cuivres. */
    private long phoneBills;
    private long phoneTotal;

    EconomyLedger() {}

    public static EconomyLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(EconomyLedger::load, EconomyLedger::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Écriture
    // ---------------------------------------------------------------------------------------------

    /** Compte des pièces créées. Un montant nul ou négatif n'est pas noté. */
    public void created(MoneySource source, long amount, @Nullable UUID author, String reason) {
        created(source, amount, author, reason, EconomyConfig.ledgerMaxLines(), System.currentTimeMillis());
    }

    /** Compte des pièces détruites. Un montant nul ou négatif n'est pas noté. */
    public void destroyed(MoneySink sink, long amount, @Nullable UUID author, String reason) {
        destroyed(sink, amount, author, reason, EconomyConfig.ledgerMaxLines(), System.currentTimeMillis());
    }

    /**
     * Compte un transfert d'argent (entre deux personnes ou vers le trésor) : aucune pièce n'est créée ni détruite.
     * Un montant nul ou négatif n'est pas noté.
     */
    public void transferred(MoneyTransfer type, long amount, @Nullable UUID author, String reason) {
        transferred(type, amount, author, reason, EconomyConfig.ledgerMaxLines(), System.currentTimeMillis());
    }

    void transferred(MoneyTransfer type, long amount, @Nullable UUID author, String reason, int maxLines, long now) {
        if (amount <= 0L) {
            return;
        }
        transferred[type.ordinal()] = Math.addExact(transferred[type.ordinal()], amount);
        add(new Entry(now, author, amount, type.kind(), clip(reason)), maxLines);
    }

    void created(MoneySource source, long amount, @Nullable UUID author, String reason, int maxLines, long now) {
        if (amount <= 0L) {
            return;
        }
        created[source.ordinal()] = Math.addExact(created[source.ordinal()], amount);
        add(new Entry(now, author, amount, source.kind(), clip(reason)), maxLines);
    }

    void destroyed(MoneySink sink, long amount, @Nullable UUID author, String reason, int maxLines, long now) {
        if (amount <= 0L) {
            return;
        }
        destroyed[sink.ordinal()] = Math.addExact(destroyed[sink.ordinal()], amount);
        add(new Entry(now, author, amount, sink.kind(), clip(reason)), maxLines);
    }

    /**
     * Compte le butin d'une mort : le total {@link MoneySource#MOB_LOOT}, le nombre de morts payantes, le total du
     * joueur et celui du palier. Une ligne de journal seulement si {@code journal} (gros butin) : une ligne par mort
     * pousserait dehors les autres lignes. Un montant nul ou négatif n'est pas noté.
     */
    public void lootCreated(UUID player, String tierId, long amount, String reason, boolean journal) {
        lootCreated(player, tierId, amount, reason, journal, EconomyConfig.ledgerMaxLines(), System.currentTimeMillis());
    }

    void lootCreated(UUID player, String tierId, long amount, String reason, boolean journal, int maxLines, long now) {
        if (amount <= 0L) {
            return;
        }
        int i = MoneySource.MOB_LOOT.ordinal();
        created[i] = Math.addExact(created[i], amount);
        lootKills++;
        lootByPlayer.merge(player, amount, Math::addExact);
        lootByTier.merge(tierId, amount, Math::addExact);
        if (journal) {
            add(new Entry(now, player, amount, MoneySource.MOB_LOOT.kind(), clip(reason)), maxLines);
        } else {
            setDirty();
        }
    }

    /**
     * Compte une récompense de quête payée : le total {@link MoneySource#QUEST}, le nombre de réclamations, le total du
     * joueur et celui du modèle. Une ligne de journal « quête : &lt;id&gt; » seulement si {@code journal} (grosse
     * récompense). Un montant nul ou négatif n'est pas noté.
     */
    public void questCreated(UUID player, String templateId, long amount, boolean journal) {
        questCreated(player, templateId, amount, journal, EconomyConfig.ledgerMaxLines(), System.currentTimeMillis());
    }

    void questCreated(UUID player, String templateId, long amount, boolean journal, int maxLines, long now) {
        if (amount <= 0L) {
            return;
        }
        int i = MoneySource.QUEST.ordinal();
        created[i] = Math.addExact(created[i], amount);
        questClaims++;
        questByPlayer.merge(player, amount, Math::addExact);
        questByTemplate.merge(templateId, amount, Math::addExact);
        if (journal) {
            add(new Entry(now, player, amount, MoneySource.QUEST.kind(), clip("quête : " + templateId)), maxLines);
        } else {
            setDirty();
        }
    }

    /**
     * Compte une facture refusée au prélèvement (total insuffisant), à son premier refus seulement : le compteur
     * {@link #refusedDebits()} et une ligne du journal ({@link #KIND_DEBIT_REFUSED}, montant de la facture) datée de
     * {@code now} (horloge de l'économie). Aucune pièce n'a bougé : aucun total ne change.
     */
    public void debitRefused(@Nullable UUID debtor, long amount, String reason, long now) {
        refusedDebits++;
        add(new Entry(now, debtor, Math.max(0L, amount), KIND_DEBIT_REFUSED, clip(reason)),
                EconomyConfig.ledgerMaxLines());
    }

    /**
     * Note une ligne au journal sans toucher aux totaux (un geste qui ne crée, ne détruit ni ne transfère rien : les
     * réglages du maire sur l'électricité, par exemple). Montant négatif : 0.
     */
    public void noted(String kind, @Nullable UUID author, long amount, String reason) {
        add(new Entry(System.currentTimeMillis(), author, Math.max(0L, amount), kind, clip(reason)),
                EconomyConfig.ledgerMaxLines());
    }

    /** Compte une facture d'électricité payée (son montant entier, taxe comprise). */
    public void electricityPaid(long amount) {
        if (amount <= 0L) {
            return;
        }
        electricityBills++;
        long sum = electricityTotal + amount;
        electricityTotal = sum < electricityTotal ? Long.MAX_VALUE : sum;
        setDirty();
    }

    /** Factures d'électricité payées depuis le début. */
    public long electricityBillsPaid() {
        return electricityBills;
    }

    /** Total des factures d'électricité payées, en cuivres (taxe comprise). */
    public long electricityPaidTotal() {
        return electricityTotal;
    }

    /** Compte un abonnement du téléphone payé (son montant entier, taxe comprise). */
    public void phonePaid(long amount) {
        if (amount <= 0L) {
            return;
        }
        phoneBills++;
        long sum = phoneTotal + amount;
        phoneTotal = sum < phoneTotal ? Long.MAX_VALUE : sum;
        setDirty();
    }

    /** Abonnements du téléphone payés depuis le début. */
    public long phoneBillsPaid() {
        return phoneBills;
    }

    /** Total des abonnements du téléphone payés, en cuivres (taxe comprise). */
    public long phonePaidTotal() {
        return phoneTotal;
    }

    /** Factures refusées au moins une fois au prélèvement, depuis le début (une facture refusée chaque nuit compte une fois). */
    public long refusedDebits() {
        return refusedDebits;
    }

    private void add(Entry entry, int maxLines) {
        entries.addLast(entry);
        while (entries.size() > Math.max(1, maxLines)) {
            entries.removeFirst();
        }
        setDirty();
    }

    private static String clip(String reason) {
        String text = reason == null ? "" : reason;
        return text.length() <= MAX_REASON ? text : text.substring(0, MAX_REASON);
    }

    /**
     * Note que ce joueur a reçu sa somme de départ.
     *
     * @return vrai si l'identifiant était inconnu, donc si la somme est due
     */
    public boolean markStartingGiven(UUID player) {
        if (!startingGiven.add(player)) {
            return false;
        }
        setDirty();
        return true;
    }

    public boolean hasReceivedStarting(UUID player) {
        return startingGiven.contains(player);
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    public long totalCreated(MoneySource source) {
        return created[source.ordinal()];
    }

    public long totalDestroyed(MoneySink sink) {
        return destroyed[sink.ordinal()];
    }

    /** Total des transferts de ce genre depuis le début. */
    public long totalTransferred(MoneyTransfer type) {
        return transferred[type.ordinal()];
    }

    /**
     * Créé moins détruit : ce qui existe encore, d'après les comptes. Peut être négatif si des pièces que le
     * registre n'a jamais vues naître (mode créatif, par exemple) ont brûlé.
     */
    public long inCirculation() {
        long total = 0L;
        for (long value : created) {
            total += value;
        }
        for (long value : destroyed) {
            total -= value;
        }
        return total;
    }

    /** Morts qui ont donné du butin, depuis le début. */
    public long lootKills() {
        return lootKills;
    }

    /** Butin total par joueur, en cuivres (copie). */
    public Map<UUID, Long> lootByPlayer() {
        return new HashMap<>(lootByPlayer);
    }

    /** Butin total par palier, en cuivres (copie). */
    public Map<String, Long> lootByTier() {
        return new HashMap<>(lootByTier);
    }

    /** Réclamations de quêtes payées, depuis le début. */
    public long questClaims() {
        return questClaims;
    }

    /** Récompenses de quêtes par joueur, en cuivres (copie). */
    public Map<UUID, Long> questByPlayer() {
        return new HashMap<>(questByPlayer);
    }

    /** Récompenses de quêtes par modèle, en cuivres (copie). */
    public Map<String, Long> questByTemplate() {
        return new HashMap<>(questByTemplate);
    }

    public int entryCount() {
        return entries.size();
    }

    /** Nombre de pages (au moins 1). */
    public int pageCount() {
        return Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Une page du journal, de la ligne la plus récente à la plus ancienne ; la page 0 est la plus récente. */
    public List<Entry> entries(int page) {
        List<Entry> out = new ArrayList<>(PAGE_SIZE);
        if (page < 0) {
            return out;
        }
        long skip = (long) page * PAGE_SIZE;
        Iterator<Entry> newestFirst = entries.descendingIterator();
        for (long i = 0; i < skip && newestFirst.hasNext(); i++) {
            newestFirst.next();
        }
        while (out.size() < PAGE_SIZE && newestFirst.hasNext()) {
            out.add(newestFirst.next());
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    /** Les totaux sont gardés par nom de source ou de cause : l'ordre des énumérations peut changer. */
    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag createdTag = new CompoundTag();
        for (MoneySource source : MoneySource.values()) {
            createdTag.putLong(source.name(), created[source.ordinal()]);
        }
        CompoundTag destroyedTag = new CompoundTag();
        for (MoneySink sink : MoneySink.values()) {
            destroyedTag.putLong(sink.name(), destroyed[sink.ordinal()]);
        }
        CompoundTag transferredTag = new CompoundTag();
        for (MoneyTransfer type : MoneyTransfer.values()) {
            transferredTag.putLong(type.name(), transferred[type.ordinal()]);
        }
        tag.put("created", createdTag);
        tag.put("transferred", transferredTag);
        tag.put("destroyed", destroyedTag);
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag line = new CompoundTag();
            line.putLong("t", entry.epochMillis());
            if (entry.author() != null) {
                line.putUUID("a", entry.author());
            }
            line.putLong("n", entry.amount());
            line.putString("k", entry.kind());
            line.putString("r", entry.reason());
            list.add(line);
        }
        tag.put("entries", list);
        ListTag started = new ListTag();
        for (UUID uuid : startingGiven) {
            started.add(NbtUtils.createUUID(uuid));
        }
        tag.put("starting", started);
        CompoundTag loot = new CompoundTag();
        loot.putLong("kills", lootKills);
        ListTag players = new ListTag();
        lootByPlayer.forEach((uuid, amount) -> {
            CompoundTag line = new CompoundTag();
            line.putUUID("u", uuid);
            line.putLong("n", amount);
            players.add(line);
        });
        loot.put("players", players);
        CompoundTag tiers = new CompoundTag();
        lootByTier.forEach(tiers::putLong);
        loot.put("tiers", tiers);
        tag.put("loot", loot);
        CompoundTag quest = new CompoundTag();
        quest.putLong("claims", questClaims);
        ListTag questPlayers = new ListTag();
        questByPlayer.forEach((uuid, amount) -> {
            CompoundTag line = new CompoundTag();
            line.putUUID("u", uuid);
            line.putLong("n", amount);
            questPlayers.add(line);
        });
        quest.put("players", questPlayers);
        CompoundTag templates = new CompoundTag();
        questByTemplate.forEach(templates::putLong);
        quest.put("templates", templates);
        tag.put("quest", quest);
        CompoundTag debit = new CompoundTag();
        debit.putLong("refused", refusedDebits);
        tag.put("debit", debit);
        CompoundTag power = new CompoundTag();
        power.putLong("bills", electricityBills);
        power.putLong("total", electricityTotal);
        tag.put("power", power);
        CompoundTag phone = new CompoundTag();
        phone.putLong("bills", phoneBills);
        phone.putLong("total", phoneTotal);
        tag.put("phone", phone);
        return tag;
    }

    public static EconomyLedger load(CompoundTag tag) {
        EconomyLedger ledger = new EconomyLedger();
        CompoundTag createdTag = tag.getCompound("created");
        for (MoneySource source : MoneySource.values()) {
            ledger.created[source.ordinal()] = createdTag.getLong(source.name());
        }
        CompoundTag destroyedTag = tag.getCompound("destroyed");
        for (MoneySink sink : MoneySink.values()) {
            ledger.destroyed[sink.ordinal()] = destroyedTag.getLong(sink.name());
        }
        CompoundTag transferredTag = tag.getCompound("transferred");
        for (MoneyTransfer type : MoneyTransfer.values()) {
            ledger.transferred[type.ordinal()] = transferredTag.getLong(type.name());
        }
        for (Tag raw : tag.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ledger.entries.addLast(new Entry(line.getLong("t"), line.hasUUID("a") ? line.getUUID("a") : null,
                    line.getLong("n"), line.getString("k").toLowerCase(Locale.ROOT), line.getString("r")));
        }
        for (Tag raw : tag.getList("starting", Tag.TAG_INT_ARRAY)) {
            ledger.startingGiven.add(NbtUtils.loadUUID(raw));
        }
        // Un registre d'avant le lot E4 n'a pas de « loot » : tout se relit à zéro.
        CompoundTag loot = tag.getCompound("loot");
        ledger.lootKills = loot.getLong("kills");
        for (Tag raw : loot.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            if (line.hasUUID("u")) {
                ledger.lootByPlayer.put(line.getUUID("u"), line.getLong("n"));
            }
        }
        CompoundTag tiers = loot.getCompound("tiers");
        for (String tier : tiers.getAllKeys()) {
            ledger.lootByTier.put(tier, tiers.getLong(tier));
        }
        // Un registre d'avant le lot E5 n'a pas de « quest » : tout se relit à zéro.
        CompoundTag quest = tag.getCompound("quest");
        ledger.questClaims = quest.getLong("claims");
        for (Tag raw : quest.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            if (line.hasUUID("u")) {
                ledger.questByPlayer.put(line.getUUID("u"), line.getLong("n"));
            }
        }
        CompoundTag templates = quest.getCompound("templates");
        for (String template : templates.getAllKeys()) {
            ledger.questByTemplate.put(template, templates.getLong(template));
        }
        // Un registre d'avant le lot E6 n'a pas de « debit » : zéro refus.
        ledger.refusedDebits = tag.getCompound("debit").getLong("refused");
        // Un registre d'avant la tâche 6 d'E6 n'a pas de « power » : zéro facture d'électricité payée.
        ledger.electricityBills = Math.max(0L, tag.getCompound("power").getLong("bills"));
        ledger.electricityTotal = Math.max(0L, tag.getCompound("power").getLong("total"));
        // Un registre d'avant le lot T6 n'a pas de « phone » : zéro abonnement payé.
        ledger.phoneBills = Math.max(0L, tag.getCompound("phone").getLong("bills"));
        ledger.phoneTotal = Math.max(0L, tag.getCompound("phone").getLong("total"));
        return ledger;
    }
}
