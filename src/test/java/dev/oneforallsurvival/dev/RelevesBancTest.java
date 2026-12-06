package dev.oneforallsurvival.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneySink;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.shadow.ShadowBook;
import dev.oneforallsurvival.phone.shadow.ShadowRules;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreCatalog;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Status;
import dev.oneforallsurvival.phone.net.PhoneBilling;
import dev.oneforallsurvival.phone.net.SimCard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Les relevés du banc à deux clients (lot T5) sur des livres remplis : des comptes justes, ni texte, ni pseudo, ni UUID. */
class RelevesBancTest {

    private static final UUID ANA = new UUID(1, 1);
    private static final UUID BEN = new UUID(2, 2);
    private static final UUID TEL_A = new UUID(3, 3);
    private static final UUID TEL_B = new UUID(4, 4);
    private static final long NOW = 100L * ShadowRules.HOUR;
    private static final Pattern UN_UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private static EchoPost post(int n, UUID author, boolean official, UUID photo, List<UUID> mentions) {
        return new EchoPost(new UUID(100, n), author, "NomSecret", official, "texte secret " + n, photo, false,
                NOW - 1000 + n, mentions, false);
    }

    private static void sansSecret(String reponse) {
        assertFalse(reponse.contains("secret") || reponse.contains("Secret") || UN_UUID.matcher(reponse).find(), reponse);
    }

    @Test
    void lEchoDUnJoueurSeCompte() {
        EchoBook b = new EchoBook();
        b.add(post(1, ANA, false, new UUID(9, 9), List.of()), 100);
        b.add(post(2, ANA, true, null, List.of()), 100);
        b.add(post(3, BEN, false, null, List.of(ANA)), 100);
        b.add(post(4, ANA, false, null, List.of()), 100);
        b.retire(new UUID(100, 4));
        b.setLike(new UUID(100, 1), BEN, true);
        b.setLike(new UUID(100, 1), ANA, true);
        b.setLike(new UUID(100, 3), ANA, true);
        b.addRemovalNotice(ANA);

        String ana = RelevesBanc.echo(b, ANA, NOW);
        assertEquals("DUO_ECHO publications=2 photos=1 officielles=1 jaime=2 aimees=2 mentions=1 nonVues=1 "
                + "suspendu=false avis=1 total=3", ana);
        sansSecret(ana);
        b.suspend(BEN, NOW + 1000);
        assertEquals("DUO_ECHO publications=1 photos=0 officielles=0 jaime=1 aimees=1 mentions=0 nonVues=0 "
                + "suspendu=true avis=0 total=3", RelevesBanc.echo(b, BEN, NOW));
        assertEquals(new UUID(100, 2), RelevesBanc.derniere(b, ANA).orElseThrow(), "la retirée ne compte plus");
        assertEquals(java.util.Optional.empty(), RelevesBanc.derniere(b, TEL_A));
    }

