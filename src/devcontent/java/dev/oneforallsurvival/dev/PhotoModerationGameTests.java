package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoLog;
import dev.oneforallsurvival.phone.photo.PhotoRemovals;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.PhotoStore.Stored;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le retrait des photos par l'équipe et le journal (lot T4, tâche 2) : {@code /phone photos retirer | journal | de |
 * voir}, au niveau 2 seulement, un faux joueur au nom d'un membre de l'équipe refusé ; le fichier part, le quota de
 * l'auteur se libère, l'avis (sans le nom du membre de l'équipe) est donné tout de suite ou gardé pour l'absent ; le
 * retrait se relit après une écriture de l'index sur fichier. Chaque essai a son auteur et son équipe sous des noms qui
 * lui sont propres (les essais d'un lot tournent ensemble).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PhotoModerationGameTests {

    static final String LOT = "telephone_photos_moderation";
    private static final String CLE_AVIS = "message.oneforallsurvival.photo.removed_notice";

    /** Les photos retirées vues par l'écouteur de retrait. */
    private static final List<UUID> RETIREES = new CopyOnWriteArrayList<>();
    private static Runnable ecouteur;

    private PhotoModerationGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        PhotoStockageGameTests.preparer(null);
        PhotoStockageGameTests.viderRegistres(level.getServer());
        RETIREES.clear();
        ecouteur = PhotoRemovals.addListener(RETIREES::add);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        if (ecouteur != null) {
            ecouteur.run();
            ecouteur = null;
        }
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoStockageGameTests.ranger();
        PhotoStockageGameTests.apresJoueurs();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Une source de commande qui garde ce qu'on lui dit. */
    private record Ecoute(List<Component> messages) implements CommandSource {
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

    /** Le texte d'un message traduit sans fichier de langue : la clé puis ses arguments, à plat. */
    private static String aplat(Component message) {
        StringBuilder out = new StringBuilder();
        if (message.getContents() instanceof TranslatableContents t) {
            out.append(t.getKey());
            for (Object arg : t.getArgs()) {
                out.append(' ').append(arg instanceof Component c ? aplat(c) : String.valueOf(arg));
            }
        } else {
            out.append(message.getString());
        }
        for (Component enfant : message.getSiblings()) {
            out.append(' ').append(aplat(enfant));
        }
        return out.toString();
    }

    private static String tout(List<Component> sortie) {
        StringBuilder out = new StringBuilder();
        for (Component c : sortie) {
            out.append(aplat(c)).append('\n');
        }
        return out.toString();
    }

    private static int commande(MinecraftServer serveur, CommandSourceStack source, String texte) {
        return serveur.getCommands().performPrefixedCommand(source, texte);
    }

    private static CommandSourceStack equipe(JoueurDeTest joueur, List<Component> sortie, int niveau) {
        return joueur.joueur().createCommandSourceStack().withSource(new Ecoute(sortie)).withPermission(niveau);
    }

    private static PhotoStore.Engine moteur(GameTestHelper helper) {
        return PhotoStore.engine(helper.getLevel().getServer());
    }

    /** Dépose une photo et rend son identifiant (l'écriture se publie au tic suivant). */
    private static UUID deposer(JoueurDeTest auteur, byte[] jpeg) {
        Stored s = PhotoStore.store(auteur.joueur(), UUID.randomUUID(), jpeg, false);
        if (s.outcome() != Outcome.STORED) {
            throw new IllegalStateException("dépôt d'essai refusé : " + s.outcome());
        }
        return s.id();
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leRetraitSupprimeLeFichierLiberelQuotaEtPrevientLAuteurSansNommerLEquipe(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoStockageGameTests.joueur(helper, "ModAuteurA");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeA");
        PhotoStore.Engine moteur = moteur(helper);
        byte[] jpeg = PhotoStockageGameTests.vraieImage(10);
        List<Component> sortie = new ArrayList<>();
        UUID[] id = new UUID[1];
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(auteur, jpeg))
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0
                        && Files.exists(moteur.files().directory().resolve(id[0] + ".jpg")), "photo pas écrite"))
                .thenExecute(() -> {
                    helper.assertTrue(moteur.index().countBy(auteur.uuid()) == 1, "une photo gardée");
                    auteur.composantsRecus();
                    int r = commande(serveur, equipe(chef, sortie, 2), "phone photos retirer " + id[0]);
                    helper.assertTrue(r == 1, "retrait accepté : " + r + " " + tout(sortie));
                    PhotoIndex.Entry e = moteur.index().get(id[0]).orElse(null);
                    helper.assertTrue(e != null && e.removed() != null && e.removed().staff().equals(chef.uuid()),
                            "entrée marquée retirée par l'équipe : " + e);
                    helper.assertTrue(moteur.index().countBy(auteur.uuid()) == 0, "quota libéré");
                    PhotoLog.Line ligne = moteur.log().latest(200).stream().filter(l -> l.photo().equals(id[0])
                            && l.kind() == PhotoLog.Kind.STAFF_REMOVED).findFirst().orElse(null);
                    helper.assertTrue(ligne != null && ligne.author().equals(auteur.uuid())
                            && ligne.authorName().equals("ModAuteurA") && ligne.bytes() == jpeg.length,
                            "ligne STAFF_REMOVED : " + ligne);
                    helper.assertTrue(RETIREES.contains(id[0]), "les écouteurs (galeries, fils, clients) sont prévenus");
                    // L'auteur en ligne est prévenu, sans le nom du membre de l'équipe.
                    List<Component> recus = auteur.composantsRecus();
                    helper.assertTrue(recus.stream().anyMatch(c -> aplat(c).equals(CLE_AVIS)),
                            "avis à l'auteur : " + recus.stream().map(PhotoModerationGameTests::aplat).toList());
                    helper.assertTrue(recus.stream().noneMatch(c -> aplat(c).contains("ModEquipeA")),
                            "le nom du membre de l'équipe n'est pas dit à l'auteur");
                    helper.assertTrue(moteur.index().pendingNotices(auteur.uuid()) == 0, "aucun avis gardé : il est en ligne");
                    // Une seconde fois, ou une photo inconnue : refusé.
                    sortie.clear();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos retirer " + id[0]) == 0,
                            "déjà retirée");
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2),
                            "phone photos retirer " + UUID.randomUUID()) == 0, "inconnue");
                })
                .thenWaitUntil(() -> helper.assertTrue(!Files.exists(moteur.files().directory().resolve(id[0] + ".jpg")),
                        "fichier pas encore supprimé"))
                .thenExecute(() -> {
                    // Plus aucun octet à lire.
                    AtomicReference<Optional<byte[]>> lu = new AtomicReference<>();
                    PhotoStore.read(serveur, id[0], lu::set);
                    lectures.put(id[0], lu);
                })
                .thenWaitUntil(() -> helper.assertTrue(lectures.get(id[0]).get() != null, "lecture pas publiée"))
                .thenExecute(() -> helper.assertTrue(lectures.remove(id[0]).get().isEmpty(), "une retirée ne se lit plus"))
                .thenSucceed();
    }

    private static final java.util.Map<UUID, AtomicReference<Optional<byte[]>>> lectures =
            new java.util.concurrent.ConcurrentHashMap<>();

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unJoueurSansDroitEtUnFauxJoueurAuNomDeLEquipeSontRefuses(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoStockageGameTests.joueur(helper, "ModAuteurB");
        JoueurDeTest simple = PhotoStockageGameTests.joueur(helper, "ModSimpleB");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeB");
        PhotoStore.Engine moteur = moteur(helper);
        List<Component> sortie = new ArrayList<>();
        UUID[] id = new UUID[1];
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(auteur, PhotoStockageGameTests.vraieImage(11)))
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "photo pas écrite"))
                .thenExecute(() -> {
                    String retirer = "phone photos retirer " + id[0];
                    helper.assertTrue(commande(serveur, equipe(simple, sortie, 0), retirer) == 0,
                            "sans le niveau 2 : refusé");
                    helper.assertTrue(commande(serveur, equipe(simple, sortie, 1), retirer) == 0,
                            "niveau 1 : refusé");
                    // Un faux joueur (déployeur, mod) au nom d'un membre de l'équipe, avec le niveau 2.
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                            new GameProfile(chef.uuid(), "ModEquipeB"));
                    CommandSourceStack source = faux.createCommandSourceStack().withSource(new Ecoute(sortie))
                            .withPermission(4);
                    helper.assertTrue(commande(serveur, source, retirer) == 0, "un faux joueur est refusé");
                    helper.assertTrue(commande(serveur, source, "phone photos journal") == 0,
                            "le journal aussi est refusé à un faux joueur");
                    helper.assertTrue(commande(serveur, source, "phone photos de ModAuteurB") == 0, "de : refusé");
                    helper.assertTrue(commande(serveur, source, "phone photos voir " + id[0]) == 0, "voir : refusé");
                    PhotoIndex.Entry e = moteur.index().get(id[0]).orElse(null);
                    helper.assertTrue(e != null && e.live() && moteur.index().countBy(auteur.uuid()) == 1
                            && Files.exists(moteur.files().directory().resolve(id[0] + ".jpg")),
                            "la photo est intacte : " + e);
                    helper.assertTrue(!RETIREES.contains(id[0]), "aucun écouteur prévenu");
                    // Le vrai membre de l'équipe, lui, peut.
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), retirer) == 1, "l'équipe retire");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unAuteurAbsentRecoitSonAvisALaConnexion(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoStockageGameTests.joueur(helper, "ModAuteurC");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeC");
        PhotoStore.Engine moteur = moteur(helper);
        List<Component> sortie = new ArrayList<>();
        UUID[] id = new UUID[2];
        JoueurDeTest[] revenu = new JoueurDeTest[1];
        helper.startSequence()
                .thenExecute(() -> {
                    id[0] = deposer(auteur, PhotoStockageGameTests.vraieImage(12));
                    id[1] = deposer(auteur, PhotoStockageGameTests.vraieImage(13));
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "photos pas écrites"))
                .thenExecute(() -> {
                    auteur.quitter();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos retirer " + id[0]) == 1
                            && commande(serveur, equipe(chef, sortie, 2), "phone photos retirer " + id[1]) == 1,
                            "retraits : " + tout(sortie));
                    helper.assertTrue(moteur.index().pendingNotices(auteur.uuid()) == 2,
                            "avis gardés pour l'absent : " + moteur.index().pendingNotices(auteur.uuid()));
                    // Les avis gardés se relisent avec l'index.
                    File fichier = null;
                    try {
                        fichier = Files.createTempFile("photos-avis-essai", ".dat").toFile();
                        NbtIo.writeCompressed(moteur.index().save(new CompoundTag()), fichier);
                        helper.assertTrue(PhotoIndex.load(NbtIo.readCompressed(fichier))
                                .pendingNotices(auteur.uuid()) == 2, "avis relus");
                    } catch (IOException e) {
                        helper.fail("fichier de l'index : " + e.getClass().getSimpleName());
                    } finally {
                        if (fichier != null && !fichier.delete()) {
                            fichier.deleteOnExit();
                        }
                    }
                    revenu[0] = PhotoStockageGameTests.joueur(helper, "ModAuteurC");
                    List<Component> recus = revenu[0].composantsALaConnexion();
                    helper.assertTrue(recus.stream().anyMatch(c -> aplat(c).equals(
                            "message.oneforallsurvival.photo.removed_notice_many 2")),
                            "avis remis à la connexion : " + recus.stream().map(PhotoModerationGameTests::aplat).toList());
                    helper.assertTrue(moteur.index().pendingNotices(auteur.uuid()) == 0, "avis remis une seule fois");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leRetraitSeRelitApresUneEcritureDeLIndex(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoStockageGameTests.joueur(helper, "ModAuteurD");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeD");
        PhotoStore.Engine moteur = moteur(helper);
        List<Component> sortie = new ArrayList<>();
        UUID[] id = new UUID[2];
        helper.startSequence()
                .thenExecute(() -> {
                    id[0] = deposer(auteur, PhotoStockageGameTests.vraieImage(14));
                    id[1] = deposer(auteur, PhotoStockageGameTests.vraieImage(15));
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "photos pas écrites"))
                .thenExecute(() -> helper.assertTrue(commande(serveur, equipe(chef, sortie, 2),
                        "phone photos retirer " + id[0]) == 1, "retrait"))
                .thenWaitUntil(() -> helper.assertTrue(!Files.exists(moteur.files().directory().resolve(id[0] + ".jpg")),
                        "fichier pas encore supprimé"))
                .thenExecute(() -> {
                    // Écrit sur un vrai fichier, relu : l'état après relance.
                    File fichier = null;
                    PhotoIndex relu = null;
                    try {
                        fichier = Files.createTempFile("photos-retrait-essai", ".dat").toFile();
                        NbtIo.writeCompressed(moteur.index().save(new CompoundTag()), fichier);
                        relu = PhotoIndex.load(NbtIo.readCompressed(fichier));
                    } catch (IOException e) {
                        helper.fail("fichier de l'index : " + e.getClass().getSimpleName());
                    } finally {
                        if (fichier != null && !fichier.delete()) {
                            fichier.deleteOnExit();
                        }
                    }
                    PhotoIndex.Entry retiree = relu.get(id[0]).orElse(null);
                    helper.assertTrue(retiree != null && retiree.removed() != null
                            && retiree.removed().staff().equals(chef.uuid()), "entrée retirée relue : " + retiree);
                    helper.assertTrue(relu.get(id[1]).orElseThrow().live(), "l'autre reste gardée");
                    helper.assertTrue(relu.countBy(auteur.uuid()) == 1, "quota relu : " + relu.countBy(auteur.uuid()));
                    helper.assertTrue(!relu.live().contains(id[0]) && relu.live().contains(id[1]), "photos gardées relues");
                    helper.assertTrue(!moteur.files().present().contains(id[0]) && moteur.files().present().contains(id[1]),
                            "fichier retiré absent, l'autre présent");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Journal et consultation
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leJournalSeLitParLaLigneLaPlusRecenteEtResteBorne(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeE");
        PhotoStore.Engine moteur = moteur(helper);
        helper.startSequence()
                .thenExecute(() -> {
                    UUID auteur = UUID.nameUUIDFromBytes("ModJournal".getBytes());
                    // Plus de lignes que la borne : la plus ancienne tombe. Dans un même tic, aucun autre essai ne s'intercale.
                    for (int i = 0; i < PhotoLog.MAX_LINES + 10; i++) {
                        moteur.log().append(new PhotoLog.Line(i, PhotoLog.Kind.UPLOAD, UUID.randomUUID(), auteur,
                                "ModJournal", UUID.randomUUID(), 100 + i));
                    }
                    UUID recente = UUID.randomUUID();
                    moteur.log().append(new PhotoLog.Line(10_000_000L, PhotoLog.Kind.STAFF_REMOVED, recente, auteur,
                            "ModJournal", UUID.randomUUID(), 4_242));
                    helper.assertTrue(moteur.log().size() == PhotoLog.MAX_LINES, "journal borné : " + moteur.log().size());
                    List<Component> sortie = new ArrayList<>();
                    int r = commande(serveur, equipe(chef, sortie, 2), "phone photos journal 1");
                    String texte = tout(sortie);
                    helper.assertTrue(r == 1 && texte.contains(recente.toString()) && texte.contains("ModJournal")
                            && texte.contains("4242"), "la ligne la plus récente d'abord : " + r + " " + texte);
                    helper.assertTrue(texte.contains("kind.staff_removed"), "genre dit : " + texte);
                    helper.assertTrue(!texte.contains(auteur.toString()), "aucun UUID de titulaire dans la réponse");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos journal 5") == 5,
                            "cinq lignes demandées");
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos journal 101") == 0,
                            "plus de 100 : refusé à l'analyse");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void deListeLesPhotosDUnJoueurEtVoirDitSaFiche(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoStockageGameTests.joueur(helper, "ModAuteurF");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "ModEquipeF");
        PhotoStore.Engine moteur = moteur(helper);
        List<Component> sortie = new ArrayList<>();
        UUID[] id = new UUID[2];
        helper.startSequence()
                .thenExecute(() -> {
                    id[0] = deposer(auteur, PhotoStockageGameTests.vraieImage(16));
                    id[1] = deposer(auteur, PhotoStockageGameTests.vraieImage(17));
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "photos pas écrites"))
                .thenExecute(() -> {
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos retirer " + id[1]) == 1,
                            "une retirée");
                    sortie.clear();
                    int r = commande(serveur, equipe(chef, sortie, 2), "phone photos de modauteurf");
                    String texte = tout(sortie);
                    helper.assertTrue(r == 2 && texte.contains(id[0].toString()) && texte.contains(id[1].toString())
                            && texte.contains("state.kept") && texte.contains("state.removed"),
                            "les deux, gardée et retirée : " + r + " " + texte);
                    helper.assertTrue(!texte.contains(auteur.uuid().toString()), "aucun UUID de titulaire");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos de PersonneDeCeNom") == 0,
                            "aucune photo d'un inconnu");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos voir " + id[0]) == 1,
                            "fiche d'une photo");
                    String fiche = tout(sortie);
                    helper.assertTrue(fiche.contains(id[0].toString()) && fiche.contains("ModAuteurF")
                            && fiche.contains("state.kept"), "fiche : " + fiche);
                    sortie.clear();
                    helper.assertTrue(commande(serveur, equipe(chef, sortie, 2), "phone photos voir " + UUID.randomUUID())
                            == 0, "photo inconnue");
                })
                .thenSucceed();
    }
}
