package dev.oneforallsurvival.dev;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * Le banc d'Ombre (lot T5, tâche 11) : les octets que le client reçoit vraiment, relevés avant leur décodage. Dans les
 * paquets d'état d'un type donné du canal du mod, il cherche le nom et l'UUID d'un autre joueur (celui qui ne doit
 * jamais s'y lire) et un mot témoin qui, lui, doit s'y lire : sans ce témoin, « rien trouvé » ne prouverait rien. Seuls
 * des comptes en sortent, jamais un octet. {@link #lire} tourne sur le fil du réseau.
 */
final class OctetsRecus {

    private static final String NOM_DE_LA_SONDE = "ofs_octets_recus";

    private final byte[] canal;
    private final int discriminant;
    private final byte[] temoin;
    private final byte[] nom;
    private final List<byte[]> uuid;

    private int paquets;
    private int avecTemoin;
    private int avecNom;
    private int avecUuid;
    /** Par genre d'état (premier octet du contenu) : paquets lus, puis paquets portant le nom. */
    private final Map<Integer, int[]> genres = new TreeMap<>();

    OctetsRecus(String canal, int discriminant, String temoin, String nom, UUID joueur) {
        this.canal = canal.getBytes(StandardCharsets.UTF_8);
        this.discriminant = discriminant;
        this.temoin = bas(temoin.getBytes(StandardCharsets.UTF_8));
        this.nom = bas(nom.getBytes(StandardCharsets.UTF_8));
        ByteBuffer brut = ByteBuffer.allocate(16);
        brut.putLong(joueur.getMostSignificantBits()).putLong(joueur.getLeastSignificantBits());
        String ecrit = joueur.toString().toLowerCase(Locale.ROOT);
        this.uuid = List.of(bas(brut.array()), ecrit.getBytes(StandardCharsets.US_ASCII),
                ecrit.replace("-", "").getBytes(StandardCharsets.US_ASCII));
    }

    /** Une trame reçue, déjà décompressée : numéro du paquet, canal, puis le numéro du paquet du mod et son contenu. */
    synchronized void lire(byte[] trame) {
        int debut = -1;
        // Le canal suit le numéro du paquet (au plus cinq octets) et sa propre longueur (un octet).
        for (int i = 2; i <= 6 && i + canal.length < trame.length; i++) {
            if ((trame[i - 1] & 0xff) == canal.length && egal(trame, i, canal)) {
                debut = i + canal.length;
                break;
            }
        }
        if (debut < 0 || (trame[debut] & 0xff) != discriminant) {
            return;
        }
        byte[] contenu = new byte[trame.length - debut - 1];
        System.arraycopy(trame, debut + 1, contenu, 0, contenu.length);
        byte[] enBas = bas(contenu);
        paquets++;
        if (contient(enBas, temoin)) {
            avecTemoin++;
        }
        int[] genre = genres.computeIfAbsent(contenu.length == 0 ? -1 : contenu[0] & 0xff, k -> new int[2]);
        genre[0]++;
        if (contient(enBas, nom)) {
            avecNom++;
            genre[1]++;
        }
        if (uuid.stream().anyMatch(u -> contient(enBas, u))) {
            avecUuid++;
        }
    }

    /** Des paquets lus, le témoin au moins une fois, et jamais le nom ni l'UUID. */
    synchronized boolean propre() {
        return paquets > 0 && avecTemoin > 0 && avecNom == 0 && avecUuid == 0;
    }

    synchronized String resume() {
        return "paquets=" + paquets + " avecTemoin=" + avecTemoin + " avecNom=" + avecNom + " avecUuid=" + avecUuid;
    }

    /** Pour situer un échec : par genre d'état, « genre lus/avec le nom ». Le verdict, lui, reste {@link #propre}. */
    synchronized String parGenre(IntFunction<String> nomDuGenre) {
        return genres.entrySet().stream()
                .map(e -> nomDuGenre.apply(e.getKey()) + " " + e.getValue()[0] + "/" + e.getValue()[1])
                .collect(Collectors.joining(", "));
    }

    /** Branche la sonde dans le tuyau d'une connexion, avant le décodage ; une sonde déjà là est remplacée. */
    void brancher(ChannelPipeline tuyau) {
        if (tuyau.get(NOM_DE_LA_SONDE) != null) {
            tuyau.remove(NOM_DE_LA_SONDE);
        }
        tuyau.addBefore("decoder", NOM_DE_LA_SONDE, new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
                if (message instanceof ByteBuf b) {
                    lire(ByteBufUtil.getBytes(b, b.readerIndex(), b.readableBytes()));
                }
                super.channelRead(ctx, message);
            }
        });
    }

    private static byte[] bas(byte[] octets) {
        byte[] out = octets.clone();
        for (int i = 0; i < out.length; i++) {
            if (out[i] >= 'A' && out[i] <= 'Z') {
                out[i] += 'a' - 'A';
            }
        }
        return out;
    }

    private static boolean egal(byte[] dans, int a, byte[] cherche) {
        for (int j = 0; j < cherche.length; j++) {
            if (dans[a + j] != cherche[j]) {
                return false;
            }
        }
        return true;
    }

    private static boolean contient(byte[] dans, byte[] cherche) {
        for (int i = 0; i + cherche.length <= dans.length; i++) {
            if (egal(dans, i, cherche)) {
                return true;
            }
        }
        return false;
    }
}
