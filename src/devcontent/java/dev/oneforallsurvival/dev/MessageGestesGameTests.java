package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.call.PhoneDirectory;
import dev.oneforallsurvival.phone.message.Message;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.message.MessageUpdates;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Kind;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.SimCard;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les gestes de l'application Messages par paquet (lot T3, tâche 10) : écrire, renvoyer, ouvrir (marque lu), supprimer,
 * signaler la saisie, demander la liste ; chaque geste est revérifié par le serveur (session, téléphone en main, verrou,
 * numéro, texte) et les réponses arrivent comme le client les lit (octets envoyés, décodés). Même montage que
 * {@link MessageGameTests} : deux opérateurs, deux joueurs d'essai, chaque essai sous ses propres noms.
 *
 * <p>{@link JoueurDeTest#envoyer} fait traiter un paquet sur place : deux gestes qui écrivent se suivent sous le frein de
 * l'écran sauf si on l'oublie ({@link AppelPaquetsGameTests#oublierFrein}). Dans les séquences, aucune exception autre
 * qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MessageGestesGameTests {

    private static final String LOT = "telephone_messages_gestes";

    private MessageGestesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AppelGameTests.apres();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "mg_" + prefixe);
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B),
                "antennes en service");
    }

    /** Un geste de messagerie envoyé par paquet, au numéro de session ouvert du joueur ; le frein est oublié d'abord. */
    private static void geste(GameTestHelper helper, JoueurDeTest j, Action action, String numero, String texte) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        j.envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, j), action, numero, texte));
    }

    private static void vider(JoueurDeTest... joueurs) {
        AppelPaquetsGameTests.vider(joueurs);
        for (JoueurDeTest j : joueurs) {
            j.etatsMessageRecus();
        }
    }

    private static PhoneMessages messages(Essai essai) {
        return PhoneMessages.get(essai.serveur());
    }

    private static List<Message> fil(Essai essai, SimCard carte, String numero) {
        return messages(essai).thread(carte.simId(), numero);
    }

    private static PhoneMessageStatePacket de(GameTestHelper helper, List<PhoneMessageStatePacket> recus, Kind genre,
            String qui) {
        List<PhoneMessageStatePacket> trouves = recus.stream().filter(e -> e.kind() == genre).toList();
        helper.assertTrue(trouves.size() == 1, qui + " : un état " + genre + " attendu, vus "
                + recus.stream().map(e -> e.kind().name()).toList());
        return trouves.get(0);
    }

    private static void rienRecu(GameTestHelper helper, Paire p, String cas) {
        helper.assertTrue(p.m().etatsMessageRecus().isEmpty() && p.l().etatsMessageRecus().isEmpty(),
                cas + " : aucun état envoyé");
    }

    private static void avion(MinecraftServer srv, ItemStack phone, boolean on) {
        PhoneItem.phoneId(phone).ifPresent(phoneId -> {
            PhoneData data = PhoneData.get(srv);
            PhoneData.PhoneRecord r = data.record(phoneId);
            data.put(phoneId, new PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(), r.codeHash(),
                    r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Écrire
    // ---------------------------------------------------------------------------------------------

    /**
     * Un geste {@code SEND} complet par le gestionnaire du paquet : le message est rangé des deux côtés, l'expéditeur
     * reçoit l'issue, son fil et sa liste ; le destinataire, écran fermé, reçoit sa liste (un non lu), « Message de … » en
     * barre d'action et le son de notification, sans fil.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void ecrireParPaquetRangeEtPousseAuxDeuxPorteurs(GameTestHelper helper) {
        Paire p = paire(helper, "ecrire");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.codeEtFerme(helper, p.l());
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    PhoneDirectory.get(essai.serveur()).saveContact(p.carteL().simId(), p.carteM().number(), "Maman");
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.SEND, versL, "Salut, à ce soir");
                    List<Message> chezM = fil(essai, p.carteM(), versL);
                    List<Message> chezL = fil(essai, p.carteL(), p.carteM().number());
                    helper.assertTrue(chezM.size() == 1 && chezL.size() == 1
                            && chezM.get(0).text().equals("Salut, à ce soir")
                            && chezM.get(0).dir() == Message.Direction.OUT
                            && chezL.get(0).dir() == Message.Direction.IN
                            && chezL.get(0).id().equals(chezM.get(0).id()), "rangé des deux côtés : " + chezM + chezL);

                    List<PhoneMessageStatePacket> m = p.m().etatsMessageRecus();
                    PhoneMessageStatePacket issue = de(helper, m, Kind.OUTCOME, "expéditeur");
                    helper.assertTrue(issue.outcome() == MessageService.Outcome.DELIVERED
                            && issue.number().equals(versL), "issue : " + issue);
                    PhoneMessageStatePacket filM = de(helper, m, Kind.THREAD, "expéditeur");
                    helper.assertTrue(filM.number().equals(versL) && filM.lines().size() == 1
                            && filM.lines().get(0).out() && !filM.lines().get(0).undelivered()
                            && filM.lines().get(0).text().equals("Salut, à ce soir")
                            && filM.lines().get(0).id().equals(chezM.get(0).id()), "fil de M : " + filM.lines());
                    PhoneMessageStatePacket listeM = de(helper, m, Kind.LIST, "expéditeur");
                    helper.assertTrue(listeM.chats().size() == 1 && listeM.chats().get(0).number().equals(versL)
                            && listeM.chats().get(0).out() && listeM.chats().get(0).unread() == 0,
                            "liste de M : " + listeM.chats());

                    List<PhoneMessageStatePacket> l = p.l().etatsMessageRecus();
                    helper.assertTrue(l.size() == 1 && l.get(0).kind() == Kind.LIST, "destinataire : une liste, pas de fil : "
                            + l.stream().map(e -> e.kind().name()).toList());
                    PhoneMessageStatePacket.Chat c = l.get(0).chats().get(0);
                    helper.assertTrue(l.get(0).chats().size() == 1 && c.number().equals(p.carteM().number())
                            && c.name().equals("Maman") && c.unread() == 1 && !c.out()
                            && c.preview().equals("Salut, à ce soir"), "liste de L : " + c);
                    helper.assertTrue(p.l().clesRecues().contains(MessageUpdates.INCOMING),
                            "« Message de … » en barre d'action chez L (écran fermé)");
                    helper.assertTrue(p.l().sonsNommesRecus().contains("minecraft:block.note_block.chime"),
                            "le son de notification que le mod a déjà");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Le serveur revérifie chaque geste : un numéro de session faux, le téléphone qui n'est plus en main, l'écran
     * verrouillé, la session d'un autre joueur : rien n'est rangé, rien n'est envoyé. Le témoin (geste en règle) passe.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unGesteSansLeTelephoneEnMainOuVerrouilleEstRefuse(GameTestHelper helper) {
        Paire p = paire(helper, "refus");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    vider(p.m(), p.l());
                    int session = AppelPaquetsGameTests.session(helper, p.m());
                    // Un numéro de session faux.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    p.m().envoyer(new PhoneMessageActionPacket(session + 1000, Action.SEND, versL, "faux"));
                    p.m().envoyer(new PhoneMessageActionPacket(session + 1000, Action.LIST, "", ""));
                    helper.assertTrue(fil(essai, p.carteM(), versL).isEmpty(), "session fausse : rien de rangé");
                    rienRecu(helper, p, "session fausse");
                    // La session d'un autre joueur ne vaut pas la sienne.
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(new PhoneMessageActionPacket(session, Action.SEND, p.carteM().number(), "volé"));
                    helper.assertTrue(fil(essai, p.carteL(), p.carteM().number()).isEmpty()
                            || session == AppelPaquetsGameTests.session(helper, p.l()), "session d'un autre : rien");
                    p.l().etatsMessageRecus();
                    p.m().etatsMessageRecus();
                    // Le téléphone n'est plus dans la main de la session.
                    ItemStack tenu = p.m().joueur().getItemInHand(InteractionHand.MAIN_HAND);
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
                    geste(helper, p.m(), Action.SEND, versL, "sans téléphone");
                    geste(helper, p.m(), Action.LIST, "", "");
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, tenu);
                    helper.assertTrue(fil(essai, p.carteM(), versL).isEmpty(), "sans téléphone : rien de rangé");
                    rienRecu(helper, p, "sans téléphone en main");
                    // L'écran est verrouillé : aucun geste de messagerie.
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.LOCK, "");
                    p.m().etatsTelephoneRecus();
                    geste(helper, p.m(), Action.SEND, versL, "verrouillé");
                    geste(helper, p.m(), Action.LIST, "", "");
                    geste(helper, p.m(), Action.OPEN, versL, "");
                    helper.assertTrue(fil(essai, p.carteM(), versL).isEmpty(), "verrouillé : rien de rangé");
                    rienRecu(helper, p, "écran verrouillé");
                    // Le témoin : déverrouillé, téléphone en main, le même geste passe.
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.UNLOCK,
                            AppelPaquetsGameTests.CODE);
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.SEND, versL, "en règle");
                    helper.assertTrue(fil(essai, p.carteM(), versL).size() == 1, "témoin : le message part");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Un texte plus long que la borne est coupé à la construction du paquet : 280 unités arrivent, pas plus. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leTexteEtLeNumeroSontBornesEtJugesParLeServeur(GameTestHelper helper) {
        Paire p = paire(helper, "bornes");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.SEND, "12", "numéro faux");
                    PhoneMessageStatePacket issue = de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "numéro faux");
                    helper.assertTrue(issue.outcome() == MessageService.Outcome.BAD_NUMBER
                            && issue.message().getString().length() > 0, "numéro faux : " + issue);
                    geste(helper, p.m(), Action.SEND, versL, "   ");
                    PhoneMessageStatePacket vide = de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "texte vide");
                    helper.assertTrue(vide.outcome() == MessageService.Outcome.EMPTY, "texte vide : " + vide);
                    helper.assertTrue(fil(essai, p.carteM(), versL).isEmpty(), "les refus ne rangent rien");
                    geste(helper, p.m(), Action.SEND, versL, "a".repeat(MessageRules.MAX_TEXT + 120));
                    List<Message> m = fil(essai, p.carteM(), versL);
                    helper.assertTrue(m.size() == 1 && m.get(0).text().length() == MessageRules.MAX_TEXT,
                            "coupé à 280 : " + m);
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Ouvrir, supprimer, lister
    // ---------------------------------------------------------------------------------------------

    /** {@code OPEN} marque la conversation lue et rend le fil puis la liste ; un numéro illisible ne fait rien. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void ouvrirMarqueLuEtRendLeFil(GameTestHelper helper) {
        Paire p = paire(helper, "ouvrir");
        Essai essai = p.essai();
        String deM = p.carteM().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    helper.assertTrue(MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(),
                            "Un").outcome() == MessageService.Outcome.DELIVERED, "premier message");
                    helper.assertTrue(MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(),
                            "Deux").outcome() == MessageService.Outcome.DELIVERED, "second message");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId(), deM) == 2, "deux non lus");
                    vider(p.m(), p.l());
                    geste(helper, p.l(), Action.OPEN, "abc", "");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId(), deM) == 2
                            && p.l().etatsMessageRecus().isEmpty(), "numéro illisible : rien ne change");
                    geste(helper, p.l(), Action.OPEN, deM, "");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId(), deM) == 0, "lu");
                    List<PhoneMessageStatePacket> l = p.l().etatsMessageRecus();
                    PhoneMessageStatePacket f = de(helper, l, Kind.THREAD, "fil");
                    helper.assertTrue(f.number().equals(deM) && f.lines().size() == 2
                            && !f.lines().get(0).out() && f.lines().get(0).text().equals("Un")
                            && f.lines().get(1).text().equals("Deux"), "fil de L : " + f.lines());
                    PhoneMessageStatePacket liste = de(helper, l, Kind.LIST, "liste");
                    helper.assertTrue(liste.chats().size() == 1 && liste.chats().get(0).unread() == 0,
                            "la liste ne compte plus de non lu : " + liste.chats());
                    // LIST : la liste à la demande.
                    geste(helper, p.l(), Action.LIST, "", "");
                    PhoneMessageStatePacket demandee = de(helper, p.l().etatsMessageRecus(), Kind.LIST, "demande");
                    helper.assertTrue(demandee.chats().size() == 1, "la liste à la demande");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** {@code DELETE} efface la conversation de cette carte seulement : l'autre bout garde la sienne. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void supprimerEffaceSeulementSaConversation(GameTestHelper helper) {
        Paire p = paire(helper, "suppr");
        Essai essai = p.essai();
        String deM = p.carteM().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    helper.assertTrue(MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(),
                            "À effacer").outcome() == MessageService.Outcome.DELIVERED, "message");
                    vider(p.m(), p.l());
                    geste(helper, p.l(), Action.DELETE, "abc", "");
                    helper.assertTrue(fil(essai, p.carteL(), deM).size() == 1 && p.l().etatsMessageRecus().isEmpty(),
                            "numéro illisible : rien ne change");
                    geste(helper, p.l(), Action.DELETE, deM, "");
                    helper.assertTrue(fil(essai, p.carteL(), deM).isEmpty(), "conversation effacée chez L");
                    helper.assertTrue(fil(essai, p.carteM(), p.carteL().number()).size() == 1,
                            "M garde la sienne");
                    PhoneMessageStatePacket liste = de(helper, p.l().etatsMessageRecus(), Kind.LIST, "liste");
                    helper.assertTrue(liste.chats().isEmpty(), "la liste est vide : " + liste.chats());
                    rienRecu(helper, p, "M n'est pas prévenu");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Non distribué et renvoi
    // ---------------------------------------------------------------------------------------------

    /**
     * Un envoi sans trajet (mode avion) reste chez l'expéditeur, non distribué (issue, fil et liste le disent) ; le
     * renvoi par paquet, mode avion levé, le distribue sous le même identifiant ; un renvoi d'un message qui n'est pas non
     * distribué, ou d'un identifiant illisible, ne fait rien de plus.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void nonDistribuePuisRenvoyeParPaquet(GameTestHelper helper) {
        Paire p = paire(helper, "renvoi");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        UUID[] id = new UUID[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    avion(essai.serveur(), p.phoneM(), true);
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.SEND, versL, "Tu m'entends ?");
                    List<PhoneMessageStatePacket> m = p.m().etatsMessageRecus();
                    PhoneMessageStatePacket issue = de(helper, m, Kind.OUTCOME, "envoi raté");
                    helper.assertTrue(issue.outcome() == MessageService.Outcome.UNDELIVERED
                            && issue.message().getString().length() > 0, "non distribué avec son motif : " + issue);
                    PhoneMessageStatePacket f = de(helper, m, Kind.THREAD, "fil");
                    helper.assertTrue(f.lines().size() == 1 && f.lines().get(0).undelivered() && f.lines().get(0).out(),
                            "le fil montre le message non distribué : " + f.lines());
                    helper.assertTrue(de(helper, m, Kind.LIST, "liste").chats().get(0).undelivered(),
                            "la liste le dit aussi");
                    id[0] = f.lines().get(0).id();
                    helper.assertTrue(fil(essai, p.carteL(), p.carteM().number()).isEmpty(), "rien chez L");
                    // Renvoi encore sans trajet : rien ne change, l'issue le dit.
                    geste(helper, p.m(), Action.RESEND, versL, id[0].toString());
                    List<PhoneMessageStatePacket> encore = p.m().etatsMessageRecus();
                    helper.assertTrue(de(helper, encore, Kind.OUTCOME, "renvoi raté").outcome()
                            == MessageService.Outcome.UNDELIVERED && fil(essai, p.carteM(), versL).size() == 1
                            && fil(essai, p.carteM(), versL).get(0).status() == Message.Status.UNDELIVERED,
                            "un renvoi raté ne change rien");
                    avion(essai.serveur(), p.phoneM(), false);
                    // Un identifiant illisible, ou inconnu : rien.
                    geste(helper, p.m(), Action.RESEND, versL, "pas-un-uuid");
                    helper.assertTrue(p.m().etatsMessageRecus().isEmpty(), "identifiant illisible : rien");
                    geste(helper, p.m(), Action.RESEND, versL, UUID.randomUUID().toString());
                    helper.assertTrue(de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "inconnu").outcome()
                            == MessageService.Outcome.EMPTY, "un message inconnu ne se renvoie pas");
                    // Le renvoi, mode avion levé : distribué sous le même identifiant.
                    geste(helper, p.m(), Action.RESEND, versL, id[0].toString());
                    List<PhoneMessageStatePacket> apres = p.m().etatsMessageRecus();
                    helper.assertTrue(de(helper, apres, Kind.OUTCOME, "renvoi").outcome()
                            == MessageService.Outcome.DELIVERED, "renvoyé");
                    PhoneMessageStatePacket fil2 = de(helper, apres, Kind.THREAD, "fil renvoyé");
                    helper.assertTrue(fil2.lines().size() == 1 && !fil2.lines().get(0).undelivered()
                            && fil2.lines().get(0).id().equals(id[0]), "même identifiant, parti : " + fil2.lines());
                    List<Message> chezL = fil(essai, p.carteL(), p.carteM().number());
                    helper.assertTrue(chezL.size() == 1 && chezL.get(0).id().equals(id[0]), "arrivé chez L : " + chezL);
                    // Un message parti ne se renvoie pas.
                    geste(helper, p.m(), Action.RESEND, versL, id[0].toString());
                    helper.assertTrue(de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "déjà parti").outcome()
                            == MessageService.Outcome.EMPTY && fil(essai, p.carteL(), p.carteM().number()).size() == 1,
                            "un message parti ne se renvoie pas");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Saisie
    // ---------------------------------------------------------------------------------------------

    /**
     * « X écrit… » n'arrive qu'à un destinataire dont l'écran déverrouillé est ouvert sur son téléphone, une fois toutes
     * les deux secondes ; écran fermé, il n'arrive rien ; l'expéditeur ne reçoit rien et rien n'est gardé.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void laSaisieNArriveQuALEcranOuvert(GameTestHelper helper) {
        Paire p = paire(helper, "saisie");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.TYPING, versL, "");
                    geste(helper, p.m(), Action.TYPING, versL, "");
                    List<PhoneMessageStatePacket> l = p.l().etatsMessageRecus();
                    helper.assertTrue(l.size() == 1 && l.get(0).kind() == Kind.TYPING
                            && l.get(0).number().equals(p.carteM().number()), "un seul « écrit… » chez L : "
                            + l.stream().map(e -> e.kind().name()).toList());
                    helper.assertTrue(p.m().etatsMessageRecus().isEmpty(), "l'expéditeur ne reçoit rien");
                    helper.assertTrue(fil(essai, p.carteM(), versL).isEmpty()
                            && fil(essai, p.carteL(), p.carteM().number()).isEmpty(), "la saisie ne garde rien");
                    AppelPaquetsGameTests.ecran(helper, p.l(), PhoneActionPacket.Action.CLOSE, "");
                    p.l().etatsMessageRecus();
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    geste(helper, p.m(), Action.TYPING, versL, "");
                    helper.assertTrue(p.l().etatsMessageRecus().isEmpty(), "écran fermé chez L : rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Le nom du carnet de L accompagne la conversation, jamais le texte du carnet d'un autre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leNomVientDuCarnetDeCeluiQuiLit(GameTestHelper helper) {
        Paire p = paire(helper, "nom");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    PhoneDirectory dir = PhoneDirectory.get(essai.serveur());
                    dir.saveContact(p.carteM().simId(), versL, "Léa du phare");
                    helper.assertTrue(MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "Coucou")
                            .outcome() == MessageService.Outcome.DELIVERED, "message");
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.OPEN, versL, "");
                    PhoneMessageStatePacket f = de(helper, p.m().etatsMessageRecus(), Kind.THREAD, "fil de M");
                    helper.assertTrue(f.name().equals("Léa du phare"), "M voit le nom de son carnet : " + f.name());
                    geste(helper, p.l(), Action.OPEN, p.carteM().number(), "");
                    PhoneMessageStatePacket g = de(helper, p.l().etatsMessageRecus(), Kind.THREAD, "fil de L");
                    helper.assertTrue(g.name().isEmpty(), "L n'a pas M dans son carnet : « " + g.name() + " »");
                    Optional<String> aucun = dir.nameOf(p.carteL().simId(), p.carteM().number());
                    helper.assertTrue(aucun.isEmpty(), "le carnet de L est resté vide");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
