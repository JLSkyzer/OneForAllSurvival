package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.HopitalScene.AUTOCLAVE;
import static dev.oneforallsurvival.dev.HopitalScene.CENTRIFUGEUSE;
import static dev.oneforallsurvival.dev.HopitalScene.COFFRET;
import static dev.oneforallsurvival.dev.HopitalScene.NEGATOSCOPE;
import static dev.oneforallsurvival.dev.HopitalScene.PURIFICATEUR;
import static dev.oneforallsurvival.dev.HopitalScene.RADIO;
import static dev.oneforallsurvival.dev.HopitalScene.TABLE;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.FilmTournage;
import dev.oneforallsurvival.dev.HopitalScene;
import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.ClicheScreen;
import dev.oneforallsurvival.hospital.client.ConsentScreen;
import dev.oneforallsurvival.hospital.client.OperationScreen;
import dev.oneforallsurvival.hospital.client.StationScreen;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.lang.reflect.Method;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Les scènes « hôpital » du chapitre Médecin (lot M5) : coffret électrique médical, radiographie et cliché, négatoscope,
 * table d'opération, consentement, fiche du médecin, instruments, autoclave, centrifugeuse et purificateur. La salle est
 * celle des essais ({@link HopitalScene}), sans les sources créatives : le courant est donné au coffret et à
 * l'autoclave à chaque tic. Robin est le joueur de l'atelier (opérateur), Maelle une joueuse simulée.
 */
final class ScenesMedecinHopital {

    private static final String MAELLE = "Maelle";

    /** Le courant de la salle, coupé par les scènes qui montrent la panne. */
    private static volatile boolean courant;

    private ScenesMedecinHopital() {}

    static void scenes(Atelier atelier) {
        coffret(atelier);
        salle(atelier);
        radio(atelier);
        allonge(atelier);
        consentement(atelier);
        operation(atelier);
        autoclave(atelier);
        centrifugeuse(atelier);
    }

    // --- outils ----------------------------------------------------------------------------------------------------

