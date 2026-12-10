package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.EscortService;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.SearchMenu;
import dev.oneforallsurvival.police.SearchService;
import dev.oneforallsurvival.police.SearchService.Outcome;
import dev.oneforallsurvival.role.RoleBook;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La fouille et la confiscation (lot P1, tâche 8), côté serveur : le geste, les clics et le bouton passent par les vrais
 * paquets du client. La preuve centrale est le total des objets, compté avant et après.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FouilleGameTests {

    private static final String LOT = "police_fouille";
    private static final String LOT_SAC = "police_fouille_sac";

    private FouilleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        EscortService.reset();
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_SAC)
    public static void apresSac(ServerLevel level) {
        apres(level);
    }

    /** Un policier et un menotté, côte à côte. */
    private record Paire(JoueurDeTest police, JoueurDeTest cible) {
        ServerPlayer p() {
            return police.joueur();
        }

        ServerPlayer c() {
            return cible.joueur();
        }
    }

    private static Paire paire(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest police = MenottesGameTests.joueur(s, nom + "p", RoleBook.POLICE_ROLE_ID, x, z);
        JoueurDeTest cible = MenottesGameTests.joueur(s, nom + "c", RoleBook.DEFAULT_ROLE_ID, x + 1, z);
        MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                new ItemStack(PoliceRegistry.HANDCUFFS.get()));
        helper.assertTrue(police.joueur().getMainHandItem().isEmpty(), "départ : " + nom + " main vide");
        police.joueur().getInventory().clearContent();
        cible.joueur().getInventory().clearContent();
        police.clesRecues();
        cible.clesRecues();
        return new Paire(police, cible);
    }

    private static ItemStack objet(String id, int n) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(OneForAllSurvival.MODID, id)), n);
    }

    private static ItemStack sacs(int n) {
        return new ItemStack(PoliceRegistry.EVIDENCE_BAG.get(), n);
    }

    private static ItemStack fer(int n) {
        return new ItemStack(Items.IRON_INGOT, n);
    }

    private static void cliquer(JoueurDeTest police, ServerPlayer cible, boolean accroupi) {
        police.envoyerVanille(
                ServerboundInteractPacket.createInteractionPacket(cible, accroupi, InteractionHand.MAIN_HAND),
                ServerboundInteractPacket::new);
        police.joueur().setShiftKeyDown(false);
    }

    private static SearchMenu ouvrir(GameTestHelper helper, Paire paire) {
        helper.assertTrue(SearchService.open(paire.p(), paire.c()) == Outcome.OPENED
                && paire.p().containerMenu instanceof SearchMenu, "la fouille s'ouvre");
        return (SearchMenu) paire.p().containerMenu;
    }

    /** Le bouton de menu du client : confisquer la case. */
    private static Outcome confisquer(JoueurDeTest police, int caseFouillee) {
        SearchMenu menu = (SearchMenu) police.joueur().containerMenu;
        police.envoyerVanille(new ServerboundContainerButtonClickPacket(menu.containerId, caseFouillee),
                ServerboundContainerButtonClickPacket::new);
        return menu.status();
    }

    /** Tous les objets d'un joueur, case par case, tels qu'ils sont. */
    private static List<String> inventaire(ServerPlayer p) {
        Inventory inventaire = p.getInventory();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < inventaire.getContainerSize(); i++) {
            ItemStack pile = inventaire.getItem(i);
            out.add(pile.isEmpty() ? "" : pile.save(new net.minecraft.nbt.CompoundTag()).toString());
        }
        return out;
    }

    /** Le fer d'un joueur, sacs scellés compris. */
    private static int ferDe(ServerPlayer p) {
        int total = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack pile = p.getInventory().getItem(i);
            total += pile.is(Items.IRON_INGOT) ? pile.getCount()
                    : EvidenceBag.isSealed(pile) && EvidenceBag.contentName(pile).getString()
                            .equals(fer(1).getHoverName().getString()) ? EvidenceBag.contentCount(pile) : 0;
        }
        return total;
    }

    private static ItemStack scelle(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (EvidenceBag.isSealed(p.getInventory().getItem(i))) {
                return p.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean casier(GameTestHelper helper, ServerPlayer cible, PoliceAction action, String texte) {
        return MenottesGameTests.casier(helper, cible, action).stream().anyMatch(l -> l.text().contains(texte));
    }

    private static int auSol(GameTestHelper helper, ServerPlayer p) {
        AABB autour = p.getBoundingBox().inflate(3);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, autour).size();
    }

    // --- Le geste --------------------------------------------------------------------------------------------------

    /** Accroupi, main vide, sur un menotté : la fouille, ni échange ni escorte ; une ligne par ouverture. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFouilleSOuvreAccroupiMainVide(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_a", 1.5, 1.5);
            JoueurDeTest citoyen = MenottesGameTests.joueur(s, "fo_cit", RoleBook.DEFAULT_ROLE_ID, 2.5, 2.5);
            JoueurDeTest libre = MenottesGameTests.joueur(s, "fo_libre", RoleBook.DEFAULT_ROLE_ID, 1.5, 2.5);

            cliquer(citoyen, a.c(), true);
            helper.assertTrue(!(citoyen.joueur().containerMenu instanceof SearchMenu), "un citoyen ne fouille pas");
            helper.assertTrue(SearchService.open(citoyen.joueur(), a.c()) == Outcome.NOT_ALLOWED, "ni par le service");
            helper.assertTrue(SearchService.open(a.p(), libre.joueur()) == Outcome.NOT_CUFFED, "pas menotté");
            cliquer(a.police(), libre.joueur(), true);
            helper.assertTrue(!(a.p().containerMenu instanceof SearchMenu), "rien sur un joueur libre");
            // Le clic sur le joueur libre a proposé un échange : on l'oublie.
            a.police().clesRecues();
            a.cible().clesRecues();

            cliquer(a.police(), a.c(), true);
            helper.assertTrue(a.p().containerMenu instanceof SearchMenu, "la fouille s'ouvre");
            cliquer(a.police(), a.c(), true);
            helper.assertTrue(MenottesGameTests.lignes(helper, PoliceAction.SEARCH, a.c()).size() == 1,
                    "une ligne au journal par ouverture");
            helper.assertTrue(MenottesGameTests.casier(helper, a.c(), PoliceAction.SEARCH).size() == 1
                    && casier(helper, a.c(), PoliceAction.SEARCH, "Fouille"), "une ligne au casier");
            helper.assertTrue(EscortService.escortOf(a.p().getUUID()).isEmpty(), "pas d'escorte");
            List<String> recu = a.cible().clesRecues();
            helper.assertTrue(recu.contains("message.oneforallsurvival.police.search.you")
                    && recu.stream().noneMatch(c -> c.contains("trade")), "avertie, aucun échange proposé : " + recu);

            a.p().closeContainer();
            Vec3 loin = helper.absoluteVec(new Vec3(1.5, 1, 6.5));
            a.p().teleportTo(loin.x, loin.y, loin.z);
            helper.assertTrue(SearchService.open(a.p(), a.c()) == Outcome.TOO_FAR, "à plus de 4 blocs");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Aucun clic ne déplace rien, en survie comme en créatif : ni chez le fouillé, ni chez le policier, ni au curseur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFouilleNeDonneRienATenir(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_n", 2.5, 2.5);
            a.c().getInventory().setItem(0, fer(12));
            a.c().getInventory().setItem(9, new ItemStack(Items.DIAMOND_SWORD));
            a.c().getInventory().setItem(39, new ItemStack(Items.IRON_HELMET));
            a.c().getInventory().setItem(40, objet("gold_coin", 3));
            a.p().getInventory().setItem(1, new ItemStack(Items.APPLE, 5));
            a.p().getInventory().setItem(10, sacs(2));
            for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
                a.p().setGameMode(mode);
                SearchMenu menu = ouvrir(helper, a);
                helper.assertTrue(menu.getSlot(0).getItem().getCount() == 12
                        && menu.getSlot(39).getItem().is(Items.IRON_HELMET), mode + " : la copie montre la cible");
                List<String> avantCible = inventaire(a.c());
                List<String> avantPolice = inventaire(a.p());
                for (int emplacement : List.of(0, 9, 39, 40, 41 + 27 + 1, 41 + 1, -999)) {
                    for (ClickType type : ClickType.values()) {
                        if (emplacement == -999 && type == ClickType.SWAP) {
                            continue; // aucun client n'envoie une touche numérique hors de l'écran
                        }
                        for (int bouton : List.of(0, 1, 2, 5, 40)) {
                            a.police().envoyerVanille(new ServerboundContainerClickPacket(menu.containerId,
                                    menu.getStateId(), emplacement, bouton, type, ItemStack.EMPTY,
                                    new Int2ObjectOpenHashMap<>()), ServerboundContainerClickPacket::new);
                        }
                    }
                }
                helper.assertTrue(menu.quickMoveStack(a.p(), 0).isEmpty(), "maj-clic : rien");
                helper.assertTrue(inventaire(a.c()).equals(avantCible), mode + " : la cible n'a rien perdu");
                helper.assertTrue(inventaire(a.p()).equals(avantPolice) && menu.getCarried().isEmpty(),
                        mode + " : le policier n'a rien gagné");
                helper.assertTrue(auSol(helper, a.p()) == 0, mode + " : rien au sol");
                menu.broadcastChanges();
                helper.assertTrue(a.p().containerMenu == menu && menu.getSlot(40).getItem().getCount() == 3,
                        "toujours ouvert, les pièces montrées sans être touchées");
                a.p().closeContainer();
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Confisquer ------------------------------------------------------------------------------------------------

    /**
     * La pile entre dans un sac scellé chez le policier ; casier et journal. Sous cagoule, rien au casier, la cagoule
     * confisquée comprise ; les gestes suivants s'inscrivent.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void confisquerMetLObjetDansUnSacScelle(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_c", 2.5, 2.5);
            a.c().getInventory().setItem(12, fer(3));
            a.p().getInventory().setItem(20, sacs(1));
            ouvrir(helper, a);
            helper.assertTrue(confisquer(a.police(), 12) == Outcome.DONE, "confisqué");
            helper.assertTrue(a.c().getInventory().getItem(12).isEmpty() && ferDe(a.c()) == 0, "la pile est partie");
            ItemStack sac = a.p().getInventory().getItem(20);
            String affaire = EvidenceBag.caseNumber(sac);
            helper.assertTrue(EvidenceBag.isSealed(sac) && EvidenceBag.contentCount(sac) == 3
                    && affaire.matches("\\d{4}-\\d{4,}"), "sac scellé à la place du vide : " + sac.getTag());
            helper.assertTrue(EvidenceBag.custody(sac).get(0).holder().equals(a.p().getUUID()), "scelleur");
            helper.assertTrue(casier(helper, a.c(), PoliceAction.CONFISCATE,
                    "Confiscation : 3 × minecraft:iron_ingot — sac " + affaire), "ligne au casier");
            helper.assertTrue(MenottesGameTests.lignes(helper, PoliceAction.CONFISCATE, a.c()).size() == 1,
                    "ligne au journal");
            helper.assertTrue(a.p().containerMenu instanceof SearchMenu menu && menu.getSlot(12).getItem().isEmpty(),
                    "la copie est relue");
            ItemStack rendu = EvidenceBag.unseal(sac.copy(), a.p(), 0L);
            helper.assertTrue(ItemStack.matches(rendu, fer(3)), "le contenu tel quel : " + rendu);

            Paire m = paire(helper, s, "fo_m", 2.5, 4.5);
            m.c().getInventory().setItem(39, objet("cagoule", 1));
            m.c().getInventory().setItem(2, fer(4));
            m.p().getInventory().setItem(0, ItemStack.EMPTY);
            m.p().getInventory().setItem(9, sacs(2));
            ouvrir(helper, m);
            helper.assertTrue(MenottesGameTests.casier(helper, m.c(), PoliceAction.SEARCH).isEmpty(),
                    "masqué : la fouille n'entre pas au casier");
            helper.assertTrue(confisquer(m.police(), 39) == Outcome.DONE, "cagoule confisquée");
            helper.assertTrue(MenottesGameTests.casier(helper, m.c(), PoliceAction.CONFISCATE).isEmpty(),
                    "ni sa confiscation");
            helper.assertTrue(MenottesGameTests.lignes(helper, PoliceAction.CONFISCATE, m.c()).size() == 1,
                    "le journal garde le vrai joueur");
            helper.assertTrue(confisquer(m.police(), 2) == Outcome.DONE
                    && MenottesGameTests.casier(helper, m.c(), PoliceAction.CONFISCATE).size() == 1,
                    "visage découvert : au casier");
            helper.assertTrue(ferDe(m.p()) == 4 && ferDe(m.c()) == 0, "les deux sacs d'une pile ont servi");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * La cible a déplacé, remplacé ou entamé l'objet : refus, rien de créé. Ce qu'elle cache au curseur ou dans sa grille
     * de fabrication revient dans ses cases.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void confisquerUnObjetQuiABougeNeDupliquePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_b", 2.5, 2.5);
            Inventory cible = a.c().getInventory();
            cible.setItem(12, fer(8));
            a.p().getInventory().setItem(0, ItemStack.EMPTY);
            a.p().getInventory().setItem(20, sacs(1));
            SearchMenu menu = ouvrir(helper, a);

            // Déplacé.
            cible.setItem(13, cible.getItem(12).copy());
            cible.setItem(12, ItemStack.EMPTY);
            helper.assertTrue(SearchService.confiscate(a.p(), a.c().getUUID(), 12, fer(8)) == Outcome.CHANGED,
                    "case vidée");
            // Remplacé : une autre pile est venue dans la case montrée.
            cible.setItem(12, new ItemStack(Items.DIAMOND, 2));
            helper.assertTrue(confisquer(a.police(), 12) == Outcome.CHANGED, "autre objet");
            helper.assertTrue(cible.getItem(12).getCount() == 2, "le remplaçant reste");
            // La copie vient d'être relue : un clic parti avant que le client la voie est refusé.
            helper.assertTrue(confisquer(a.police(), 12) == Outcome.CHANGED, "case qui vient de changer");
            // Entamé.
            cible.getItem(13).shrink(1);
            helper.assertTrue(SearchService.confiscate(a.p(), a.c().getUUID(), 13, fer(8)) == Outcome.CHANGED,
                    "nombre différent");
            helper.assertTrue(ferDe(a.c()) == 7 && ferDe(a.p()) == 0
                    && a.p().getInventory().getItem(20).is(PoliceRegistry.EVIDENCE_BAG.get())
                    && !EvidenceBag.isSealed(a.p().getInventory().getItem(20)), "rien de pris ni de créé");

            // Au curseur et dans la grille de fabrication : l'inventaire du fouillé les reprend.
            a.c().inventoryMenu.setCarried(cible.getItem(13).copy());
            cible.setItem(13, ItemStack.EMPTY);
            a.c().inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.EMERALD, 4));
            menu.broadcastChanges();
            helper.assertTrue(a.c().inventoryMenu.getCarried().isEmpty()
                    && a.c().inventoryMenu.getCraftSlots().isEmpty(), "ses mains sont vidées");
            helper.assertTrue(ferDe(a.c()) == 7 && cible.countItem(Items.EMERALD) == 4, "dans ses cases");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Inventaire plein : rien ne bouge ; un sac seul dans sa case y laisse le sac scellé ; sans sac, rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void policierPleinRienNeBouge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_p", 2.5, 2.5);
            a.c().getInventory().setItem(5, fer(6));
            ouvrir(helper, a);
            helper.assertTrue(confisquer(a.police(), 5) == Outcome.NO_BAG, "sans sac vide");
            Inventory police = a.p().getInventory();
            for (int i = 0; i < police.items.size(); i++) {
                police.items.set(i, new ItemStack(Items.DIRT, 64));
            }
            police.offhand.set(0, sacs(2));
            List<String> avant = inventaire(a.p());
            helper.assertTrue(confisquer(a.police(), 5) == Outcome.FULL, "plein");
            helper.assertTrue(ferDe(a.c()) == 6 && inventaire(a.p()).equals(avant) && auSol(helper, a.p()) == 0,
                    "rien ne bouge");
            police.offhand.set(0, sacs(1));
            helper.assertTrue(confisquer(a.police(), 5) == Outcome.DONE, "le sac seul cède sa place");
            helper.assertTrue(EvidenceBag.isSealed(police.offhand.get(0)) && ferDe(a.c()) == 0 && ferDe(a.p()) == 6,
                    "scellé en seconde main");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ni pièce ni bourse pleine, ni sac de preuves, ne passent dans un sac. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void largentNeVaPasAuSac(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_arg", 2.5, 2.5);
            ItemStack bourse = objet("purse", 1);
            dev.oneforallsurvival.economy.Purse.add(bourse, dev.oneforallsurvival.economy.Coin.GOLD, 4);
            a.c().getInventory().setItem(3, objet("gold_coin", 7));
            a.c().getInventory().setItem(4, bourse);
            a.c().getInventory().setItem(5, sacs(1));
            a.p().getInventory().setItem(20, sacs(3));
            ouvrir(helper, a);
            List<String> avantCible = inventaire(a.c());
            List<String> avantPolice = inventaire(a.p());
            helper.assertTrue(confisquer(a.police(), 3) == Outcome.MONEY, "pièces");
            helper.assertTrue(confisquer(a.police(), 4) == Outcome.MONEY, "bourse pleine");
            helper.assertTrue(confisquer(a.police(), 5) == Outcome.BAG, "sac de preuves");
            helper.assertTrue(inventaire(a.c()).equals(avantCible) && inventaire(a.p()).equals(avantPolice),
                    "rien ne bouge");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La cible libérée, ou partie : plus de confiscation, l'écran se ferme. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCibleQuiPartFermeLaFouille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_g", 1.5, 1.5);
            Paire b = paire(helper, s, "fo_h", 1.5, 3.5);
            for (Paire paire : List.of(a, b)) {
                paire.c().getInventory().setItem(7, fer(2));
                paire.p().getInventory().setItem(20, sacs(1));
                ouvrir(helper, paire);
            }
            SearchMenu menuA = (SearchMenu) a.p().containerMenu;
            RestraintService.release(b.c(), RestraintService.Reason.STAFF, null);
            helper.assertTrue(!b.p().containerMenu.stillValid(b.p()), "libérée : l'écran n'est plus valable");
            helper.assertTrue(SearchService.confiscate(b.p(), b.c().getUUID(), 7, fer(2)) == Outcome.NOT_CUFFED,
                    "libérée");
            a.cible().quitter();
            helper.assertTrue(!menuA.stillValid(a.p()), "partie : l'écran n'est plus valable");
            helper.assertTrue(SearchService.confiscate(a.p(), a.c().getUUID(), 7, fer(2)) == Outcome.GONE, "partie");
            helper.assertTrue(ferDe(a.p()) == 0 && ferDe(b.p()) == 0, "rien de pris");
            helper.startSequence()
                    .thenWaitUntil(() -> helper.assertTrue(a.p().containerMenu == a.p().inventoryMenu
                            && b.p().containerMenu == b.p().inventoryMenu, "écrans fermés par le serveur"))
                    .thenExecute(s::ranger)
                    .thenSucceed();
        } catch (RuntimeException e) {
            s.ranger();
            throw e;
        }
    }

    /**
     * Un sac déjà scellé porté par la cible se saisit tel quel : aucun sac vide consommé, la chaîne de garde gagne le
     * policier, une ligne au casier ; inventaire plein, rien ne bouge.
     */
    @GameTest(template = "test/plancher", batch = LOT_SAC)
    public static void unSacScelleSeSaisitTelQuel(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_s", 2.5, 2.5);
            JoueurDeTest scelleur = MenottesGameTests.joueur(s, "fo_ss", RoleBook.POLICE_ROLE_ID, 4.5, 2.5);
            ItemStack sac = EvidenceBag.seal(sacs(1), fer(3), scelleur.joueur(), "2026-9001", 1L);
            helper.assertTrue(EvidenceBag.isSealed(sac), "départ : scellé");
            a.c().getInventory().setItem(12, sac);
            a.c().getInventory().tick();
            helper.assertTrue(EvidenceBag.custody(sac).size() == 2, "départ : chez la cible");
            ouvrir(helper, a);

            Inventory police = a.p().getInventory();
            for (int i = 0; i < police.items.size(); i++) {
                police.items.set(i, new ItemStack(Items.DIRT, 64));
            }
            helper.assertTrue(confisquer(a.police(), 12) == Outcome.FULL && a.c().getInventory().getItem(12) == sac,
                    "plein : rien ne bouge");
            police.items.set(20, ItemStack.EMPTY);
            police.offhand.set(0, sacs(2));
            Outcome sortie = confisquer(a.police(), 12);
            helper.assertTrue(sortie == Outcome.DONE, "saisi : " + sortie);
            ItemStack saisi = police.items.get(20);
            helper.assertTrue(a.c().getInventory().getItem(12).isEmpty() && EvidenceBag.isSealed(saisi)
                    && EvidenceBag.caseNumber(saisi).equals("2026-9001") && EvidenceBag.contentCount(saisi) == 3,
                    "le même sac, toujours scellé : " + saisi);
            helper.assertTrue(police.offhand.get(0).getCount() == 2, "aucun sac vide consommé");
            List<EvidenceBag.Custody> chaine = EvidenceBag.custody(saisi);
            helper.assertTrue(chaine.size() == 3 && chaine.get(0).holder().equals(scelleur.uuid())
                    && chaine.get(1).holder().equals(a.c().getUUID())
                    && chaine.get(2).holder().equals(a.p().getUUID()), "chaîne de garde : " + chaine.size());
            helper.assertTrue(casier(helper, a.c(), PoliceAction.CONFISCATE,
                    "Saisie du sac scellé 2026-9001 : 3 × minecraft:iron_ingot"), "ligne au casier");
            a.police().composantsRecus();
            CasierGameTests.tape(a.police(), 0, "police record " + CasierGameTests.pseudo(a.c()));
            String vu = a.police().composantsRecus().toString();
            helper.assertTrue(vu.contains("item.minecraft.iron_ingot") && !vu.contains("minecraft:iron_ingot"),
                    "à la lecture, le nom traduit : " + vu);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Deux policiers voient le même objet : un seul le confisque. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void deuxPoliciersSurLaMemeCible(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "fo_d", 2.5, 2.5);
            JoueurDeTest second = MenottesGameTests.joueur(s, "fo_d2", RoleBook.POLICE_ROLE_ID, 4.5, 2.5);
            a.c().getInventory().setItem(8, fer(5));
            a.p().getInventory().setItem(20, sacs(1));
            second.joueur().getInventory().setItem(20, sacs(1));
            ouvrir(helper, a);
            helper.assertTrue(SearchService.open(second.joueur(), a.c()) == Outcome.OPENED, "le second aussi");
            helper.assertTrue(confisquer(a.police(), 8) == Outcome.DONE, "le premier");
            helper.assertTrue(confisquer(second, 8) == Outcome.CHANGED, "le second arrive trop tard");
            helper.assertTrue(ferDe(a.c()) + ferDe(a.p()) + ferDe(second.joueur()) == 5 && ferDe(a.p()) == 5,
                    "cinq lingots, une fois");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
