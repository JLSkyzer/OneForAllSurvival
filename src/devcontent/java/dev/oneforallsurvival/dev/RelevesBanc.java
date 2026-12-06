package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneySink;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Status;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.net.PhoneBilling;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.shadow.ShadowBook;
import dev.oneforallsurvival.phone.shadow.ShadowRules;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreCatalog;
import java.util.Collection;
import java.util.List;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Les relevés du banc à deux clients pour le lot T5 (commandes {@code e2etel duo echo|ombre|applis}), calculés sur les
 * livres du serveur sans rien y changer. Une réponse finit au journal des clients : elle ne porte que des comptes, des
 * oui ou non et des identifiants d'appli, jamais un texte, un nom, un pseudo, un nom de canal ni un UUID.
 */
final class RelevesBanc {

    private RelevesBanc() {}

    /** Ce qu'Écho garde de ce joueur ; {@code total} : toutes les publications visibles du serveur. */
    static String echo(EchoBook book, UUID joueur, long now) {
        List<EchoPost> visibles = book.all().stream().filter(p -> !p.removed()).toList();
        List<EchoPost> siennes = visibles.stream().filter(p -> p.author().equals(joueur)).toList();
        return "DUO_ECHO publications=" + siennes.size()
                + " photos=" + siennes.stream().filter(p -> p.photo() != null).count()
                + " officielles=" + siennes.stream().filter(EchoPost::official).count()
                + " jaime=" + siennes.stream().mapToInt(p -> book.likeCount(p.id())).sum()
                + " aimees=" + visibles.stream().filter(p -> book.liked(p.id(), joueur)).count()
                + " mentions=" + visibles.stream().filter(p -> p.mentions().contains(joueur)).count()
                + " nonVues=" + book.mentionsAfter(joueur, book.mentionsSeen(joueur))
                + " suspendu=" + book.suspended(joueur, now)
                + " avis=" + book.pendingRemovalNotices(joueur)
                + " total=" + visibles.size();
    }

    /** La dernière publication visible de ce joueur (celle que l'équipe retire au banc). */
    static Optional<UUID> derniere(EchoBook book, UUID joueur) {
        return book.newestFirst(p -> p.author().equals(joueur), null, 1).stream().map(EchoPost::id).findFirst();
    }

    /**
     * Ce qu'Ombre garde pour ce téléphone : un pseudo ou non, ses canaux, les messages vivants de ces canaux, ceux qu'il
     * a écrits ; {@code total} : tous les messages rangés sur le serveur.
     */
    static String ombre(ShadowBook book, UUID phone, UUID joueur, long now, int keepHours) {
        List<String> rejoints = book.channelKeys().stream().filter(k -> book.isMember(k, phone)).toList();
        return "DUO_OMBRE pseudo=" + book.pseudoOf(phone).isPresent()
                + " canaux=" + rejoints.size()
                + " messages=" + vivants(book, rejoints, now, keepHours).size()
                + " siens=" + vivants(book, book.channelKeys(), now, keepHours).stream()
                        .filter(m -> m.phoneId().equals(phone)).count()
                + " banni=" + book.banned(joueur, phone, now)
                + " total=" + book.messageCount();
    }

    /** Le pseudo de ce téléphone est-il exactement {@code attendu} ? Le pseudo lui-même ne sort pas. */
    static String pseudo(ShadowBook book, UUID phone, String attendu) {
        return "DUO_OMBRE_PSEUDO egal=" + book.pseudoOf(phone).map(p -> p.name().equals(attendu)).orElse(false);
    }

    /** Un canal désigné par son nom, comme un joueur le taperait : existe-t-il, ce téléphone en est-il, que porte-t-il. */
    static String canal(ShadowBook book, UUID phone, String brut, long now, int keepHours) {
        Optional<String> cle = ShadowRules.channel(brut).map(ShadowRules::channelKey);
        List<ShadowBook.Message> messages = cle.map(k -> vivants(book, List.of(k), now, keepHours)).orElse(List.of());
        return "DUO_OMBRE_CANAL valide=" + cle.isPresent()
                + " existe=" + cle.map(book::channelExists).orElse(false)
                + " membre=" + cle.map(k -> book.isMember(k, phone)).orElse(false)
                + " messages=" + messages.size()
                + " siens=" + messages.stream().filter(m -> m.phoneId().equals(phone)).count();
    }

