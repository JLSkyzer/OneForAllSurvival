package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.FilmTournage;
import dev.oneforallsurvival.dev.HopitalScene;
import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.PharmacyScreen;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.pharmacy.FamilyItem;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.pharmacy.PillFlaskItem;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.ward.PerfusionService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;

/**
 * Les scènes « séjour et pharmacie » du chapitre Médecin (lot M6) : le lit d'hôpital avec son moniteur et sa perche, le
 * repos vu par le patient, la perfusion, le repas au lit ; les quatre machines de la pharmacie, leurs écrans et le
 * flacon. Les gestes sont les vrais (clic droit du jeu, clics dans les écrans) ; le courant est donné au coffret à
 * chaque tic, sans source à l'écran. Robin est le joueur de l'atelier, Maelle une joueuse simulée.
 */
final class ScenesMedecinSejour {

    private static final String MAELLE = "Maelle";

    private static final BlockPos COFFRET = new BlockPos(0, 0, 7);
    /** Le lit, pieds au nord : la tête dépasse sur la case (0, 0, 4). */
    private static final BlockPos LIT = new BlockPos(0, 0, 3);
    private static final BlockPos MONITEUR = new BlockPos(-1, 0, 4);
    private static final BlockPos PERCHE = new BlockPos(1, 0, 4);
    private static final BlockPos BALANCE = new BlockPos(3, 0, 4);
    private static final BlockPos ISOLATEUR = new BlockPos(1, 0, 4);
    private static final BlockPos GELULES = new BlockPos(-1, 0, 4);
    private static final BlockPos EMBOUTEILLEUSE = new BlockPos(-3, 0, 4);

    /** Le courant de la salle, coupé par la scène qui montre la pause. */
    private static volatile boolean courant;

    private ScenesMedecinSejour() {}

    static void scenes(Atelier atelier) {
        chambre(atelier);
        allongee(atelier);
        repos(atelier);
        perfusion(atelier);
        repas(atelier);
        pharmacie(atelier);
        balance(atelier);
        isolateur(atelier);
        gelules(atelier);
        embouteilleuse(atelier);
        flacon(atelier);
    }

    // --- outils ----------------------------------------------------------------------------------------------------

    private static void poser(ServerLevel monde, BlockPos pos, String id) {
        BlockState etat = HopitalScene.bloc(id).defaultBlockState();
        for (Property<?> p : etat.getProperties()) {
            if (p instanceof DirectionProperty d && "facing".equals(p.getName())) {
                etat = etat.setValue(d, Direction.NORTH);
            }
        }
        monde.setBlock(pos, etat, Block.UPDATE_ALL);
    }

