package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le socle du lot P1 (tâche 1) : la réserve du policier (rôle ou équipe, jamais un faux joueur), le matériel qui reste sur
 * la table de craft, les commandes {@code /police} réservées à l'équipe.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PoliceSocleGameTests {

    private static final String LOT = "police_socle";
    private static final List<String> OBJETS = List.of("handcuffs", "handcuffs_key", "police_baton", "evidence_bag");

    /** Ce que l'essai a changé, rendu par {@link #ranger} (à la fin de l'essai, et après le lot s'il a échoué). */
    private static final List<Runnable> A_RENDRE = new ArrayList<>();

    private PoliceSocleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        ranger();
    }

    private static void ranger() {
        for (int i = A_RENDRE.size() - 1; i >= 0; i--) {
            A_RENDRE.get(i).run();
        }
        A_RENDRE.clear();
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        MinecraftServer serveur = helper.getLevel().getServer();
        String suffixe = Long.toString(System.nanoTime(), 36);
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(),
                nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5)),
                helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        UUID uuid = j.uuid();
        RoleSavedData.get(serveur).book().assign(uuid, role);
        A_RENDRE.add(() -> {
            if (j.connecte()) {
                j.quitter();
            }
            RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
        });
        return j;
    }

    private static void equipe(GameTestHelper helper, JoueurDeTest j) {
        MinecraftServer serveur = helper.getLevel().getServer();
        serveur.getPlayerList().getOps().add(new ServerOpListEntry(j.joueur().getGameProfile(), 2, false));
        A_RENDRE.add(() -> serveur.getPlayerList().getOps().remove(j.joueur().getGameProfile()));
    }

    private static CommandSourceStack source(JoueurDeTest j, int niveau) {
        return j.joueur().createCommandSourceStack().withPermission(niveau);
    }

    /**
     * Citoyen, ingénieur, médecin et faux joueur (au nom d'un policier, même de l'équipe) : refusés ; le policier et
     * l'équipe : admis. Le refus annonce {@code police_only} une seule fois, jamais à qui passe.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulsLePolicierEtLEquipePassentLaReserve(GameTestHelper helper) {
        try {
            JoueurDeTest policier = joueur(helper, "ps_p", RoleBook.POLICE_ROLE_ID);
            JoueurDeTest citoyen = joueur(helper, "ps_c", RoleBook.DEFAULT_ROLE_ID);
            JoueurDeTest ingenieur = joueur(helper, "ps_i", RoleBook.ENGINEER_ROLE_ID);
            JoueurDeTest medecin = joueur(helper, "ps_m", RoleBook.DOCTOR_ROLE_ID);
            JoueurDeTest membre = joueur(helper, "ps_e", RoleBook.DEFAULT_ROLE_ID);
            equipe(helper, membre);
            equipe(helper, policier);
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(policier.uuid(), "[DeployeurPolice]"));
            helper.assertTrue(RoleGate.isPolice(RoleSavedData.get(helper.getLevel().getServer()).book(), faux.getUUID()),
                    "le registre voit bien le rôle de policier sous cet identifiant");
            helper.assertTrue(!RoleGate.canDoPoliceWork(faux), "faux joueur au nom d'un policier de l'équipe : refusé");
            helper.assertTrue(!RoleGate.requirePolice(faux), "faux joueur : require refuse");

            for (JoueurDeTest refuse : List.of(citoyen, ingenieur, medecin)) {
                refuse.clesRecues();
                helper.assertTrue(!RoleGate.canDoPoliceWork(refuse.joueur()), "pas policier : " + refuse.uuid());
                helper.assertTrue(!RoleGate.requirePolice(refuse.joueur()), "require refuse");
                List<String> cles = refuse.clesRecues();
                helper.assertTrue(cles.stream().filter(RoleGate.POLICE_ONLY_KEY::equals).count() == 1,
                        "un refus, dit une fois : " + cles);
            }
            policier.clesRecues();
            helper.assertTrue(RoleGate.canDoPoliceWork(policier.joueur()), "le policier passe");
            helper.assertTrue(RoleGate.requirePolice(policier.joueur()), "require laisse passer le policier");
            helper.assertTrue(policier.clesRecues().isEmpty(), "aucun refus pour lui");
            helper.assertTrue(membre.joueur().hasPermissions(2) && RoleGate.canDoPoliceWork(membre.joueur()),
                    "l'équipe (niveau 2) contourne");
            helper.assertTrue(RoleGate.requirePolice(membre.joueur()), "require laisse passer l'équipe");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /**
     * Les quatre objets de police se fabriquent sur la table, pas à l'établi : recette au {@code RecipeManager}, absente
     * du catalogue de l'établi, objet dans le tag {@code table_only} ; la grille de chaque recette donne l'objet, et lui
     * seul.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesObjetsDuMetierRestentSurLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getRecipeManager();
        for (String nom : OBJETS) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", nom);
            Item objet = ForgeRegistries.ITEMS.getValue(id);
            helper.assertTrue(objet != null && objet != Items.AIR, "objet absent : " + id);
            helper.assertTrue(manager.byKey(id).isPresent(), "la recette doit rester sur la table : " + id);
            helper.assertTrue(BenchCatalog.current().byId(id).isEmpty(), "la recette ne doit pas être à l'établi : " + id);
            helper.assertTrue(BenchCatalog.isTableOnly(id), "objet hors du tag table_only : " + id);
        }
        var grilles = List.of(
                BandageGameTests.grille(Items.IRON_INGOT, null, Items.IRON_INGOT, Items.IRON_INGOT, Items.CHAIN,
                        Items.IRON_INGOT),
                BandageGameTests.grille(Items.IRON_NUGGET, null, null, Items.IRON_INGOT),
                BandageGameTests.grille(Items.IRON_INGOT, null, null, Items.STICK, null, null, Items.LEATHER),
                BandageGameTests.grille(Items.PAPER, Items.STRING, Items.PAPER, Items.PAPER, null, Items.PAPER,
                        Items.PAPER, Items.PAPER, Items.PAPER));
        for (int i = 0; i < OBJETS.size(); i++) {
            List<CraftingRecipe> trouvees = manager.getRecipesFor(RecipeType.CRAFTING, grilles.get(i), level);
            helper.assertTrue(trouvees.size() == 1, OBJETS.get(i) + " : une seule recette : "
                    + trouvees.stream().map(r -> r.getId().toString()).toList());
            ItemStack fait = trouvees.get(0).assemble(grilles.get(i), level.registryAccess());
            helper.assertTrue(fait.is(ForgeRegistries.ITEMS.getValue(new ResourceLocation("oneforallsurvival", OBJETS.get(i)))),
                    OBJETS.get(i) + " : résultat " + fait);
        }
        helper.assertTrue(PoliceRegistry.tabItems().size() == OBJETS.size(), "les quatre objets sont à l'onglet créatif");
        helper.succeed();
    }

    /** {@code /police release} : refusé en dessous du niveau 2 sans rien dire d'autre ; l'équipe reçoit une réponse. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void releaseParLEquipeSeulement(GameTestHelper helper) {
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            JoueurDeTest policier = joueur(helper, "ps_rp", RoleBook.POLICE_ROLE_ID);
            JoueurDeTest cible = joueur(helper, "ps_rc", RoleBook.DEFAULT_ROLE_ID);
            String commande = "police release " + cible.joueur().getGameProfile().getName();
            for (int niveau : new int[] {0, 1}) {
                policier.composantsRecus();
                helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(policier, niveau), commande) == 0,
                        "refusé au niveau " + niveau + " (même policier)");
                helper.assertTrue(policier.composantsRecus().stream()
                        .noneMatch(c -> c.toString().contains("command.oneforallsurvival.police.release")),
                        "le refus de permission ne passe pas par la commande");
            }
            policier.composantsRecus();
            serveur.getCommands().performPrefixedCommand(source(policier, 2), commande);
            List<Component> lus = policier.composantsRecus();
            helper.assertTrue(lus.stream().anyMatch(c -> c.toString().contains("command.oneforallsurvival.police.release.not_cuffed")),
                    "l'équipe reçoit la réponse de la commande : " + lus);
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /**
     * {@code /police journal} : lu par l'équipe seule ; une ligne écrite par {@link PoliceJournal#record} s'y retrouve
     * avec le vrai nom de l'auteur et de la cible, avec le filtre par joueur. Le test cherche SA ligne (le journal du monde
     * d'essai est partagé), jamais par un compte.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leJournalSeLitParLEquipeSeulement(GameTestHelper helper) {
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            JoueurDeTest auteur = joueur(helper, "ps_ja", RoleBook.POLICE_ROLE_ID);
            JoueurDeTest cible = joueur(helper, "ps_jc", RoleBook.DEFAULT_ROLE_ID);
            JoueurDeTest chef = joueur(helper, "ps_je", RoleBook.DEFAULT_ROLE_ID);
            equipe(helper, chef);
            PoliceJournal.Entry ecrite = PoliceJournal.record(auteur.joueur(), cible.joueur(), PoliceAction.CUFF, "essai");
            PoliceJournal.Entry trouvee = PoliceJournal.get(serveur).all().stream().filter(e -> e.seq() == ecrite.seq())
                    .findFirst().orElse(null);
            helper.assertTrue(trouvee != null && trouvee.author().equals(auteur.uuid())
                    && cible.uuid().equals(trouvee.target()) && trouvee.action() == PoliceAction.CUFF
                    && trouvee.authorName().equals(auteur.joueur().getGameProfile().getName())
                    && trouvee.dimension().equals("minecraft:overworld"), "la ligne écrite : " + trouvee);

            // Le joueur d'essai n'est pas au cache de profils : un sélecteur le désigne (comme /medical traces).
            String commande = "police journal @a[name=" + cible.joueur().getGameProfile().getName() + "]";
            for (int niveau : new int[] {0, 1}) {
                auteur.composantsRecus();
                helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(auteur, niveau), commande) == 0,
                        "refusé au niveau " + niveau);
                helper.assertTrue(auteur.composantsRecus().stream()
                        .noneMatch(c -> c.toString().contains("command.oneforallsurvival.police.journal")),
                        "aucune ligne du journal lue au niveau " + niveau);
            }
            chef.composantsRecus();
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(chef, 2), commande) > 0,
                    "l'équipe lit");
            List<Component> lus = chef.composantsRecus();
            String nomAuteur = auteur.joueur().getGameProfile().getName();
            helper.assertTrue(lus.stream().anyMatch(c -> c.toString().contains(nomAuteur)),
                    "l'équipe voit le vrai nom de l'auteur : " + lus);
            helper.succeed();
        } finally {
            ranger();
        }
    }
}