    /**
     * Les applis de ce téléphone, ses achats notés, le catalogue publié ({@code appli:prix}), et les achats de ce joueur
     * aux lignes données du registre de l'économie (leur nombre et leur somme).
     */
    static String applis(PhoneApps apps, StoreCatalog catalog, UUID phone, UUID joueur,
            Iterable<EconomyLedger.Entry> registre) {
        int achats = 0;
        long paye = 0;
        for (EconomyLedger.Entry e : registre) {
            if (MoneySink.APP_STORE.kind().equals(e.kind()) && joueur.equals(e.author())) {
                achats++;
                paye += e.amount();
            }
        }
        List<StoreApp> toutes = List.of(StoreApp.values());
        return "DUO_APPLIS installees=" + liste(toutes.stream().filter(a -> apps.isInstalled(phone, a)).map(StoreApp::id)
                        .toList())
                + " achetees=" + liste(toutes.stream().filter(a -> apps.owned(phone, a)).map(StoreApp::id).toList())
                + " catalogue=" + liste(catalog.apps().stream().map(a -> a.id() + ":" + catalog.price(a).orElse(0)).toList())
                + " achats=" + achats
                + " paye=" + paye;
    }

    /**
     * L'abonnement du téléphone vu des registres (banc {@code duo-abonnement}, lot T6) : les factures d'abonnement de
     * l'opérateur, celles de cet abonné jour par jour dans l'ordre d'émission ({@code jour:montant:statut:taxe}), les
     * pièces de la caisse, du trésor et de l'abonné. {@code fondateur} et {@code sansNom} comptent les factures dues par
     * le fondateur ou portant une SIM sans nom : elles ne doivent jamais exister. Ni nom, ni UUID, ni numéro.
     *
     * @param toutes toutes les factures de l'opérateur (les autres genres sont ignorés)
     * @param jour le dernier jour dont le prélèvement a été présenté ({@code -1} : aucun)
     * @param taxeDemain la taxe du lendemain, {@code -1} si elle ne change pas
     * @param portees les cartes SIM que l'abonné porte dans son inventaire
     * @param cartes l'état de chaque carte nominative de l'abonné
     */
    static String abonnement(List<Invoice> toutes, UUID abonne, UUID fondateur, Set<UUID> cartesSansNom, long jour,
            long tarif, int taxe, int taxeDemain, long caisse, long tresor, long pieces, int portees,
            List<SimCard.State> cartes) {
        List<Invoice> telephone = toutes.stream().filter(f -> PhoneBilling.ref(f).isPresent()).toList();
        List<Invoice> siennes = telephone.stream().filter(f -> f.debtor().equals(abonne))
                .sorted(Comparator.comparingLong(Invoice::issuedAt)).toList();
        List<Invoice> payees = siennes.stream().filter(f -> f.status() == Status.PAID).toList();
        List<Invoice> dues = siennes.stream().filter(f -> f.status() == Status.DUE).toList();
        return "DUO_ABONNEMENT jour=" + jour
                + " tarif=" + tarif
                + " taxe=" + taxe
                + " taxeDemain=" + taxeDemain
                + " factures=" + telephone.size()
                + " deB=" + ordonnee(siennes.stream().map(f -> {
                    PhoneBilling.Ref ref = PhoneBilling.ref(f).orElseThrow();
                    return ref.epochDay() + ":" + f.amount() + ":" + f.status() + ":" + ref.taxPercent();
                }).toList())
                + " payees=" + payees.size()
                + " dues=" + dues.size()
                + " dueTotal=" + dues.stream().mapToLong(Invoice::amount).sum()
                + " taxes=" + ordonnee(payees.stream().map(f -> Integer.toString(PhoneBilling.ref(f).orElseThrow()
                        .taxPercent())).toList())
                + " fondateur=" + telephone.stream().filter(f -> f.debtor().equals(fondateur)).count()
                + " sansNom=" + telephone.stream().filter(f -> cartesSansNom.contains(PhoneBilling.ref(f).orElseThrow()
                        .simId())).count()
                + " caisse=" + caisse
                + " tresor=" + tresor
                + " pieces=" + pieces
                + " portees=" + portees
                + " cartes=" + ordonnee(cartes.stream().map(SimCard.State::name).toList());
    }