    @Test
    void lOmbreDUnTelephoneSeCompte() {
        ShadowBook b = new ShadowBook();
        assertEquals("DUO_OMBRE pseudo=false canaux=0 messages=0 siens=0 banni=false total=0",
                RelevesBanc.ombre(b, TEL_A, ANA, NOW, 24));
        b.setPseudo(TEL_A, new ShadowBook.Pseudo("CorbeauSecret", ANA, "NomSecret", NOW));
        b.join("quai-nord", "Quai-Nord", TEL_A);
        b.join("quai-nord", "Quai-Nord", TEL_B);
        b.join("ailleurs", "Ailleurs", TEL_B);
        b.addMessage("quai-nord", message(1, TEL_A, ANA, NOW - 25 * ShadowRules.HOUR), 100);
        b.addMessage("quai-nord", message(2, TEL_A, ANA, NOW - 10), 100);
        b.addMessage("quai-nord", message(3, TEL_B, BEN, NOW - 5), 100);
        b.addMessage("ailleurs", message(4, TEL_B, BEN, NOW - 5), 100);

        String a = RelevesBanc.ombre(b, TEL_A, ANA, NOW, 24);
        assertEquals("DUO_OMBRE pseudo=true canaux=1 messages=2 siens=1 banni=false total=4", a);
        sansSecret(a);
        assertEquals("DUO_OMBRE_PSEUDO egal=true", RelevesBanc.pseudo(b, TEL_A, "CorbeauSecret"));
        assertEquals("DUO_OMBRE_PSEUDO egal=false", RelevesBanc.pseudo(b, TEL_A, "corbeausecret"));
        assertEquals("DUO_OMBRE_PSEUDO egal=false", RelevesBanc.pseudo(b, TEL_B, "CorbeauSecret"));
        assertEquals("DUO_OMBRE_CANAL valide=true existe=true membre=true messages=2 siens=1",
                RelevesBanc.canal(b, TEL_A, "QUAI-NORD", NOW, 24));
        assertEquals("DUO_OMBRE_CANAL valide=true existe=true membre=false messages=1 siens=0",
                RelevesBanc.canal(b, TEL_A, "ailleurs", NOW, 24));
        assertEquals("DUO_OMBRE_CANAL valide=true existe=false membre=false messages=0 siens=0",
                RelevesBanc.canal(b, TEL_A, "quai-nor", NOW, 24));
        assertEquals("DUO_OMBRE_CANAL valide=false existe=false membre=false messages=0 siens=0",
                RelevesBanc.canal(b, TEL_A, "", NOW, 24));
    }

    private static ShadowBook.Message message(int n, UUID phone, UUID author, long at) {
        return new ShadowBook.Message(new UUID(200, n), phone, author, "CorbeauSecret", "texte secret " + n, at);
    }

    @Test
    void lesApplisDUnTelephoneEtSesAchatsSeComptent() {
        StoreCatalog catalog = new StoreCatalog();
        PhoneApps apps = new PhoneApps();
        assertEquals("DUO_APPLIS installees=[] achetees=[] catalogue=[] achats=0 paye=0",
                RelevesBanc.applis(apps, catalog, TEL_A, ANA, List.of()));
        catalog.publish(StoreApp.NOTES, 50);
        catalog.publish(StoreApp.ADS, 7);
        apps.install(TEL_A, StoreApp.NOTES, true);
        apps.install(TEL_A, StoreApp.MAP, true);
        apps.uninstall(TEL_A, StoreApp.MAP);
        String achat = MoneySink.APP_STORE.kind();
        List<EconomyLedger.Entry> registre = List.of(
                new EconomyLedger.Entry(1, ANA, 50, achat, "achat"),
                new EconomyLedger.Entry(2, BEN, 50, achat, "achat"),
                new EconomyLedger.Entry(3, ANA, 100, MoneySink.STAFF.kind(), "retrait"));
        String lu = RelevesBanc.applis(apps, catalog, TEL_A, ANA, registre);
        assertEquals("DUO_APPLIS installees=[notes] achetees=[carte;notes] catalogue=[annonces:7;notes:50] "
                + "achats=1 paye=50", lu);
        sansSecret(lu);
    }

    // --- L'abonnement du téléphone (lot T6, banc duo-abonnement) -----------------------------------------------------------

    private static final UUID CARTE_B = new UUID(7, 7);
    private static final UUID SANS_NOM = new UUID(8, 8);

    private static Invoice abonnement(int n, UUID debiteur, UUID carte, long jour, int taxe, Status etat, long montant) {
        PhoneBilling.Ref ref = new PhoneBilling.Ref("mairie", carte, taxe, jour, montant, "0612345678", "Mairie");
        return new Invoice(new UUID(200, n), ANA, "Ana", debiteur, "NomSecret", montant, "motif secret", 1000L + n, etat,
                0L, PhoneBilling.KIND + ":" + ref.encode());
    }

