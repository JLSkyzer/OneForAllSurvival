package dev.oneforallsurvival.dev;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.FineService;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.HeldGoods;
import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.BatonItem;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EscortService;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.SearchService;
import dev.oneforallsurvival.police.StunEffect;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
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
 * Le socle du lot P1 (tâche 1) : la réserve du policier (rôle ou équipe, jamais un faux joueur), le matériel qui a quitté la
 * table de craft, les commandes {@code /police} réservées à l'équipe, et une ligne au journal pour chaque geste du lot.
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
        EscortService.reset();
        RestraintService.reset();
        BatonItem.useRoll(null);
        BatonItem.forgetHits();
        SoinsGameTests.apres(level);
    }

    /**
     * Review Focus 4 : chaque {@link PoliceAction}, réussie par le service ou la commande qui la produit, laisse au journal
     * une ligne qui porte ce policier ou cette cible. Une action ajoutée sans geste ici rend l'essai rouge.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void chaqueGesteLaisseUneLigneAuJournal(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest police = MenottesGameTests.joueur(s, "ps_gp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
        JoueurDeTest cible = MenottesGameTests.joueur(s, "ps_gc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
        ServerPlayer p = police.joueur();
        ServerPlayer c = cible.joueur();
        String nom = c.getGameProfile().getName();
        try {
            // Matraque.
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 0);
            p.getInventory().setItem(p.getInventory().selected, new ItemStack(PoliceRegistry.POLICE_BATON.get()));
            BlesseGameTests.sansProtectionDEntree(c);
            c.invulnerableTime = 0;
            helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BatonItem.hit(p, c)) && StunEffect.isStunned(c),
                    "étourdi");
            BatonItem.useRoll(null);
            StunEffect.remove(c);
            // Un tir de taser.
            ItemStack taser = new ItemStack(PoliceRegistry.TASER.get());
            dev.oneforallsurvival.machine.ItemBattery.store(taser, 6000, 6000);
            dev.oneforallsurvival.police.TaserItem.fire(p, taser);
            StunEffect.remove(c);
            // Reddition.
            p.getInventory().clearContent();
            MenottesGameTests.enMain(p, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
            cible.composantsRecus();
            helper.assertTrue(RestraintService.cuff(p, c, InteractionHand.MAIN_HAND) == RestraintService.Outcome.ASKED,
                    "demandée");
            String lien = cible.composantsRecus().stream().flatMap(m -> JoueurDeTest.commandes(m).stream())
                    .filter(x -> x.startsWith("/police surrender "))
                    .findFirst().orElse("");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(cible, 0), lien) == 1,
                    "acceptée : " + lien);
            // Escorte, fouille, saisie.
            p.getInventory().clearContent();
            helper.assertTrue(EscortService.toggle(p, c) == EscortService.Outcome.STARTED
                    && EscortService.toggle(p, c) == EscortService.Outcome.STOPPED, "escorte");
            c.getInventory().setItem(10, new ItemStack(Items.STICK, 2));
            p.getInventory().setItem(20, new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()));
            helper.assertTrue(SearchService.open(p, c) == SearchService.Outcome.OPENED, "fouille");
            helper.assertTrue(SearchService.confiscate(p, c.getUUID(), 10, new ItemStack(Items.STICK, 2))
                    == SearchService.Outcome.DONE, "saisie");
            p.closeContainer();
            // Sceller puis desceller à la main.
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE));
            SoinsReservesGameTests.utiliser(p);
            p.setShiftKeyDown(true);
            SoinsReservesGameTests.utiliser(p);
            p.setShiftKeyDown(false);
            // Les cinq façons d'ouvrir des menottes que le service connaît.
            for (RestraintService.Reason raison : RestraintService.Reason.values()) {
                if (!Restraint.isCuffed(c)) {
                    MenottesGameTests.menotterUnEtourdi(p, c, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
                }
                helper.assertTrue(RestraintService.release(c, raison, raison == RestraintService.Reason.KEY ? p : null),
                        "ouvertes : " + raison);
            }
            // Le casier.
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(police, 0),
                    "police note " + nom + " vu") == 1, "note");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(police, 0),
                    "police record " + nom) == 1, "lecture");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(police, 0),
                    "police extract " + nom) == 1, "extrait");
            long numero = CriminalRecords.get(serveur).lines(c.getUUID()).get(0).seq();
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(police, 2),
                    "police erase " + nom + " " + numero) == 1, "effacement");
            // Contravention hors de sa bourse (elle reste due), puis notée payée à la main.
            p.getInventory().clearContent();
            FineService.resetCooldown(p.getUUID());
            helper.assertTrue(FineService.issue(p, c, "", "Tags", PoliceConfig.freeFineMaxAmount())
                    == FineService.Outcome.DONE, "contravention");
            InvoiceRegistry factures = InvoiceRegistry.get(serveur);
            String amende = factures.owedBy(c.getUUID()).stream()
                    .filter(i -> i.status() == InvoiceRegistry.Status.DUE).findFirst().orElseThrow().shortId();
            helper.assertTrue(FineService.settleByHand(p, amende), "notée payée");
            HeldGoods.get(serveur).takePending(c.getUUID());
            // Cellule : incarcéré, libéré, incarcéré de nouveau puis évadé ; la salle est retirée ensuite.
            Vec3 devant = p.position();
            Vec3 dedans = c.position();
            RestraintService.release(c, RestraintService.Reason.STAFF, null);
            PorteCelluleGameTests.salle(helper);
            CelluleGameTests.placer(helper, police, 0.5, 1, 2.5);
            CelluleGameTests.placer(helper, cible, 2.5, 2, 2.5);
            BlockPos porte = helper.absolutePos(CelluleGameTests.DOOR);
            for (CellService.CellRelease fin : List.of(CellService.CellRelease.POLICE,
                    CellService.CellRelease.ESCAPED)) {
                MenottesGameTests.menotterUnEtourdi(p, c, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
                helper.assertTrue(CellService.jail(p, c, porte, 5) == CellService.Outcome.DONE, "incarcéré");
                CellService.release(c, fin, fin == CellService.CellRelease.POLICE ? p : null);
            }
            BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(4, 4, 4))
                    .forEach(pos -> helper.setBlock(pos, Blocks.AIR));
            p.teleportTo(devant.x, devant.y, devant.z);
            c.teleportTo(dedans.x, dedans.y, dedans.z);
            // Le dernier : mis à terre, le serveur ouvre les menottes à son prochain tic.
            MenottesGameTests.menotterUnEtourdi(p, c, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
            DownedState.put(c, new DownedState(6000, helper.getLevel().getGameTime()));
        } catch (RuntimeException e) {
            s.ranger();
            throw e;
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!Restraint.isCuffed(c), "menottes ouvertes à terre"))
                .thenExecute(() -> {
                    try {
                        List<PoliceJournal.Entry> lignes = PoliceJournal.get(serveur).all().stream()
                                .filter(e -> police.uuid().equals(e.author()) || cible.uuid().equals(e.author())
                                        || cible.uuid().equals(e.target()))
                                .toList();
                        List<PoliceAction> sans = java.util.Arrays.stream(PoliceAction.values())
                                // « Payée » n'est le geste de personne : le trésor l'écrit au casier quand il encaisse.
                                // Les gestes du lot P3 (serrures, mandat, bande, avis) ont leurs propres essais.
                                .filter(a -> a != PoliceAction.FINE_PAID && a.ordinal() < PoliceAction.LOCKPICK.ordinal()
                                        && lignes.stream().noneMatch(e -> e.action() == a)).toList();
                        helper.assertTrue(sans.isEmpty(), "gestes sans ligne au journal : " + sans);
                    } finally {
                        DownedState.clear(c);
                        MedicalEffects.remove(c, MedicalRegistry.DOWNED.get());
                        c.setForcedPose(null);
                        s.ranger();
                    }
                })
                .thenSucceed();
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
     * Les quatre objets de police ont quitté la table pour l'établi de policier (lot P2) : plus de recette au
     * {@code RecipeManager} ni d'objet au tag {@code table_only}, et la grille d'avant ne donne plus rien.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesObjetsDuMetierOntQuitteLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getRecipeManager();
        for (String nom : OBJETS) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", nom);
            Item objet = ForgeRegistries.ITEMS.getValue(id);
            helper.assertTrue(objet != null && objet != Items.AIR, "objet absent : " + id);
            helper.assertTrue(manager.byKey(id).isEmpty(), "la recette est encore sur la table : " + id);
            helper.assertTrue(BenchCatalog.current().byId(id).isPresent(), "la recette n'est à aucun établi : " + id);
            helper.assertTrue(!BenchCatalog.isTableOnly(id), "objet encore au tag table_only : " + id);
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
            helper.assertTrue(trouvees.isEmpty(), OBJETS.get(i) + " : la table le fabrique encore : "
                    + trouvees.stream().map(r -> r.getId().toString()).toList());
        }
        // Les quatre objets du métier, le taser, le carnet et la porte de cellule (lot P2), puis la serrure, la clé, le
        // crochet, la bande et l'affiche (lot P3).
        helper.assertTrue(PoliceRegistry.tabItems().size() == OBJETS.size() + 14,
                "dix-huit objets à l'onglet créatif (lots P1 à P5) : " + PoliceRegistry.tabItems().size());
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