    /**
     * Tous les abonnements du serveur d'essai (bout en bout, lot T6) : les factures d'abonnement de l'opérateur, une
     * entrée par facture ({@code étiquette:jour:montant:statut:refus:taxe}, triées par étiquette puis par jour), les
     * pièces de la caisse, du trésor et des coffres-forts, et ce que le téléphone a encaissé. {@code etiquettes} donne le
     * nom que le banc a choisi pour chaque débiteur ({@code ?} sinon) : aucun nom n'est lu dans les factures. Ni UUID, ni
     * numéro.
     *
     * @param refus le nombre de refus compté sur chaque facture (par son identifiant)
     * @param jour le dernier jour dont le prélèvement a été présenté ({@code -1} : aucun)
     * @param payeTotal ce que les abonnements payés ont versé (compteur du journal de l'économie)
     */
    static String abonnements(List<Invoice> toutes, java.util.Map<UUID, String> etiquettes, UUID fondateur,
            Set<UUID> cartesSansNom, java.util.function.ToIntFunction<UUID> refus, long jour, long tarif, long caisse,
            long tresor, long coffres, long payeTotal) {
        List<Invoice> telephone = toutes.stream().filter(f -> PhoneBilling.ref(f).isPresent()).toList();
        List<Invoice> payees = telephone.stream().filter(f -> f.status() == Status.PAID).toList();
        List<Invoice> dues = telephone.stream().filter(f -> f.status() == Status.DUE).toList();
        List<String> lignes = telephone.stream()
                .sorted(Comparator.<Invoice, String>comparing(f -> etiquettes.getOrDefault(f.debtor(), "?"))
                        .thenComparingLong(f -> PhoneBilling.ref(f).orElseThrow().epochDay())
                        .thenComparingLong(Invoice::issuedAt))
                .map(f -> {
                    PhoneBilling.Ref ref = PhoneBilling.ref(f).orElseThrow();
                    return etiquettes.getOrDefault(f.debtor(), "?") + ":" + ref.epochDay() + ":" + f.amount() + ":"
                            + f.status() + ":" + refus.applyAsInt(f.id()) + ":" + ref.taxPercent();
                }).toList();
        return "DUO_ABONNEMENTS jour=" + jour
                + " tarif=" + tarif
                + " factures=" + telephone.size()
                + " payees=" + payees.size()
                + " dues=" + dues.size()
                + " dueTotal=" + dues.stream().mapToLong(Invoice::amount).sum()
                + " refusees=" + telephone.stream().filter(f -> refus.applyAsInt(f.id()) >= 1).count()
                + " fondateur=" + telephone.stream().filter(f -> f.debtor().equals(fondateur)).count()
                + " sansNom=" + telephone.stream().filter(f -> cartesSansNom.contains(PhoneBilling.ref(f).orElseThrow()
                        .simId())).count()
                + " caisse=" + caisse
                + " tresor=" + tresor
                + " coffres=" + coffres
                + " payeTotal=" + payeTotal
                + " parAbonne=" + ordonnee(lignes);
    }

    /** Les éléments dans l'ordre donné (celui des émissions), entre crochets. */
    private static String ordonnee(Collection<String> elements) {
        return "[" + String.join(";", elements) + "]";
    }

    private static String liste(Collection<String> elements) {
        return elements.stream().sorted().collect(Collectors.joining(";", "[", "]"));
    }

    private static List<ShadowBook.Message> vivants(ShadowBook book, List<String> cles, long now, int keepHours) {
        return cles.stream()
                .flatMap(k -> book.latest(k, null, Integer.MAX_VALUE, m -> !ShadowRules.expired(m.at(), now, keepHours))
                        .stream())
                .toList();
    }
}
