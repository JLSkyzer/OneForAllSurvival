package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.record.MedicalCopyItem;
import dev.oneforallsurvival.medical.record.RecordService;
import dev.oneforallsurvival.medical.record.client.RecordLayout;
import dev.oneforallsurvival.medical.record.client.RecordScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Essai réel à un client de la paillasse, du dossier, de l'alambic et de la table de craft (lot M3, tâche 8 ;
 * {@code -PwithPack -PsoinShots -PsoinShotsPaillasse}) : tout passe par les gestes du jeu (clic droit sur le bloc ou le
 * patient visé, clics des écrans et des cases) ; le serveur intégré ne sert qu'à bâtir la scène et à relire l'état.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
final class PaillasseVisuels {

    private static final String NOTE = "Brûlure légère à la main, changer le pansement demain.";
    private static final List<String> CHAT = new CopyOnWriteArrayList<>();
    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static volatile String lu = "";
    private static volatile List<ItemStack> grille = List.of();
    private static volatile ItemStack bouteille = ItemStack.EMPTY;
    private static volatile ItemStack reactif = ItemStack.EMPTY;
    private static volatile ItemStack distille = ItemStack.EMPTY;
    private static int avantFile;

    private PaillasseVisuels() {}

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent.System event) {
        if (event.getMessage().getContents() instanceof TranslatableContents t) {
            CHAT.add(t.getKey());
        }
    }

    static void composer() {
        pas(0.5, "langue", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.0, "scène", PaillasseVisuels::scene);
        paillasse();
        refusIngenieur();
        sang();
        dossier();
        table();
        alambic();
    }

    // --- La scène -------------------------------------------------------------------------------------------------

    private static void scene(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 4; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            monde.setBlock(o.offset(2, 0, 1), BenchRegistry.block(BenchKind.ENGINEER).defaultBlockState(), 3);
            monde.setBlock(o.offset(-2, 0, 1), Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
            monde.setBlock(o.offset(2, 0, -1), Blocks.BREWING_STAND.defaultBlockState(), 3);
            joueur.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0f, 30f);
            RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
            var sac = joueur.getInventory();
            sac.clearContent();
            sac.setItem(0, new ItemStack(BenchRegistry.item(BenchKind.DOCTOR)));
            sac.setItem(1, pile("hospitals:clipboard", 1));
            sac.setItem(2, pile("hospitals:folder", 1));
            sac.setItem(3, pile("hospitals:bloodbagapositive", 1));
            sac.setItem(9, new ItemStack(Items.STRING, 32));
            sac.setItem(10, new ItemStack(Items.WHITE_WOOL, 16));
            sac.setItem(11, new ItemStack(Items.LEATHER, 8));
            sac.setItem(12, pile("marbledsfirstaid:bandaid", 8));
            sac.setItem(13, pile("marbledsfirstaid:morphine", 4));
            sac.selected = 0;
            ServerPlayer p = SoinShots.patient.joueur();
            BlesseGameTests.soigner(p);
            p.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() - 2.0, 0f, 0f);
            RecordService.forgetDelays(joueur.getUUID());
            RecordService.forgetDelays(p.getUUID());
        });
    }

    // --- La paillasse ----------------------------------------------------------------------------------------------

    private static void paillasse() {
        // Poser la paillasse d'un vrai clic sur le dessus du sol, deux blocs devant.
        pas(1.5, "viser le sol", mc -> {
            mc.player.getInventory().selected = 0;
            viser(mc, centre(0, 0, 2).add(0, -0.5, 0));
        });
        pas(0.6, "poser la paillasse", PaillasseVisuels::clicDroit);
        pas(1.0, "paillasse posée", mc -> {
            String bloc = id(mc, 0, 0, 2);
            note("bloc posé à la main : " + bloc);
            if (!bloc.equals("oneforallsurvival:doctor_bench")) {
                SoinShots.echec("poser", "bloc " + bloc);
            }
            viser(mc, centre(0, 0, 2));
        });
        pas(0.6, "ouvrir la paillasse", PaillasseVisuels::clicDroit);
        quand("paillasse ouverte", mc -> ecran(mc) != null && !BenchClientState.catalog().isEmpty(), 10, mc -> {
            note("paillasse ouverte au vrai clic : " + BenchClientState.catalog().size() + " recettes");
            SoinShots.capturer(mc, "01-paillasse", "paillasse ouverte au clic droit");
        });
        commander("pansement", "firstaid:plaster", 6);
        commander("trousse", "marbledsfirstaid:first_aid_kit", 4);
        quand("file reçue", mc -> BenchClientState.queue().size() >= 5, 10, mc -> {
            note("file après commande : " + noms());
            SoinShots.capturer(mc, "02-file-main", "file à la main : pansements et trousses");
            lireTete(mc);
        });
        pas(0.5, "mesure main début", mc -> {
            partirDeMesure();
            lireTete(mc);
        });
        pas(4.0, "mesure main fin", mc -> lireTete(mc));
        pas(0.5, "mesure main", mc -> {
            double v = vitesse();
            note(String.format(Locale.ROOT, "vitesse à la main : %.2f tic de recette par tic", v));
            if (v < 0.5 || v > 1.5) {
                SoinShots.echec("main", "vitesse " + v);
            }
            // Une vraie source de courant contre la paillasse (bloc d'énergie créative de Crafts & Additions).
            serveur(mc, (serveur, joueur) -> {
                var source = BuiltInRegistries.BLOCK.get(new ResourceLocation("createaddition", "creative_energy"));
                joueur.serverLevel().setBlock(ORIGINE[0].offset(-1, 0, 2), source.defaultBlockState(), 3);
            });
        });
        pas(2.0, "lecture sous courant", PaillasseVisuels::lireTete);
        pas(0.4, "mesure courant début", mc -> {
            partirDeMesure();
            lireTete(mc);
        });
        pas(1.0, "mesure courant fin", mc -> lireTete(mc));
        pas(0.4, "mesure courant", mc -> {
            double v = vitesse();
            note(String.format(Locale.ROOT, "vitesse sous courant : %.2f ; bloc %s", v, etat(mc, 0, 0, 2)));
            if (v < 2.5) {
                SoinShots.echec("courant", "vitesse " + v);
            }
            SoinShots.capturer(mc, "03-file-courant", "file sous courant");
        });
        // Annuler la dernière ligne par son bouton.
        quand("annuler au bouton", mc -> ecran(mc) != null && BenchClientState.queue().size() >= 2, 5, mc -> {
            avantFile = BenchClientState.queue().size();
            lu = String.valueOf(matieres(mc));
            if (!annulerDerniere(mc)) {
                SoinShots.echec("annuler", "bouton introuvable");
            }
        });
        pas(1.5, "annulation rendue", mc -> {
            int rendues = matieres(mc);
            note("annulation au bouton : file " + avantFile + " -> " + BenchClientState.queue().size()
                    + ", matières au sac " + lu + " -> " + rendues);
            if (BenchClientState.queue().size() >= avantFile || rendues <= Integer.parseInt(lu)) {
                SoinShots.echec("annuler", "file ou matières inchangées");
            }
            SoinShots.capturer(mc, "04-apres-annulation", "après annulation");
        });
        quand("file finie", mc -> BenchClientState.queue().isEmpty(), 120, mc -> note("file finie"));
        pas(0.8, "ouvrir le stock", mc -> {
            BenchScreen s = ecran(mc);
            if (s == null) {
                SoinShots.echec("stock", "écran absent : " + mc.screen);
                return;
            }
            int[] p = s.hoverPoint("stock");
            s.mouseClicked(p[0], p[1], 0);
        });
        quand("stock ouvert", mc -> mc.screen instanceof BenchStockScreen, 8, mc -> {});
        pas(1.0, "capture stock", mc -> {
            SoinShots.capturer(mc, "05-stock", "stock de la paillasse");
            if (mc.screen instanceof BenchStockScreen s) {
                for (int i = 0; i < 3; i++) {
                    mc.gameMode.handleInventoryMouseClick(s.getMenu().containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                }
            }
        });
        pas(1.5, "récupéré", mc -> {
            int pansements = compte(mc, "firstaid:plaster");
            int trousses = compte(mc, "marbledsfirstaid:first_aid_kit");
            note("récupérés au stock : pansements " + pansements + ", trousses " + trousses);
            if (pansements < 1 || trousses < 1) {
                SoinShots.echec("récupérer", "pansements " + pansements + ", trousses " + trousses);
            }
            SoinShots.capturer(mc, "06-stock-vide", "stock après la prise");
            mc.player.closeContainer();
            mc.setScreen(null);
        });
    }

    private static void commander(String nom, String resultat, int fois) {
        quand("choisir " + nom, mc -> ecran(mc) != null, 8, mc -> {
            var recette = BenchClientState.catalog().stream()
                    .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString().equals(resultat))
                    .findFirst().orElse(null);
            if (recette == null || !ecran(mc).selectById(recette.id())) {
                SoinShots.echec(nom, "recette de " + resultat + " absente de la paillasse");
                return;
            }
            note(nom + " : recette " + recette.id());
            ecran(mc).setQuantity(fois);
        });
        pas(0.8, "bouton fabriquer " + nom, mc -> {
            BenchScreen s = ecran(mc);
            int[] p = s.hoverPoint("crafter");
            s.mouseClicked(p[0], p[1], 0);
        });
        pas(0.8, "après " + nom, mc -> note("file : " + noms()));
    }

    // --- L'établi d'ingénieur refusé au médecin --------------------------------------------------------------------

    private static void refusIngenieur() {
        pas(0.5, "viser l'établi", mc -> {
            mc.player.getInventory().selected = 4;
            viser(mc, centre(2, 0, 1));
        });
        pas(0.6, "clic établi", mc -> {
            SoinShots.journal("visé : " + mc.hitResult.getType() + " " + id(mc, 2, 0, 1));
            effacerBarres();
            clicDroit(mc);
        });
        pas(1.5, "établi refusé", mc -> {
            boolean message = SoinShots.barreOuChat("message.oneforallsurvival.engineer_only") || CHAT.contains("message.oneforallsurvival.engineer_only");
            note("établi d'ingénieur : écran " + mc.screen + ", message " + message);
            if (mc.screen != null || !message) {
                SoinShots.echec("établi", "écran " + mc.screen + ", message " + message);
            }
            SoinShots.capturer(mc, "07-etabli-refuse", "établi d'ingénieur refusé au médecin");
        });
    }

    // --- Le sang ---------------------------------------------------------------------------------------------------

    private static void sang() {
        pas(0.5, "inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.6, "survol de la poche", mc -> {
            if (mc.screen instanceof InventoryScreen e) {
                var s = e.getMenu().slots.get(36 + 3);
                SoinShots.souris(mc, e.getGuiLeft() + s.x + 8, e.getGuiTop() + s.y + 8);
            }
        });
        pas(0.6, "capture poche", mc -> {
            ItemStack poche = mc.player.getInventory().getItem(3);
            note("poche tenue : " + poche.getHoverName().getString() + " ; infobulle "
                    + poche.getTooltipLines(mc.player, TooltipFlag.NORMAL).stream().map(c -> c.getString()).toList());
            SoinShots.capturer(mc, "08-poche", "poche de sang : nom et infobulle");
            mc.setScreen(null);
        });
    }

    // --- Le dossier, avec la vraie planchette et la vraie chemise d'Hospitals --------------------------------------

    private static void dossier() {
        for (int i = 1; i <= 2; i++) {
            String objet = i == 1 ? "planchette" : "chemise";
            int case_ = i;
            pas(1.0, "tenir la " + objet, mc -> {
                mc.player.getInventory().selected = case_;
                viser(mc, centre(0, 0, -3).add(0, 0.9, 0.5));
                serveur(mc, (serveur, joueur) -> RecordService.forgetDelays(joueur.getUUID()));
            });
            pas(0.8, "clic sur le patient (" + objet + ")", PaillasseVisuels::clicDroit);
            quand("dossier ouvert (" + objet + ")", mc -> mc.screen instanceof RecordScreen, 8, mc -> {});
            pas(0.8, "capture dossier " + objet, mc -> {
                if (!(mc.screen instanceof RecordScreen e)) {
                    return;
                }
                note(objet + " d'Hospitals : dossier de " + e.page().name() + ", " + e.page().total() + " ligne(s)");
                SoinShots.capturer(mc, "09-dossier-" + objet, "dossier ouvert avec la " + objet + " d'Hospitals");
                if (case_ == 2) {
                    mc.setScreen(null);
                }
            });
            if (i == 1) {
                pas(0.6, "taper la note", mc -> ecran(mc, "note", e -> {
                    for (char c : NOTE.toCharArray()) {
                        e.charTyped(c, 0);
                    }
                }));
                pas(0.6, "bouton ajouter", mc -> ecran(mc, "ajouter", e -> clic(e, e.layout().add())));
                pas(1.5, "note ajoutée", mc -> ecran(mc, "ajoutée", e -> {
                    note("après ajout : " + e.page().total() + " ligne(s)");
                    if (e.page().total() < 1) {
                        SoinShots.echec("note", "aucune ligne");
                    }
                    SoinShots.capturer(mc, "10-note", "note ajoutée");
                }));
                pas(0.4, "bouton copie", mc -> ecran(mc, "copie", e -> clic(e, e.layout().copy())));
                pas(1.5, "copie remise", mc -> {
                    SoinShots.capturer(mc, "11-copie-remise", "copie remise");
                    mc.setScreen(null);
                    serveur(mc, (serveur, joueur) -> {
                        var sac = SoinShots.patient.joueur().getInventory();
                        for (int s = 0; s < sac.getContainerSize(); s++) {
                            if (sac.getItem(s).is(MedicalRegistry.MEDICAL_COPY.get())) {
                                joueur.getInventory().setItem(8, sac.removeItemNoUpdate(s));
                            }
                        }
                        joueur.inventoryMenu.broadcastChanges();
                    });
                });
                pas(1.0, "tenir la copie", mc -> {
                    mc.player.getInventory().selected = 8;
                    viser(mc, centre(0, 3, 0));
                });
                pas(0.6, "lire la copie", PaillasseVisuels::clicDroit);
                quand("copie lue", mc -> mc.screen instanceof RecordScreen, 8, mc -> {});
                pas(0.8, "capture copie", mc -> {
                    ItemStack copie = mc.player.getInventory().getItem(8);
                    if (!copie.is(MedicalRegistry.MEDICAL_COPY.get())) {
                        SoinShots.echec("copie", "copie absente");
                    }
                    var contenu = MedicalCopyItem.read(copie);
                    note("copie : " + contenu);
                    SoinShots.capturer(mc, "12-copie-lue", "copie lue");
                    mc.setScreen(null);
                });
            }
        }
    }

    // --- La table de craft : un sol d'Hospitals de retour, la planchette absente ------------------------------------

    private static void table() {
        pas(0.5, "recettes de la table", mc -> serveur(mc, (serveur, joueur) -> {
            var registre = serveur.registryAccess();
            ShapedRecipe sol = null;
            boolean planchetteSurTable = false;
            for (CraftingRecipe r : serveur.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                String res = BuiltInRegistries.ITEM.getKey(r.getResultItem(registre).getItem()).toString();
                if (res.equals("hospitals:vinyl_floor_white_type_1") && r instanceof ShapedRecipe s) {
                    sol = s;
                }
                if (res.equals("hospitals:clipboard")) {
                    planchetteSurTable = true;
                }
            }
            if (sol == null) {
                lu = "SANS_RECETTE";
                return;
            }
            List<ItemStack> cases = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                cases.add(ItemStack.EMPTY);
            }
            for (int y = 0; y < sol.getHeight(); y++) {
                for (int x = 0; x < sol.getWidth(); x++) {
                    Ingredient ing = sol.getIngredients().get(y * sol.getWidth() + x);
                    if (!ing.isEmpty()) {
                        cases.set(y * 3 + x, ing.getItems()[0].copyWithCount(1));
                    }
                }
            }
            grille = cases;
            lu = "planchetteSurTable=" + planchetteSurTable + " recette=" + sol.getId();
            // Les ingrédients, un tas par objet, dans le sac à partir de la case 18.
            var sac = joueur.getInventory();
            int libre = 18;
            List<Item> donnes = new ArrayList<>();
            for (ItemStack c : cases) {
                if (!c.isEmpty() && !donnes.contains(c.getItem())) {
                    donnes.add(c.getItem());
                    // Un seau ne s'empile pas : un tas plus gros que permis resterait au curseur.
                    sac.setItem(libre++, new ItemStack(c.getItem(), Math.min(16, new ItemStack(c.getItem()).getMaxStackSize())));
                }
            }
            joueur.inventoryMenu.broadcastChanges();
        }));
        pas(1.0, "viser la table", mc -> {
            note("table : " + lu);
            if (!lu.startsWith("planchetteSurTable=false")) {
                SoinShots.echec("table", lu);
            }
            mc.player.getInventory().selected = 7;
            viser(mc, centre(-2, 0, 1));
        });
        pas(0.6, "ouvrir la table", PaillasseVisuels::clicDroit);
        quand("table ouverte", mc -> mc.screen instanceof CraftingScreen, 8, mc -> {});
        for (int k = 0; k < 9; k++) {
            int cas = k;
            pas(0.25, "case " + (k + 1), mc -> {
                if (grille.size() <= cas || grille.get(cas).isEmpty() || !(mc.screen instanceof CraftingScreen e)) {
                    return;
                }
                Item objet = grille.get(cas).getItem();
                var menu = e.getMenu();
                for (var slot : menu.slots) {
                    if (slot.index >= 10 && slot.getItem().is(objet)) {
                        // Prendre le tas, poser un objet (clic droit) dans la case, reposer le reste.
                        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.PICKUP, mc.player);
                        mc.gameMode.handleInventoryMouseClick(menu.containerId, 1 + cas, 1, ClickType.PICKUP, mc.player);
                        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.PICKUP, mc.player);
                        return;
                    }
                }
                SoinShots.echec("grille", "ingrédient absent : " + objet);
            });
        }
        pas(1.0, "résultat", mc -> {
            if (!(mc.screen instanceof CraftingScreen e)) {
                SoinShots.echec("table", "écran absent");
                return;
            }
            String res = BuiltInRegistries.ITEM.getKey(e.getMenu().getSlot(0).getItem().getItem()).toString();
            note("résultat de la table : " + e.getMenu().getSlot(0).getItem() + " (" + res + ")");
            if (!res.equals("hospitals:vinyl_floor_white_type_1")) {
                SoinShots.echec("table", "résultat " + res);
            }
            SoinShots.capturer(mc, "13-table-sol", "sol d'Hospitals à la table de craft");
            mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, 0, 0, ClickType.QUICK_MOVE, mc.player);
        });
        pas(1.0, "sol pris", mc -> {
            int n = compte(mc, "hospitals:vinyl_floor_white_type_1");
            note("sols pris à la table : " + n);
            if (n < 1) {
                SoinShots.echec("table", "aucun sol pris");
            }
            mc.player.closeContainer();
            mc.setScreen(null);
        });
    }

    // --- L'alambic à la main ---------------------------------------------------------------------------------------

    private static void alambic() {
        pas(0.5, "chercher une distillation réservée", mc -> serveur(mc, (serveur, joueur) -> {
            List<ItemStack> fioles = new ArrayList<>();
            fioles.add(new ItemStack(Items.GLASS_BOTTLE));
            for (var potion : List.of(Potions.WATER, Potions.AWKWARD, Potions.MUNDANE, Potions.THICK)) {
                fioles.add(PotionUtils.setPotion(new ItemStack(Items.POTION), potion));
            }
            for (Item item : BuiltInRegistries.ITEM) {
                if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("marbledsfirstaid")) {
                    fioles.add(new ItemStack(item));
                }
            }
            for (ItemStack fiole : fioles) {
                for (Item item : BuiltInRegistries.ITEM) {
                    ItemStack sortie = BrewingRecipeRegistry.getOutput(fiole.copy(), new ItemStack(item));
                    if (!sortie.isEmpty() && (sortie.is(CareItems.Tags.MEDICAL) || sortie.is(BenchKind.DOCTOR.jobTag()))) {
                        bouteille = fiole.copy();
                        reactif = new ItemStack(item);
                        distille = sortie.copy();
                        lu = BuiltInRegistries.ITEM.getKey(fiole.getItem()) + " + " + BuiltInRegistries.ITEM.getKey(item)
                                + " -> " + BuiltInRegistries.ITEM.getKey(sortie.getItem());
                        var sac = joueur.getInventory();
                        sac.setItem(27, fiole.copy());
                        sac.setItem(28, new ItemStack(item, 4));
                        sac.setItem(29, new ItemStack(Items.BLAZE_POWDER, 4));
                        // Citoyen pour le premier essai.
                        RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DEFAULT_ROLE_ID);
                        joueur.inventoryMenu.broadcastChanges();
                        return;
                    }
                }
            }
            lu = "AUCUNE";
        }));
        pas(3.0, "viser l'alambic", mc -> {
            note("distillation réservée trouvée : " + lu);
            if (lu.equals("AUCUNE")) {
                SoinShots.echec("alambic", "aucune distillation réservée");
            }
            mc.player.getInventory().selected = 7;
            CHAT.clear();
            viser(mc, centre(2, 0, -1));
        });
        pas(0.6, "ouvrir l'alambic (citoyen)", PaillasseVisuels::clicDroit);
        quand("alambic ouvert", mc -> mc.screen instanceof BrewingStandScreen, 8, mc -> {});
        pas(0.5, "remplir l'alambic", PaillasseVisuels::remplirAlambic);
        pas(25.0, "citoyen : rien ne sort", mc -> {
            ItemStack bas = mc.screen instanceof BrewingStandScreen e ? e.getMenu().getSlot(0).getItem() : ItemStack.EMPTY;
            ItemStack haut = mc.screen instanceof BrewingStandScreen e ? e.getMenu().getSlot(3).getItem() : ItemStack.EMPTY;
            boolean message = CHAT.contains("message.oneforallsurvival.brewing.doctor_only");
            note("citoyen, 25 s : fiole " + bas + ", réactif " + haut + ", message " + message);
            if (!ItemStack.isSameItemSameTags(bas, bouteille) || haut.getCount() != 4 || !message) {
                SoinShots.echec("alambic-citoyen", "fiole " + bas + ", réactif " + haut + ", message " + message);
            }
            SoinShots.capturer(mc, "14-alambic-citoyen", "alambic bloqué pour un citoyen, message au chat");
            mc.player.closeContainer();
            mc.setScreen(null);
        });
        pas(0.5, "devenir médecin", mc -> serveur(mc, (serveur, joueur) -> RoleSavedData.get(serveur).book()
                .assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID)));
        pas(0.8, "revoir l'alambic", mc -> viser(mc, centre(2, 0, -1)));
        pas(0.6, "ouvrir l'alambic (médecin)", PaillasseVisuels::clicDroit);
        pas(25.0, "médecin : le soin sort", mc -> {
            ItemStack bas = mc.screen instanceof BrewingStandScreen e ? e.getMenu().getSlot(0).getItem() : ItemStack.EMPTY;
            note("médecin, 25 s : fiole " + bas + " (attendu " + distille + ")");
            if (!ItemStack.isSameItemSameTags(bas, distille)) {
                SoinShots.echec("alambic-medecin", "fiole " + bas);
            }
            SoinShots.capturer(mc, "15-alambic-medecin", "alambic : le soin sort pour le médecin");
            mc.player.closeContainer();
            mc.setScreen(null);
        });
    }

    private static void remplirAlambic(Minecraft mc) {
        if (!(mc.screen instanceof BrewingStandScreen e)) {
            SoinShots.echec("alambic", "écran absent");
            return;
        }
        var menu = e.getMenu();
        Item fiole = bouteille.getItem();
        Item objet = reactif.getItem();
        for (var slot : menu.slots) {
            if (slot.index >= 5 && !slot.getItem().isEmpty()
                    && (slot.getItem().is(fiole) || slot.getItem().is(objet) || slot.getItem().is(Items.BLAZE_POWDER))) {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.PICKUP, mc.player);
                int cible = slot.getItem().isEmpty() && menu.getCarried().is(Items.BLAZE_POWDER) ? 4
                        : menu.getCarried().is(objet) ? 3 : 0;
                mc.gameMode.handleInventoryMouseClick(menu.containerId, cible, 0, ClickType.PICKUP, mc.player);
            }
        }
        note("alambic rempli : " + menu.getSlot(0).getItem() + ", " + menu.getSlot(3).getItem() + ", " + menu.getSlot(4).getItem());
    }

    // --- Outils ----------------------------------------------------------------------------------------------------

    private static ItemStack pile(String id, int n) {
        Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(id));
        if (item == Items.AIR) {
            SoinShots.echec("objet", id + " absent");
        }
        return new ItemStack(item, n);
    }

    private static int compte(Minecraft mc, String id) {
        return mc.player.getInventory().countItem(BuiltInRegistries.ITEM.get(new ResourceLocation(id)));
    }

    private static int matieres(Minecraft mc) {
        return compte(mc, "minecraft:string") + compte(mc, "minecraft:white_wool") + compte(mc, "minecraft:leather")
                + compte(mc, "marbledsfirstaid:bandaid") + compte(mc, "marbledsfirstaid:morphine");
    }

    private static Vec3 centre(int dx, int dy, int dz) {
        BlockPos p = ORIGINE[0].offset(dx, dy, dz);
        return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    private static String id(Minecraft mc, int dx, int dy, int dz) {
        return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(ORIGINE[0].offset(dx, dy, dz)).getBlock()).toString();
    }

    private static String etat(Minecraft mc, int dx, int dy, int dz) {
        return mc.level.getBlockState(ORIGINE[0].offset(dx, dy, dz)).toString();
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    /** Le vrai clic droit du jeu ({@code Minecraft.startUseItem}). */
    private static void clicDroit(Minecraft mc) {
        try {
            var m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean annulerDerniere(Minecraft mc) {
        BenchScreen s = ecran(mc);
        if (s == null) {
            return false;
        }
        // Balaie l'écran : le premier point dont le clic annule la dernière ligne de la file est le bouton lui-même.
        try {
            Field panneaux = BenchScreen.class.getDeclaredField("panes");
            panneaux.setAccessible(true);
            for (Object p : (Iterable<?>) panneaux.get(s)) {
                if (!p.getClass().getSimpleName().equals("QueuePane")) {
                    continue;
                }
                int x = champ(p, "x");
                int y = champ(p, "y");
                int w = champ(p, "w");
                var cancelAt = p.getClass().getDeclaredMethod("cancelAt", double.class, double.class);
                cancelAt.setAccessible(true);
                int derniere = BenchClientState.queue().size() - 1;
                for (int py = y; py < y + 90; py++) {
                    for (int px = x; px < x + w; px++) {
                        int index = (int) cancelAt.invoke(p, (double) px, (double) py);
                        if (index == Math.min(derniere, 3)) {
                            note("clic sur Annuler en " + px + "," + py + " (ligne " + index + ")");
                            s.mouseClicked(px + 2, py + 2, 0);
                            return true;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return false;
    }

    private static int champ(Object o, String nom) throws ReflectiveOperationException {
        Class<?> c = o.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(nom);
                f.setAccessible(true);
                return f.getInt(o);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(nom);
    }

    private static BenchScreen ecran(Minecraft mc) {
        return mc.screen instanceof BenchScreen s ? s : null;
    }

    private static void ecran(Minecraft mc, String quoi, Consumer<RecordScreen> geste) {
        if (mc.screen instanceof RecordScreen e) {
            geste.accept(e);
        } else {
            SoinShots.echec(quoi, "écran du dossier absent : " + mc.screen);
        }
    }

    private static void clic(RecordScreen e, RecordLayout.Box b) {
        e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
    }

    private static String noms() {
        return BenchClientState.queue().stream().map(r -> r.result().getCount() + "x" + r.result().getHoverName().getString())
                .toList().toString();
    }

    /** L'avancement de chaque ligne de la file du médecin, lu au serveur : identifiant, tics faits et tics totaux. */
    private static volatile Map<UUID, double[]> file = Map.of();
    private static volatile long ticLu;
    private static Map<UUID, double[]> file0 = Map.of();
    private static long tic0;

    private static void lireTete(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> {
            Map<UUID, double[]> lue = new LinkedHashMap<>();
            for (WorkshopEntry e : WorkshopSavedData.get(serveur).of(joueur.getUUID(), BenchKind.DOCTOR).queue()) {
                lue.put(e.id(), new double[] {e.doneTicks(), e.totalTicks()});
            }
            file = lue;
            ticLu = serveur.overworld().getGameTime();
        });
    }

    private static void partirDeMesure() {
        file0 = file;
        tic0 = ticLu;
    }

    /** Travail fait par tic depuis le départ de la mesure ; une ligne partie de la file a été finie. */
    private static double vitesse() {
        double fait = 0;
        for (var e : file0.entrySet()) {
            double[] maintenant = file.get(e.getKey());
            fait += (maintenant == null ? e.getValue()[1] : maintenant[0]) - e.getValue()[0];
        }
        return ticLu == tic0 ? 0 : fait / (ticLu - tic0);
    }

    private static void effacerBarres() {
        SoinShots.effacerBarres();
        CHAT.clear();
    }

    private static void note(String texte) {
        SoinShots.journal(texte);
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void quand(String nom, Predicate<Minecraft> pret, double delai, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(0.2, nom, action, pret, delai));
    }
}