    /** Une dalle propre, le coffret au fond, sous courant ; Robin est rangé et a le rôle demandé. */
    private static Scene monter(Atelier atelier, String nom, String role, boolean chambre) {
        return atelier.scene(nom)
                .serveur("la salle, sous courant", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ServerPlayer robin = lieu.joueur();
                    ranger(robin);
                    BlockPos o = lieu.origine();
                    ServerLevel monde = lieu.monde();
                    for (int x = -6; x <= 6; x++) {
                        for (int z = -4; z <= 9; z++) {
                            monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
                            for (int y = 0; y < 4; y++) {
                                monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                            }
                        }
                    }
                    monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    if (chambre) {
                        poser(monde, o.offset(LIT), "hospitals:hospital_bed");
                        poser(monde, o.offset(MONITEUR), "hospitals:heart_rate_monitor");
                        poser(monde, o.offset(PERCHE), "hospitals:iv_stand");
                    } else {
                        poser(monde, o.offset(BALANCE), "hospitals:analytical_balance");
                        poser(monde, o.offset(ISOLATEUR), "hospitals:compounding_isolator");
                        poser(monde, o.offset(GELULES), "hospitals:capsule_filling_machine");
                        poser(monde, o.offset(EMBOUTEILLEUSE), "hospitals:bottle_filling_machine");
                    }
                    RoleSavedData.get(robin.server).book().assign(robin.getUUID(), role);
                    courant = true;
                    lieu.tenir(m -> {
                        if (courant && m.getBlockEntity(o.offset(COFFRET)) instanceof CabinetBlockEntity c) {
                            c.energy().receiveEnergy(200, false);
                        }
                    });
                })
                .pause(3500);
    }

    private static void ranger(ServerPlayer j) {
        LyingService.stop(j, LyingService.Reason.LEFT);
        ScenesMedecin.remettre(j);
        j.getInventory().clearContent();
        j.getInventory().selected = 0;
        j.getFoodData().setFoodLevel(20);
        j.inventoryMenu.broadcastChanges();
    }

    private static Scene fin(Scene scene) {
        return scene.client("touches relâchées", mc -> {
                    mc.options.keyShift.setDown(false);
                    mc.options.keyUse.setDown(false);
                    ScenesEconomie.chatMasque(mc);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    ranger(lieu.joueur());
                    lieu.joueur().setGameMode(GameType.CREATIVE);
                });
    }

    private static ItemStack objet(String id, int nombre) {
        var item = BuiltInRegistries.ITEM.get(new ResourceLocation(id));
        if (item == Items.AIR) {
            throw new IllegalStateException("objet absent : " + id);
        }
        return new ItemStack(item, nombre);
    }

    /** Maelle, couchée sur le lit de la scène. */
    private static void coucherMaelle(Lieu lieu) {
        JoueurDeTest m = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 1.5), 0F, true);
        ScenesMedecin.remettre(m.joueur());
        lieu.tenir(monde -> {
            if (m.connecte()) {
                m.joueur().doTick();
            }
        });
        BlockPos lit = lieu.p(LIT.getX(), LIT.getY(), LIT.getZ());
        if (!LyingService.lie(m.joueur(), lit,
                LyingService.yawFor(lieu.monde().getBlockState(lit), m.joueur()), LyingService.Cause.BED)) {
            throw new IllegalStateException("impossible d'allonger Maelle");
        }
    }

    /** Le kit posé sur la perche par le code du jeu (le vrai clic est montré dans la scène « perfusion »). */
    private static void kit(Lieu lieu) {
        BlockPos perche = lieu.p(PERCHE.getX(), PERCHE.getY(), PERCHE.getZ());
        if (!(lieu.monde().getBlockEntity(lieu.p(COFFRET.getX(), COFFRET.getY(), COFFRET.getZ()))
                instanceof CabinetBlockEntity c)) {
            throw new IllegalStateException("pas de coffret");
        }
        var data = c.stationData(perche).orElseThrow(() -> new IllegalStateException("perche sans case"));
        ItemStack kit = objet("hospitals:iv_kit", 1);
        kit.getOrCreateTag().putInt(PerfusionService.TAG_TICKS, PerfusionService.remaining(kit));
        data.set(0, kit);
        c.stationChanged();
        var etat = c.getBlockState();
        lieu.monde().sendBlockUpdated(c.getBlockPos(), etat, etat, 3);
    }

    /** Clic droit vrai, avec ce qui est tenu, sur la face nord du bloc. */
    private static Scene toucher(Scene scene, BlockPos relatif) {
        return scene.client("clic droit " + relatif.toShortString(), mc -> FilmTournage.clicDroit(mc,
                scene.lieu().p(relatif.getX(), relatif.getY(), relatif.getZ()), Direction.NORTH));
    }

    /** L'interface du jeu sans le réticule : chat, barre d'action, icônes d'effets. */
    private static Scene interfaceJeu(Scene scene) {
        return scene.client("interface du jeu", mc -> {
            WikiStudio.ath(mc, true);
            WikiStudio.reticule(false);
        });
    }

    /** Le chat de l'atelier est masqué : on le montre, vidé, pour les messages du jeu. */
    private static Scene chatVide(Scene scene) {
        return scene.client("chat montré, vidé", ScenesEconomie::chatVisible);
    }

    private static Scene infobulle(Scene scene, String nom, Supplier<ItemStack> pile) {
        return scene.ouvrir("infobulle " + nom, () -> new ScenesElectricite.Infobulle(pile.get()))
                .pause(400)
                .prise(nom)
                .fermer();
    }

    // --- le séjour -------------------------------------------------------------------------------------------------

    private static void chambre(Atelier atelier) {
        Scene s = monter(atelier, "chambre", RoleBook.DOCTOR_ROLE_ID, true)
                .serveur("Maelle au lit, un kit sur la perche", lieu -> {
                    kit(lieu);
                    coucherMaelle(lieu);
                })
                .camera(new Vec3(-1.7, 2.3, 0.9), new Vec3(0.5, 0.6, 4.0))
                .pause(1500)
                .repereBloc("lit", LIT, 0.5, 0.6, 0.1)
                .repereBloc("moniteur", MONITEUR, 0.5, 1.4, 0.5)
                .repereBloc("perche", PERCHE, 0.5, 1.9, 0.5)
                .prise("sejour-chambre");
        fin(s);
    }

    private static void allongee(Atelier atelier) {
        Scene s = monter(atelier, "allongee", RoleBook.DEFAULT_ROLE_ID, true)
                .serveur("Maelle au lit", ScenesMedecinSejour::coucherMaelle)
                .camera(new Vec3(2.6, 2.2, 1.8), new Vec3(0.4, 0.7, 4.0))
                .pause(1500)
                .prise("lit-allongee");
        fin(s);
    }

    /** Robin au lit, moniteur et perfusion : les messages, les icônes, l'écran d'inventaire. */
    private static void repos(Atelier atelier) {
        Scene s = monter(atelier, "repos", RoleBook.DEFAULT_ROLE_ID, true)
                .serveur("un kit sur la perche, Robin convalescent", lieu -> {
                    kit(lieu);
                    lieu.joueur().setGameMode(GameType.SURVIVAL);
                    lieu.joueur().addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), 6000));
                })
                .camera(new Vec3(0.5, 1.62, 1.4), new Vec3(0.5, 0.5, 3.5));
        chatVide(s);
        interfaceJeu(s);
        s.client("chat, barre d'action et icônes", mc -> WikiStudio.elements(VanillaGuiOverlay.CHAT_PANEL,
                VanillaGuiOverlay.RECORD_OVERLAY, VanillaGuiOverlay.POTION_ICONS));
        toucher(s, LIT)
                .attendre("allongé", () -> Minecraft.getInstance().player.hasEffect(HospitalRegistry.LYING.get()))
                .client("regard vers les pieds", mc -> {
                    mc.player.setYRot(180F);
                    mc.player.setXRot(18F);
                })
                .pause(1800)
                .prise("lit-repos")
                .ouvrir("inventaire du patient", () -> new InventoryScreen(Minecraft.getInstance().player))
                .pause(600)
                .prise("lit-effets")
                .fermer();
        fin(s);
    }

    private static void perfusion(Atelier atelier) {
        Scene s = monter(atelier, "perfusion", RoleBook.DOCTOR_ROLE_ID, true)
                .serveur("Robin médecin, un kit en main", lieu -> {
                    lieu.joueur().getInventory().setItem(0, objet("hospitals:iv_kit", 1));
                    lieu.joueur().inventoryMenu.broadcastChanges();
                })
                .camera(new Vec3(1.5, 1.7, 1.9), new Vec3(1.5, 1.0, 4.5));
        chatVide(s);
        interfaceJeu(s);
        toucher(s, PERCHE)
                .pause(1500)
                .prise("perche-pose");
        chatVide(s);
        toucher(s, PERCHE)
                .pause(900)
                .prise("perche-etat");
        infobulle(s, "kit-entame", () -> {
            ItemStack kit = objet("hospitals:iv_kit", 1);
            kit.getOrCreateTag().putInt(PerfusionService.TAG_TICKS, 3040);
            return kit;
        });
        fin(s);
    }

    /** Au lit, on mange : le pain en main, la bouchée en cours. */
    private static void repas(Atelier atelier) {
        Scene s = monter(atelier, "repas", RoleBook.DEFAULT_ROLE_ID, true)
                .serveur("Robin a faim, du pain en main", lieu -> {
                    lieu.joueur().setGameMode(GameType.SURVIVAL);
                    lieu.joueur().getInventory().setItem(0, new ItemStack(Items.BREAD, 3));
                    lieu.joueur().getFoodData().setFoodLevel(10);
                    lieu.joueur().inventoryMenu.broadcastChanges();
                })
                .camera(new Vec3(0.5, 1.62, 1.4), new Vec3(0.5, 0.5, 3.5));
        interfaceJeu(s);
        toucher(s, LIT)
                .attendre("toujours debout (du pain en main ne couche pas)", () -> !Minecraft.getInstance().player
                        .hasEffect(HospitalRegistry.LYING.get()))
                .serveur("le pain rangé", lieu -> {
                    lieu.joueur().getInventory().selected = 1;
                    lieu.joueur().inventoryMenu.broadcastChanges();
                })
                .client("case vide", mc -> mc.player.getInventory().selected = 1)
                .pause(600);
        toucher(s, LIT)
                .attendre("allongé", () -> Minecraft.getInstance().player.hasEffect(HospitalRegistry.LYING.get()))
                .client("le pain en main", mc -> {
                    mc.player.getInventory().selected = 0;
                    mc.player.setYRot(180F);
                    mc.player.setXRot(22F);
                })
                .pause(600);
        s.client("manger", mc -> mc.options.keyUse.setDown(true))
                .attendre("la bouchée", () -> Minecraft.getInstance().player.isUsingItem()
                        && Minecraft.getInstance().player.getTicksUsingItem() >= 14)
                .prise("lit-repas")
                .client("lâcher", mc -> mc.options.keyUse.setDown(false));
        fin(s);
    }

    // --- la pharmacie ----------------------------------------------------------------------------------------------

    private static void pharmacie(Atelier atelier) {
        Scene s = monter(atelier, "pharmacie", RoleBook.DOCTOR_ROLE_ID, false)
                .camera(new Vec3(0.5, 2.3, 0.2), new Vec3(0.5, 0.6, 4.8))
                .repereBloc("balance", BALANCE, 0.5, 1.0, 0.5)
                .repereBloc("isolateur", ISOLATEUR, 0.5, 1.2, 0.5)
                .repereBloc("gelules", GELULES, 0.5, 1.2, 0.5)
                .repereBloc("embouteilleuse", EMBOUTEILLEUSE, 0.5, 1.2, 0.5)
                .prise("pharmacie");
        fin(s);
    }

    /** Ouvre la machine placée en {@code machine} par un vrai clic, les cases de l'inventaire garnies. */
    private static Scene machine(Atelier atelier, String nom, BlockPos machine, Supplier<ItemStack[]> inventaire) {
        Scene s = monter(atelier, nom, RoleBook.DOCTOR_ROLE_ID, false)
                .serveur("l'inventaire du médecin", lieu -> {
                    var inv = lieu.joueur().getInventory();
                    ItemStack[] piles = inventaire.get();
                    for (int i = 0; i < piles.length; i++) {
                        inv.setItem(9 + i, piles[i]);
                    }
                    lieu.joueur().inventoryMenu.broadcastChanges();
                })
                .camera(new Vec3(machine.getX() + 0.5, 1.7, 2.2), new Vec3(machine.getX() + 0.5, 0.45, 4.5));
        return toucher(s, machine)
                .attendre("l'écran de la machine", () -> Minecraft.getInstance().screen instanceof PharmacyScreen)
                .pause(700);
    }

    /** Maj + clic sur la première case de l'inventaire qui porte cet objet. */
    private static Scene verser(Scene scene, String nom, Predicate<ItemStack> voulu) {
        return scene.client("maj-clic " + nom, mc -> {
            PharmacyMenu m = (PharmacyMenu) mc.player.containerMenu;
            for (Slot slot : m.slots) {
                if (slot.container == mc.player.getInventory() && voulu.test(slot.getItem())) {
                    mc.gameMode.handleInventoryMouseClick(m.containerId, slot.index, 0, ClickType.QUICK_MOVE,
                            mc.player);
                    return;
                }
            }
            throw new IllegalStateException(nom + " absent de l'inventaire");
        }).pause(300);
    }

    private static void appuyer(Minecraft mc, int x, int y) {
        PharmacyScreen e = (PharmacyScreen) mc.screen;
        e.mouseClicked(e.getGuiLeft() + x, e.getGuiTop() + y, 0);
        e.mouseReleased(e.getGuiLeft() + x, e.getGuiTop() + y, 0);
    }

    private static Scene lancer(Scene scene) {
        return scene.client("Lancer", mc -> appuyer(mc, 88, 94));
    }

    /** La case de sortie porte quelque chose. */
    private static boolean produit() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.player.containerMenu instanceof PharmacyMenu m)) {
            return false;
        }
        return !m.getSlot(PharmacyStations.inputs(m.kind())).getItem().isEmpty() && !m.running();
    }

    /** L'écran d'une machine rendu comme si la souris était en ({@code x}, {@code y}). */
    private static final class Survol extends Screen {
        private final Screen dessous;
        private final int x;
        private final int y;

        private Survol(Screen dessous, int x, int y) {
            super(Component.empty());
            this.dessous = dessous;
            this.x = x;
            this.y = y;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partialTick) {
            dessous.render(g, x, y, partialTick);
        }
    }

    private static ItemStack[] ingredients() {
        return new ItemStack[] {new ItemStack(Items.DANDELION, 4), new ItemStack(Items.HONEY_BOTTLE, 2),
                objet("oneforallsurvival:salt", 2)};
    }

    private static void balance(Atelier atelier) {
        Scene s = machine(atelier, "balance", BALANCE, ScenesMedecinSejour::ingredients)
                .client("survol du « ? »", mc -> {
                    PharmacyScreen e = (PharmacyScreen) mc.screen;
                    mc.setScreen(new Survol(e, e.getGuiLeft() + 162, e.getGuiTop() + 10));
                })
                .pause(600)
                .prise("balance-compositions")
                .client("fin du survol", mc -> mc.setScreen(((Survol) mc.screen).dessous));
        verser(s, "les fleurs", p -> p.is(Items.DANDELION));
        verser(s, "le miel", p -> p.is(Items.HONEY_BOTTLE));
        verser(s, "le sel", p -> p.is(objet("oneforallsurvival:salt", 1).getItem()));
        s.pause(600).prise("balance-pret");
        lancer(s)
                .attendre("la préparation", ScenesMedecinSejour::produit, 20_000)
                .pause(600)
                .prise("balance-fini")
                .fermer();
        infobulle(s, "preparation", () -> FamilyItem.of(PharmacyRegistry.PREPARATION.get(), "antalgic", 1));
        fin(s);
    }

    private static void isolateur(Atelier atelier) {
        Scene s = machine(atelier, "isolateur", ISOLATEUR, () -> new ItemStack[] {
                FamilyItem.of(PharmacyRegistry.PREPARATION.get(), "antalgic", 1)});
        verser(s, "la préparation", p -> p.is(PharmacyRegistry.PREPARATION.get()));
        lancer(s)
                .pause(7000)
                .prise("isolateur-marche")
                .serveur("courant coupé", lieu -> {
                    courant = false;
                    ((CabinetBlockEntity) lieu.monde().getBlockEntity(lieu.p(COFFRET.getX(), COFFRET.getY(),
                            COFFRET.getZ()))).drainEnergy(Integer.MAX_VALUE);
                })
                .pause(2000)
                .prise("isolateur-pause")
                .serveur("le courant revient", lieu -> courant = true)
                .attendre("la substance", ScenesMedecinSejour::produit, 40_000)
                .pause(600)
                .prise("isolateur-fini")
                .fermer();
        infobulle(s, "substance", () -> FamilyItem.of(PharmacyRegistry.SUBSTANCE.get(), "antalgic", 1));
        fin(s);
    }

    private static void gelules(Atelier atelier) {
        Scene s = machine(atelier, "gelules", GELULES, () -> new ItemStack[] {
                FamilyItem.of(PharmacyRegistry.SUBSTANCE.get(), "antalgic", 1)});
        verser(s, "la substance", p -> p.is(PharmacyRegistry.SUBSTANCE.get()));
        s.client("flèche >", mc -> appuyer(mc, 162, 62))
                .pause(900)
                .prise("gelules-choix");
        lancer(s)
                .attendre("les pilules", ScenesMedecinSejour::produit, 30_000)
                .pause(600)
                .prise("gelules-fini")
                .fermer();
        fin(s);
    }

    private static void embouteilleuse(Atelier atelier) {
        Scene s = machine(atelier, "embouteilleuse", EMBOUTEILLEUSE, () -> new ItemStack[] {
                objet("hospitals:pill_1", 16), new ItemStack(PharmacyRegistry.EMPTY_FLASK.get())});
        verser(s, "les pilules", p -> p.is(objet("hospitals:pill_1", 1).getItem()));
        verser(s, "le flacon", p -> p.is(PharmacyRegistry.EMPTY_FLASK.get()));
        s.pause(500).prise("flacon-pret");
        lancer(s)
                .attendre("le flacon plein", ScenesMedecinSejour::produit, 25_000)
                .pause(600)
                .prise("flacon-fini")
                .fermer();
        fin(s);
    }

    private static void flacon(Atelier atelier) {
        Scene s = monter(atelier, "flacon", RoleBook.DEFAULT_ROLE_ID, false)
                .serveur("un flacon plein en main", lieu -> {
                    lieu.joueur().getInventory().setItem(0,
                            PillFlaskItem.of(new ResourceLocation("hospitals:pill_1"), 16));
                    lieu.joueur().setGameMode(GameType.SURVIVAL);
                    lieu.joueur().inventoryMenu.broadcastChanges();
                });
        infobulle(s, "flacon-infobulle", () -> PillFlaskItem.of(new ResourceLocation("hospitals:pill_1"), 16));
        infobulle(s, "flacon-vide", () -> new ItemStack(PharmacyRegistry.EMPTY_FLASK.get()));
        s.camera(new Vec3(0.5, 2.2, -1.0), new Vec3(0.5, 3.0, 4.0));
        interfaceJeu(s);
        s.client("accroupi", mc -> mc.options.keyShift.setDown(true))
                .pause(600)
                .client("clic droit", mc -> {
                    try {
                        var m = Minecraft.class.getDeclaredMethod("startUseItem");
                        m.setAccessible(true);
                        m.invoke(mc);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .pause(700)
                .prise("flacon-verse");
        fin(s);
    }
}
