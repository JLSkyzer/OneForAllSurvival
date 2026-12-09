package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le registre public de la mairie (lot M1, tâche 1) : tout le monde le lit sur le registre du serveur, seule l'équipe
 * le corrige (par une ligne de plus, rien ne s'efface), une page au-delà de la dernière est refusée.
 *
 * <p>Chaque essai tient dans un seul appel. Le registre du serveur ne perd jamais de ligne : les essais n'y ajoutent que
 * ce qu'ils annoncent, avec un motif qui leur est propre, et lisent les lignes de tête (jamais un compte). Les refus
 * se jouent sur un registre détaché ({@link TownRecord#detached()}). Maire et équipe sont rendus en fin d'essai.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RegistreMairieGameTests {

    private static final String LOT = "maire_registre";
    private static final String KEY = "command.oneforallsurvival.townhall.";
    private static final Vec3 JOUEUR = new Vec3(3.5, 0, 3.5);

    private RegistreMairieGameTests() {}

    private static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    /** Joueurs d'essai, équipe et maire : tout est rendu, même si l'essai échoue. */
    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx = suffixe();
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<GameProfile> equipe = new ArrayList<>();
        private final List<UUID> uuids = new ArrayList<>();
        private final Optional<UUID> maireAvant;

        Essai(GameTestHelper helper) {
            this.helper = helper;
            for (int x = 0; x <= 7; x++) {
                for (int z = 0; z <= 7; z++) {
                    helper.setBlock(new net.minecraft.core.BlockPos(x, -1, z), Blocks.STONE);
                }
            }
            this.maireAvant = RoleSavedData.get(serveur()).book().mayor();
        }

        MinecraftServer serveur() {
            return helper.getLevel().getServer();
        }

        RoleBook livre() {
            return RoleSavedData.get(serveur()).book();
        }

        JoueurDeTest citoyen(String court) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), court + "_" + sfx, helper.absoluteVec(JOUEUR));
            Vec3 ici = helper.absoluteVec(JOUEUR);
            j.joueur().teleportTo(ici.x, ici.y, ici.z);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            uuids.add(j.uuid());
            EconomyLedger.get(serveur()).markStartingGiven(j.uuid());
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!j.joueur().hasPermissions(2), "le joueur d'essai ne doit pas être de l'équipe");
            return j;
        }

        JoueurDeTest maire(String court) {
            JoueurDeTest j = citoyen(court);
            livre().appointMayor(j.uuid());
            return j;
        }

        JoueurDeTest equipe(String court) {
            JoueurDeTest j = citoyen(court);
            serveur().getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(), 4, false));
            equipe.add(j.joueur().getGameProfile());
            helper.assertTrue(j.joueur().hasPermissions(2), "le joueur de l'équipe doit être opérateur");
            return j;
        }

        int commande(JoueurDeTest j, String commande) {
            return serveur().getCommands().performPrefixedCommand(j.joueur().createCommandSourceStack(), commande);
        }

        TownRecord.Entry decision(TownRecord registre, String motif) {
            return registre.add(new RecordAuthor(UUID.randomUUID(), "Robin", RecordAuthor.Kind.MAYOR),
                    RecordSubject.SALES_TAX, "", "0", "5", 0L, null, "", motif, EconomyClock.now());
        }

        @Override
        public void close() {
            for (GameProfile profil : equipe) {
                serveur().getPlayerList().getOps().remove(profil);
            }
            if (maireAvant.isPresent()) {
                livre().appointMayor(maireAvant.get());
            } else {
                livre().removeMayor();
            }
            for (JoueurDeTest j : joueurs) {
                if (j.connecte()) {
                    j.quitter();
                }
            }
            for (UUID uuid : uuids) {
                livre().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            }
        }
    }

    /** Un citoyen sans aucun droit lit le registre du serveur : la ligne qui vient d'y être écrite, en clair. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutLeMondeLitLeRegistre(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest citoyen = e.citoyen("rg_c");
            TownRecord registre = TownRecord.get(e.serveur());
            TownRecord.Entry ligne = e.decision(registre, "lire " + e.sfx);
            citoyen.textesRecus();
            helper.assertTrue(e.commande(citoyen, "townhall log") >= 1, "la lecture réussit sans droit");
            List<String> textes = citoyen.textesRecus();
            String attendue = RecordText.line(ligne);
            helper.assertTrue(textes.stream().anyMatch(t -> t.contains(attendue)),
                    "la ligne attendue est lue en clair : " + attendue + " dans " + textes);
            helper.assertTrue(registre.bySeq(ligne.seq()).isPresent(), "la lecture n'efface rien");
            helper.assertTrue(e.commande(citoyen, "townhall") == 1, "le résumé de la ville est public");
            helper.assertTrue(citoyen.clesRecues().contains(KEY + "title"), "le résumé répond");
            helper.succeed();
        }
    }

    /** Maire, citoyen et faux joueur sont refusés sans rien écrire ; l'équipe et la console ajoutent une ligne. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeCorrige(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest citoyen = e.citoyen("rg_c");
            JoueurDeTest maire = e.maire("rg_m");
            JoueurDeTest equipe = e.equipe("rg_e");
            TownRecord registre = TownRecord.detached();
            TownRecord.Entry ligne = e.decision(registre, "erreur");
            long dernier = registre.lastSeq();

            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(equipe.uuid(), "[Automate]"));
            CommandSourceStack[] refuses = {citoyen.joueur().createCommandSourceStack(),
                    maire.joueur().createCommandSourceStack(), faux.createCommandSourceStack()};
            for (CommandSourceStack source : refuses) {
                helper.assertTrue(TownHallCommands.correct(source, registre, ligne.seq(), "motif valable")
                        == TownHallCommands.Result.NOT_ALLOWED, "refusé : " + source.getTextName());
            }
            helper.assertTrue(registre.lastSeq() == dernier && registre.size() == 1, "un refus n'écrit rien");
            citoyen.clesRecues();
            helper.assertTrue(e.commande(citoyen, "townhall correct " + ligne.seq() + " motif valable") == 0,
                    "le citoyen est refusé aussi par la commande");
            helper.assertTrue(citoyen.clesRecues().contains(KEY + "correct.denied"), "refus dit clairement");

            for (String mauvais : new String[] {"", "   ", "avec § dedans", "deux\nlignes", "x".repeat(500)}) {
                helper.assertTrue(TownHallCommands.correct(equipe.joueur().createCommandSourceStack(), registre,
                        ligne.seq(), mauvais) == TownHallCommands.Result.BAD_REASON, "motif refusé : " + mauvais.length());
            }
            helper.assertTrue(TownHallCommands.correct(equipe.joueur().createCommandSourceStack(), registre, 99L,
                    "motif valable") == TownHallCommands.Result.NO_SUCH_LINE, "ligne inconnue");
            helper.assertTrue(registre.lastSeq() == dernier, "les refus de l'équipe n'écrivent rien non plus");

            helper.assertTrue(TownHallCommands.correct(equipe.joueur().createCommandSourceStack(), registre,
                    ligne.seq(), "taux mal saisi") == TownHallCommands.Result.DONE, "l'équipe corrige");
            TownRecord.Entry correction = registre.latest(1).get(0);
            helper.assertTrue(correction.subject().equals(RecordSubject.CORRECTION.name())
                    && correction.corrects() == ligne.seq() && correction.reason().equals("taux mal saisi")
                    && correction.author().kind() == RecordAuthor.Kind.STAFF, "ligne de correction : " + correction);
            helper.assertTrue(registre.bySeq(ligne.seq()).isPresent(), "la ligne corrigée reste");
            helper.assertTrue(TownHallCommands.correct(e.serveur().createCommandSourceStack(), registre, ligne.seq(),
                    "console") == TownHallCommands.Result.DONE, "la console corrige comme l'équipe");
            TownRecord.Entry parConsole = registre.latest(1).get(0);
            helper.assertTrue(parConsole.author().kind() == RecordAuthor.Kind.STAFF
                    && parConsole.author().name().isEmpty() && parConsole.author().id() == null,
                    "console : équipe sans nom : " + parConsole.author());

            // Par la vraie commande, sur le registre du serveur : une ligne de plus, la corrigée reste.
            TownRecord reel = TownRecord.get(e.serveur());
            TownRecord.Entry visee = e.decision(reel, "visée " + e.sfx);
            long avant = reel.lastSeq();
            helper.assertTrue(e.commande(maire, "townhall correct " + visee.seq() + " le maire n'a pas le droit") == 0
                    && reel.lastSeq() == avant, "le maire ne corrige pas");
            helper.assertTrue(e.commande(equipe, "townhall correct " + visee.seq() + " erreur de saisie") == 1,
                    "l'équipe corrige par la commande");
            TownRecord.Entry tete = reel.latest(1).get(0);
            helper.assertTrue(tete.corrects() == visee.seq() && tete.seq() == avant + 1
                    && reel.bySeq(visee.seq()).isPresent(), "ligne de tête : " + tete);
            helper.succeed();
        }
    }

    /** Une page au-delà de la dernière est refusée avec la dernière page dite, rien n'est écrit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unePageAuDelaDeLaDerniereEstRefusee(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest citoyen = e.citoyen("rg_p");
            TownRecord registre = TownRecord.get(e.serveur());
            e.decision(registre, "page " + e.sfx);
            long dernier = registre.lastSeq();
            int pages = registre.pageCount();
            citoyen.clesRecues();
            helper.assertTrue(e.commande(citoyen, "townhall log " + (pages + 1)) == 0, "page trop loin refusée");
            helper.assertTrue(citoyen.clesRecues().contains(KEY + "log.no_page"), "le refus le dit");
            helper.assertTrue(e.commande(citoyen, "townhall log " + pages) >= 1, "la dernière page se lit");
            helper.assertTrue(e.commande(citoyen, "townhall log 0") == 0, "page 0 : refusée par la syntaxe");
            helper.assertTrue(registre.lastSeq() == dernier, "lire n'écrit rien");
            helper.succeed();
        }
    }

    /** Le registre détaché d'un essai ne touche jamais celui du serveur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unRegistreDetacheNEstPasCeluiDuServeur(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            TownRecord reel = TownRecord.get(e.serveur());
            long avant = reel.lastSeq();
            TownRecord detache = TownRecord.detached();
            e.decision(detache, "à part");
            helper.assertTrue(reel.lastSeq() == avant && detache.lastSeq() == 1L, "deux registres distincts");
            helper.succeed();
        }
    }
}