    @Test
    void lAbonnementSeCompteFactureParFactureDansLOrdreDEmission() {
        List<Invoice> toutes = List.of(
                abonnement(1, BEN, CARTE_B, 20_001, 0, Status.PAID, 7),
                abonnement(2, BEN, CARTE_B, 20_002, 0, Status.PAID, 7),
                abonnement(3, BEN, CARTE_B, 20_004, 20, Status.PAID, 7),
                abonnement(4, BEN, CARTE_B, 20_005, 20, Status.DUE, 7),
                // Une facture privée d'E2 et une facture d'un autre genre : jamais comptées.
                new Invoice(new UUID(300, 1), ANA, "Ana", BEN, "NomSecret", 99, "privée", 1L, Status.DUE, 0L),
                new Invoice(new UUID(300, 2), ANA, "Ana", BEN, "NomSecret", 99, "courant", 2L, Status.DUE, 0L,
                        "electricity:abcd"));
        String r = RelevesBanc.abonnement(toutes, BEN, ANA, Set.of(SANS_NOM), 20_005L, 7L, 20, -1, 20L, 1L, 6L, 1,
                List.of(SimCard.State.ACTIVE));
        assertEquals("DUO_ABONNEMENT jour=20005 tarif=7 taxe=20 taxeDemain=-1 factures=4 "
                + "deB=[20001:7:PAID:0;20002:7:PAID:0;20004:7:PAID:20;20005:7:DUE:20] payees=3 dues=1 dueTotal=7 "
                + "taxes=[0;0;20] fondateur=0 sansNom=0 caisse=20 tresor=1 pieces=6 portees=1 cartes=[ACTIVE]", r);
        sansSecret(r);
    }

    @Test
    void uneFactureDuFondateurOuDUneSimSansNomSeVoitDansLeReleve() {
        List<Invoice> toutes = List.of(
                abonnement(1, ANA, new UUID(9, 9), 20_001, 0, Status.DUE, 7),
                abonnement(2, BEN, SANS_NOM, 20_001, 0, Status.DUE, 7));
        String r = RelevesBanc.abonnement(toutes, BEN, ANA, Set.of(SANS_NOM), -1L, 0L, 0, 20, 0L, 0L, 0L, 0, List.of());
        assertEquals("DUO_ABONNEMENT jour=-1 tarif=0 taxe=0 taxeDemain=20 factures=2 deB=[20001:7:DUE:0] payees=0 "
                + "dues=1 dueTotal=7 taxes=[] fondateur=1 sansNom=1 caisse=0 tresor=0 pieces=0 portees=0 cartes=[]", r);
    }

    // --- Tous les abonnements du serveur d'essai (lot T6, bout en bout) ----------------------------------------------------

    @Test
    void tousLesAbonnementsSeLisentParEtiquetteEtParJour() {
        UUID locataire = new UUID(11, 1);
        UUID usager = new UUID(11, 2);
        List<Invoice> toutes = List.of(
                abonnement(2, usager, CARTE_B, 20_002, 0, Status.DUE, 7),
                abonnement(1, locataire, CARTE_B, 20_001, 0, Status.PAID, 7),
                abonnement(3, locataire, CARTE_B, 20_002, 0, Status.PAID, 7),
                abonnement(4, usager, CARTE_B, 20_001, 0, Status.DUE, 7),
                // Une facture d'un autre genre : jamais comptée.
                new Invoice(new UUID(300, 2), ANA, "Ana", BEN, "NomSecret", 99, "courant", 2L, Status.DUE, 0L,
                        "electricity:abcd"));
        String r = RelevesBanc.abonnements(toutes, Map.of(locataire, "Locataire", usager, "Usager"), ANA,
                Set.of(SANS_NOM), id -> id.equals(new UUID(200, 2)) ? 3 : id.equals(new UUID(200, 4)) ? 1 : 0, 20_002L, 7L,
                14L, 0L, 486L, 14L);
        assertEquals("DUO_ABONNEMENTS jour=20002 tarif=7 factures=4 payees=2 dues=2 dueTotal=14 refusees=2 fondateur=0 "
                + "sansNom=0 caisse=14 tresor=0 coffres=486 payeTotal=14 parAbonne=[Locataire:20001:7:PAID:0:0;"
                + "Locataire:20002:7:PAID:0:0;Usager:20001:7:DUE:1:0;Usager:20002:7:DUE:3:0]", r);
        sansSecret(r);
    }
}
