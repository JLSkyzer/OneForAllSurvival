package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.phone.message.Extra;
import dev.oneforallsurvival.phone.message.Message;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket;
import dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket;
import dev.oneforallsurvival.phone.vocal.VoiceNoteCodec;
import dev.oneforallsurvival.phone.vocal.VoiceNotes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le bouton « + » de Messages côté serveur, joué par le gestionnaire de paquets sur deux opérateurs et deux joueurs
 * d'essai (même montage que {@link MessagesPhotoGameTests}) : la position envoyée est celle de l'expéditeur lue par le
 * serveur (le client n'en donne aucune), un vocal envoyé par morceaux se range et se lit chez le destinataire, jamais chez
 * un tiers qui connaît son identifiant, et un vocal trop long, trop gros ou qui n'est pas un vocal est refusé sans rien
 * ranger. Chaque essai a ses joueurs sous des noms propres.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MessagesVocauxGameTests {

    static final String LOT = "telephone_messages_vocaux";
    private static Path dossier;

    private MessagesVocauxGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) throws java.io.IOException {
        dossier = Files.createTempDirectory("ofas-vocaux");
        VoiceNotes.useDirectory(dossier);
        VoiceNotes.reset();
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        VoiceNotes.reset();
        VoiceNotes.useDirectory(null);
        AppelGameTests.apres();
    }

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "mv_" + prefixe);
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B), "antennes en service");
    }

    private static List<Message> fil(GameTestHelper helper, SimCard carte, String numero) {
        return PhoneMessages.get(helper.getLevel().getServer()).thread(carte.simId(), numero);
    }

    private static void geste(GameTestHelper helper, JoueurDeTest j, Action action, String numero, String texte) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        j.envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, j), action, numero, texte));
    }

    private static short[] voix(int secondes) {
        short[] pcm = new short[secondes * VoiceNoteCodec.SAMPLE_RATE];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (9000 * Math.sin(2 * Math.PI * 330 * i / VoiceNoteCodec.SAMPLE_RATE));
        }
        return pcm;
    }

    /** Envoie un vocal par morceaux, comme le client. */
    private static void envoyerVocal(GameTestHelper helper, JoueurDeTest j, String numero, byte[] blob, int envoi) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        int session = AppelPaquetsGameTests.session(helper, j);
        j.envoyer(PhoneVoiceNotePacket.begin(session, envoi, blob.length, numero));
        int total = (blob.length + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES;
        for (int i = 0; i < total; i++) {
            int from = i * PhotoRules.CHUNK_BYTES;
            j.envoyer(PhoneVoiceNotePacket.chunk(session, envoi, i, total,
                    java.util.Arrays.copyOfRange(blob, from, Math.min(blob.length, from + PhotoRules.CHUNK_BYTES))));
        }
        j.envoyer(PhoneVoiceNotePacket.end(session, envoi));
    }

    private static long fichiers() {
        try (var flux = Files.list(dossier)) {
            return flux.count();
        } catch (java.io.IOException e) {
            return -1;
        }
    }

    /** La position d'un message vient du serveur : celle de l'expéditeur, jamais une valeur du client. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void laPositionEnvoyeeEstCelleDeLExpediteur(GameTestHelper helper) {
        Paire p = paire(helper, "pos");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    // Le texte du geste est ignoré : aucune coordonnée venue du client ne compte.
                    geste(helper, p.m(), Action.SEND_LOCATION, versL, "9999 9999");
                    List<Message> chezM = fil(helper, p.carteM(), versL);
                    List<Message> chezL = fil(helper, p.carteL(), p.carteM().number());
                    helper.assertTrue(chezM.size() == 1 && chezL.size() == 1, "rangé des deux côtés : " + chezM + chezL);
                    Extra extra = chezL.get(0).extra();
                    var pos = p.m().joueur().blockPosition();
                    helper.assertTrue(extra != null && extra.kind() == Extra.Kind.LOCATION && extra.x() == pos.getX()
                            && extra.z() == pos.getZ() && extra.label().equals(
                                    p.m().joueur().level().dimension().location().toString())
                            && chezM.get(0).text().isEmpty() && chezL.get(0).dir() == Message.Direction.IN,
                            "position de l'expéditeur : " + chezL);
                    var listeL = p.l().etatsMessageRecus().stream()
                            .filter(e -> e.kind() == PhoneMessageStatePacket.Kind.LIST).toList();
                    helper.assertTrue(!listeL.isEmpty() && listeL.get(listeL.size() - 1).chats().get(0).extraKind()
                            == Extra.Kind.LOCATION, "la liste de L dit « Position »");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Un contact part avec son numéro et son nom ; un numéro qui n'en est pas un ne part pas. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unContactSEnvoieEtUnFauxNumeroNon(GameTestHelper helper) {
        Paire p = paire(helper, "ctc");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    geste(helper, p.m(), Action.SEND_CONTACT, versL, "pas un numéro\nMarie");
                    helper.assertTrue(fil(helper, p.carteM(), versL).isEmpty(), "un faux numéro ne part pas");
                    geste(helper, p.m(), Action.SEND_CONTACT, versL, "0698765432\nMarie");
                    List<Message> chezL = fil(helper, p.carteL(), p.carteM().number());
                    helper.assertTrue(chezL.size() == 1 && chezL.get(0).extra() != null
                            && chezL.get(0).extra().equals(Extra.contact("Marie", "0698765432")), "contact reçu : " + chezL);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Un vocal de 3 s part par morceaux : rangé sur le disque (un fichier), cité des deux côtés, lu par le destinataire
     * (octets identiques), jamais par un tiers qui connaît son identifiant (« introuvable »), et un 2e vocal qui n'est pas
     * un vocal est refusé sans fichier de plus.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 600)
    public static void unVocalSEnvoieEtSeLitSeulementParLeFil(GameTestHelper helper) {
        Paire p = paire(helper, "voc");
        Essai essai = p.essai();
        JoueurDeTest x = PhotoEnvoiGameTests.porteur(helper, "mv_voc_x");
        String versL = p.carteL().number();
        byte[] vocal = VoiceNoteCodec.encode(voix(3), VoiceNoteCodec.SAMPLE_RATE);
        UUID[] id = new UUID[1];
        List<PhoneVoiceNoteStatePacket> chezL = new ArrayList<>();
        List<PhoneVoiceNoteStatePacket> chezX = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    envoyerVocal(helper, p.m(), versL, vocal, 7);
                })
                // Le fichier s'écrit hors du fil du serveur : le message suit.
                .thenWaitUntil(() -> helper.assertTrue(!fil(helper, p.carteM(), versL).isEmpty(), "vocal pas encore rangé"))
                .thenExecute(() -> {
                    List<Message> m = fil(helper, p.carteM(), versL);
                    List<Message> l = fil(helper, p.carteL(), p.carteM().number());
                    helper.assertTrue(m.size() == 1 && l.size() == 1 && m.get(0).extra() != null
                            && m.get(0).extra().kind() == Extra.Kind.VOICE && l.get(0).extra().equals(m.get(0).extra())
                            && m.get(0).extra().n() == 3000, "vocal cité des deux côtés : " + m + l);
                    id[0] = m.get(0).extra().ref();
                    helper.assertTrue(fichiers() == 1, "un fichier : " + fichiers());
                    helper.assertTrue(VoiceNotes.exists(helper.getLevel().getServer(), id[0]), "connu du serveur");
                    p.l().etatsVocalRecus();
                    x.etatsVocalRecus();
                    int sl = AppelPaquetsGameTests.session(helper, p.l());
                    int sx = PhotoEnvoiGameTests.session(helper, x);
                    p.l().envoyer(PhoneVoiceNotePacket.fetch(sl, id[0]));
                    x.envoyer(PhoneVoiceNotePacket.fetch(sx, id[0]));
                })
                .thenWaitUntil(() -> {
                    chezL.addAll(p.l().etatsVocalRecus());
                    chezX.addAll(x.etatsVocalRecus());
                    helper.assertTrue(!chezL.isEmpty() && !chezX.isEmpty()
                            && chezL.stream().filter(e -> !e.missing()).count() >= (long) ((vocal.length
                                    + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES), "réponses pas encore arrivées");
                })
                .thenExecute(() -> {
                    java.io.ByteArrayOutputStream octets = new java.io.ByteArrayOutputStream();
                    for (PhoneVoiceNoteStatePacket e : chezL) {
                        helper.assertTrue(!e.missing(), "L reçoit des morceaux, pas « introuvable »");
                        octets.writeBytes(e.data());
                    }
                    helper.assertTrue(java.util.Arrays.equals(octets.toByteArray(), vocal), "L lit le même vocal");
                    helper.assertTrue(chezX.size() == 1 && chezX.get(0).missing(), "le tiers reçoit « introuvable » : " + chezX);
                    // Un envoi qui n'est pas un vocal : refusé, rien de rangé.
                    envoyerVocal(helper, p.m(), versL, new byte[2000], 8);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(fil(helper, p.carteM(), versL).size() == 1 && fichiers() == 1,
                            "un faux vocal ne range rien : " + fil(helper, p.carteM(), versL) + " " + fichiers());
                    var issues = p.m().etatsMessageRecus().stream()
                            .filter(e -> e.kind() == PhoneMessageStatePacket.Kind.OUTCOME
                                    && e.outcome() == dev.oneforallsurvival.phone.message.MessageService.Outcome.BAD_VOICE)
                            .toList();
                    helper.assertTrue(!issues.isEmpty(), "M apprend que le vocal est refusé");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Plus long que la durée permise : refusé (réglage `voiceNoteMaxSeconds`), rien de rangé. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unVocalTropLongEstRefuse(GameTestHelper helper) {
        Paire p = paire(helper, "long");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        // 70 s : sous la taille maximale (400 000 octets) mais au-dessus des 60 s.
        byte[] trop = VoiceNoteCodec.encode(voix(70), VoiceNoteCodec.SAMPLE_RATE);
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    p.m().etatsMessageRecus();
                    long avant = fichiers();
                    envoyerVocal(helper, p.m(), versL, trop, 9);
                    helper.assertTrue(fil(helper, p.carteM(), versL).isEmpty() && fichiers() == avant,
                            "rien de rangé");
                    var issues = p.m().etatsMessageRecus().stream()
                            .filter(e -> e.kind() == PhoneMessageStatePacket.Kind.OUTCOME
                                    && e.outcome() == dev.oneforallsurvival.phone.message.MessageService.Outcome.BAD_VOICE)
                            .toList();
                    helper.assertTrue(issues.size() == 1 && issues.get(0).message() != null
                            && issues.get(0).message().getString().length() > 0, "refus dit : " + issues);
                    essai.fermer();
                })
                .thenSucceed();
    }
}
