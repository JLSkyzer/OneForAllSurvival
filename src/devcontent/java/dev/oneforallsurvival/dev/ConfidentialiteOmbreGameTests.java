package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.ParseResults;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhonePrivacy;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import dev.oneforallsurvival.phone.shadow.ShadowService.Join;
import dev.oneforallsurvival.phone.shadow.ShadowService.Page;
import dev.oneforallsurvival.phone.shadow.ShadowService.Pseudo;
import dev.oneforallsurvival.phone.shadow.ShadowService.SendOutcome;
import dev.oneforallsurvival.phone.shadow.ShadowView;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La garde de l'anonymat d'Ombre (lot T5, tâche 5), côté service ; les octets de chaque paquet que reçoit un lecteur
 * s'ajouteront avec les paquets (tâche 8). Un auteur A écrit ; un lecteur B, sans aucun droit, relit tout ce que le
 * serveur lui rend : page, réponses au pseudo, liste de ses canaux, arbre et suggestions de commandes, pile du
 * téléphone de A vue par un autre joueur. Il n'y trouve ni l'UUID de A (texte, texte compact, 16 octets), ni son nom
 * Minecraft, ni le {@code phone_id} du téléphone ; l'arbre de B n'a ni {@code phone} ni {@code ombre} (fait F4) ; la
 * pile de A n'a que l'énergie. Et le journal du serveur, relu après un passage de l'équipe, ne contient ni pseudo, ni
 * nom de canal, ni texte.
 *
 * <p>Lot {@code telephone_ombre_confidentialite}. Dans les séquences, aucune exception autre qu'une assertion.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ConfidentialiteOmbreGameTests {

    static final String LOT = "telephone_ombre_confidentialite";
    private static final List<GameProfile> EQUIPE = new ArrayList<>();

    private ConfidentialiteOmbreGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        OmbreGameTests.monter(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        for (GameProfile profil : EQUIPE) {
            level.getServer().getPlayerList().getOps().remove(profil);
        }
        EQUIPE.clear();
        OmbreGameTests.demonter(level);
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static void equipe(GameTestHelper helper, JoueurDeTest j) {
        GameProfile profil = j.joueur().getGameProfile();
        OmbreGameTests.serveur(helper).getPlayerList().getOps().add(new ServerOpListEntry(profil, 4, false));
        EQUIPE.add(profil);
        helper.assertTrue(j.joueur().hasPermissions(2), "le joueur de l'équipe doit être opérateur");
    }

    private static byte[] octets(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static boolean contient(byte[] meule, byte[] aiguille) {
        for (int i = 0; i + aiguille.length <= meule.length; i++) {
            if (Arrays.equals(Arrays.copyOfRange(meule, i, i + aiguille.length), aiguille)) {
                return true;
            }
        }
        return false;
    }

    /** Cherche un identifiant (texte, texte compact, 16 octets) et un nom (casse ignorée) dans ce que B a reçu. */
    static void chercher(GameTestHelper helper, byte[] recu, String ou, UUID joueur, String nom, UUID telephone) {
        String texte = new String(recu, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        for (UUID id : new UUID[] {joueur, telephone}) {
            String dashes = id.toString().toLowerCase(Locale.ROOT);
            helper.assertTrue(!texte.contains(dashes) && !texte.contains(dashes.replace("-", "")),
                    ou + " : un identifiant en clair");
            helper.assertTrue(!contient(recu, octets(id)), ou + " : un identifiant en 16 octets");
        }
        helper.assertTrue(!texte.contains(nom.toLowerCase(Locale.ROOT)), ou + " : le nom Minecraft de l'auteur");
    }

    private static EmbeddedChannel canalDe(JoueurDeTest j) {
        try {
            Field f = JoueurDeTest.class.getDeclaredField("canal");
            f.setAccessible(true);
            return (EmbeddedChannel) f.get(j);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("canal du joueur d'essai illisible : " + e);
        }
    }

    /** L'arbre de commandes que le serveur envoie à ce joueur, en octets ; vide s'il n'est pas parti. */
    private static String arbre(MinecraftServer serveur, JoueurDeTest j) {
        EmbeddedChannel c = canalDe(j);
        while (c.readOutbound() != null) {
            // On repart d'un canal vide.
        }
        serveur.getCommands().sendCommands(j.joueur());
        String texte = "";
        Object o;
        while ((o = c.readOutbound()) != null) {
            if (o instanceof ClientboundCommandsPacket paquet) {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                paquet.write(buf);
                byte[] brut = new byte[buf.readableBytes()];
                buf.getBytes(buf.readerIndex(), brut);
                texte = new String(brut, StandardCharsets.ISO_8859_1);
            }
        }
        return texte;
    }

    /** Les commandes de la racine d'un arbre reçu (octets relus tels quels). */
    private static List<String> racine(MinecraftServer serveur, String brut) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(brut.getBytes(StandardCharsets.ISO_8859_1)));
        List<String> noms = new ArrayList<>();
        new ClientboundCommandsPacket(buf).getRoot(net.minecraft.commands.CommandBuildContext.simple(
                serveur.registryAccess(), net.minecraft.world.flag.FeatureFlags.REGISTRY.allFlags()))
                .getChildren().forEach(n -> noms.add(n.getName()));
        return noms;
    }

    private static List<String> suggestions(MinecraftServer serveur, CommandSourceStack source, String saisie) {
        var dispatcher = serveur.getCommands().getDispatcher();
        ParseResults<CommandSourceStack> analyse = dispatcher.parse(saisie, source);
        List<String> out = new ArrayList<>();
        dispatcher.getCompletionSuggestions(analyse).join().getList().forEach(s -> out.add(s.getText()));
        return out;
    }

    private record Muet(List<Component> messages) implements CommandSource {
        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message);
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ce qu'un lecteur sans droit reçoit
    // ---------------------------------------------------------------------------------------------

    /**
     * Pour un auteur A et un lecteur B sans droits : la page, les réponses au pseudo (nom de joueur, pseudo pris), la
     * liste des canaux ne portent ni l'UUID de A, ni son nom, ni le {@code phone_id} ; la forme des vues n'a pas de champ
     * d'auteur ; l'arbre et les suggestions de B n'ont ni {@code phone} ni {@code ombre} (celui de l'équipe, oui) ; la
     * pile du téléphone de A vue par B n'a que l'énergie.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unLecteurSansDroitNeVoitNiUuidNiNomNiTelephoneNiCommandeDOmbre(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "cfa");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omc_cfa_chef");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    equipe(helper, chef);
                    int sm = OmbreGameTests.session(helper, p.m());
                    int sl = OmbreGameTests.session(helper, p.l());
                    UUID auteur = p.m().uuid();
                    String nomDeA = p.m().joueur().getGameProfile().getName();
                    UUID telA = OmbreGameTests.telephone(p, p.m());
                    OmbreGameTests.pseudo(helper, p.m(), "Conf_A");
                    OmbreGameTests.rejoindre(helper, p.m(), "Conf canal", Join.JOINED, "A crée");
                    OmbreGameTests.ecrire(helper, p.m(), "Conf canal", "bonjour", SendOutcome.SENT, "A écrit");

                    StringBuilder recu = new StringBuilder();
                    // B tente le nom de A, puis son pseudo : il n'apprend rien de plus que « pas disponible ».
                    Pseudo nomPris = ShadowService.choosePseudo(p.l().joueur(), sl, nomDeA);
                    Pseudo pseudoPris = ShadowService.choosePseudo(p.l().joueur(), sl, "conf_a");
                    helper.assertTrue(nomPris == Pseudo.PLAYER_NAME && pseudoPris == Pseudo.TAKEN,
                            "refus attendus : " + nomPris + ", " + pseudoPris);
                    recu.append(nomPris).append(pseudoPris);
                    OmbreGameTests.pseudo(helper, p.l(), "Conf_B");
                    OmbreGameTests.rejoindre(helper, p.l(), "conf CANAL", Join.JOINED, "B rejoint");
                    Page page = OmbreGameTests.lire(p.l(), sl, "Conf canal");
                    helper.assertTrue(page.messages().size() == 1, "B lit le message de A");
                    recu.append(OmbreGameTests.tout(page));
                    recu.append(ShadowService.joined(p.l().joueur(), sl)).append(ShadowService.ownPseudo(p.l().joueur(), sl));
                    recu.append(OmbreGameTests.tout(OmbreGameTests.lire(p.l(), sl, "Canal-non-rejoint")));
                    recu.append(OmbreGameTests.lire(p.l(), sl, "Conf canal").messages());
                    chercher(helper, recu.toString().getBytes(StandardCharsets.UTF_8), "ce que B lit", auteur, nomDeA, telA);
                    // A, lui, se lit lui-même sans se nommer.
                    chercher(helper, OmbreGameTests.tout(OmbreGameTests.lire(p.m(), sm, "Conf canal"))
                            .getBytes(StandardCharsets.UTF_8), "ce que A lit", auteur, nomDeA, telA);

                    // La forme : une vue n'a ni auteur, ni téléphone, ni nom ; une page n'a que son état et ses vues.
                    Set<String> vue = new TreeSet<>();
                    for (RecordComponent c : ShadowView.class.getRecordComponents()) {
                        vue.add(c.getName());
                    }
                    helper.assertTrue(vue.equals(new TreeSet<>(List.of("id", "pseudo", "text", "atMinute", "mine"))),
                            "champs d'une vue : " + vue);
                    Set<String> forme = new TreeSet<>();
                    for (RecordComponent c : Page.class.getRecordComponents()) {
                        forme.add(c.getName());
                    }
                    helper.assertTrue(forme.equals(new TreeSet<>(List.of("status", "messages"))), "champs d'une page : " + forme);

                    // Les commandes : B ne reçoit ni /phone ni ombre ; l'équipe, si.
                    String arbreDeB = arbre(serveur, p.l());
                    helper.assertTrue(!arbreDeB.isEmpty(), "l'arbre de B est parti");
                    helper.assertTrue(!arbreDeB.contains("ombre") && !arbreDeB.contains("retirer")
                            && !arbreDeB.contains("suspendre"), "l'arbre de B n'a ni ombre ni commande d'équipe");
                    helper.assertTrue(!racine(serveur, arbreDeB).contains("phone"), "l'arbre de B n'a pas /phone");
                    String arbreDeLEquipe = arbre(serveur, chef);
                    helper.assertTrue(racine(serveur, arbreDeLEquipe).contains("phone") && arbreDeLEquipe.contains("ombre"),
                            "témoin : l'arbre de l'équipe a phone et ombre");
                    helper.assertTrue(suggestions(serveur, p.l().joueur().createCommandSourceStack().withSource(new Muet(sortie)),
                            "phone ").isEmpty(), "B : aucune suggestion sous /phone");
                    helper.assertTrue(suggestions(serveur, chef.joueur().createCommandSourceStack().withSource(new Muet(sortie)),
                            "phone ").contains("ombre"), "témoin : l'équipe se voit proposer ombre");

                    // La pile du téléphone de A vue par un autre joueur : l'énergie, rien d'autre.
                    ItemStack vuDeB = PhonePrivacy.forOthers(p.phoneM());
                    Set<String> cles = new TreeSet<>(vuDeB.getTag() == null ? Set.of() : vuDeB.getTag().getAllKeys());
                    helper.assertTrue(PhoneItem.phoneId(p.phoneM()).isPresent(), "témoin : le téléphone de A a un phone_id");
                    helper.assertTrue(cles.equals(Set.of("energy")), "pile de A vue par B : " + cles);
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Le journal du serveur
    // ---------------------------------------------------------------------------------------------

    /**
     * Après un passage complet (pseudo, canal, messages, puis les gestes de l'équipe : qui, canal, retirer, bannir,
     * lever, fermer), le journal du serveur ne contient ni le pseudo, ni le nom du canal, ni le texte, ni le nom de
     * l'auteur ; la réponse à l'équipe, elle, les porte (témoin : le contrôle ne passe pas à vide).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leJournalDuServeurNeDitNiPseudoNiCanalNiTexte(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "cfj");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omc_cfj_chef");
        List<Component> sortie = new ArrayList<>();
        String pseudo = "ZorroSecretXyz";
        String canal = "CanalSecretXyz";
        String texte = "texteSecretXyz";
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    OmbreGameTests.pseudo(helper, p.m(), pseudo);
                    OmbreGameTests.rejoindre(helper, p.m(), canal, Join.JOINED, "crée");
                    UUID message = OmbreGameTests.ecrire(helper, p.m(), canal, texte, SendOutcome.SENT, "écrit");
                    CommandSourceStack equipe = chef.joueur().createCommandSourceStack().withSource(new Muet(sortie))
                            .withPermission(2);
                    for (String c : List.of("phone ombre qui " + pseudo, "phone ombre canal " + canal,
                            "phone ombre canal \"" + canal + "\" 3", "phone ombre bannir " + pseudo + " 1",
                            "phone ombre lever " + pseudo, "phone ombre journal", "phone ombre retirer " + message,
                            "phone ombre fermer " + canal)) {
                        helper.assertTrue(serveur.getCommands().performPrefixedCommand(equipe, c) >= 0, c);
                    }
                    helper.assertTrue(!sortie.isEmpty(), "témoin : l'équipe a reçu des réponses");
                    Path journal = FMLPaths.GAMEDIR.get().resolve("logs").resolve("latest.log");
                    String lu;
                    try {
                        // Le journal est écrit dans le jeu de caractères de la machine ; les secrets cherchés sont en ASCII.
                        lu = Files.readString(journal, StandardCharsets.ISO_8859_1);
                    } catch (java.io.IOException e) {
                        throw new AssertionError("journal du serveur illisible : " + journal);
                    }
                    helper.assertTrue(lu.length() > 100, "témoin : le journal du serveur n'est pas vide");
                    for (String secret : new String[] {pseudo, canal, texte}) {
                        helper.assertTrue(!lu.toLowerCase(Locale.ROOT).contains(secret.toLowerCase(Locale.ROOT)),
                                "le journal du serveur porte un texte d'Ombre");
                    }
                    essai.fermer();
                })
                .thenSucceed();
    }
}
