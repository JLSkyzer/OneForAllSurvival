package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.message.Message;
import dev.oneforallsurvival.phone.message.MessageListener;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.AntennaLoad;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.net.TrafficKind;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les messages côté serveur (lot T3, tâche 9) : livrés entre deux opérateurs, gardés pour un absent, non distribués
 * (sans signal, carte suspendue, opérateur supprimé, numéro inconnu) puis renvoyés ; le trafic des antennes revient à ce
 * qu'il était ; la messagerie se relit après une écriture sur fichier ; l'envoi est freiné. Ni paquet, ni page.
 *
 * <p>Chaque essai fonde ses propres opérateurs sous des noms qui lui sont propres (même montage que
 * {@link AppelGameTests}). Dans les séquences, aucune exception autre qu'une assertion (leçon du 2026-11-20) ; l'essai se
 * range à sa dernière étape, et l'{@code @AfterBatch} fait partir les joueurs restés.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MessageGameTests {

    private static final String LOT = "telephone_messages";

    /** Un message arrivé chez un joueur, vu par l'écouteur d'essai, avec le trafic de message ouvert à cet instant. */
    private record Livre(UUID destinataire, String de, Message message, int traficOuvert) {}

    private record Saisie(UUID destinataire, String de) {}

    private static final List<Livre> LIVRES = new ArrayList<>();
    private static final List<Saisie> SAISIES = new ArrayList<>();
    private static boolean ecoute;

    private MessageGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AppelGameTests.apres();
    }

    private static void ecouter(MinecraftServer serveur) {
        if (ecoute) {
            return;
        }
        ecoute = true;
        MessageService.addListener(new MessageListener() {
            @Override
            public void delivered(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber,
                    Message message) {
                int ouvert = 0;
                PhoneOperators registre = PhoneOperators.get(serveur);
                for (var antenne : registre.antennas()) {
                    ouvert += registre.traffic(antenne.id(), TrafficKind.MESSAGE);
                }
                LIVRES.add(new Livre(recipientPlayer, fromNumber, message, ouvert));
            }

            @Override
            public void typing(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber) {
                SAISIES.add(new Saisie(recipientPlayer, fromNumber));
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        Paire p = AppelGameTests.paire(helper, "ms_" + prefixe);
        ecouter(p.essai().serveur());
        return p;
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B),
                "antennes en service");
    }

    private static PhoneMessages messages(Essai essai) {
        return PhoneMessages.get(essai.serveur());
    }

    private static String cle(Component message) {
        return message != null && message.getContents() instanceof TranslatableContents t ? t.getKey() : "aucune";
    }

    private static void issue(GameTestHelper helper, MessageService.Send s, MessageService.Outcome attendu,
            String cle, String cas) {
        helper.assertTrue(s.outcome() == attendu, cas + " : " + attendu + " attendu, vu " + s.outcome() + " "
                + cle(s.message()));
        if (cle == null) {
            helper.assertTrue(s.message() == null, cas + " : aucun message attendu, vu " + cle(s.message()));
        } else {
            helper.assertTrue(cle.equals(cle(s.message())), cas + " : message " + cle + " attendu, vu "
                    + cle(s.message()));
        }
    }

    private static List<Message> fil(Essai essai, SimCard carte, String numero) {
        return messages(essai).thread(carte.simId(), numero);
    }

    private static Message unique(GameTestHelper helper, List<Message> fil, String qui) {
        helper.assertTrue(fil.size() == 1, qui + " : un message attendu, vu " + fil.size());
        return fil.get(0);
    }

    private static void avion(MinecraftServer srv, ItemStack phone, boolean on) {
        PhoneItem.phoneId(phone).ifPresent(phoneId -> {
            PhoneData data = PhoneData.get(srv);
            PhoneData.PhoneRecord r = data.record(phoneId);
            data.put(phoneId, new PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(), r.codeHash(),
                    r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
        });
    }

    private static long livresA(UUID joueur) {
        return LIVRES.stream().filter(l -> l.destinataire().equals(joueur)).count();
    }

    private static long saisiesA(UUID joueur) {
        return SAISIES.stream().filter(s -> s.destinataire().equals(joueur)).count();
    }

    // ---------------------------------------------------------------------------------------------
    // Livré
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void livreEntreDeuxOperateurs(GameTestHelper helper) {
        Paire p = paire(helper, "livre");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        long[] avant = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenIdle(2)
                .thenExecute(() -> {
                    avant[0] = EconomyClock.now();
                    // Numéro avec espaces, texte avec signe de couleur, contrôle et espaces des bouts.
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, SimNumbers.format(versL),
                            "  Salut §cà ce soir\t \n"), MessageService.Outcome.DELIVERED, null, "envoi");
                    long apres = EconomyClock.now();
                    Message chezM = unique(helper, fil(essai, p.carteM(), versL), "expéditeur");
                    Message chezL = unique(helper, fil(essai, p.carteL(), p.carteM().number()), "destinataire");
                    helper.assertTrue(chezM.dir() == Message.Direction.OUT && chezM.status() == Message.Status.SENT
                            && chezM.text().equals("Salut cà ce soir"), "côté expéditeur : " + chezM + " "
                            + chezM.text());
                    helper.assertTrue(chezL.dir() == Message.Direction.IN && chezL.status() == Message.Status.SENT
                            && chezL.text().equals(chezM.text()) && chezL.id().equals(chezM.id()),
                            "côté destinataire : " + chezL);
                    helper.assertTrue(chezM.atMillis() >= avant[0] && chezM.atMillis() <= apres
                            && chezL.atMillis() == chezM.atMillis(), "date de l'horloge de l'économie : "
                            + chezM.atMillis() + " pas dans " + avant[0] + ".." + apres);
                    PhoneMessages store = messages(essai);
                    helper.assertTrue(store.unread(p.carteL().simId()) == 1
                            && store.unread(p.carteL().simId(), p.carteM().number()) == 1
                            && store.unread(p.carteM().simId()) == 0, "un non lu chez L, aucun chez M");
                    helper.assertTrue(livresA(p.l().uuid()) == 1 && LIVRES.stream().anyMatch(l ->
                            l.destinataire().equals(p.l().uuid()) && l.de().equals(p.carteM().number())
                                    && l.message().equals(chezL)), "l'écouteur voit le message arriver chez L");
                    helper.assertTrue(livresA(p.m().uuid()) == 0, "rien n'est annoncé à l'expéditeur");
                    // Les autres issues, sans rien ranger.
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteM().number(), "moi"),
                            MessageService.Outcome.SELF, "message.oneforallsurvival.message.self", "à soi-même");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, "abc", "x"),
                            MessageService.Outcome.BAD_NUMBER, "message.oneforallsurvival.message.bad_number",
                            "numéro faux");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, " § \t"),
                            MessageService.Outcome.EMPTY, "message.oneforallsurvival.message.empty", "texte vide");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "a".repeat(281)),
                            MessageService.Outcome.EMPTY, "message.oneforallsurvival.message.empty", "texte trop long");
                    helper.assertTrue(fil(essai, p.carteM(), versL).size() == 1, "les refus ne rangent rien");
                    // Saisie : un signal, le suivant dans les deux secondes est freiné.
                    MessageService.typing(p.m().joueur(), p.phoneM(), false, versL);
                    MessageService.typing(p.m().joueur(), p.phoneM(), false, versL);
                    helper.assertTrue(saisiesA(p.l().uuid()) == 1 && SAISIES.stream().anyMatch(s ->
                            s.destinataire().equals(p.l().uuid()) && s.de().equals(p.carteM().number())),
                            "un seul signal relayé à L : " + saisiesA(p.l().uuid()));
                    helper.assertTrue(messages(essai).thread(p.carteL().simId(), p.carteM().number()).size() == 1,
                            "la saisie ne garde rien");
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    MessageService.typing(p.m().joueur(), p.phoneM(), false, versL);
                    helper.assertTrue(saisiesA(p.l().uuid()) == 2, "deux secondes plus tard le signal repart : "
                            + saisiesA(p.l().uuid()));
                    // Une saisie vers un numéro inconnu ne dit rien à personne.
                    long avantSaisies = SAISIES.size();
                    MessageService.typing(p.l().joueur(), p.phoneL(), false, "0699999999");
                    helper.assertTrue(SAISIES.size() == avantSaisies, "aucune saisie vers un inconnu");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void horsLigneLeMessageEstGardePourLui(GameTestHelper helper) {
        Paire p = paire(helper, "absent");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    p.l().quitter();
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(),
                            "Tu es là ?"), MessageService.Outcome.DELIVERED, null, "destinataire hors ligne");
                    Message chezM = unique(helper, fil(essai, p.carteM(), p.carteL().number()), "expéditeur");
                    Message chezL = unique(helper, fil(essai, p.carteL(), p.carteM().number()), "absent");
                    helper.assertTrue(chezM.status() == Message.Status.SENT && chezL.dir() == Message.Direction.IN
                            && chezL.id().equals(chezM.id()), "même message des deux côtés");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId()) == 1, "à lire à sa prochaine ouverture");
                    helper.assertTrue(livresA(p.l().uuid()) == 0, "personne à qui l'annoncer");
                    // Un second message : toujours distribué, deux non lus.
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(), "Hého"),
                            MessageService.Outcome.DELIVERED, null, "second message");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId(), p.carteM().number()) == 2,
                            "deux non lus");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Non distribué, puis renvoyé
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void sansSignalNonDistribuePuisRenvoye(GameTestHelper helper) {
        Paire p = paire(helper, "signal");
        Essai essai = p.essai();
        MinecraftServer srv = essai.serveur();
        String versL = p.carteL().number();
        UUID[] id = new UUID[2];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    // Sans signal : loin de toute antenne.
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    MessageService.Send s = MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "premier");
                    issue(helper, s, MessageService.Outcome.UNDELIVERED, RelayFailure.Reason.CALLER_NO_SIGNAL.langKey(),
                            "sans signal");
                    // Mode avion.
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    avion(srv, p.phoneM(), true);
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), true, versL, "second"),
                            MessageService.Outcome.UNDELIVERED, RelayFailure.Reason.CALLER_AIRPLANE.langKey(),
                            "mode avion");
                    avion(srv, p.phoneM(), false);
                    // Batterie vide.
                    PhoneItem.store(p.phoneM(), 0);
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "troisième"),
                            MessageService.Outcome.UNDELIVERED, "message.oneforallsurvival.phone.battery_empty",
                            "batterie vide");
                    PhoneItem.store(p.phoneM(), PhoneConfig.capacity());
                    List<Message> chezM = fil(essai, p.carteM(), versL);
                    helper.assertTrue(chezM.size() == 3 && chezM.stream().allMatch(m ->
                            m.dir() == Message.Direction.OUT && m.status() == Message.Status.UNDELIVERED),
                            "trois messages non distribués chez M : " + chezM);
                    id[0] = chezM.get(0).id();
                    id[1] = chezM.get(1).id();
                    helper.assertTrue(messages(essai).resendable(p.carteM().simId(), versL, id[0]), "renvoyable");
                    helper.assertTrue(fil(essai, p.carteL(), p.carteM().number()).isEmpty()
                            && messages(essai).unread(p.carteL().simId()) == 0, "rien chez L");
                    helper.assertTrue(livresA(p.l().uuid()) == 0, "rien n'est annoncé");
                    // Un message envoyé ne se renvoie pas ; un identifiant inconnu non plus.
                    issue(helper, MessageService.resend(p.m().joueur(), p.phoneM(), false, versL, UUID.randomUUID()),
                            MessageService.Outcome.EMPTY, "message.oneforallsurvival.message.empty", "inconnu");
                    // Un renvoi qui échoue encore laisse tout tel quel.
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    issue(helper, MessageService.resend(p.m().joueur(), p.phoneM(), false, versL, id[0]),
                            MessageService.Outcome.UNDELIVERED, RelayFailure.Reason.CALLER_NO_SIGNAL.langKey(),
                            "renvoi sans signal");
                    helper.assertTrue(fil(essai, p.carteM(), versL).equals(chezM), "le renvoi raté ne change rien");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                })
                .thenExecute(() -> {
                    // Le signal est revenu : le renvoi part et remplace l'ancien.
                    issue(helper, MessageService.resend(p.m().joueur(), p.phoneM(), false, versL, id[0]),
                            MessageService.Outcome.DELIVERED, null, "renvoi");
                    List<Message> chezM = fil(essai, p.carteM(), versL);
                    helper.assertTrue(chezM.size() == 3, "toujours trois chez M (remplacé, pas ajouté) : " + chezM);
                    Optional<Message> renvoye = chezM.stream().filter(m -> m.id().equals(id[0])).findFirst();
                    helper.assertTrue(renvoye.isPresent() && renvoye.get().status() == Message.Status.SENT
                            && renvoye.get().text().equals("premier"), "premier message parti : " + renvoye);
                    helper.assertTrue(chezM.stream().filter(m -> m.status() == Message.Status.UNDELIVERED).count() == 2,
                            "les deux autres restent non distribués");
                    Message chezL = unique(helper, fil(essai, p.carteL(), p.carteM().number()), "destinataire");
                    helper.assertTrue(chezL.id().equals(id[0]) && chezL.dir() == Message.Direction.IN
                            && chezL.text().equals("premier"), "même message chez L : " + chezL);
                    helper.assertTrue(!messages(essai).resendable(p.carteM().simId(), versL, id[0]),
                            "plus renvoyable");
                    issue(helper, MessageService.resend(p.m().joueur(), p.phoneM(), false, versL, id[0]),
                            MessageService.Outcome.EMPTY, "message.oneforallsurvival.message.empty", "déjà parti");
                    helper.assertTrue(livresA(p.l().uuid()) == 1, "l'arrivée est annoncée une fois");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneCarteSuspendueNeRecoitPas(GameTestHelper helper) {
        Paire p = paire(helper, "suspendue");
        Essai essai = p.essai();
        PhoneOperators registre = essai.registre();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    helper.assertTrue(registre.setState(p.carteL().simId(), SimCard.State.SUSPENDED), "carte suspendue");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "Allô"),
                            MessageService.Outcome.UNDELIVERED, RelayFailure.Reason.CALLEE_SIM_INACTIVE.langKey(),
                            "carte suspendue");
                    Message chezM = unique(helper, fil(essai, p.carteM(), versL), "expéditeur");
                    helper.assertTrue(chezM.status() == Message.Status.UNDELIVERED, "non distribué chez M");
                    helper.assertTrue(messages(essai).conversations(p.carteL().simId()).isEmpty(), "rien chez L");
                    helper.assertTrue(registre.setState(p.carteL().simId(), SimCard.State.ACTIVE), "carte rendue");
                    issue(helper, MessageService.resend(p.m().joueur(), p.phoneM(), false, versL, chezM.id()),
                            MessageService.Outcome.DELIVERED, null, "renvoi après réactivation");
                    helper.assertTrue(unique(helper, fil(essai, p.carteL(), p.carteM().number()), "L").dir()
                            == Message.Direction.IN, "arrivé chez L");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unOperateurSupprimeNeRecoitPas(GameTestHelper helper) {
        Paire p = paire(helper, "supprime");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    OperateurDEssai.oublier(essai.serveur(), p.l().uuid());
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "Allô"),
                            MessageService.Outcome.UNDELIVERED, RelayFailure.Reason.CALLEE_OPERATOR_REMOVED.langKey(),
                            "opérateur supprimé");
                    Message chezM = unique(helper, fil(essai, p.carteM(), versL), "expéditeur");
                    helper.assertTrue(chezM.status() == Message.Status.UNDELIVERED && messages(essai).resendable(
                            p.carteM().simId(), versL, chezM.id()), "non distribué, renvoyable chez M");
                    helper.assertTrue(messages(essai).conversations(p.carteL().simId()).isEmpty(), "rien chez L");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unNumeroInconnuNeSeDistingueDUnDestinataireHorsPortee(GameTestHelper helper) {
        Paire p = paire(helper, "inconnu");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    helper.assertTrue(essai.registre().cardByNumber("0699999999").isEmpty(), "numéro libre");
                    MessageService.Send inconnu = MessageService.send(p.m().joueur(), p.phoneM(), false,
                            "0699999999", "Qui est là ?");
                    // L, connecté avec son téléphone, mais loin de toute antenne de son opérateur.
                    essai.placer(p.l(), AppelGameTests.B, 1_000);
                    MessageService.Send horsPortee = MessageService.send(p.m().joueur(), p.phoneM(), false, versL,
                            "Qui est là ?");
                    helper.assertTrue(inconnu.outcome() == MessageService.Outcome.UNDELIVERED
                            && horsPortee.outcome() == inconnu.outcome(), "même issue : " + inconnu.outcome() + " "
                            + horsPortee.outcome());
                    helper.assertTrue(cle(inconnu.message()).equals(RelayFailure.Reason.CALLEE_NO_COVERAGE.langKey())
                            && cle(inconnu.message()).equals(cle(horsPortee.message()))
                            && inconnu.message().getString().equals(horsPortee.message().getString()),
                            "même texte : " + cle(inconnu.message()) + " / " + cle(horsPortee.message()));
                    helper.assertTrue(!cle(inconnu.message()).equals(RelayFailure.Reason.CALLEE_UNKNOWN.langKey()),
                            "le texte ne dit pas que le numéro n'existe pas");
                    // Rangés pareil chez l'expéditeur, rien ailleurs.
                    helper.assertTrue(fil(essai, p.carteM(), "0699999999").size() == 1
                            && fil(essai, p.carteM(), versL).size() == 1
                            && fil(essai, p.carteM(), "0699999999").get(0).status() == Message.Status.UNDELIVERED
                            && fil(essai, p.carteM(), versL).get(0).status() == Message.Status.UNDELIVERED,
                            "deux non distribués chez M");
                    helper.assertTrue(messages(essai).conversations(p.carteL().simId()).isEmpty(), "rien chez L");
                    essai.placer(p.l(), AppelGameTests.B, 0);
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Consommation, fichier, frein
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void laConsommationRevientALaVeilleEtLaMessagerieSeRelit(GameTestHelper helper) {
        Paire p = paire(helper, "conso");
        Essai essai = p.essai();
        MinecraftServer srv = essai.serveur();
        AntennaLoad.Breakdown[] veille = new AntennaLoad.Breakdown[2];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenIdle(2)
                .thenExecute(() -> {
                    veille[0] = essai.conso(AppelGameTests.A);
                    veille[1] = essai.conso(AppelGameTests.B);
                    helper.assertTrue(veille[0].traffic() == 0 && veille[1].traffic() == 0, "aucun trafic avant");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, p.carteL().number(),
                            "Bien reçu à l'été, ça va ?\nOui."), MessageService.Outcome.DELIVERED, null, "envoi");
                    issue(helper, MessageService.send(p.l().joueur(), p.phoneL(), false, p.carteM().number(), "Oui"),
                            MessageService.Outcome.DELIVERED, null, "réponse");
                    // Pendant la distribution la poignée du message était ouverte sur les deux antennes (une chacune).
                    helper.assertTrue(LIVRES.stream().filter(l -> l.destinataire().equals(p.l().uuid())
                            || l.destinataire().equals(p.m().uuid())).allMatch(l -> l.traficOuvert() == 2),
                            "poignée ouverte sur les deux antennes pendant la distribution : "
                                    + LIVRES.stream().map(Livre::traficOuvert).toList());
                    // Et refermée dans le même appel.
                    PhoneOperators registre = essai.registre();
                    for (var antenne : registre.antennas()) {
                        helper.assertTrue(registre.traffic(antenne.id(), TrafficKind.MESSAGE) == 0,
                                "trafic de message refermé");
                        helper.assertTrue(registre.traffic(antenne.id(), TrafficKind.CALL) == 0
                                && registre.traffic(antenne.id(), TrafficKind.FACETIME) == 0, "aucun autre trafic");
                    }
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(essai.conso(AppelGameTests.A).equals(veille[0])
                            && essai.conso(AppelGameTests.B).equals(veille[1]),
                            "consommation revenue à la veille : " + essai.conso(AppelGameTests.A) + " "
                                    + essai.conso(AppelGameTests.B) + " au lieu de " + veille[0] + " " + veille[1]);
                    // Écrit sur un vrai fichier, relu : les deux messageries sont retrouvées telles quelles.
                    PhoneMessages ecrit = messages(essai);
                    List<Message> m = ecrit.thread(p.carteM().simId(), p.carteL().number());
                    List<Message> l = ecrit.thread(p.carteL().simId(), p.carteM().number());
                    helper.assertTrue(m.size() == 2 && l.size() == 2, "deux messages de chaque côté : " + m.size() + " "
                            + l.size());
                    File fichier = null;
                    PhoneMessages relu = null;
                    try {
                        fichier = Files.createTempFile("messages-essai", ".dat").toFile();
                        NbtIo.writeCompressed(ecrit.save(new CompoundTag()), fichier);
                        relu = PhoneMessages.load(NbtIo.readCompressed(fichier));
                    } catch (IOException e) {
                        helper.fail("fichier de messagerie : " + e.getClass().getSimpleName());
                    } finally {
                        if (fichier != null && !fichier.delete()) {
                            fichier.deleteOnExit();
                        }
                    }
                    helper.assertTrue(relu != null && relu.thread(p.carteM().simId(), p.carteL().number()).equals(m)
                            && relu.thread(p.carteL().simId(), p.carteM().number()).equals(l),
                            "les fils relus sont ceux qui ont été écrits");
                    helper.assertTrue(relu.unread(p.carteL().simId()) == 1 && relu.unread(p.carteM().simId()) == 1,
                            "les non lus aussi : " + relu.unread(p.carteL().simId()) + " "
                                    + relu.unread(p.carteM().simId()));
                    helper.assertTrue(relu.conversations(p.carteM().simId()).get(0).last().text().equals("Oui"),
                            "le dernier message est la réponse");
                    // La lecture met les non lus à zéro.
                    ecrit.markRead(p.carteL().simId(), p.carteM().number());
                    helper.assertTrue(ecrit.unread(p.carteL().simId()) == 0, "lu");
                    helper.assertTrue(srv != null, "serveur");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneRafaleEstFreinee(GameTestHelper helper) {
        Paire p = paire(helper, "rafale");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    int limite = PhoneConfig.messagesPerMinute();
                    helper.assertTrue(limite == 20, "20 messages par minute : " + limite);
                    for (int i = 0; i < limite; i++) {
                        issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "m" + i),
                                MessageService.Outcome.DELIVERED, null, "message " + i);
                    }
                    // Freiné, même vers un numéro qui n'existe pas ou mal écrit : rien n'apprend s'il existe.
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "de trop"),
                            MessageService.Outcome.TOO_FAST, "message.oneforallsurvival.message.too_fast", "21e message");
                    issue(helper, MessageService.send(p.m().joueur(), p.phoneM(), false, "abc", "x"),
                            MessageService.Outcome.TOO_FAST, "message.oneforallsurvival.message.too_fast", "22e envoi");
                    helper.assertTrue(fil(essai, p.carteM(), versL).size() == limite
                            && fil(essai, p.carteL(), p.carteM().number()).size() == limite,
                            "vingt messages de chaque côté, le freiné n'est rangé nulle part");
                    helper.assertTrue(messages(essai).unread(p.carteL().simId()) == limite, "vingt non lus chez L");
                    // Un autre joueur n'est pas freiné.
                    issue(helper, MessageService.send(p.l().joueur(), p.phoneL(), false, p.carteM().number(), "salut"),
                            MessageService.Outcome.DELIVERED, null, "autre joueur");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
