package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.bloc;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.JobBenchBlock;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundsService;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordService;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.medical.record.client.RecordLayout;
import dev.oneforallsurvival.medical.record.client.RecordScreen;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.medical.client.CareScreen;
import dev.oneforallsurvival.medical.client.DiagnosisScreen;
import dev.oneforallsurvival.medical.client.DownedMarkersClient;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le chapitre « Médecin » du wiki (lot M1) : le bandage de fortune posé par l'écran de soin, sur soi puis sur autrui
 * (Maelle, joueuse simulée, accroupi), et le blessé après une grosse chute (vraie répartition de First Aid, plancher et
 * effet « Blessé »). Les clics sont les vrais : le clic droit du jeu ({@code startUseItem}) ouvre l'écran, le clic sur
 * une partie passe par {@code CareScreen.mouseClicked}. Le joueur de l'atelier (Robin) est opérateur : les gestes
 * ouverts à tous ne dépendent pas de son rôle.
 */
public final class ScenesMedecin implements Chapitre {

    private static final ResourceLocation BANDAGE = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    private static final String MAELLE = "Maelle";

    @Override
    public String id() {
        return "medecin";
    }

    @Override
    public void scenes(Atelier atelier) {
        soigner(atelier);
        autrui(atelier);
        blesse(atelier);
        aterre(atelier);
        repere(atelier);
        releve(atelier);
        defibrillateur(atelier);
        stethoscope(atelier);
        paillasse(atelier);
        dossier(atelier);
        sang(atelier);
        saignement(atelier);
        fracture(atelier);
        infection(atelier);
        pilules(atelier);
        ScenesMedecinHopital.scenes(atelier);
        ScenesMedecinSejour.scenes(atelier);
    }

    // --- outils ----------------------------------------------------------------------------------------------------

    /** Le vrai clic droit du jeu (main tenue, rien de visé). */
    private static void clicDroit(Minecraft mc) {
        try {
            Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Robin au sol, en survie, à la position relative donnée, le regard {@code yaw}/{@code pitch}. */
    private static void auSol(Lieu lieu, Vec3 rel, float yaw, float pitch) {
        ServerPlayer robin = lieu.joueur();
        robin.setGameMode(GameType.SURVIVAL);
        robin.getAbilities().flying = false;
        robin.onUpdateAbilities();
        robin.setNoGravity(false);
        robin.setDeltaMovement(Vec3.ZERO);
        Vec3 ou = lieu.v(rel.x, rel.y, rel.z);
        robin.teleportTo(lieu.monde(), ou.x, ou.y, ou.z, yaw, pitch);
    }

    private static void bandages(ServerPlayer joueur, int nombre) {
        joueur.getInventory().clearContent();
        joueur.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.get(BANDAGE), nombre));
        joueur.getInventory().selected = 0;
    }

    /** Toutes les parties au maximum, puis les blessures de la démonstration. */
    private static void blesser(net.minecraft.world.entity.player.Player cible) {
        for (PartState s : FirstAidBody.parts(cible)) {
            FirstAidBody.set(cible, s.part(), s.max());
        }
        FirstAidBody.set(cible, EnumPlayerPart.LEFT_ARM, 1f);
        FirstAidBody.set(cible, EnumPlayerPart.RIGHT_LEG, 1.5f);
        FirstAidBody.set(cible, EnumPlayerPart.HEAD, 3f);
        FirstAidBody.set(cible, EnumPlayerPart.LEFT_FOOT, 3.5f);
    }

    private static void soigne(net.minecraft.world.entity.player.Player cible) {
        for (PartState s : FirstAidBody.parts(cible)) {
            FirstAidBody.set(cible, s.part(), s.max());
        }
        if (cible instanceof ServerPlayer sp) {
            WoundEvents.update(sp);
        }
    }

    private static boolean ecranSoin(Minecraft mc) {
        return mc.screen instanceof CareScreen e && e.layout() != null;
    }

    private static CareScreen soin(Minecraft mc) {
        if (mc.screen instanceof CareScreen e) {
            return e;
        }
        throw new IllegalStateException("écran de soin absent : " + mc.screen);
    }

    /** Le centre d'une partie du corps de l'écran de soin, en pixels d'interface. */
    private static double[] centre(Minecraft mc, EnumPlayerPart partie) {
        var b = soin(mc).layout().figure().get(partie);
        return new double[] {b.x() + b.w() / 2.0, b.y() + b.h() / 2.0};
    }

    /** Clique la partie par le vrai chemin de l'écran. */
    private static void cliquer(Minecraft mc, EnumPlayerPart partie) {
        double[] c = centre(mc, partie);
        soin(mc).mouseClicked(c[0], c[1], 0);
    }

    // --- le bandage de fortune sur soi -----------------------------------------------------------------------------