    private static Scene monter(Atelier atelier, String nom) {
        return atelier.scene(nom)
                .serveur("la salle d'hôpital, sous courant", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    ScenesMedecin.remettre(lieu.joueur());
                    lieu.joueur().getInventory().clearContent();
                    BlockPos o = lieu.origine();
                    HopitalScene.construire(lieu.monde(), o);
                    // Les sources d'énergie créatives des essais ne se montrent pas : le courant est donné à chaque tic.
                    lieu.monde().setBlock(o.offset(HopitalScene.SOURCE), Blocks.AIR.defaultBlockState(), 3);
                    lieu.monde().setBlock(o.offset(HopitalScene.SOURCE_AUTOCLAVE), Blocks.AIR.defaultBlockState(), 3);
                    courant = true;
                    lieu.tenir(monde -> {
                        if (!courant) {
                            return;
                        }
                        var coffret = HopitalScene.coffret(monde, o);
                        if (coffret != null) {
                            coffret.energy().receiveEnergy(200, false);
                        }
                        var autoclave = HopitalScene.autoclave(monde, o);
                        if (autoclave != null) {
                            autoclave.energy().receiveEnergy(200, false);
                        }
                    });
                })
                .pause(3000);
    }

    private static Scene couper(Scene scene) {
        return scene.serveur("courant coupé", lieu -> {
            courant = false;
            var coffret = HopitalScene.coffret(lieu.monde(), lieu.origine());
            coffret.drainEnergy(Integer.MAX_VALUE);
        });
    }

    private static void role(ServerPlayer j, String id) {
        RoleSavedData.get(j.server).book().assign(j.getUUID(), id);
    }

    private static JoueurDeTest maelle(Lieu lieu, Vec3 rel, float yaw) {
        JoueurDeTest m = ScenesEconomie.figurant(lieu, MAELLE, rel, yaw, true);
        ScenesMedecin.remettre(m.joueur());
        lieu.tenir(monde -> {
            if (m.connecte()) {
                m.joueur().doTick();
            }
        });
        return m;
    }

    private static ServerPlayer maelle(Lieu lieu) {
        return lieu.serveur().getPlayerList().getPlayerByName(MAELLE);
    }

    private static void blessure(ServerPlayer j, EnumPlayerPart part, WoundKind kind, int a) {
        BodyWounds.add(j, new Wound(part, kind, j.server.overworld().getGameTime(), a, 0));
    }

    private static ItemStack hopital(String nom, int nombre) {
        var item = BuiltInRegistries.ITEM.get(new ResourceLocation("hospitals", nom));
        if (item == net.minecraft.world.item.Items.AIR) {
            throw new IllegalStateException("objet absent : hospitals:" + nom);
        }
        return new ItemStack(item, nombre);
    }

    private static OperationType interne() {
        return OperationTypes.all().stream().filter(t -> t.treats() == OperationType.Treats.INTERNAL_BLEEDING)
                .findFirst().orElseThrow();
    }

    private static void allonger(ServerPlayer p, BlockPos table) {
        if (!LyingService.lie(p, table, LyingService.yawFor(p.serverLevel().getBlockState(table), p),
                LyingService.Cause.TABLE)) {
            throw new IllegalStateException("impossible d'allonger " + p.getGameProfile().getName());
        }
    }

    /** Robin, debout sur la dalle, à la position relative donnée. */
    private static void debout(Lieu lieu, double x, double z) {
        ServerPlayer robin = lieu.joueur();
        robin.setGameMode(GameType.SURVIVAL);
        robin.getAbilities().flying = false;
        robin.onUpdateAbilities();
        robin.setNoGravity(false);
        robin.setDeltaMovement(Vec3.ZERO);
        Vec3 ou = lieu.v(x, 0, z);
        robin.teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 0F, 20F);
    }

    /** Clic droit vrai, avec ce qui est tenu, sur la face nord du bloc. */
    private static Scene toucher(Scene scene, BlockPos relatif) {
        return scene.client("clic droit " + relatif.toShortString(), mc -> FilmTournage.clicDroit(mc,
                scene.lieu().p(relatif.getX(), relatif.getY(), relatif.getZ()), Direction.NORTH));
    }

    private static void clicEnLair(Minecraft mc) {
        try {
            Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** La barre d'action seule, sur la scène nue. */
    private static void barre(Minecraft mc) {
        WikiStudio.ath(mc, true);
        WikiStudio.elements(VanillaGuiOverlay.RECORD_OVERLAY);
        WikiStudio.reticule(false);
        mc.gameRenderer.setRenderHand(false);
    }

    private static void deposer(Minecraft mc, Predicate<ItemStack> voulu) {
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() && voulu.test(slot.getItem())) {
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot.index, 0,
                        ClickType.QUICK_MOVE, mc.player);
            }
        }
    }

    /** Deux seringues en pile : prises, puis une posée (clic droit) dans chacune des deux cases d'entrée. */
    private static void uneParCase(Minecraft mc) {
        int menu = mc.player.containerMenu.containerId;
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() && !slot.getItem().isEmpty()) {
                mc.gameMode.handleInventoryMouseClick(menu, slot.index, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(menu, 0, 1, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(menu, 1, 1, ClickType.PICKUP, mc.player);
                return;
            }
        }
        throw new IllegalStateException("aucune seringue dans l'inventaire");
    }

    /** Le bouton « Lancer » de l'écran d'un appareil, par le vrai clic de l'écran. */
    private static void lancer(Minecraft mc) {
        AbstractContainerScreen<?> e = (AbstractContainerScreen<?>) mc.screen;
        e.mouseClicked(e.getGuiLeft() + 88, e.getGuiTop() + 92, 0);
    }

    private static Scene infobulle(Scene scene, String nom, java.util.function.Supplier<ItemStack> pile) {
        return scene.ouvrir("infobulle " + nom, () -> new ScenesElectricite.Infobulle(pile.get()))
                .pause(400)
                .prise(nom)
                .fermer();
    }

    // --- le coffret -------------------------------------------------------------------------------------------------

    private static void coffret(Atelier atelier) {
        Scene s = monter(atelier, "coffret")
                .camera(new Vec3(1.9, 1.7, 5.2), new Vec3(0.5, 0.5, 7.0))
                .repereBloc("voyant", COFFRET, 0.5, 0.75, 0.0)
                .prise("coffret-marche")
                .client("barre d'action seule", ScenesMedecinHopital::barre);
        toucher(s, COFFRET)
                .pause(700)
                .prise("coffret-message");
        couper(s)
                .pause(2500)
                .client("barre vidée", mc -> WikiStudio.ath(mc, false))
                .pause(300)
                .prise("coffret-coupe")
                .client("barre d'action seule", ScenesMedecinHopital::barre);
        toucher(s, COFFRET)
                .pause(700)
                .prise("coffret-message-coupe");
    }

    private static void salle(Atelier atelier) {
        monter(atelier, "salle")
                .camera(new Vec3(-0.4, 2.9, -0.4), new Vec3(0.2, 0.6, 4.6))
                .repereBloc("support", HopitalScene.SUPPORT, 0.5, 1.0, 0.5)
                .repereBloc("radio", RADIO, 0.5, 1.0, 0.5)
                .repereBloc("negatoscope", NEGATOSCOPE, 0.5, 0.5, 0.5)
                .repereBloc("table", TABLE, 0.5, 0.8, 0.5)
                .repereBloc("anesthesie", HopitalScene.ANESTHESIE, 0.5, 1.0, 0.5)
                .prise("salle");
    }

    // --- radiographie, cliché, négatoscope --------------------------------------------------------------------------

    private static void radio(Atelier atelier) {
        Scene s = monter(atelier, "radio")
                .serveur("Maelle devant le support, deux fractures dont une cachée ; Robin est le médecin", lieu -> {
                    JoueurDeTest m = maelle(lieu, new Vec3(-2.5, 0, 3.4), 180F);
                    blessure(m.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE, 0);
                    blessure(m.joueur(), EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN);
                    role(lieu.joueur(), RoleBook.DOCTOR_ROLE_ID);
                })
                .camera(new Vec3(0.4, 1.9, 0.6), new Vec3(-1.8, 0.9, 4.0))
                .pause(800)
                .repereMonde("patient", new Vec3(-2.5, 1.2, 3.4))
                .repereBloc("support", HopitalScene.SUPPORT, 0.5, 1.0, 0.5)
                .repereBloc("machine", RADIO, 0.5, 0.9, 0.5)
                .prise("radio-pose")
                .camera(new Vec3(-0.5, 1.7, 2.0), new Vec3(-0.5, 0.6, 4.5));
        toucher(s, RADIO)
                .attendre("le cliché est dans l'inventaire", () -> Minecraft.getInstance().player.getInventory().items
                        .stream().anyMatch(i -> i.is(HospitalRegistry.CLICHE.get())), 15_000);
        infobulle(s, "cliche-infobulle", () -> Minecraft.getInstance().player.getInventory().items.stream()
                .filter(i -> i.is(HospitalRegistry.CLICHE.get())).findFirst().orElseThrow().copy())
                .serveur("le cliché en main", lieu -> {
                    var inv = lieu.joueur().getInventory();
                    int ou = inv.findSlotMatchingItem(inv.items.stream()
                            .filter(i -> i.is(HospitalRegistry.CLICHE.get())).findFirst().orElseThrow());
                    if (ou != 0) {
                        ItemStack pile = inv.removeItemNoUpdate(ou);
                        inv.setItem(0, pile);
                    }
                    inv.selected = 0;
                })
                .camera(new Vec3(0.5, 2.6, -1.0), new Vec3(0.5, 6.0, 2.0))
                .attendre("cliché en main", () -> Minecraft.getInstance().player.getMainHandItem()
                        .is(HospitalRegistry.CLICHE.get()))
                .client("clic droit en l'air", ScenesMedecinHopital::clicEnLair)
                .attendre("le cliché en grand", () -> Minecraft.getInstance().screen instanceof ClicheScreen)
                .pause(600)
                .prise("cliche-grand")
                .fermer()
                .camera(new Vec3(0.5, 1.6, 2.2), new Vec3(0.5, 1.5, 4.5));
        toucher(s, NEGATOSCOPE)
                .pause(1500)
                .prise("negatoscope-allume");
        couper(s)
                .pause(2500)
                .prise("negatoscope-eteint")
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    ScenesMedecin.remettre(lieu.joueur());
                });
    }

    // --- la table d'opération ---------------------------------------------------------------------------------------

    private static void allonge(Atelier atelier) {
        monter(atelier, "allonge")
                .serveur("Maelle allongée sur la table", lieu -> {
                    JoueurDeTest m = maelle(lieu, new Vec3(2.5, 0, 3.4), 0F);
                    allonger(m.joueur(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()));
                })
                .camera(new Vec3(0.6, 2.4, 2.0), new Vec3(2.7, 0.8, 4.5))
                .pause(1500)
                .prise("allonge")
                .serveur("rangement", lieu -> ScenesEconomie.quitterFigurants());
    }

    private static void consentement(Atelier atelier) {
        monter(atelier, "consentement")
                .serveur("Robin, blessé, allongé ; Maelle est la médecin", lieu -> {
                    JoueurDeTest m = maelle(lieu, new Vec3(1.0, 0, 3.4), -45F);
                    role(m.joueur(), RoleBook.DOCTOR_ROLE_ID);
                    role(lieu.joueur(), RoleBook.POLICE_ROLE_ID);
                    debout(lieu, 2.5, 3.2);
                    blessure(lieu.joueur(), EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0);
                    allonger(lieu.joueur(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()));
                })
                .pause(1500)
                .serveur("la proposition", lieu -> constat("proposition : "
                        + OperationService.offer(maelle(lieu), lieu.joueur(), interne())))
                .attendre("le consentement s'affiche", () -> Minecraft.getInstance().screen instanceof ConsentScreen)
                .pause(1200)
                .prise("consentement")
                .client("accepter", mc -> {
                    ConsentScreen e = (ConsentScreen) mc.screen;
                    var b = e.layout().accept();
                    e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
                })
                .attendre("endormi", () -> Minecraft.getInstance().player
                        .hasEffect(HospitalRegistry.ANAESTHETISED.get()))
                .client("interface du jeu", mc -> {
                    mc.gui.getChat().clearMessages(false);
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(false);
                })
                .pause(2500)
                .prise("sous-anesthesie")
                .serveur("Maelle termine l'opération", lieu -> {
                    for (String i : new String[] {"surgicalmarker", "scalpel", "retractor", "forceps",
                        "surgicalscissors"}) {
                        OperationService.useInstrument(maelle(lieu), hopital(i, 1));
                    }
                })
                .attendre("réveillé", () -> !Minecraft.getInstance().player
                        .hasEffect(HospitalRegistry.ANAESTHETISED.get()))
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    ScenesMedecin.remettre(lieu.joueur());
                });
    }

    private static void operation(Atelier atelier) {
        Scene s = monter(atelier, "operation")
                .serveur("Maelle, blessée, allongée ; Robin est le médecin", lieu -> {
                    role(lieu.joueur(), RoleBook.DOCTOR_ROLE_ID);
                    JoueurDeTest m = maelle(lieu, new Vec3(2.5, 0, 3.4), 0F);
                    blessure(m.joueur(), EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0);
                    allonger(m.joueur(), lieu.p(TABLE.getX(), TABLE.getY(), TABLE.getZ()));
                })
                .camera(new Vec3(3.8, 1.8, 1.8), new Vec3(4.3, 0.7, 4.5))
                .pause(1000);
        toucher(s, HopitalScene.ANESTHESIE)
                .pause(1000)
                .serveur("Maelle accepte", lieu -> ScenesEconomie.figurant(MAELLE)
                        .envoyer(new OperationPackets.Consent(true)))
                .attendre("la fiche s'ouvre", () -> Minecraft.getInstance().screen instanceof OperationScreen)
                .pause(800)
                .prise("operation-fiche-debut")
                .fermer()
                .serveur("premier instrument", lieu -> OperationService.useInstrument(lieu.joueur(),
                        hopital("surgicalmarker", 1)))
                .pause(1000);
        toucher(s, HopitalScene.ANESTHESIE)
                .attendre("la fiche", () -> Minecraft.getInstance().screen instanceof OperationScreen)
                .pause(800)
                .prise("operation-fiche")
                .fermer()
                .client("barre d'action seule", ScenesMedecinHopital::barre)
                .serveur("un mauvais instrument", lieu -> OperationService.useInstrument(lieu.joueur(),
                        hopital("forceps", 1)))
                .pause(700)
                .prise("operation-mauvais")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false));
        couper(s)
                .pause(2000)
                .ouvrir("fiche sans courant", OperationScreen::new)
                .pause(800)
                .prise("operation-suspendue")
                .fermer()
                .serveur("le courant revient", lieu -> courant = true)
                .pause(3000)
                .serveur("la suite dans l'ordre", lieu -> {
                    for (String i : new String[] {"scalpel", "retractor", "forceps", "surgicalscissors"}) {
                        OperationService.useInstrument(lieu.joueur(), hopital(i, 1));
                    }
                })
                .pause(1000);
        infobulle(s, "instrument-sale", () -> {
            ItemStack pile = hopital("scalpel", 1);
            Sterility.markDirty(pile);
            return pile;
        });
        infobulle(s, "instrument-sterile", () -> hopital("scalpel", 1))
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    ScenesMedecin.remettre(lieu.joueur());
                });
    }

    // --- l'autoclave ------------------------------------------------------------------------------------------------

    private static void autoclave(Atelier atelier) {
        Scene s = monter(atelier, "autoclave")
                .camera(new Vec3(5.6, 1.9, 1.4), new Vec3(8.2, 0.7, 4.5))
                .repereBloc("autoclave", AUTOCLAVE, 0.5, 1.0, 0.5)
                .repereBloc("reservoir", HopitalScene.RESERVOIR, 0.5, 1.0, 0.5)
                .prise("autoclave-bloc")
                .serveur("trois instruments sales, pas d'eau", lieu -> {
                    var a = HopitalScene.autoclave(lieu.monde(), lieu.origine());
                    String[] noms = {"scalpel", "forceps", "retractor"};
                    for (int i = 0; i < noms.length; i++) {
                        ItemStack pile = hopital(noms[i], 1);
                        Sterility.markDirty(pile);
                        a.inventory().setStackInSlot(i, pile);
                    }
                })
                .camera(new Vec3(6.5, 1.6, 2.2), new Vec3(6.5, 0.5, 4.5));
        toucher(s, AUTOCLAVE)
                .attendre("écran de l'autoclave", () -> Minecraft.getInstance().screen instanceof
                        AbstractContainerScreen<?>)
                .pause(800)
                .prise("autoclave-sans-eau")
                .serveur("de l'eau potable", lieu -> HopitalScene.autoclave(lieu.monde(), lieu.origine()).waterTank()
                        .fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1000), IFluidHandler.FluidAction.EXECUTE))
                .pause(6000)
                .prise("autoclave-marche")
                .fermer();
    }

    // --- la centrifugeuse et le purificateur ------------------------------------------------------------------------

    private static void centrifugeuse(Atelier atelier) {
        Scene s = monter(atelier, "centrifugeuse")
                .serveur("Robin médecin, une poche de sang et quatre seringues vides", lieu -> {
                    role(lieu.joueur(), RoleBook.DOCTOR_ROLE_ID);
                    var inv = lieu.joueur().getInventory();
                    inv.setItem(9, hopital("bloodbagopositive", 1));
                    inv.setItem(10, hopital("empty_syringe", 4));
                })
                .camera(new Vec3(-4.6, 1.8, 1.6), new Vec3(-5.0, 0.6, 4.5))
                .repereBloc("centrifugeuse", CENTRIFUGEUSE, 0.5, 0.9, 0.5)
                .repereBloc("purificateur", PURIFICATEUR, 0.5, 0.9, 0.5)
                .prise("sang-bloc")
                .camera(new Vec3(-4.5, 1.6, 2.2), new Vec3(-4.5, 0.4, 4.5));
        toucher(s, CENTRIFUGEUSE)
                .attendre("écran de la centrifugeuse", () -> Minecraft.getInstance().screen instanceof StationScreen)
                .client("charger", mc -> deposer(mc, p -> !p.isEmpty()))
                .pause(900)
                .prise("centrifugeuse-pret")
                .client("Lancer", ScenesMedecinHopital::lancer)
                .pause(6000)
                .prise("centrifugeuse-marche")
                .fermer()
                .serveur("deux seringues mélangées", lieu -> {
                    var inv = lieu.joueur().getInventory();
                    inv.clearContent();
                    inv.setItem(9, hopital("syringe_blood_mixed", 2));
                })
                .camera(new Vec3(-5.5, 1.6, 2.2), new Vec3(-5.5, 0.4, 4.5));
        toucher(s, PURIFICATEUR)
                .attendre("écran du purificateur", () -> Minecraft.getInstance().screen instanceof StationScreen)
                .client("une seringue par case", ScenesMedecinHopital::uneParCase)
                .pause(900)
                .prise("purificateur-pret")
                .fermer()
                .serveur("rangement", lieu -> ScenesMedecin.remettre(lieu.joueur()));
    }
}
