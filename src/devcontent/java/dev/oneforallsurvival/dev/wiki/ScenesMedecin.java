package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.medical.client.CareScreen;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;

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
}
