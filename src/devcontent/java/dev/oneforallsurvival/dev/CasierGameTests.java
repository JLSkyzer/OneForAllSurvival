package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EscortService;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.SearchService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le casier (lot P1, tâche 9) : lu, annoté, extrait et effacé par les vraies commandes {@code /police}. Chaque ligne est
 * cherchée par son contenu, jamais par un compte du journal (plafonné et partagé).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CasierGameTests {

    private static final String LOT = "police_casier";
    private static final String CMD = "command.oneforallsurvival.police.";

    private CasierGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        EscortService.reset();
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        return MenottesGameTests.joueur(s, nom, RoleBook.POLICE_ROLE_ID, x, z);
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return MenottesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x, z);
    }

    static String pseudo(ServerPlayer p) {
        return p.getGameProfile().getName();
    }

    /** La commande telle que le joueur la tape, au niveau donné. */
    static int tape(JoueurDeTest j, int niveau, String commande) {
        return j.joueur().server.getCommands().performPrefixedCommand(
                j.joueur().createCommandSourceStack().withPermission(niveau), commande);
    }

    /** Les messages reçus, en une seule chaîne : clés de langue et textes y sont lisibles. */
    private static String lus(JoueurDeTest j) {
        return String.join("\n", j.composantsRecus().stream().map(Component::toString).toList());
    }

    private static List<CriminalRecords.Line> casier(ServerPlayer p) {
        return CriminalRecords.get(p.server).lines(p.getUUID());
    }

    private static boolean journal(MinecraftServer serveur, PoliceAction action, ServerPlayer auteur, UUID cible) {
        return PoliceJournal.get(serveur).all().stream().anyMatch(e -> e.action() == action
                && auteur.getUUID().equals(e.author()) && cible.equals(e.target()));
    }

    private static ItemStack cagoule() {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(
                new net.minecraft.resources.ResourceLocation(OneForAllSurvival.MODID, "cagoule")));
    }

    /** Citoyen refusé sans rien lire ; la lecture d'un policier est au journal ; aucun sélecteur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulsLesPoliciersLisentLeCasier(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = policier(s, "ca_lp", 1.5, 1.5);
            JoueurDeTest suspect = citoyen(s, "ca_ls", 2.5, 1.5);
            JoueurDeTest curieux = citoyen(s, "ca_lc", 3.5, 1.5);
            MinecraftServer serveur = helper.getLevel().getServer();
            UUID cible = suspect.uuid();
            helper.assertTrue(CriminalRecords.noteAbout(suspect.joueur(), PoliceAction.SEARCH, police.joueur(),
                    "ligne-lue"), "une ligne au casier");
            String lire = "police record " + pseudo(suspect.joueur());

            curieux.composantsRecus();
            curieux.clesRecues();
            helper.assertTrue(tape(curieux, 0, lire) == 0, "citoyen refusé");
            String vu = lus(curieux);
            helper.assertTrue(vu.contains(RoleGate.POLICE_ONLY_KEY) && !vu.contains("ligne-lue")
                    && !vu.contains(CMD + "record"), "le refus seul : " + vu);
            helper.assertTrue(!journal(serveur, PoliceAction.RECORD_READ, curieux.joueur(), cible),
                    "un refus n'est pas une lecture");

            police.composantsRecus();
            helper.assertTrue(tape(police, 0, lire) == 1, "le policier lit");
            vu = lus(police);
            helper.assertTrue(vu.contains(CMD + "record.header") && vu.contains("ligne-lue")
                    && vu.contains(pseudo(police.joueur())), "la ligne et son auteur : " + vu);
            helper.assertTrue(journal(serveur, PoliceAction.RECORD_READ, police.joueur(), cible),
                    "la lecture est au journal");
            helper.assertTrue(tape(police, 0, lire + " 2") == 1 && lus(police).contains(CMD + "record.none"),
                    "page vide");

            for (String selecteur : List.of("@a", "@p", "@a[limit=1]")) {
                police.composantsRecus();
                helper.assertTrue(tape(police, 0, "police record " + selecteur) == 0
                        && !lus(police).contains("ligne-lue"), "aucun sélecteur : " + selecteur);
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La note entre avec son auteur, nettoyée ; trop longue ou d'un citoyen, rien n'entre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneNoteEntreAvecSonAuteur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = policier(s, "ca_np", 1.5, 1.5);
            JoueurDeTest suspect = citoyen(s, "ca_ns", 2.5, 1.5);
            JoueurDeTest curieux = citoyen(s, "ca_nc", 3.5, 1.5);
            String note = "police note " + pseudo(suspect.joueur()) + " ";

            helper.assertTrue(tape(curieux, 0, note + "calomnie") == 0, "citoyen refusé");
            helper.assertTrue(tape(police, 0, note + "x".repeat(201)) == 0
                    && lus(police).contains(CMD + "note.bad"), "plus de 200 caractères : refusée, jamais coupée");
            helper.assertTrue(tape(police, 0, note + "§§ ") == 0, "vide après nettoyage");
            helper.assertTrue(casier(suspect.joueur()).isEmpty(), "rien n'est entré");

            helper.assertTrue(tape(police, 0, note + "§cvu près de la banque") == 1, "notée");
            List<CriminalRecords.Line> lignes = casier(suspect.joueur());
            helper.assertTrue(lignes.size() == 1 && lignes.get(0).action() == PoliceAction.RECORD_NOTE
                    && lignes.get(0).text().equals("cvu près de la banque")
                    && lignes.get(0).author().equals(police.uuid())
                    && lignes.get(0).authorName().equals(pseudo(police.joueur())), "la ligne : " + lignes);
            helper.assertTrue(journal(helper.getLevel().getServer(), PoliceAction.RECORD_NOTE, police.joueur(),
                    suspect.uuid()), "au journal");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un livre écrit valide, les lignes les plus récentes d'abord, jamais plus de 14 lignes de texte écrit par page. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lExtraitEstUnLivreLisible(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = policier(s, "ca_ep", 1.5, 1.5);
            JoueurDeTest suspect = citoyen(s, "ca_es", 2.5, 1.5);
            JoueurDeTest curieux = citoyen(s, "ca_ec", 3.5, 1.5);
            String nom = pseudo(suspect.joueur());
            CriminalRecords.noteAbout(suspect.joueur(), PoliceAction.CONFISCATE, police.joueur(),
                    "Confiscation : 3 × minecraft:iron_ingot — sac 2026-0001");
            for (int i = 0; i < 12; i++) {
                CriminalRecords.noteAbout(suspect.joueur(), PoliceAction.SEARCH, police.joueur(), "ligne-" + i + " fin");
            }
            tape(police, 0, "police note " + nom + " " + "mot ".repeat(49) + "bout");
            police.joueur().getInventory().clearContent();

            helper.assertTrue(tape(curieux, 0, "police extract " + nom) == 0
                    && curieux.joueur().getInventory().countItem(Items.WRITTEN_BOOK) == 0, "citoyen refusé");
            helper.assertTrue(tape(police, 0, "police extract " + nom) == 1, "extrait remis");
            ItemStack livre = police.joueur().getInventory().items.stream().filter(p -> p.is(Items.WRITTEN_BOOK))
                    .findFirst().orElse(ItemStack.EMPTY);
            CompoundTag tag = livre.getTag();
            helper.assertTrue(tag != null && WrittenBookItem.makeSureTagIsValid(tag), "livre valide : " + tag);
            helper.assertTrue(tag.getString("author").equals("Police")
                    && livre.getHoverName().getString().equals("Extrait de casier : " + nom), "titre et auteur : " + tag);

            StringBuilder tout = new StringBuilder();
            var pages = tag.getList("pages", Tag.TAG_STRING);
            helper.assertTrue(pages.size() > 1 && pages.size() <= 50, "pages : " + pages.size());
            for (int i = 0; i < pages.size(); i++) {
                Component page = Component.Serializer.fromJson(pages.getString(i));
                long lignes = page.getString().chars().filter(c -> c == '\n').count() + 1;
                helper.assertTrue(lignes <= 14, "page " + i + " : " + lignes + " lignes");
                tout.append(page.getString()).append('\n');
                helper.assertTrue(!pages.getString(i).contains("minecraft:iron_ingot"), "le nom, pas l'identifiant");
            }
            String texte = tout.toString();
            helper.assertTrue(texte.startsWith("Extrait de casier\n"), "page 1 : " + texte);
            helper.assertTrue(texte.indexOf("Note : mot") > 0 && texte.indexOf("Note : mot") < texte.indexOf("ligne-11")
                    && texte.indexOf("ligne-11") < texte.indexOf("ligne-0 ")
                    && texte.indexOf("ligne-0 ") < texte.indexOf("Confiscation"), "plus récentes d'abord : " + texte);
            helper.assertTrue(String.join("", pages.stream().map(Tag::getAsString).toList())
                    .contains("item.minecraft.iron_ingot"), "nom traduit chez le lecteur");
            helper.assertTrue(texte.contains("par " + pseudo(police.joueur()).substring(0, 5)), "auteurs");
            helper.assertTrue(journal(helper.getLevel().getServer(), PoliceAction.RECORD_EXTRACT, police.joueur(),
                    suspect.uuid()), "au journal");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Seule l'équipe efface ; le geste est au journal. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeEfface(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest chef = null;
        try {
            JoueurDeTest police = policier(s, "ca_xp", 1.5, 1.5);
            JoueurDeTest suspect = citoyen(s, "ca_xs", 2.5, 1.5);
            chef = citoyen(s, "ca_xe", 3.5, 1.5);
            serveur.getPlayerList().getOps().add(new ServerOpListEntry(chef.joueur().getGameProfile(), 2, false));
            String nom = pseudo(suspect.joueur());
            tape(police, 0, "police note " + nom + " a-effacer");
            tape(police, 0, "police note " + nom + " a-garder");
            long numero = casier(suspect.joueur()).get(0).seq();

            helper.assertTrue(tape(police, 0, "police erase " + nom + " " + numero) == 0
                    && casier(suspect.joueur()).size() == 2, "un policier n'efface pas");
            chef.composantsRecus();
            helper.assertTrue(tape(chef, 2, "police erase " + nom + " 999999999") == 0
                    && lus(chef).contains(CMD + "erase.none"), "numéro inconnu");
            helper.assertTrue(tape(chef, 2, "police erase " + nom + " " + numero) == 1, "l'équipe efface");
            helper.assertTrue(casier(suspect.joueur()).size() == 1
                    && casier(suspect.joueur()).get(0).text().equals("a-garder"), "la bonne ligne");
            helper.assertTrue(journal(serveur, PoliceAction.RECORD_ERASE, chef.joueur(), suspect.uuid()), "au journal");
        } finally {
            if (chef != null) {
                serveur.getPlayerList().getOps().remove(chef.joueur().getGameProfile());
            }
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Sous cagoule : rien au casier de la personne visée. Un policier cagoulé n'est pas nommé au casier qu'il remplit (le
     * journal de l'équipe garde son vrai nom). Une note au pseudo entre même s'il est masqué : la refuser le dirait.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMasqueNEntrePasAuCasier(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = policier(s, "ca_mp", 1.5, 1.5);
            JoueurDeTest suspect = citoyen(s, "ca_ms", 2.5, 1.5);
            MinecraftServer serveur = helper.getLevel().getServer();
            suspect.joueur().setItemSlot(EquipmentSlot.HEAD, cagoule());
            helper.assertTrue(NameVisibility.hidesName(suspect.joueur()), "masqué");
            helper.assertTrue(!CriminalRecords.noteAbout(suspect.joueur(), PoliceAction.SEARCH, police.joueur(), "rien"),
                    "refusé");
            helper.assertTrue(casier(suspect.joueur()).isEmpty(), "rien au casier");

            MenottesGameTests.menotterUnEtourdi(police.joueur(), suspect.joueur(),
                    new ItemStack(dev.oneforallsurvival.police.PoliceRegistry.HANDCUFFS.get()));
            helper.assertTrue(SearchService.open(police.joueur(), suspect.joueur()) == SearchService.Outcome.OPENED,
                    "fouillé");
            police.joueur().closeContainer();
            helper.assertTrue(casier(suspect.joueur()).isEmpty(), "ni les menottes ni la fouille");
            helper.assertTrue(journal(serveur, PoliceAction.SEARCH, police.joueur(), suspect.uuid()),
                    "le journal garde le vrai joueur");

            suspect.joueur().setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            police.joueur().setItemSlot(EquipmentSlot.HEAD, cagoule());
            helper.assertTrue(CriminalRecords.noteAbout(suspect.joueur(), PoliceAction.SEARCH, police.joueur(), "anonyme"),
                    "visage découvert");
            CriminalRecords.Line ligne = casier(suspect.joueur()).get(0);
            helper.assertTrue(ligne.authorName().isEmpty() && !ligne.author().equals(police.uuid()),
                    "l'auteur masqué n'est pas nommé : " + ligne.authorName());
            police.composantsRecus();
            helper.assertTrue(tape(police, 0, "police record " + pseudo(suspect.joueur())) == 1, "lu");
            helper.assertTrue(lus(police).contains(NameVisibility.MASKED_KEY), "« Inconnu masqué » à la lecture");

            suspect.joueur().setItemSlot(EquipmentSlot.HEAD, cagoule());
            helper.assertTrue(tape(police, 0, "police note " + pseudo(suspect.joueur()) + " nommé par son pseudo") == 1
                    && casier(suspect.joueur()).size() == 2, "la note au pseudo entre");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Parti, le joueur se désigne encore par son pseudo, quelle que soit la casse ; un inconnu est dit inconnu. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesNomsDesAbsentsSeLisent(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = policier(s, "ca_ap", 1.5, 1.5);
            JoueurDeTest parti = citoyen(s, "ca_as", 2.5, 1.5);
            String nom = pseudo(parti.joueur());
            CriminalRecords.noteAbout(parti.joueur(), PoliceAction.SEARCH, police.joueur(), "avant-depart");
            parti.quitter();
            helper.assertTrue(helper.getLevel().getServer().getPlayerList().getPlayerByName(nom) == null, "parti");

            for (String ecrit : List.of(nom, nom.toUpperCase(java.util.Locale.ROOT))) {
                police.composantsRecus();
                helper.assertTrue(tape(police, 0, "police record " + ecrit) == 1, "lu : " + ecrit);
                String vu = lus(police);
                helper.assertTrue(vu.contains(nom) && vu.contains("avant-depart"), "son casier : " + vu);
            }
            helper.assertTrue(tape(police, 0, "police note " + nom + " en son absence") == 1, "noté absent");
            CriminalRecords relu = CriminalRecords.load(
                    CriminalRecords.get(helper.getLevel().getServer()).save(new CompoundTag()));
            helper.assertTrue(relu.find(nom).isPresent(), "le nom survit à la relecture");
            police.composantsRecus();
            helper.assertTrue(tape(police, 0, "police record personne_ici") == 0
                    && lus(police).contains(CMD + "unknown"), "inconnu");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
