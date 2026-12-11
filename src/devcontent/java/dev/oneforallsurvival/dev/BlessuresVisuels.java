package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SoinShots.ETAPES;
import static dev.oneforallsurvival.dev.SoinShots.capturer;
import static dev.oneforallsurvival.dev.SoinShots.echec;
import static dev.oneforallsurvival.dev.SoinShots.journal;
import static dev.oneforallsurvival.dev.SoinShots.souris;
import static dev.oneforallsurvival.dev.SoinShots.surLeServeur;

import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundsService;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code -PsoinShotsBlessures} (lot M4, tâches 4 et 5), au vrai client : le minage ralenti par un bras cassé, mesuré en
 * tics du client jusqu'à la disparition du bloc (et confirmée par le serveur), les gouttes de sang, les icônes et le
 * plâtre en main et au sol.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BlessuresVisuels {

    /** Un écran vide : tant qu'il est ouvert, le jeu n'annule pas à chaque tic un minage que la souris ne tient pas. */
    private static final class Voile extends Screen {
        private Voile() {
            super(Component.empty());
        }

        @Override
        public void render(GuiGraphics g, int x, int y, float partiel) {
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private static final int PAS_FINI = -1;
    private static volatile BlockPos cible;
    private static boolean mine;
    private static boolean commence;
    private static int tics;
    private static int dernier = PAS_FINI;
    private static volatile boolean serveurDAccord;

    private BlessuresVisuels() {}

    @SubscribeEvent
    public static void onTic(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || !mine || mc.level == null || mc.gameMode == null) {
            return;
        }
        if (mc.level.getBlockState(cible).isAir()) {
            mine = false;
            dernier = tics;
            return;
        }
        if (++tics > 400) {
            mine = false;
            return;
        }
        if (!commence) {
            commence = true;
            mc.gameMode.startDestroyBlock(cible, Direction.NORTH);
        } else {
            mc.gameMode.continueDestroyBlock(cible, Direction.NORTH);
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    private static void sansPause(Minecraft mc) {
        try {
            var champ = mc.gameMode.getClass().getDeclaredField("destroyDelay");
            champ.setAccessible(true);
            champ.setInt(mc.gameMode, 0);
        } catch (ReflectiveOperationException e) {
            echec("minage", "pause du minage inaccessible : " + e);
        }
    }

    private static void poser(ServerPlayer joueur, EnumPlayerPart part, WoundKind kind, int a, int b) {
        BodyWounds.add(joueur, new Wound(part, kind, joueur.server.overworld().getGameTime(), a, b));
        rafraichir(joueur);
    }

    private static void rafraichir(ServerPlayer joueur) {
        WoundsService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(joueur,
                joueur.level().dimension(), joueur.level().dimension()));
    }

    private static void guerir(ServerPlayer joueur) {
        WoundsService.cure(joueur, w -> true);
        BlesseGameTests.soigner(joueur);
    }

    static void composer() {
        double[] pleins = new double[1];
        ETAPES.add(new SoinShots.Etape(1.0, "scène", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                joueur.getInventory().clearContent();
                joueur.teleportTo(joueur.serverLevel(), joueur.getX(), joueur.getY(), joueur.getZ(), 0f, 0f);
                joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
            });
        }));
        mesure("sain", joueur -> {
        }, 1.0, pleins);
        mesure("bras-casse", joueur -> poser(joueur, EnumPlayerPart.RIGHT_ARM, WoundKind.FRACTURE, 0, 0), 2.0, pleins);
        mesure("bras-attele", joueur -> poser(joueur, EnumPlayerPart.RIGHT_ARM, WoundKind.FRACTURE,
                FractureRules.SPLINTED, 0), 4.0 / 3.0, pleins);
        mesure("fracture-cachee", joueur -> poser(joueur, EnumPlayerPart.RIGHT_ARM, WoundKind.FRACTURE,
                FractureRules.HIDDEN, 0), 2.0, pleins);
        ETAPES.add(new SoinShots.Etape(0.5, "cachée : image", mc -> {
            if (mc.player.hasEffect(MedicalRegistry.FRACTURE.get())) {
                echec("cachée", "le client connaît l'effet Fracture");
            }
            capturer(mc, "m4-cachee-hud", "fracture cachée : aucune icône");
        }));
        mesure("gueri", joueur -> {
        }, 1.0, pleins);

        // Les gouttes de sang, vues de dos puis chez un blessé en face.
        ETAPES.add(new SoinShots.Etape(0.5, "sang : soi", mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setXRot(20f);
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                joueur.getInventory().clearContent();
                SaignementGameTests.saigne(joueur, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
                rafraichir(joueur);
            });
        }));
        for (int i = 0; i < 4; i++) {
            int rang = i;
            ETAPES.add(new SoinShots.Etape(1.3, "sang : image " + rang,
                    mc -> capturer(mc, "m4-sang-soi-" + rang, "saignement important, vu de dos")));
        }
        ETAPES.add(new SoinShots.Etape(0.5, "sang : autrui", mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                ServerPlayer autre = SoinShots.patient.joueur();
                autre.teleportTo(joueur.serverLevel(), joueur.getX(), joueur.getY(), joueur.getZ() + 2.5, 180f, 0f);
                SaignementGameTests.saigne(autre, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
                rafraichir(autre);
            });
            mc.player.setYRot(0f);
            mc.player.setXRot(20f);
        }));
        for (int i = 0; i < 4; i++) {
            int rang = i;
            ETAPES.add(new SoinShots.Etape(1.3, "sang d'autrui : image " + rang,
                    mc -> capturer(mc, "m4-sang-autrui-" + rang, "le blessé en face saigne")));
        }

        icones("1280x720", 1280, 720, 2);
        icones("320x240", 640, 480, 2);

        infectionEtPilules();

        voirEtLire("1280x720", 1280, 720, 2);
        voirEtLire("320x240", 640, 480, 2);

        // Le plâtre : en main (première et troisième personne), au sol, en infobulle.
        ETAPES.add(new SoinShots.Etape(0.5, "plâtre en main", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.resizeDisplay();
            mc.player.setXRot(10f);
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                SoinShots.patient.joueur().teleportTo(joueur.getX() + 30, joueur.getY(), joueur.getZ());
                joueur.getInventory().clearContent();
                joueur.getInventory().selected = 0;
                joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MedicalRegistry.MEDICAL_CAST.get(), 3));
            });
            mc.player.getInventory().selected = 0;
        }));
        ETAPES.add(new SoinShots.Etape(1.5, "plâtre : première personne",
                mc -> capturer(mc, "m4-platre-main", "plâtre en main")));
        ETAPES.add(new SoinShots.Etape(0.2, "de face", mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setXRot(0f);
        }));
        ETAPES.add(new SoinShots.Etape(1.0, "plâtre : de face",
                mc -> capturer(mc, "m4-platre-main-face", "plâtre en main, vu de face")));
        ETAPES.add(new SoinShots.Etape(0.2, "au sol", mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(40f);
            surLeServeur(mc, joueur -> {
                ItemEntity au = new ItemEntity(joueur.level(), joueur.getX(), joueur.getY() + 0.3, joueur.getZ() + 1.8,
                        new ItemStack(MedicalRegistry.MEDICAL_CAST.get()), 0, 0, 0);
                au.setNeverPickUp();
                joueur.level().addFreshEntity(au);
            });
        }));
        ETAPES.add(new SoinShots.Etape(1.5, "plâtre au sol", mc -> capturer(mc, "m4-platre-sol", "plâtre au sol")));
        ETAPES.add(new SoinShots.Etape(0.5, "infobulle", mc -> mc.setScreen(new InventoryScreen(mc.player))));
        ETAPES.add(new SoinShots.Etape(0.5, "infobulle survol", mc -> {
            if (mc.screen instanceof InventoryScreen e) {
                souris(mc, e.getGuiLeft() + 16, e.getGuiTop() + 150);
            } else {
                echec("infobulle", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new SoinShots.Etape(0.5, "infobulle image",
                mc -> capturer(mc, "m4-platre-infobulle", "inventaire, infobulle du plâtre")));
        ETAPES.add(new SoinShots.Etape(0.2, "fin", mc -> mc.setScreen(null)));
    }

    /** Les blessures chargées de la démonstration « voir et lire » : trois signes sur un même bras, et chaque état. */
    private static void toutBlesse(ServerPlayer j) {
        guerir(j);
        for (var e : java.util.List.copyOf(j.getActiveEffects())) {
            dev.oneforallsurvival.medical.MedicalEffects.remove(j, e.getEffect());
        }
        SaignementGameTests.saigne(j, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
        poser(j, EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE, FractureRules.SPLINTED, 0);
        dev.oneforallsurvival.medical.InfectionService.infect(j, EnumPlayerPart.LEFT_ARM);
        poser(j, EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.OPEN, 0);
        poser(j, EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, FractureRules.CAST, 0);
        poser(j, EnumPlayerPart.RIGHT_FOOT, WoundKind.BLEED_SEVERE, 0, BleedingRules.TOURNIQUET);
        poser(j, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0, BleedingRules.SLOWED);
        poser(j, EnumPlayerPart.RIGHT_ARM, WoundKind.FRACTURE, FractureRules.HIDDEN, 0);
    }

    private static void role(ServerPlayer joueur, String role) {
        dev.oneforallsurvival.role.RoleSavedData.get(joueur.server).book().assign(joueur.getUUID(), role);
    }

    private static void ecouter(String t, boolean medecin) {
        ETAPES.add(new SoinShots.Etape(0.8, t + " écoute : préparer", mc -> {
            SoinShots.effacerBarres();
            surLeServeur(mc, joueur -> {
                role(joueur, medecin ? dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID
                        : dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID);
                joueur.getInventory().selected = 0;
                joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SoinShots.stethoscope()));
            });
        }));
        ETAPES.add(new SoinShots.Etape(0.8, t + " écoute : clic", mc -> surLeServeur(mc, joueur -> {
            dev.oneforallsurvival.medical.StethoscopeService.forget(joueur.getUUID());
            joueur.interactOn(SoinShots.patient.joueur(), InteractionHand.MAIN_HAND);
        })));
    }

    /** Lot M4, tâche 8 : la fiche du stéthoscope, la ligne du citoyen et les signes de l'écran de soin. */
    private static void voirEtLire(String t, int largeur, int hauteur, int echelle) {
        ResourceLocation bandage = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
        ETAPES.add(new SoinShots.Etape(0.8, t + " voir : scène", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            surLeServeur(mc, joueur -> {
                ServerPlayer p = SoinShots.patient.joueur();
                BlesseGameTests.sansProtectionDEntree(p);
                var monde = joueur.serverLevel();
                p.teleportTo(monde, joueur.getX(), joueur.getY(), joueur.getZ() + 2.0, 180f, 0f);
                joueur.teleportTo(monde, joueur.getX(), joueur.getY(), joueur.getZ(), 0f, 25f);
                joueur.removeAllEffects();
                joueur.getInventory().clearContent();
                toutBlesse(p);
            });
        }));
        ecouter(t, true);
        ETAPES.add(new SoinShots.Etape(1.0, t + " fiche", mc -> {
            capturer(mc, "m4-" + t + "-fiche", "fiche du médecin, blessures");
            if (!(mc.screen instanceof dev.oneforallsurvival.medical.client.DiagnosisScreen)) {
                echec(t + " fiche", "fiche absente : " + mc.screen);
            }
        }));
        for (EnumPlayerPart part : new EnumPlayerPart[] {EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM}) {
            ETAPES.add(new SoinShots.Etape(0.5, t + " fiche survol " + part, mc -> {
                if (mc.screen instanceof dev.oneforallsurvival.medical.client.DiagnosisScreen e) {
                    var b = e.layout().rows().get(part).zone();
                    souris(mc, b.x() + b.w() / 2.0, b.y() + b.h() / 2.0);
                }
            }));
            ETAPES.add(new SoinShots.Etape(0.5, t + " fiche détail " + part, mc -> capturer(mc,
                    "m4-" + t + "-fiche-" + part.name().toLowerCase(Locale.ROOT), "fiche, détail survolé")));
        }
        ETAPES.add(new SoinShots.Etape(0.2, t + " fiche fermer", mc -> mc.setScreen(null)));
        ecouter(t, false);
        ETAPES.add(new SoinShots.Etape(1.0, t + " citoyen", mc -> {
            capturer(mc, "m4-" + t + "-citoyen", "ligne lue par un citoyen");
            if (mc.screen != null) {
                echec(t + " citoyen", "aucune fiche attendue : " + mc.screen);
            }
        }));
        // L'écran de soin sur le blessé (accroupi) puis sur soi (le regard en l'air).
        for (boolean soi : new boolean[] {false, true}) {
            String cas = t + (soi ? " soin sur soi" : " soin d'autrui");
            String image = "m4-" + t + (soi ? "-soin-soi" : "-soin-autrui");
            ETAPES.add(new SoinShots.Etape(0.8, cas + " : préparer", mc -> {
                mc.options.keyShift.setDown(!soi);
                surLeServeur(mc, joueur -> {
                    if (soi) {
                        toutBlesse(joueur);
                    }
                    joueur.getInventory().selected = 0;
                    joueur.setItemInHand(InteractionHand.MAIN_HAND,
                            new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(bandage), 4));
                });
                mc.player.getInventory().selected = 0;
                mc.player.setYRot(0f);
                mc.player.setXRot(soi ? -80f : 20f);
            }));
            ETAPES.add(new SoinShots.Etape(1.0, cas + " : clic", SoinShots::clicSouris));
            ETAPES.add(new SoinShots.Etape(1.0, cas + " : image", mc -> {
                capturer(mc, image, "écran de soin, signes");
                if (mc.screen instanceof dev.oneforallsurvival.medical.client.CareScreen e && e.layout() != null) {
                    var b = e.layout().figure().get(EnumPlayerPart.LEFT_ARM);
                    souris(mc, b.x() + b.w() / 2.0, b.y() + b.h() / 2.0);
                } else {
                    echec(cas, "écran de soin absent : " + mc.screen);
                }
            }));
            ETAPES.add(new SoinShots.Etape(0.5, cas + " : survol",
                    mc -> capturer(mc, image + "-survol", "écran de soin, bras survolé")));
            ETAPES.add(new SoinShots.Etape(0.3, cas + " : fermer", mc -> {
                mc.setScreen(null);
                mc.options.keyShift.setDown(false);
            }));
        }
        ETAPES.add(new SoinShots.Etape(0.5, t + " voir : rangement", mc -> surLeServeur(mc, joueur -> {
            guerir(joueur);
            guerir(SoinShots.patient.joueur());
            joueur.getInventory().clearContent();
        })));
    }

    /** Un bloc de pierre taillée devant les yeux, miné à la pioche en bois après {@code etat} ; durée en tics. */
    private static void mesure(String nom, java.util.function.Consumer<ServerPlayer> etat, double attendu,
            double[] sain) {
        ETAPES.add(new SoinShots.Etape(0.8, nom + " : état", mc -> {
            cible = BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ() + 2);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                etat.accept(joueur);
                joueur.serverLevel().setBlockAndUpdate(cible, Blocks.COBBLESTONE.defaultBlockState());
            });
        }));
        ETAPES.add(new SoinShots.Etape(1.5, nom + " : miner", mc -> {
            tics = 0;
            dernier = PAS_FINI;
            commence = false;
            serveurDAccord = false;
            // Le bloc précédent laisse cinq tics de pause avant le suivant : ils fausseraient la durée.
            sansPause(mc);
            mc.setScreen(new Voile());
            mine = true;
        }));
        ETAPES.add(new SoinShots.Etape(0.1, nom + " : miné", mc -> surLeServeur(mc,
                joueur -> serveurDAccord = joueur.level().getBlockState(cible).isAir()), mc -> !mine, 25));
        ETAPES.add(new SoinShots.Etape(1.0, nom + " : durée", mc -> {
            mc.setScreen(null);
            if (dernier == PAS_FINI) {
                echec(nom, "bloc jamais miné");
                return;
            }
            if (nom.equals("sain")) {
                sain[0] = dernier;
            }
            double rapport = dernier / sain[0];
            surLeServeur(mc, joueur -> serveurDAccord = joueur.level().getBlockState(cible).isAir());
            journal(String.format(Locale.ROOT,
                    "minage %s : %d tics (x%.2f du sain, attendu x%.2f), vitesse client %.2f, gêne reçue %s", nom,
                    dernier, rapport, attendu,
                    mc.player.getDigSpeed(Blocks.COBBLESTONE.defaultBlockState(), cible),
                    mc.player.hasEffect(MedicalRegistry.LIMB_STRAIN.get())
                            ? mc.player.getEffect(MedicalRegistry.LIMB_STRAIN.get()).getAmplifier() : "aucune"));
            if (Math.abs(rapport - attendu) > 0.12 * attendu) {
                echec(nom, "rapport " + rapport + " au lieu de " + attendu);
            }
        }));
        ETAPES.add(new SoinShots.Etape(0.5, nom + " : serveur", mc -> {
            if (!serveurDAccord) {
                echec(nom, "le serveur a refusé le bloc miné par le client");
            }
        }));
    }

    /**
     * Lot M4, tâches 6 et 7 : le geste au lavabo et la pilule avalée par le vrai client (bloc d'essai et poison sans le
     * pack, lavabo et pilule d'Hospitals avec), puis les trois icônes au HUD et dans l'inventaire.
     */
    private static void infectionEtPilules() {
        boolean pack = net.minecraftforge.fml.ModList.get().isLoaded("hospitals");
        ETAPES.add(new SoinShots.Etape(0.5, "lavabo : scène", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            mc.player.setYRot(0f);
            mc.player.setXRot(20f);
            cible = BlockPos.containing(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 2);
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                joueur.removeAllEffects();
                joueur.getInventory().clearContent();
                var bloc = pack ? net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(
                        new net.minecraft.resources.ResourceLocation("hospitals", "scrub_sink")) : Blocks.LODESTONE;
                joueur.serverLevel().setBlockAndUpdate(cible, bloc.defaultBlockState());
            });
        }));
        ETAPES.add(new SoinShots.Etape(1.0, "lavabo : clic", mc -> mc.gameMode.useItemOn(mc.player,
                InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(cible), Direction.UP, cible, false))));
        ETAPES.add(new SoinShots.Etape(1.0, "lavabo : image", mc -> {
            if (!mc.player.hasEffect(MedicalRegistry.CLEAN_HANDS.get())) {
                echec("lavabo", "pas de mains propres au vrai client");
            }
            capturer(mc, "m4-lavabo", "après le clic au lavabo");
            surLeServeur(mc, joueur -> {
                joueur.serverLevel().setBlockAndUpdate(cible, Blocks.AIR.defaultBlockState());
                var pilule = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                        new net.minecraft.resources.ResourceLocation(pack ? "hospitals:pill_1"
                                : "minecraft:poisonous_potato"));
                joueur.getInventory().selected = 0;
                joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(pilule, 2));
            });
            mc.player.getInventory().selected = 0;
        }));
        ETAPES.add(new SoinShots.Etape(1.0, "pilule : avaler", mc -> {
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }));
        ETAPES.add(new SoinShots.Etape(0.8, "pilule : en bouche",
                mc -> capturer(mc, "m4-pilule-bouche", "pilule en cours de prise")));
        ETAPES.add(new SoinShots.Etape(2.0, "pilule : avalée", mc -> {
            mc.options.keyUse.setDown(false);
            if (!mc.player.hasEffect(MedicalRegistry.PAINKILLER.get())) {
                echec("pilule", "pas d'antalgique au vrai client");
            }
            surLeServeur(mc, joueur -> {
                joueur.removeEffect(net.minecraft.world.effect.MobEffects.POISON);
                joueur.removeEffect(net.minecraft.world.effect.MobEffects.HUNGER);
                dev.oneforallsurvival.medical.InfectionService.infect(joueur, EnumPlayerPart.LEFT_ARM);
            });
        }));
        ETAPES.add(new SoinShots.Etape(1.5, "infection HUD",
                mc -> capturer(mc, "m4-infection-hud", "icônes Infecté, Mains propres, Antalgique")));
        ETAPES.add(new SoinShots.Etape(0.5, "infection inventaire",
                mc -> mc.setScreen(new InventoryScreen(mc.player))));
        for (int i = 0; i < 3; i++) {
            int rang = i;
            ETAPES.add(new SoinShots.Etape(0.5, "infection survoler " + rang, mc -> {
                if (mc.screen instanceof InventoryScreen e) {
                    souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16 + 33 * rang);
                } else {
                    echec("infection inventaire", "inventaire absent : " + mc.screen);
                }
            }));
            ETAPES.add(new SoinShots.Etape(0.5, "infection image " + rang, mc -> capturer(mc,
                    "m4-infection-inventaire-" + rang, "inventaire, effet survolé " + rang)));
        }
        ETAPES.add(new SoinShots.Etape(0.2, "infection fermer", mc -> mc.setScreen(null)));
    }

    /** Un bras cassé, un bras qui saigne, une jambe sous garrot : HUD, puis chaque effet survolé dans l'inventaire. */
    private static void icones(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new SoinShots.Etape(0.5, t + " icônes", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            surLeServeur(mc, joueur -> {
                guerir(joueur);
                joueur.removeAllEffects();
                SaignementGameTests.saigne(joueur, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
                poser(joueur, EnumPlayerPart.RIGHT_ARM, WoundKind.FRACTURE, 0, 0);
                poser(joueur, EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE, 0, BleedingRules.TOURNIQUET);
            });
        }));
        ETAPES.add(new SoinShots.Etape(1.5, t + " HUD", mc -> capturer(mc, "m4-" + t + "-hud", "icônes au HUD")));
        ETAPES.add(new SoinShots.Etape(0.5, t + " inventaire",
                mc -> mc.setScreen(new InventoryScreen(mc.player))));
        for (int i = 0; i < 3; i++) {
            int rang = i;
            ETAPES.add(new SoinShots.Etape(0.5, t + " survoler " + rang, mc -> {
                if (mc.screen instanceof InventoryScreen e) {
                    souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16 + 33 * rang);
                } else {
                    echec(t + " inventaire", "inventaire absent : " + mc.screen);
                }
            }));
            ETAPES.add(new SoinShots.Etape(0.5, t + " image " + rang, mc -> capturer(mc,
                    "m4-" + t + "-inventaire-" + rang, "inventaire, effet survolé " + rang)));
        }
        ETAPES.add(new SoinShots.Etape(0.2, t + " fermer", mc -> mc.setScreen(null)));
    }
}