    private void soigner(Atelier atelier) {
        atelier.scene("soigner")
                .serveur("Robin au sol, bras gauche et jambe droite blessés, huit bandages en main", lieu -> {
                    ile(lieu);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, -8F);
                    ServerPlayer j = lieu.joueur();
                    bandages(j, 8);
                    blesser(j);
                })
                .attendre("client au sol, bandages en main", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.player != null && mc.player.onGround() && mc.player.getMainHandItem().is(
                            BuiltInRegistries.ITEM.get(BANDAGE)) && Math.abs(mc.player.getXRot() + 8F) < 1F;
                })
                .echelle(2)
                .client("clic droit", mc -> clicDroit(mc))
                .attendre("écran de soin", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("bras", mc -> centre(mc, EnumPlayerPart.LEFT_ARM))
                .repereInterface("tete", mc -> centre(mc, EnumPlayerPart.HEAD))
                .repereInterface("jambe", mc -> centre(mc, EnumPlayerPart.RIGHT_LEG))
                .prise("soigner-ecran")
                .client("clic sur le bras gauche", mc -> cliquer(mc, EnumPlayerPart.LEFT_ARM))
                .attendre("soin en cours", () -> Minecraft.getInstance().screen instanceof CareScreen e
                        && e.state().running())
                .pause(1200)
                .prise("soigner-en-cours")
                .attendre("soin fini, écran fermé", () -> !(Minecraft.getInstance().screen instanceof CareScreen), 15_000)
                .serveur("bras gauche à 2, un bandage de moins", lieu -> {
                    ServerPlayer j = lieu.joueur();
                    float bras = FirstAidBody.part(j, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
                    int reste = j.getMainHandItem().getCount();
                    constat("bras gauche après le bandage : " + bras + ", bandages : " + reste);
                    if (Math.abs(bras - 2f) > 1e-4f || reste != 7) {
                        throw new IllegalStateException("bras " + bras + " (2 attendu), pile " + reste + " (7 attendue)");
                    }
                })
                .pause(600)
                .client("deuxième bandage sur le même bras", mc -> clicDroit(mc))
                .attendre("écran de soin, bras gauche grisé", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("bras", mc -> centre(mc, EnumPlayerPart.LEFT_ARM))
                .prise("soigner-plafond")
                .client("fermer", mc -> soin(mc).onClose())
                .serveur("rangement", lieu -> soigne(lieu.joueur()));
    }

    // --- le bandage de fortune sur autrui ---------------------------------------------------------------------------

    private void autrui(Atelier atelier) {
        atelier.scene("autrui")
                .serveur("Robin et Maelle face à face, Maelle blessée, huit bandages en main", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.0), 180F, true);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 12F);
                    ServerPlayer j = lieu.joueur();
                    bandages(j, 8);
                    blesser(maelle.joueur());
                })
                .client("accroupi", mc -> mc.options.keyShift.setDown(true))
                .attendre("Robin accroupi, bandages en main", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.player != null && mc.player.isShiftKeyDown() && mc.player.getMainHandItem().is(
                            BuiltInRegistries.ITEM.get(BANDAGE));
                })
                .client("main et réticule, rien d'autre", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.CROSSHAIR);
                    WikiStudio.reticule(true);
                })
                .pause(1200)
                .prise("autrui-geste")
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .pause(300)
                .client("clic droit sur Maelle", mc -> clicDroit(mc))
                .attendre("écran de soin de Maelle", () -> ecranSoin(Minecraft.getInstance())
                        && ((CareScreen) Minecraft.getInstance().screen).opening().patientName().equals(MAELLE))
                .pause(600)
                .repereInterface("bras", mc -> centre(mc, EnumPlayerPart.LEFT_ARM))
                .prise("autrui-ecran")
                .client("fermer, debout", mc -> {
                    soin(mc).onClose();
                    mc.options.keyShift.setDown(false);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    soigne(lieu.joueur());
                });
    }

    // --- le blessé ---------------------------------------------------------------------------------------------------

    private void blesse(Atelier atelier) {
        atelier.scene("blesse")
                .serveur("Robin tombe de très haut : First Aid répartit, le plancher le garde en vie", lieu -> {
                    ile(lieu);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 10F);
                    ServerPlayer j = lieu.joueur();
                    bandages(j, 8);
                    for (PartState s : FirstAidBody.parts(j)) {
                        FirstAidBody.set(j, s.part(), s.max());
                    }
                    j.removeAllEffects();
                    j.causeFallDamage(45F, 1F, j.damageSources().fall());
                    WoundEvents.update(j);
                    constat("après la chute : vivant " + j.isAlive() + ", blessé " + WoundEvents.isWounded(j));
                })
                .attendre("effet Blessé vu du client", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.player != null && mc.player.hasEffect(MedicalRegistry.WOUNDED.get());
                })
                .serveur("la cécité de First Aid retirée pour la prise (à chaque tic)", lieu -> lieu.tenir(monde -> {
                    lieu.joueur().removeEffect(MobEffects.BLINDNESS);
                    lieu.joueur().removeEffect(MobEffects.DARKNESS);
                }))
                .pause(1500)
                .client("interface complète, sans la main", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(false);
                    mc.gameRenderer.setRenderHand(false);
                })
                .echelle(3)
                .pause(800)
                .prise("blesse-hud")
                .echelle(2)
                .client("inventaire : les effets", mc -> mc.setScreen(new InventoryScreen(mc.player)))
                .attendre("inventaire", () -> Minecraft.getInstance().screen instanceof InventoryScreen)
                .pause(800)
                .prise("blesse-effets")
                .client("fermer", WikiStudio::fermerEcran)
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("rangement : soigné", lieu -> {
                    lieu.joueur().removeAllEffects();
                    soigne(lieu.joueur());
                });
    }

    // --- à terre (lot M2) --------------------------------------------------------------------------------------------

    /** Rend à Robin un état neuf : relevé, sans effet, vie pleine, rôle d'origine, vue à la première personne. */
    static void remettre(ServerPlayer j) {
        if (DownedService.isDowned(j)) {
            DownedService.revive(j, DownedService.Revival.STAFF);
        }
        MedicalEffects.remove(j, MedicalRegistry.CONVALESCENT.get());
        MedicalEffects.remove(j, MedicalRegistry.WOUNDED.get());
        MedicalEffects.remove(j, MedicalRegistry.CLEAN_HANDS.get());
        j.removeAllEffects();
        WoundsService.cure(j, w -> true);
        soigne(j);
        RoleSavedData.get(j.server).book().assign(j.getUUID(), RoleBook.DEFAULT_ROLE_ID);
    }

    private static void medecin(ServerPlayer j) {
        RoleSavedData.get(j.server).book().assign(j.getUUID(), RoleBook.DOCTOR_ROLE_ID);
    }

    /** Fait tiquer la joueuse simulée : sans cela, sa pose (couchée ou debout) n'est jamais recalculée. */
    private static void tiquer(Lieu lieu, JoueurDeTest j) {
        lieu.tenir(monde -> {
            if (j.connecte()) {
                j.joueur().doTick();
            }
        });
    }

    private static boolean maellePose(Minecraft mc, boolean couchee) {
        return mc.level != null && mc.level.players().stream()
                .anyMatch(p -> MAELLE.equals(p.getGameProfile().getName()) && (p.getPose() == Pose.SWIMMING) == couchee);
    }

    /**
     * Robin est mis à terre : ce que voit le joueur (bandeau et temps), vu de derrière (il rampe), la liste des effets,
     * puis le relevage et la convalescence.
     */
    private void aterre(Atelier atelier) {
        atelier.scene("aterre")
                .serveur("Robin au sol, vie pleine, mis à terre", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 14F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    // Ce que laisse un coup mortel : tête et torse au plancher, quelques parties touchées.
                    FirstAidBody.set(j, EnumPlayerPart.HEAD, 1f);
                    FirstAidBody.set(j, EnumPlayerPart.BODY, 1f);
                    FirstAidBody.set(j, EnumPlayerPart.LEFT_ARM, 0.5f);
                    FirstAidBody.set(j, EnumPlayerPart.RIGHT_LEG, 1f);
                    DownedService.knockDown(j, null, j.damageSources().generic());
                    constat("Robin à terre : " + DownedService.isDowned(j));
                    if (!DownedService.isDowned(j)) {
                        throw new IllegalStateException("Robin n'est pas à terre");
                    }
                })
                .attendre("effet À terre vu du client", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.player != null && mc.player.hasEffect(MedicalRegistry.DOWNED.get());
                })
                .serveur("la cécité de First Aid retirée pour la prise (à chaque tic)", lieu -> lieu.tenir(monde -> {
                    lieu.joueur().removeEffect(MobEffects.BLINDNESS);
                    lieu.joueur().removeEffect(MobEffects.DARKNESS);
                }))
                .pause(1500)
                .client("interface complète, sans la main", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(false);
                    mc.gameRenderer.setRenderHand(false);
                })
                .echelle(2)
                .pause(1000)
                .prise("aterre-hud")
                .client("vue de derrière", mc -> {
                    WikiStudio.ath(mc, false);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                })
                .pause(1000)
                .prise("aterre-ramper")
                .client("vue normale, inventaire : les effets", mc -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.setScreen(new InventoryScreen(mc.player));
                })
                .attendre("inventaire", () -> Minecraft.getInstance().screen instanceof InventoryScreen)
                .pause(800)
                .prise("aterre-effets")
                .client("fermer", WikiStudio::fermerEcran)
                .client("interface : la barre d'action seule", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.RECORD_OVERLAY, VanillaGuiOverlay.HOTBAR);
                })
                .serveur("Robin est relevé (équipe)", lieu -> DownedService.revive(lieu.joueur(),
                        DownedService.Revival.STAFF))
                .attendre("effet Convalescence vu du client", () -> Minecraft.getInstance().player != null
                        && Minecraft.getInstance().player.hasEffect(MedicalRegistry.CONVALESCENT.get()))
                .pause(600)
                .prise("aterre-releve")
                .client("interface masquée, inventaire : la convalescence", mc -> {
                    WikiStudio.ath(mc, false);
                    mc.setScreen(new InventoryScreen(mc.player));
                })
                .attendre("inventaire", () -> Minecraft.getInstance().screen instanceof InventoryScreen)
                .pause(800)
                .prise("convalescence-effets")
                .client("fermer", WikiStudio::fermerEcran)
                .serveur("rangement", lieu -> remettre(lieu.joueur()));
    }

    /** Le repère des médecins : colonne et icône dans le champ, icône au bord quand le blessé est hors champ, alerte au chat. */
    private void repere(Atelier atelier) {
        atelier.scene("repere")
                .serveur("Robin médecin, Maelle debout à 10 blocs", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(4.5, 0, 9.0), 180F, true);
                    remettre(maelle.joueur());
                    tiquer(lieu, maelle);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), -25F, 6F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                })
                .attendre("Robin face à Maelle", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return mc.player != null && mc.player.onGround() && Math.abs(mc.player.getYRot() + 25F) < 1F;
                })
                .client("chat visible, interface complète, sans la main", mc -> {
                    mc.gui.getChat().clearMessages(false);
                    mc.options.chatVisibility().set(ChatVisiblity.FULL);
                    mc.options.broadcastOptions();
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(true);
                    mc.gameRenderer.setRenderHand(false);
                })
                .echelle(2)
                .pause(1500)
                .serveur("Maelle est mise à terre par un joueur", lieu -> {
                    ServerPlayer m = lieu.monde().getServer().getPlayerList().getPlayers().stream()
                            .filter(p -> MAELLE.equals(p.getGameProfile().getName())).findFirst().orElseThrow();
                    DownedService.knockDown(m, null, m.damageSources().generic());
                })
                .attendre("repère reçu", () -> !DownedMarkersClient.markers().isEmpty())
                .pause(1800)
                .prise("repere-champ")
                .serveur("Robin se tourne : Maelle est derrière", lieu -> {
                    ServerPlayer j = lieu.joueur();
                    Vec3 ou = lieu.v(0.5, 0, 0.5);
                    j.teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 150F, 3F);
                })
                .attendre("Robin tourné", () -> Math.abs(Minecraft.getInstance().player.getYRot() - 150F) < 1F)
                .pause(1500)
                .prise("repere-bord")
                .client("chat remis", mc -> {
                    mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
                    mc.options.broadcastOptions();
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    /** Le médecin relève Maelle à mains nues : accroupi, mains vides, clic droit, dix secondes. */
    private void releve(Atelier atelier) {
        atelier.scene("releve")
                .serveur("Robin médecin et Maelle à terre à ses pieds", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.6), 180F, true);
                    remettre(maelle.joueur());
                    tiquer(lieu, maelle);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 32F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                    DownedService.knockDown(maelle.joueur(), null, maelle.joueur().damageSources().generic());
                })
                .attendre("Maelle couchée", () -> maellePose(Minecraft.getInstance(), true))
                .client("accroupi, mains vides, le réticule seul", mc -> {
                    mc.options.keyShift.setDown(true);
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.CROSSHAIR, VanillaGuiOverlay.RECORD_OVERLAY);
                    WikiStudio.reticule(true);
                })
                .echelle(2)
                .attendre("Robin accroupi", () -> Minecraft.getInstance().player.isShiftKeyDown())
                .pause(1200)
                .prise("releve-geste")
                .client("clic droit sur Maelle", ScenesMedecin::clicDroit)
                .pause(5200)
                .prise("releve-en-cours")
                .attendre("Maelle debout", () -> maellePose(Minecraft.getInstance(), false), 20_000)
                .serveur("Robin lève les yeux", lieu -> {
                    Vec3 ou = lieu.v(0.5, 0, 0.5);
                    lieu.joueur().teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 0F, 8F);
                })
                .pause(600)
                .prise("releve-fait")
                .client("debout, interface masquée", mc -> {
                    mc.options.keyShift.setDown(false);
                    WikiStudio.ath(mc, false);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    /** Le défibrillateur : en main, puis le choc sur Maelle (accroupi ou non). */
    private void defibrillateur(Atelier atelier) {
        atelier.scene("defibrillateur")
                .serveur("Robin médecin, défibrillateur chargé en main, Maelle à terre à ses pieds", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.6), 180F, true);
                    remettre(maelle.joueur());
                    tiquer(lieu, maelle);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 32F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                    ItemStack defib = new ItemStack(MedicalRegistry.DEFIBRILLATOR.get());
                    ItemBattery.store(defib, MedicalConfig.defibCapacity(), MedicalConfig.defibCapacity());
                    j.getInventory().setItem(0, defib);
                    j.getInventory().selected = 0;
                    DownedService.knockDown(maelle.joueur(), null, maelle.joueur().damageSources().generic());
                })
                .attendre("Maelle couchée, défibrillateur en main", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return maellePose(mc, true) && mc.player.getMainHandItem().is(MedicalRegistry.DEFIBRILLATOR.get());
                })
                .client("main et réticule, le reste caché", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.CROSSHAIR, VanillaGuiOverlay.RECORD_OVERLAY,
                            VanillaGuiOverlay.HOTBAR);
                    WikiStudio.reticule(true);
                })
                .echelle(2)
                .pause(1200)
                .prise("defibrillateur-geste")
                .client("clic droit sur Maelle", ScenesMedecin::clicDroit)
                .attendre("Maelle debout", () -> maellePose(Minecraft.getInstance(), false), 20_000)
                .serveur("Robin lève les yeux", lieu -> {
                    Vec3 ou = lieu.v(0.5, 0, 0.5);
                    lieu.joueur().teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 0F, 8F);
                })
                .pause(400)
                .prise("defibrillateur-choc")
                .serveur("charge restante", lieu -> {
                    int reste = dev.oneforallsurvival.medical.DefibrillatorItem.stored(lieu.joueur().getMainHandItem());
                    constat("charge après un choc : " + reste);
                    if (reste != MedicalConfig.defibCapacity() - MedicalConfig.defibCost()) {
                        throw new IllegalStateException("charge " + reste);
                    }
                })
                .client("interface masquée", mc -> WikiStudio.ath(mc, false))
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    /** Le stéthoscope : la fiche de diagnostic du médecin sur Maelle à terre, blessée et sous effets. */
    private void stethoscope(Atelier atelier) {
        atelier.scene("stethoscope")
                .serveur("Robin médecin, stéthoscope en main, Maelle à terre à 2 blocs", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.5), 180F, true);
                    remettre(maelle.joueur());
                    tiquer(lieu, maelle);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 30F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                    var item = ModList.get().isLoaded("hospitals")
                            ? ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", "stethoscope"))
                            : ForgeRegistries.ITEMS.getValue(new ResourceLocation("oneforallsurvival", "test_stethoscope"));
                    j.getInventory().setItem(0, new ItemStack(item));
                    j.getInventory().selected = 0;
                    ServerPlayer m = maelle.joueur();
                    blesser(m);
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1800, 1));
                    blessure(m, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, BleedingRules.TOURNIQUET);
                    blessure(m, EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0);
                    blessure(m, EnumPlayerPart.LEFT_FOOT, WoundKind.FRACTURE, FractureRules.OPEN, 0);
                    InfectionService.infect(m, EnumPlayerPart.HEAD);
                    DownedService.knockDown(m, null, m.damageSources().generic());
                })
                .attendre("Maelle couchée, stéthoscope en main", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    return maellePose(mc, true) && !mc.player.getMainHandItem().isEmpty();
                })
                .client("main et réticule, le reste caché", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.CROSSHAIR, VanillaGuiOverlay.HOTBAR);
                    WikiStudio.reticule(true);
                })
                .echelle(2)
                .pause(1200)
                .prise("stethoscope-geste")
                .client("clic droit sur Maelle", ScenesMedecin::clicDroit)
                .attendre("fiche de diagnostic", () -> Minecraft.getInstance().screen instanceof DiagnosisScreen)
                .pause(800)
                .prise("stethoscope-fiche")
                .client("survol de la jambe droite", mc -> {
                    var b = ((DiagnosisScreen) mc.screen).layout().rows().get(EnumPlayerPart.RIGHT_LEG).zone();
                    souris(mc, b.x() + b.w() / 2.0, b.y() + b.h() / 2.0);
                })
                .pause(600)
                .prise("stethoscope-detail")
                .client("fermer, interface masquée", mc -> {
                    WikiStudio.fermerEcran(mc);
                    WikiStudio.ath(mc, false);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    // --- la paillasse (lot M3) ---------------------------------------------------------------------------------------

    private static final BlockPos PAILLASSE = BlockPos.ZERO;
    private static final ResourceLocation PANSEMENT = new ResourceLocation("firstaid", "plaster");
    private static final ResourceLocation TROUSSE = new ResourceLocation("marbledsfirstaid", "first_aid_kit");
    private static final String SOURCE = "createaddition:creative_energy";

    private static ItemStack pile(String id, int nombre) {
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        if (item == null || item == Items.AIR) {
            throw new IllegalStateException(id + " absent (pack non chargé ?)");
        }
        return new ItemStack(item, nombre);
    }

    private static void poserPaillasse(Lieu lieu) {
        lieu.poser(0, 0, 0, BenchRegistry.block(BenchKind.DOCTOR).defaultBlockState()
                .setValue(JobBenchBlock.FACING, Direction.SOUTH));
    }

    private static BenchScreen ecranPaillasse(Minecraft mc) {
        if (mc.screen instanceof BenchScreen e) {
            return e;
        }
        throw new IllegalStateException("écran de la paillasse absent : " + mc.screen);
    }

    /** Choisit à la paillasse la recette de {@code resultat} et la quantité. */
    private static void choisir(Minecraft mc, ResourceLocation resultat, int fois) {
        var recette = BenchClientState.catalog().stream()
                .filter(r -> resultat.equals(ForgeRegistries.ITEMS.getKey(r.result().getItem())))
                .findFirst().orElseThrow(() -> new IllegalStateException("recette absente : " + resultat));
        BenchScreen e = ecranPaillasse(mc);
        if (!e.selectById(recette.id())) {
            throw new IllegalStateException("recette introuvable dans la liste : " + recette.id());
        }
        e.setQuantity(fois);
    }

    private static void cliquerEcran(Minecraft mc, String zone) {
        BenchScreen e = ecranPaillasse(mc);
        int[] p = e.hoverPoint(zone);
        e.mouseClicked(p[0], p[1], 0);
    }

    private static double[] point(Minecraft mc, String zone, double dx, double dy) {
        int[] p = ecranPaillasse(mc).hoverPoint(zone);
        return new double[] {p[0] + dx, p[1] + dy};
    }

    /** La paillasse : le bloc sous courant, l'écran, une commande, la file, le stock. */
    private void paillasse(Atelier atelier) {
        atelier.scene("paillasse")
                .serveur("paillasse alimentée, Robin médecin et ses matières", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    poserPaillasse(lieu);
                    lieu.poser(0, 0, -1, bloc(SOURCE).defaultBlockState());
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                    j.getInventory().add(new ItemStack(Items.STRING, 32));
                    j.getInventory().add(new ItemStack(Items.WHITE_WOOL, 16));
                    j.getInventory().add(new ItemStack(Items.LEATHER, 4));
                    j.getInventory().add(pile("marbledsfirstaid:bandaid", 8));
                    j.getInventory().add(pile("marbledsfirstaid:morphine", 4));
                })
                .pause(1500)
                .camera(new Vec3(1.7, 1.55, 2.4), new Vec3(0.4, 0.6, 0.2))
                .repereBloc("plateau", PAILLASSE, 0.5, 1.0, 0.7)
                .repereBloc("courant", new BlockPos(0, 0, -1), 0.95, 0.75, 0.5)
                .prise("paillasse-hero")
                .echelle(2)
                .regarder(PAILLASSE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(PAILLASSE, Direction.SOUTH, BenchScreen.class)
                .attendre("catalogue de la paillasse", () -> !BenchClientState.catalog().isEmpty())
                .client("le pansement, par quatre", mc -> choisir(mc, PANSEMENT, 4))
                .pause(800)
                .repereInterface("crafter", mc -> point(mc, "crafter", 54, 0))
                .repereInterface("stock", mc -> point(mc, "stock", 0, 28))
                .prise("paillasse-ecran")
                .client("commander", mc -> cliquerEcran(mc, "crafter"))
                .attendre("file reçue", () -> !BenchClientState.queue().isEmpty(), 10_000)
                .client("la trousse, une de plus", mc -> choisir(mc, TROUSSE, 1))
                .pause(500)
                .client("commander la trousse", mc -> cliquerEcran(mc, "crafter"))
                .pause(1200)
                .prise("paillasse-file")
                .attendre("tout est fabriqué", () -> BenchClientState.queue().isEmpty()
                        && BenchClientState.stockItems() >= 5, 60_000)
                .client("ouvrir le stock", mc -> cliquerEcran(mc, "stock"))
                .attendre("stock ouvert", () -> Minecraft.getInstance().screen instanceof BenchStockScreen, 8_000)
                .pause(800)
                .prise("paillasse-stock")
                .client("constat", mc -> constat("paillasse : " + BenchClientState.catalog().size()
                        + " recettes, " + BenchClientState.stockItems() + " objets au stock"))
                .fermer();
    }

    // --- le dossier médical (lot M3) ---------------------------------------------------------------------------------

    private static final ItemStack[] VUS = new ItemStack[2];

    private static boolean ecranDossier() {
        return Minecraft.getInstance().screen instanceof RecordScreen e && e.layout() != null;
    }

    private static void cliquerDossier(Minecraft mc, java.util.function.Function<RecordLayout.Layout,
            RecordLayout.Box> zone) {
        RecordScreen e = (RecordScreen) mc.screen;
        RecordLayout.Box b = zone.apply(e.layout());
        e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
    }

    /** Le bord gauche d'un bouton : un repère posé au milieu cacherait son libellé. */
    private static double[] bordGauche(Minecraft mc, java.util.function.Function<RecordLayout.Layout,
            RecordLayout.Box> zone) {
        RecordLayout.Box b = zone.apply(((RecordScreen) mc.screen).layout());
        return new double[] {b.x() + 2, b.y() + b.h() / 2.0};
    }

    /** La planchette (son infobulle), le dossier d'une patiente, une note, la copie remise puis lue. */
    private void dossier(Atelier atelier) {
        atelier.scene("dossier")
                .serveur("Robin médecin, planchette en main, Maelle à deux blocs, son dossier déjà commencé", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.4), 180F, true);
                    remettre(maelle.joueur());
                    tiquer(lieu, maelle);
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 12F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    medecin(j);
                    j.getInventory().setItem(0, pile("hospitals:clipboard", 1));
                    j.getInventory().selected = 0;
                    ServerPlayer m = maelle.joueur();
                    long jour = lieu.monde().getDayTime();
                    long heure = System.currentTimeMillis();
                    MedicalRecords.write(m, RecordText.care(new RecordText.Stamp(1, jour, heure - 7_200_000L),
                            UUID.randomUUID(), "Lucas", CareLevel.FIRST_AID, BANDAGE, "left_arm"));
                    MedicalRecords.write(m, RecordText.downed(new RecordText.Stamp(2, jour, heure - 3_600_000L)));
                    MedicalRecords.write(m, RecordText.revived(new RecordText.Stamp(3, jour, heure - 3_400_000L),
                            DownedService.Revival.GUARD, dev.oneforallsurvival.medical.record.RecordLine.NOBODY, ""));
                    RecordService.forgetDelays(j.getUUID());
                    RecordService.forgetDelays(m.getUUID());
                })
                .client("la case de la planchette", mc -> mc.player.getInventory().selected = 0)
                .attendre("planchette en main", () -> Minecraft.getInstance().player != null
                        && !Minecraft.getInstance().player.getMainHandItem().isEmpty())
                .echelle(3)
                .client("la planchette", mc -> VUS[0] = mc.player.getMainHandItem().copy())
                .ouvrir("infobulle de la planchette", () -> new ScenesElectricite.Infobulle(VUS[0]))
                .pause(500)
                .prise("dossier-planchette")
                .fermer()
                .echelle(2)
                .client("main et réticule", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.elements(VanillaGuiOverlay.CROSSHAIR);
                    WikiStudio.reticule(true);
                })
                .pause(1200)
                .prise("dossier-geste")
                .client("interface masquée, clic droit sur Maelle", mc -> {
                    WikiStudio.ath(mc, false);
                    clicDroit(mc);
                })
                .attendre("dossier ouvert", ScenesMedecin::ecranDossier)
                .pause(600)
                .repereInterface("note", mc -> bordGauche(mc, RecordLayout.Layout::add))
                .repereInterface("copie", mc -> bordGauche(mc, RecordLayout.Layout::copy))
                .prise("dossier-ecran")
                .client("écrire une note", mc -> {
                    for (char c : "Choc à la tête : à revoir demain matin.".toCharArray()) {
                        mc.screen.charTyped(c, 0);
                    }
                })
                .pause(600)
                .client("ajouter la note", mc -> cliquerDossier(mc, RecordLayout.Layout::add))
                .attendre("note ajoutée", () -> ecranDossier()
                        && ((RecordScreen) Minecraft.getInstance().screen).page().total() >= 4, 8_000)
                .pause(600)
                .prise("dossier-note")
                .client("remettre une copie", mc -> cliquerDossier(mc, RecordLayout.Layout::copy))
                .pause(1500)
                .prise("dossier-copie-remise")
                .fermer()
                .serveur("la copie passe dans la main de Robin", lieu -> {
                    ServerPlayer m = lieu.monde().getServer().getPlayerList().getPlayers().stream()
                            .filter(p -> MAELLE.equals(p.getGameProfile().getName())).findFirst().orElseThrow();
                    ServerPlayer j = lieu.joueur();
                    var sac = m.getInventory();
                    boolean trouvee = false;
                    for (int i = 0; i < sac.getContainerSize(); i++) {
                        if (sac.getItem(i).is(MedicalRegistry.MEDICAL_COPY.get())) {
                            j.getInventory().setItem(1, sac.removeItemNoUpdate(i));
                            j.getInventory().selected = 1;
                            trouvee = true;
                        }
                    }
                    if (!trouvee) {
                        throw new IllegalStateException("la patiente n'a pas reçu de copie");
                    }
                    j.inventoryMenu.broadcastChanges();
                })
                .attendre("copie en main", () -> Minecraft.getInstance().player.getInventory().getItem(1)
                        .is(MedicalRegistry.MEDICAL_COPY.get()))
                .client("tenir la copie", mc -> mc.player.getInventory().selected = 1)
                .echelle(3)
                .client("la copie", mc -> VUS[1] = mc.player.getInventory().getItem(1).copy())
                .ouvrir("infobulle de la copie", () -> new ScenesElectricite.Infobulle(VUS[1]))
                .pause(500)
                .prise("dossier-copie-objet")
                .fermer()
                .echelle(2)
                .client("lire la copie : clic droit", mc -> clicDroit(mc))
                .attendre("copie ouverte", ScenesMedecin::ecranDossier)
                .pause(800)
                .prise("dossier-copie-lue")
                .fermer()
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    // --- les blessures (lot M4) -------------------------------------------------------------------------------------

    /** La position que le jeu croit au curseur (coordonnées d'interface), sans toucher au curseur du système. */
    private static void souris(Minecraft mc, double gx, double gy) {
        double f = mc.getWindow().getGuiScale();
        try {
            for (String[] c : new String[][] {{"xpos", Double.toString(gx * f)}, {"ypos", Double.toString(gy * f)}}) {
                Field champ = mc.mouseHandler.getClass().getDeclaredField(c[0]);
                champ.setAccessible(true);
                champ.setDouble(mc.mouseHandler, Double.parseDouble(c[1]));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rafraichir(ServerPlayer j) {
        WoundsService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(j, j.level().dimension(),
                j.level().dimension()));
    }

    private static void blessure(ServerPlayer j, EnumPlayerPart part, WoundKind kind, int a, int b) {
        BodyWounds.add(j, new Wound(part, kind, j.server.overworld().getGameTime(), a, b));
        rafraichir(j);
    }

    /** Robin accroupi face à Maelle (qui tique), un objet de soin en main, rôle au choix. */
    private static JoueurDeTest face(Lieu lieu, String objet, boolean docteur) {
        ile(lieu);
        ScenesEconomie.quitterFigurants();
        JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(0.5, 0, 2.0), 180F, true);
        remettre(maelle.joueur());
        tiquer(lieu, maelle);
        auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 14F);
        ServerPlayer j = lieu.joueur();
        j.getInventory().clearContent();
        remettre(j);
        if (docteur) {
            medecin(j);
        }
        j.getInventory().setItem(0, pile(objet, 4));
        j.getInventory().selected = 0;
        return maelle;
    }

    private static boolean enMain(String objet) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().is(
                ForgeRegistries.ITEMS.getValue(new ResourceLocation(objet)));
    }

    /** Le saignement : ce que voit le blessé (gouttes, icône), puis le garrot posé sur Maelle. */
    private void saignement(Atelier atelier) {
        String garrot = "hospitals:tourniquet";
        atelier.scene("saignement")
                .serveur("Robin saigne du bras gauche", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 22F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    blessure(j, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0);
                })
                .client("vu de dos, interface masquée", mc -> {
                    WikiStudio.ath(mc, false);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                })
                .pause(1600)
                .prise("saignement-gouttes")
                .client("première personne, interface complète", mc -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(false);
                })
                .echelle(3)
                .pause(800)
                .prise("saignement-hud")
                .echelle(2)
                .client("fin", mc -> WikiStudio.ath(mc, false))
                .serveur("rangement", lieu -> remettre(lieu.joueur()));
        atelier.scene("garrot")
                .serveur("Maelle saigne beaucoup, Robin a un garrot", lieu -> {
                    JoueurDeTest m = face(lieu, garrot, false);
                    blessure(m.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0);
                })
                // Le serveur a posé l'objet en case 0 : la case choisie du client, elle, ne bouge que par lui.
                .client("accroupi, case 0", mc -> {
                    mc.options.keyShift.setDown(true);
                    mc.player.getInventory().selected = 0;
                })
                .attendre("garrot en main", () -> enMain(garrot) && Minecraft.getInstance().player.isShiftKeyDown())
                .pause(1200)
                .client("clic droit sur Maelle", ScenesMedecin::clicDroit)
                .attendre("écran de soin", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("bras", mc -> centre(mc, EnumPlayerPart.LEFT_ARM))
                .prise("garrot-ecran")
                .client("clic sur le bras", mc -> cliquer(mc, EnumPlayerPart.LEFT_ARM))
                .attendre("garrot posé, écran fermé", () -> !(Minecraft.getInstance().screen instanceof CareScreen),
                        15_000)
                .pause(600)
                .client("de nouveau", ScenesMedecin::clicDroit)
                .attendre("écran de soin", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("bras", mc -> centre(mc, EnumPlayerPart.LEFT_ARM))
                .prise("garrot-pose")
                .client("fermer, debout", mc -> {
                    soin(mc).onClose();
                    mc.options.keyShift.setDown(false);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    /** La fracture : l'icône chez le blessé, puis le plâtre posé par le médecin. */
    private void fracture(Atelier atelier) {
        String platre = "oneforallsurvival:medical_cast";
        atelier.scene("fracture")
                .serveur("Robin a la jambe droite cassée", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 10F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                    blessure(j, EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, 0, 0);
                })
                .client("inventaire : l'effet", mc -> mc.setScreen(new InventoryScreen(mc.player)))
                .attendre("inventaire", () -> Minecraft.getInstance().screen instanceof InventoryScreen)
                .pause(800)
                .prise("fracture-effet")
                .client("fermer", WikiStudio::fermerEcran)
                .serveur("rangement", lieu -> remettre(lieu.joueur()));
        atelier.scene("platre")
                .serveur("Maelle jambe cassée, Robin médecin avec un plâtre", lieu -> {
                    JoueurDeTest m = face(lieu, platre, true);
                    blessure(m.joueur(), EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, 0, 0);
                })
                // Le serveur a posé l'objet en case 0 : la case choisie du client, elle, ne bouge que par lui.
                .client("accroupi, case 0", mc -> {
                    mc.options.keyShift.setDown(true);
                    mc.player.getInventory().selected = 0;
                })
                .attendre("plâtre en main", () -> enMain(platre) && Minecraft.getInstance().player.isShiftKeyDown())
                .pause(1200)
                .client("clic droit sur Maelle", ScenesMedecin::clicDroit)
                .attendre("écran de soin", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("jambe", mc -> centre(mc, EnumPlayerPart.RIGHT_LEG))
                .prise("platre-ecran")
                .client("clic sur la jambe", mc -> cliquer(mc, EnumPlayerPart.RIGHT_LEG))
                .attendre("plâtre posé, écran fermé", () -> !(Minecraft.getInstance().screen instanceof CareScreen),
                        15_000)
                .pause(600)
                .client("de nouveau", ScenesMedecin::clicDroit)
                .attendre("écran de soin", () -> ecranSoin(Minecraft.getInstance()))
                .pause(600)
                .repereInterface("jambe", mc -> centre(mc, EnumPlayerPart.RIGHT_LEG))
                .prise("platre-pose")
                .client("fermer, debout", mc -> {
                    soin(mc).onClose();
                    mc.options.keyShift.setDown(false);
                })
                .serveur("rangement", lieu -> {
                    ScenesEconomie.quitterFigurants();
                    remettre(lieu.joueur());
                });
    }

    /** Se laver les mains au lavabo d'Hospitals, puis ce que voit un joueur dont la plaie s'infecte. */
    private void infection(Atelier atelier) {
        atelier.scene("infection")
                .serveur("un lavabo devant Robin", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    var lavabo = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "scrub_sink"));
                    lieu.poser(0, 0, 2, lavabo.defaultBlockState());
                    auSol(lieu, new Vec3(0.5, 0, 0.5), 0F, 24F);
                    ServerPlayer j = lieu.joueur();
                    j.getInventory().clearContent();
                    remettre(j);
                })
                .client("interface complète", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.reticule(true);
                })
                .echelle(3)
                .pause(1200)
                .client("clic droit sur le lavabo", ScenesMedecin::clicDroit)
                .attendre("mains propres", () -> Minecraft.getInstance().player.hasEffect(
                        MedicalRegistry.CLEAN_HANDS.get()))
                .pause(300)
                .prise("mains-propres")
                .echelle(2)
                .serveur("la plaie du bras s'infecte", lieu -> InfectionService.infect(lieu.joueur(),
                        EnumPlayerPart.LEFT_ARM))
                .client("inventaire : les effets", mc -> mc.setScreen(new InventoryScreen(mc.player)))
                .attendre("inventaire", () -> Minecraft.getInstance().screen instanceof InventoryScreen)
                .pause(800)
                .prise("infection-effets")
                .client("fermer, interface masquée", mc -> {
                    WikiStudio.fermerEcran(mc);
                    WikiStudio.ath(mc, false);
                })
                .serveur("rangement", lieu -> remettre(lieu.joueur()));
    }

    /** L'infobulle d'une pilule utile : sa famille. */
    private void pilules(Atelier atelier) {
        atelier.scene("pilules")
                .serveur("un antalgique et un antibiotique", lieu -> {
                    ile(lieu);
                    VUS[0] = pile("hospitals:pill_1", 1);
                    VUS[1] = pile("hospitals:pill_11", 1);
                })
                .echelle(3)
                .ouvrir("infobulle de l'antalgique", () -> new ScenesElectricite.Infobulle(VUS[0]))
                .pause(500)
                .prise("pilule-antalgique")
                .fermer()
                .ouvrir("infobulle de l'antibiotique", () -> new ScenesElectricite.Infobulle(VUS[1]))
                .pause(500)
                .prise("pilule-antibiotique")
                .fermer();
    }

    /** Une poche de sang : le même nom pour toutes, aucun groupe. */
    private void sang(Atelier atelier) {
        atelier.scene("sang")
                .serveur("une poche de sang", lieu -> {
                    ile(lieu);
                    VUS[0] = pile("hospitals:bloodbagapositive", 1);
                })
                .echelle(3)
                .ouvrir("infobulle de la poche", () -> new ScenesElectricite.Infobulle(VUS[0]))
                .pause(500)
                .prise("sang-poche")
                .client("constat", mc -> constat("poche : " + VUS[0].getHoverName().getString()))
                .fermer();
    }
}
