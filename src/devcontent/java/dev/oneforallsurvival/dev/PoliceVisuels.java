package dev.oneforallsurvival.dev;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.SearchMenu;
import dev.oneforallsurvival.police.SearchService;
import dev.oneforallsurvival.police.StunEffect;
import dev.oneforallsurvival.police.client.SearchScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import dev.oneforallsurvival.police.FineService;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.client.CellScreen;
import dev.oneforallsurvival.police.client.FineScreen;
import dev.oneforallsurvival.police.client.PoliceLayout;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Captures des visuels du policier (lot P1, tâche 10 ; développement seulement) : {@code -PsoinShots=<dossier>
 * -PsoinShotsPolice}. Chaque objet en main (première et troisième personne), à l'inventaire (infobulles), au sol et sur un
 * cadre ; l'icône « Étourdi » ; l'écran de la fouille plein, après saisie, au refus de l'argent, vide et sur une personne
 * masquée ; l'extrait de casier ouvert. À 1280 x 720 (échelle 2) puis à l'échelle 4. Le déroulé et les outils sont ceux
 * de {@link SoinShots}.
 */
final class PoliceVisuels {

    /** Un objet à montrer : son nom de fichier et sa pile, faite sur le serveur. */
    private static final List<String> OBJETS =
            List.of("menottes", "cle", "matraque", "sac-neuf", "sac-scelle", "sac-descelle");

    private PoliceVisuels() {}

    private static ServerPlayer joueur(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    /** La pile de l'objet {@code i} de {@link #OBJETS}, faite sur le fil du serveur (le joueur doit être policier). */
    private static ItemStack objet(ServerPlayer police, int i) {
        return switch (i) {
            case 0 -> new ItemStack(PoliceRegistry.HANDCUFFS.get());
            case 1 -> new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get());
            case 2 -> new ItemStack(PoliceRegistry.POLICE_BATON.get());
            case 3 -> new ItemStack(PoliceRegistry.EVIDENCE_BAG.get());
            case 4 -> scelle(police, new ItemStack(Items.IRON_INGOT, 12), "2026-0001");
            default -> {
                ItemStack sac = scelle(police, new ItemStack(Items.IRON_INGOT, 12), "2026-0002");
                EvidenceBag.unseal(sac, police, EconomyClock.now());
                yield sac;
            }
        };
    }

    private static ItemStack scelle(ServerPlayer police, ItemStack contenu, String affaire) {
        ItemStack sac = EvidenceBag.seal(new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()), contenu, police, affaire,
                EconomyClock.now());
        if (sac.isEmpty()) {
            SoinShots.echec("sac", "sac non scellé (rôle ?)");
        }
        return sac;
    }

    private static int sol(ServerLevel monde) {
        return monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
    }

    private static void etape(double attente, String nom, java.util.function.Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    static void composer() {
        passe("1280x720", 1280, 720, 2);
        passe("echelle4", 1920, 1040, 4);
    }

    private static void passe(String t, int largeur, int hauteur, int echelle) {
        etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            SoinShots.patientLoin(mc);
            SoinShots.surLeServeur(mc, joueur -> {
                RoleSavedData.get(joueur.server).book().assign(joueur.getUUID(), RoleBook.POLICE_ROLE_ID);
                joueur.getInventory().clearContent();
                joueur.removeAllEffects();
                joueur.getFoodData().setFoodLevel(20);
                joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f);
            });
        });
        etape(1.0, t + " échelle", mc -> {
            if ((int) mc.getWindow().getGuiScale() != echelle) {
                SoinShots.echec(t + " échelle", "échelle réelle " + mc.getWindow().getGuiScale());
            }
            mc.player.getInventory().selected = 0;
        });
        // Le lot P2 seul : ses écrans, ses objets sous toutes leurs formes, la porte aux quatre orientations, le tir.
        if (Boolean.getBoolean("oneforallsurvival.soinShots.policeEcrans")) {
            ecrans(t);
            objetsP2(t);
            portes(t);
            tir(t);
            return;
        }
        ecrans(t);
        objetsP2(t);
        portes(t);
        tir(t);
        enMain(t);
        inventaire(t);
        auSol(t);
        cadres(t);
        etourdi(t);
        fouille(t);
        casier(t);
    }

    // --- Les écrans du carnet et de la cellule, la porte et les textures du lot P2 (tâche 7) -----------------------

    private static final BlockPos PORTE = new BlockPos(0, 0, 3);

    private static BlockPos porte(ServerLevel monde) {
        return new BlockPos(PORTE.getX(), sol(monde), PORTE.getZ());
    }

    /** Une cellule au sud du joueur : la porte et des barreaux au nord, pierre et vitres ailleurs, 2 x 2 x 2 dedans. */
    private static void bati(ServerLevel monde, boolean poser) {
        BlockPos p = porte(monde);
        for (int x = -1; x <= 2; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 4; z++) {
                    boolean dedans = x >= 0 && x <= 1 && y < 2 && z >= 1 && z <= 2;
                    var bloc = !poser || dedans ? Blocks.AIR : z == 0 && y < 2 ? Blocks.IRON_BARS
                            : z == 3 && y < 2 ? Blocks.GLASS : Blocks.STONE;
                    monde.setBlockAndUpdate(new BlockPos(x, p.getY() + y, p.getZ() + z), bloc.defaultBlockState());
                }
            }
        }
        if (poser) {
            var bas = PoliceRegistry.CELL_DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
            int drapeaux = net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                    | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
            monde.setBlock(p, bas.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), drapeaux);
            monde.setBlock(p.above(), bas.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), drapeaux);
        }
    }

    private static void image(String t, String nom, String quoi) {
        etape(0.7, t + " " + nom, mc -> SoinShots.capturer(mc, t + "-" + nom, quoi));
    }

    private static void cliquerBoite(Minecraft mc, PoliceLayout.Box b) {
        double x = b.x() + b.w() / 2.0;
        double y = b.y() + b.h() / 2.0;
        SoinShots.souris(mc, x, y);
        mc.screen.mouseClicked(x, y, 0);
    }

    private static <E> void attendu(Minecraft mc, String t, Class<E> ecran) {
        if (!ecran.isInstance(mc.screen)) {
            SoinShots.echec(t, "écran attendu " + ecran.getSimpleName() + ", vu " + mc.screen);
        }
    }

    private static void clicPorte(Minecraft mc) {
        BlockPos p = new BlockPos(PORTE.getX(), (int) Math.floor(mc.player.getY()), PORTE.getZ());
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(p), Direction.NORTH, p, false));
    }

    private static void ecrans(String t) {
        etape(0.3, t + " préparer le carnet", mc -> {
            SoinShots.patientEnFace(mc);
            SoinShots.surLeServeur(mc, joueur -> {
                joueur.getInventory().clearContent();
                joueur.getInventory().selected = 0;
                joueur.getInventory().setItem(0, new ItemStack(PoliceRegistry.FINE_BOOK.get()));
                joueur.getInventory().setItem(1, new ItemStack(PoliceRegistry.TASER.get()));
                joueur.getInventory().setItem(2, new ItemStack(PoliceRegistry.CELL_DOOR_ITEM.get()));
                FineService.resetCooldown(joueur.getUUID());
            });
            mc.player.getInventory().selected = 0;
        });
        etape(1.2, t + " clic sur le contrevenant", mc -> {
            Player vu = mc.level.getPlayerByUUID(SoinShots.patient.uuid());
            if (vu == null) {
                SoinShots.echec(t + " carnet", "contrevenant non vu par le client");
            } else {
                mc.gameMode.interact(mc.player, vu, InteractionHand.MAIN_HAND);
            }
        });
        etape(0.8, t + " liste", mc -> {
            attendu(mc, t + " carnet", FineScreen.class);
            SoinShots.souris(mc, 2, 2);
        });
        image(t, "j-carnet-liste", "le carnet : motifs et montants");
        etape(0.4, t + " autre motif", mc -> {
            if (mc.screen instanceof FineScreen) {
                cliquerBoite(mc, PoliceLayout.fine(mc.screen.width, mc.screen.height).other());
            }
        });
        etape(0.5, t + " saisir", mc -> {
            if (mc.screen instanceof FineScreen) {
                var boites = mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                        .toList();
                if (boites.size() != 2) {
                    SoinShots.echec(t + " autre motif", "champs : " + boites.size());
                    return;
                }
                boites.get(0).setValue("Tags peints sur le mur de la mairie, la nuit");
                boites.get(1).setValue("1000");
                SoinShots.souris(mc, 2, 2);
            }
        });
        image(t, "j-carnet-libre", "motif libre");
        etape(0.4, t + " continuer", mc -> {
            if (mc.screen instanceof FineScreen) {
                cliquerBoite(mc, PoliceLayout.fine(mc.screen.width, mc.screen.height).other());
                SoinShots.souris(mc, 2, 2);
            }
        });
        image(t, "j-carnet-confirmation", "confirmation");
        etape(0.4, t + " dresser", mc -> {
            if (mc.screen instanceof FineScreen) {
                cliquerBoite(mc, PoliceLayout.fine(mc.screen.width, mc.screen.height).other());
            }
        });
        image(t, "j-carnet-dressee", "après « Dresser » : message au policier");

        etape(0.5, t + " bâtir la cellule", mc -> {
            SoinShots.patientEnFace(mc);
            SoinShots.surLeServeur(mc, joueur -> {
                ServerLevel monde = joueur.serverLevel();
                bati(monde, true);
                ServerPlayer autre = SoinShots.patient.joueur();
                joueur.getInventory().clearContent();
                joueur.getInventory().setItem(0, new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2));
                joueur.getInventory().setItem(1, new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
                joueur.getInventory().selected = 0;
                RestraintService.release(autre, RestraintService.Reason.STAFF, null);
                StunEffect.apply(autre, 400);
                var sortie = RestraintService.cuff(joueur, autre, InteractionHand.MAIN_HAND);
                StunEffect.remove(autre);
                if (sortie != RestraintService.Outcome.DONE) {
                    SoinShots.echec(t + " menotter", String.valueOf(sortie));
                }
                autre.teleportTo(0.5, sol(monde), 4.5);
                joueur.getInventory().selected = 8;
                joueur.teleportTo(monde, 0.5, sol(monde), 0.3, 0f, 8f);
            });
            mc.player.getInventory().selected = 8;
        });
        image(t, "k-porte-fermee", "la porte de cellule fermée, déverrouillée");
        etape(0.2, t + " verrouiller", mc -> SoinShots.surLeServeur(mc, joueur ->
                ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(joueur.serverLevel(),
                        porte(joueur.serverLevel()), true)));
        image(t, "k-porte-verrouillee", "la porte verrouillée");
        etape(0.2, t + " clic sur la porte", PoliceVisuels::clicPorte);
        etape(0.8, t + " écran de la cellule", mc -> {
            attendu(mc, t + " cellule", CellScreen.class);
            SoinShots.souris(mc, 2, 2);
        });
        image(t, "l-cellule-incarcerer", "un menotté à incarcérer");
        etape(0.4, t + " cinq minutes", mc -> {
            if (mc.screen instanceof CellScreen) {
                cliquerBoite(mc, PoliceLayout.cell(mc.screen.width, mc.screen.height, 1, 0, 5).durations().get(0));
            }
        });
        image(t, "l-cellule-incarcere", "après l'incarcération : message au policier");
        etape(0.4, t + " rouvrir", PoliceVisuels::clicPorte);
        etape(0.8, t + " détenus", mc -> {
            attendu(mc, t + " détenus", CellScreen.class);
            SoinShots.souris(mc, 2, 2);
        });
        image(t, "l-cellule-detenus", "un détenu et « Libérer »");
        etape(0.4, t + " ouvrir la porte", mc -> {
            if (mc.screen instanceof CellScreen) {
                cliquerBoite(mc, PoliceLayout.cell(mc.screen.width, mc.screen.height, 0, 1, 0).open());
            }
        });
        image(t, "k-porte-ouverte", "ouverte par le bouton, toujours verrouillée");
        etape(0.3, t + " de biais", mc -> SoinShots.surLeServeur(mc, joueur ->
                joueur.teleportTo(joueur.serverLevel(), -2.2, sol(joueur.serverLevel()), 1.2, -50f, 8f)));
        image(t, "k-porte-ouverte-biais", "la porte ouverte, de biais");
        etape(0.3, t + " de dedans", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerLevel monde = joueur.serverLevel();
            CellService.release(SoinShots.patient.joueur(), CellService.CellRelease.STAFF, null);
            RestraintService.release(SoinShots.patient.joueur(), RestraintService.Reason.STAFF, null);
            SoinShots.patient.joueur().teleportTo(30.5, sol(monde), 0.5);
            monde.setBlockAndUpdate(porte(monde), monde.getBlockState(porte(monde)).setValue(DoorBlock.OPEN, false));
            joueur.teleportTo(monde, 1.5, sol(monde), 5.5, 145f, 5f);
        }));
        image(t, "k-porte-de-dedans", "fermée, vue de l'intérieur");
        etape(0.3, t + " démonter", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerLevel monde = joueur.serverLevel();
            bati(monde, false);
            joueur.getInventory().clearContent();
            joueur.getInventory().setItem(0, new ItemStack(PoliceRegistry.FINE_BOOK.get()));
            joueur.getInventory().setItem(1, new ItemStack(PoliceRegistry.TASER.get()));
            joueur.getInventory().setItem(2, new ItemStack(PoliceRegistry.CELL_DOOR_ITEM.get()));
            joueur.getInventory().selected = 0;
            joueur.teleportTo(monde, 0.5, sol(monde), 0.5, 0f, 5f);
        }));
        etape(0.2, t + " fin des écrans", mc -> {
            mc.setScreen(null);
            mc.player.getInventory().selected = 0;
            SoinShots.surLeServeur(mc, joueur -> {
                joueur.getInventory().clearContent();
                joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f);
            });
        });
    }

    // --- Les objets du lot P2 (tâche 8) -----------------------------------------------------------------------------

    private static final List<String> NOUVEAUX = List.of("carnet", "pistolet-charge", "pistolet-vide", "porte");

    private static ItemStack nouveau(int i) {
        return switch (i) {
            case 0 -> new ItemStack(PoliceRegistry.FINE_BOOK.get());
            case 1 -> chargee();
            case 2 -> new ItemStack(PoliceRegistry.TASER.get());
            default -> new ItemStack(PoliceRegistry.CELL_DOOR_ITEM.get());
        };
    }

    private static ItemStack chargee() {
        ItemStack taser = new ItemStack(PoliceRegistry.TASER.get());
        ItemBattery.store(taser, PoliceConfig.taserCapacity(), PoliceConfig.taserCapacity());
        return taser;
    }

    /** Chaque objet neuf en main (les deux vues), à l'inventaire, au sol et sur un cadre. */
    private static void objetsP2(String t) {
        etape(0.3, t + " place nette", mc -> SoinShots.surLeServeur(mc, joueur -> {
            joueur.getInventory().clearContent();
            joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f);
        }));
        for (int i = 0; i < NOUVEAUX.size(); i++) {
            int n = i;
            String nom = NOUVEAUX.get(i);
            etape(0.3, t + " donner " + nom, mc -> {
                mc.player.getInventory().selected = 0;
                SoinShots.surLeServeur(mc, joueur -> joueur.getInventory().setItem(0, nouveau(n)));
            });
            etape(1.2, t + " en main " + nom, mc -> {
                if (mc.player.getMainHandItem().isEmpty()) {
                    SoinShots.echec(t + " " + nom, "rien en main");
                }
                SoinShots.capturer(mc, t + "-m-a-main-" + nom, nom + " en main");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
            etape(0.8, t + " tenu " + nom, mc -> {
                SoinShots.capturer(mc, t + "-m-b-tenu-" + nom, nom + " tenu, vu de face");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(70f);
                mc.player.setYHeadRot(70f);
            });
            etape(0.8, t + " tenu de côté " + nom, mc -> {
                SoinShots.capturer(mc, t + "-m-b-tenu-dos-" + nom, nom + " tenu, vu de dos");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setYRot(0f);
                mc.player.setYHeadRot(0f);
            });
        }
        etape(0.3, t + " quatre objets", mc -> SoinShots.surLeServeur(mc, joueur -> {
            for (int i = 0; i < NOUVEAUX.size(); i++) {
                joueur.getInventory().setItem(i, nouveau(i));
                joueur.getInventory().setItem(9 + i, nouveau(i));
            }
        }));
        etape(1.0, t + " inventaire des nouveaux", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        image(t, "m-c-inventaire", "carnet, pistolet chargé et vide, porte à l'inventaire");
        etape(0.2, t + " fermer l'inventaire des nouveaux", mc -> {
            mc.setScreen(null);
            SoinShots.surLeServeur(mc, joueur -> {
                joueur.getInventory().clearContent();
                ServerLevel monde = joueur.serverLevel();
                int sol = sol(monde);
                for (int i = 0; i < NOUVEAUX.size(); i++) {
                    ItemEntity e = new ItemEntity(monde, 1.4 - i * 0.6, sol + 0.05, 2.0, nouveau(i));
                    e.setDeltaMovement(Vec3.ZERO);
                    e.setPickUpDelay(32767);
                    monde.addFreshEntity(e);
                }
                joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 45f);
            });
        });
        etape(2.0, t + " nouveaux au sol", mc -> SoinShots.capturer(mc, t + "-m-d-au-sol-1", "au sol"));
        etape(1.6, t + " nouveaux au sol 2", mc -> SoinShots.capturer(mc, t + "-m-d-au-sol-2", "au sol, plus tard"));
        etape(0.3, t + " nouveaux sur des cadres", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ranger(joueur);
            ServerLevel monde = joueur.serverLevel();
            int sol = sol(monde);
            for (int x = -3; x <= 3; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlockAndUpdate(new BlockPos(x, sol + y, 3), Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
            }
            for (int i = 0; i < NOUVEAUX.size(); i++) {
                ItemFrame cadre = new ItemFrame(monde, new BlockPos(1 - i % 2, sol + 2 - i / 2, 2), Direction.NORTH);
                cadre.setItem(nouveau(i), false);
                monde.addFreshEntity(cadre);
            }
            joueur.teleportTo(monde, 1.0, sol, 0.9, 0f, 0f);
        }));
        etape(2.0, t + " image des cadres neufs", mc -> SoinShots.capturer(mc, t + "-m-e-cadres", "sur des cadres"));
        etape(0.2, t + " ranger les cadres neufs", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ranger(joueur);
            joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f);
        }));
    }

    /**
     * La porte aux quatre orientations : à gauche déverrouillée, au milieu verrouillée, à droite verrouillée à gonds
     * droits et ouverte ; la caméra du côté où le panneau est posé, puis de l'autre côté.
     */
    private static void portes(String t) {
        for (Direction face : Direction.Plane.HORIZONTAL) {
            String nom = face.getName();
            Direction droite = face.getClockWise();
            etape(0.3, t + " portes " + nom, mc -> SoinShots.surLeServeur(mc, joueur -> {
                ServerLevel monde = joueur.serverLevel();
                trois(monde, face, true);
                BlockPos centre = new BlockPos(0, sol(monde), -8);
                joueur.teleportTo(monde, 0.5 - face.getStepX() * 3.2, centre.getY(), -7.5 - face.getStepZ() * 3.2,
                        face.toYRot(), 6f);
            }));
            image(t, "n-porte-" + nom, "orientation " + nom + " : libre, verrouillée, ouverte à gonds droits");
            etape(0.3, t + " portes " + nom + " revers", mc -> SoinShots.surLeServeur(mc, joueur -> joueur.teleportTo(
                    joueur.serverLevel(), 0.5 + face.getStepX() * 3.2 + droite.getStepX() * 0.01,
                    joueur.getY(), -7.5 + face.getStepZ() * 3.2 + droite.getStepZ() * 0.01,
                    face.getOpposite().toYRot(), 6f)));
            image(t, "n-porte-" + nom + "-revers", "orientation " + nom + ", de l'autre côté");
            etape(0.3, t + " démonter " + nom, mc -> SoinShots.surLeServeur(mc,
                    joueur -> trois(joueur.serverLevel(), face, false)));
        }
        etape(0.2, t + " retour", mc -> SoinShots.surLeServeur(mc, joueur ->
                joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f)));
    }

    /** Trois portes à la file autour de (0, sol, -8), séparées par des piliers ; {@code poser} faux les retire. */
    private static void trois(ServerLevel monde, Direction face, boolean poser) {
        Direction droite = face.getClockWise();
        BlockPos centre = new BlockPos(0, monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 20, -8), -8);
        int drapeaux = net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        for (int i = -3; i <= 3; i++) {
            for (int y = 0; y < 2; y++) {
                BlockPos p = centre.relative(droite, i).above(y);
                if (!poser) {
                    monde.setBlock(p, Blocks.AIR.defaultBlockState(), drapeaux);
                } else if (i % 2 != 0) {
                    monde.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), drapeaux);
                } else {
                    var etat = PoliceRegistry.CELL_DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, face)
                            .setValue(CellDoorBlock.LOCKED, i >= 0)
                            .setValue(DoorBlock.OPEN, i == 2)
                            .setValue(DoorBlock.HINGE, i == 2 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
                            .setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                    monde.setBlock(p, etat, drapeaux);
                }
            }
        }
    }

    /** Le tir : fils et étincelles, saisis aussitôt après le clic, en première personne puis de côté. */
    private static void tir(String t) {
        for (String vue : List.of("main", "dos")) {
            etape(0.3, t + " viser " + vue, mc -> {
                mc.player.getInventory().selected = 0;
                SoinShots.surLeServeur(mc, joueur -> {
                    ServerLevel monde = joueur.serverLevel();
                    joueur.getInventory().setItem(0, chargee());
                    joueur.getCooldowns().removeCooldown(PoliceRegistry.TASER.get());
                    joueur.teleportTo(monde, 0.5, sol(monde), -1.5, 0f, 8f);
                    ServerPlayer autre = SoinShots.patient.joueur();
                    StunEffect.remove(autre);
                    autre.teleportTo(0.5, sol(monde), 3.5);
                });
            });
            etape(1.2, t + " tirer " + vue, mc -> {
                if ("dos".equals(vue)) {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                }
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            });
            etape(0.2, t + " image tir " + vue, mc -> SoinShots.capturer(mc, t + "-o-tir-" + vue, "tir, vue " + vue));
            etape(0.8, t + " après le tir " + vue, mc -> {
                SoinShots.capturer(mc, t + "-o-tir-" + vue + "-apres", "juste après, vue " + vue);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                SoinShots.surLeServeur(mc, joueur -> {
                    StunEffect.remove(SoinShots.patient.joueur());
                    joueur.getInventory().clearContent();
                });
            });
        }
        etape(0.3, t + " fin du tir", mc -> SoinShots.surLeServeur(mc, joueur ->
                joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f)));
    }

    private static void enMain(String t) {
        for (int i = 0; i < OBJETS.size(); i++) {
            int n = i;
            String nom = OBJETS.get(i);
            etape(0.2, t + " donner " + nom, mc -> SoinShots.surLeServeur(mc,
                    joueur -> joueur.getInventory().setItem(0, objet(joueur, n))));
            etape(1.2, t + " en main " + nom, mc -> {
                if (mc.player.getMainHandItem().isEmpty()) {
                    SoinShots.echec(t + " " + nom, "rien en main");
                }
                SoinShots.capturer(mc, t + "-a-main-" + nom, nom + " en main");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
            etape(0.8, t + " tenu " + nom, mc -> {
                SoinShots.capturer(mc, t + "-b-tenu-" + nom, nom + " tenu, vu de face");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
        }
    }

    private static void inventaire(String t) {
        etape(0.3, t + " six objets", mc -> SoinShots.surLeServeur(mc, joueur -> {
            for (int i = 0; i < OBJETS.size(); i++) {
                joueur.getInventory().setItem(i, objet(joueur, i));
                joueur.getInventory().setItem(9 + i, objet(joueur, i));
            }
        }));
        etape(1.0, t + " inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        etape(0.5, t + " image inventaire", mc -> SoinShots.capturer(mc, t + "-c-inventaire", "les six objets"));
        int[] survoles = {0, 1, 2, 4, 5};
        for (int i : survoles) {
            etape(0.2, t + " survol " + OBJETS.get(i), mc -> survoler(mc, 9 + i));
            etape(0.4, t + " infobulle " + OBJETS.get(i), mc -> SoinShots.capturer(mc,
                    t + "-c-infobulle-" + OBJETS.get(i), "infobulle " + OBJETS.get(i)));
        }
        etape(0.2, t + " fermer l'inventaire", mc -> {
            mc.setScreen(null);
            SoinShots.surLeServeur(mc, joueur -> joueur.getInventory().clearContent());
        });
    }

    /** Pose le curseur du jeu sur la case de l'inventaire du joueur de ce numéro, dans l'écran ouvert. */
    private static void survoler(Minecraft mc, int numero) {
        if (!(mc.screen instanceof AbstractContainerScreen<?> ecran)) {
            SoinShots.echec("survol", "pas d'écran : " + mc.screen);
            return;
        }
        Slot c = ecran.getMenu().slots.stream()
                .filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == numero)
                .findFirst().orElseThrow();
        SoinShots.souris(mc, ecran.getGuiLeft() + c.x + 8, ecran.getGuiTop() + c.y + 8);
    }

    private static AABB autour(Entity e) {
        return e.getBoundingBox().inflate(8);
    }

    private static void ranger(ServerPlayer joueur) {
        ServerLevel monde = joueur.serverLevel();
        monde.getEntitiesOfClass(ItemEntity.class, autour(joueur)).forEach(Entity::discard);
        monde.getEntitiesOfClass(ItemFrame.class, autour(joueur)).forEach(Entity::discard);
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y < 4; y++) {
                monde.setBlockAndUpdate(new BlockPos(x, sol(monde) + y, 3), Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void auSol(String t) {
        etape(0.3, t + " au sol", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerLevel monde = joueur.serverLevel();
            int sol = sol(monde);
            for (int i = 0; i < OBJETS.size(); i++) {
                // Le regard vers le sud : l'ouest (x décroissant) est à droite de l'écran.
                ItemEntity e = new ItemEntity(monde, 1.75 - i * 0.5, sol + 0.05, 2.2, objet(joueur, i));
                e.setDeltaMovement(Vec3.ZERO);
                e.setPickUpDelay(32767);
                monde.addFreshEntity(e);
            }
            joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 42f);
        }));
        etape(2.0, t + " image au sol", mc -> {
            int vus = mc.level.getEntitiesOfClass(ItemEntity.class, autour(mc.player)).size();
            if (vus != OBJETS.size()) {
                SoinShots.echec(t + " au sol", "objets au sol vus par le client : " + vus);
            }
            SoinShots.capturer(mc, t + "-d-au-sol-1", "au sol");
        });
        // Les objets plats tournent : une seconde image, un quart de tour plus tard.
        etape(1.6, t + " image au sol 2", mc -> SoinShots.capturer(mc, t + "-d-au-sol-2", "au sol, plus tard"));
        etape(0.2, t + " ranger le sol", mc -> SoinShots.surLeServeur(mc, PoliceVisuels::ranger));
    }

    private static void cadres(String t) {
        etape(0.5, t + " cadres", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerLevel monde = joueur.serverLevel();
            int sol = sol(monde);
            for (int x = -3; x <= 3; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlockAndUpdate(new BlockPos(x, sol + y, 3), Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
            }
            for (int i = 0; i < OBJETS.size(); i++) {
                ItemFrame cadre = new ItemFrame(monde, new BlockPos(1 - i % 3, sol + 2 - i / 3, 2), Direction.NORTH);
                cadre.setItem(objet(joueur, i), false);
                monde.addFreshEntity(cadre);
            }
            joueur.teleportTo(monde, 0.5, sol, 0.4, 0f, 0f);
        }));
        etape(2.0, t + " image cadres", mc -> SoinShots.capturer(mc, t + "-e-cadres", "sur des cadres"));
        etape(0.2, t + " ranger les cadres", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ranger(joueur);
            joueur.teleportTo(joueur.serverLevel(), 0.5, sol(joueur.serverLevel()), 0.5, 0f, 5f);
        }));
    }

    private static void etourdi(String t) {
        etape(0.3, t + " étourdi", mc -> SoinShots.surLeServeur(mc, joueur -> StunEffect.apply(joueur, 600)));
        etape(1.0, t + " image étourdi", mc -> {
            SoinShots.capturer(mc, t + "-f-etourdi-hud", "étourdi, icône du HUD");
            mc.setScreen(new InventoryScreen(mc.player));
        });
        etape(0.6, t + " image étourdi inventaire", mc -> {
            SoinShots.capturer(mc, t + "-f-etourdi-inventaire", "étourdi, effet à l'inventaire");
            mc.setScreen(null);
            SoinShots.surLeServeur(mc, StunEffect::remove);
        });
    }

    // --- La fouille ------------------------------------------------------------------------------------------------

    private static final net.minecraft.world.item.Item[] CONTENU = {
            Items.IRON_PICKAXE, Items.BREAD, Items.TORCH, Items.OAK_PLANKS, Items.COBBLESTONE, Items.IRON_INGOT,
            Items.APPLE, Items.STRING, Items.COAL, Items.ARROW, Items.BOW, Items.LEATHER, Items.PAPER, Items.GLASS_BOTTLE,
            Items.FLINT_AND_STEEL, Items.COMPASS, Items.CLOCK, Items.REDSTONE, Items.GOLD_INGOT, Items.DIAMOND};

    private static void remplir(ServerPlayer police, ServerPlayer fouille) {
        var inv = fouille.getInventory();
        inv.clearContent();
        for (int i = 0; i < 36; i++) {
            var item = CONTENU[i % CONTENU.length];
            inv.setItem(i, new ItemStack(item, item.getMaxStackSize() == 1 ? 1 : 1 + (i * 7) % 64));
        }
        inv.setItem(1, new ItemStack(Coin.values()[0].item(), 42));
        inv.setItem(2, scelle(police, new ItemStack(Items.DIAMOND, 3), "2026-0099"));
        inv.setItem(3, new ItemStack(PoliceRegistry.POLICE_BATON.get()));
        inv.setItem(4, new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
        inv.setItem(36, new ItemStack(Items.IRON_BOOTS));
        inv.setItem(37, new ItemStack(Items.IRON_LEGGINGS));
        inv.setItem(38, new ItemStack(Items.LEATHER_CHESTPLATE));
        inv.setItem(39, new ItemStack(Items.IRON_HELMET));
        inv.setItem(40, new ItemStack(Items.SHIELD));
    }

    private static void ouvrir(String t, String quoi) {
        etape(0.8, t + " ouvrir la fouille " + quoi, mc -> SoinShots.surLeServeur(mc, joueur -> {
            var sortie = SearchService.open(joueur, SoinShots.patient.joueur());
            if (sortie != SearchService.Outcome.OPENED) {
                SoinShots.echec(t + " fouille " + quoi, "ouverture : " + sortie);
            }
        }));
    }

    private static boolean fouilleOuverte(Minecraft mc, String t) {
        if (mc.screen instanceof SearchScreen) {
            return true;
        }
        SoinShots.echec(t + " fouille", "écran de fouille absent : " + mc.screen);
        return false;
    }

    /** Le vrai clic gauche de l'écran sur la case {@code i} du fouillé. */
    private static void cliquer(Minecraft mc, String t, int i) {
        if (!fouilleOuverte(mc, t)) {
            return;
        }
        SearchScreen ecran = (SearchScreen) mc.screen;
        Slot c = ecran.getMenu().slots.get(i);
        double x = ecran.getGuiLeft() + c.x + 8;
        double y = ecran.getGuiTop() + c.y + 8;
        SoinShots.souris(mc, x, y);
        ecran.mouseClicked(x, y, 0);
        ecran.mouseReleased(x, y, 0);
    }

    private static void statut(Minecraft mc, String t, SearchService.Outcome attendu) {
        if (fouilleOuverte(mc, t)) {
            var vu = ((SearchScreen) mc.screen).getMenu().status();
            if (vu != attendu) {
                SoinShots.echec(t + " statut", "attendu " + attendu + ", vu " + vu);
            }
        }
    }

    /** Aucune ligne d'état de l'écran ne doit être coupée. */
    private static void largeurs(Minecraft mc, String t) {
        int place = 2 * SearchMenu.SLOT_X + 9 * SearchMenu.SLOT_PITCH - 2 - 2 * SearchMenu.SLOT_X;
        for (String cle : List.of("hint", "status.done", "status.changed", "status.full", "status.money", "status.bag",
                "status.no_bag", "yours")) {
            Component ligne = Component.translatable("gui.oneforallsurvival.police.search." + cle);
            int large = mc.font.width(ligne);
            SoinShots.journal(String.format(Locale.ROOT, "%s ligne %s : %d px sur %d « %s »", t, cle, large, place,
                    ligne.getString()));
            if (large > place) {
                SoinShots.echec(t + " largeur " + cle, large + " px pour " + place);
            }
        }
    }

    private static void fouille(String t) {
        etape(0.3, t + " préparer le fouillé", mc -> {
            mc.player.getInventory().selected = 0;
            SoinShots.patientEnFace(mc);
        });
        etape(1.0, t + " menotter", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerPlayer autre = SoinShots.patient.joueur();
            joueur.getInventory().clearContent();
            joueur.getInventory().setItem(0, new ItemStack(PoliceRegistry.HANDCUFFS.get(), 2));
            joueur.getInventory().setItem(1, new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
            joueur.getInventory().setItem(2, new ItemStack(PoliceRegistry.POLICE_BATON.get()));
            joueur.getInventory().setItem(9, new ItemStack(PoliceRegistry.EVIDENCE_BAG.get(), 8));
            joueur.getInventory().selected = 0;
            remplir(joueur, autre);
            RestraintService.release(autre, RestraintService.Reason.STAFF, null);
            StunEffect.apply(autre, 400);
            var sortie = RestraintService.cuff(joueur, autre, InteractionHand.MAIN_HAND);
            StunEffect.remove(autre);
            SoinShots.journal("pose des menottes : " + sortie);
            if (sortie != RestraintService.Outcome.DONE) {
                SoinShots.echec(t + " menotter", String.valueOf(sortie));
            }
        }));
        ouvrir(t, "pleine");
        etape(0.8, t + " curseur écarté", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.6, t + " image fouille pleine", mc -> {
            fouilleOuverte(mc, t);
            largeurs(mc, t);
            SoinShots.capturer(mc, t + "-g-fouille-pleine", "fouille d'un inventaire plein");
        });
        etape(0.4, t + " confisquer", mc -> cliquer(mc, t, 5));
        etape(1.0, t + " curseur après saisie", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.4, t + " image saisie", mc -> {
            statut(mc, t, SearchService.Outcome.DONE);
            SoinShots.capturer(mc, t + "-g-fouille-saisi", "après une saisie");
        });
        etape(0.4, t + " argent", mc -> cliquer(mc, t, 1));
        etape(0.8, t + " curseur après argent", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.4, t + " image argent", mc -> {
            statut(mc, t, SearchService.Outcome.MONEY);
            SoinShots.capturer(mc, t + "-g-fouille-argent", "refus de l'argent");
        });
        etape(0.3, t + " survol du sac saisi", mc -> {
            if (fouilleOuverte(mc, t)) {
                SearchScreen ecran = (SearchScreen) mc.screen;
                Slot c = ecran.getMenu().slots.get(2);
                SoinShots.souris(mc, ecran.getGuiLeft() + c.x + 8, ecran.getGuiTop() + c.y + 8);
            }
        });
        etape(0.5, t + " image infobulle fouille", mc -> {
            SoinShots.capturer(mc, t + "-g-fouille-infobulle", "infobulle d'un sac scellé du fouillé");
            mc.player.closeContainer();
        });
        etape(0.5, t + " vider le fouillé", mc -> SoinShots.surLeServeur(mc,
                joueur -> SoinShots.patient.joueur().getInventory().clearContent()));
        ouvrir(t, "vide");
        etape(0.8, t + " curseur écarté", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.6, t + " image fouille vide", mc -> {
            fouilleOuverte(mc, t);
            SoinShots.capturer(mc, t + "-h-fouille-vide", "fouille d'un inventaire vide");
            mc.player.closeContainer();
        });
        etape(0.5, t + " cagoule", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerPlayer autre = SoinShots.patient.joueur();
            remplir(joueur, autre);
            autre.getInventory().setItem(39, new ItemStack(IdentityRegistry.CAGOULE.get()));
            // Le joueur d'essai n'a pas le tic qui diffuse son équipement : un vrai joueur le fait tout seul.
            joueur.connection.send(new ClientboundSetEquipmentPacket(autre.getId(),
                    List.of(Pair.of(EquipmentSlot.HEAD, autre.getItemBySlot(EquipmentSlot.HEAD)))));
        }));
        etape(1.0, t + " plaque masquée", mc -> {
            Player vu = mc.level.getPlayerByUUID(SoinShots.patient.uuid());
            if (vu == null || !vu.getItemBySlot(EquipmentSlot.HEAD).is(IdentityRegistry.CAGOULE.get())) {
                SoinShots.echec(t + " cagoule", "le client ne voit pas la cagoule du fouillé");
            }
            SoinShots.capturer(mc, t + "-i-masque-plaque", "la personne masquée devant le policier, sans écran");
        });
        ouvrir(t, "masquée");
        etape(0.8, t + " curseur écarté", mc -> SoinShots.souris(mc, 2, 2));
        etape(0.6, t + " image fouille masquée", mc -> {
            if (fouilleOuverte(mc, t)) {
                SoinShots.journal("titre : " + mc.screen.getTitle().getString());
            }
            SoinShots.capturer(mc, t + "-i-fouille-masque", "fouille d'une personne masquée, chat");
        });
        // Le plus long titre courant : le libellé « Agriculteur » devant un pseudo de seize lettres larges.
        etape(0.3, t + " titre long", mc -> {
            if (fouilleOuverte(mc, t)) {
                SearchMenu menu = ((SearchScreen) mc.screen).getMenu();
                mc.screen = null; // sans fermer le menu : seul le titre change
                mc.setScreen(new SearchScreen(menu, mc.player.getInventory(), Component.translatable(
                        "gui.oneforallsurvival.police.search.title", "[Agriculteur] WWWWWWWWWWWWWWWW")));
            }
        });
        etape(0.6, t + " image titre long", mc -> {
            SoinShots.capturer(mc, t + "-i-fouille-titre-long", "titre le plus long, rétréci");
            largeursAnglaises(mc, t);
            mc.player.closeContainer();
        });
    }

    /** Les mêmes lignes en anglais, lues dans le fichier de langue (le client d'essai est en français). */
    private static void largeursAnglaises(Minecraft mc, String t) {
        int place = 2 * SearchMenu.SLOT_X + 9 * SearchMenu.SLOT_PITCH - 2 - 2 * SearchMenu.SLOT_X;
        try (var lu = mc.getResourceManager()
                .openAsReader(new ResourceLocation("oneforallsurvival", "lang/en_us.json"))) {
            JsonObject langue = JsonParser.parseReader(lu).getAsJsonObject();
            for (var e : langue.entrySet()) {
                if (e.getKey().startsWith("gui.oneforallsurvival.police.search.") && !e.getKey().endsWith(".title")) {
                    int large = mc.font.width(e.getValue().getAsString());
                    SoinShots.journal(t + " en_us " + e.getKey() + " : " + large + " px sur " + place);
                    if (large > place) {
                        SoinShots.echec(t + " largeur en_us " + e.getKey(), large + " px pour " + place);
                    }
                }
            }
        } catch (IOException e) {
            SoinShots.echec(t + " en_us", e.toString());
        }
    }

    // --- L'extrait de casier ---------------------------------------------------------------------------------------

    private static void casier(String t) {
        etape(0.8, t + " extrait", mc -> SoinShots.surLeServeur(mc, joueur -> {
            ServerPlayer autre = SoinShots.patient.joueur();
            autre.getInventory().clearContent();
            CriminalRecords.noteAbout(autre, PoliceAction.CONFISCATE, joueur,
                    "Confiscation : 64 × minecraft:waxed_weathered_cut_copper_stairs — sac 2026-0042");
            CriminalRecords.noteAbout(autre, PoliceAction.RECORD_NOTE, joueur,
                    "MMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMM WWWWWWWWWWWWWWWWWWWWWWWW fin");
            CriminalRecords.noteAbout(autre, PoliceAction.RECORD_NOTE, joueur,
                    "Vu près de la mairie à la tombée de la nuit, a refusé de répondre aux questions posées.");
            joueur.getInventory().clearContent();
            joueur.server.getCommands().performPrefixedCommand(joueur.createCommandSourceStack(),
                    "police extract " + autre.getGameProfile().getName());
        }));
        etape(1.0, t + " livre en main", mc -> SoinShots.surLeServeur(mc, joueur -> {
            var inv = joueur.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(Items.WRITTEN_BOOK)) {
                    ItemStack livre = inv.removeItemNoUpdate(i);
                    inv.setItem(0, livre);
                    return;
                }
            }
            SoinShots.echec(t + " casier", "aucun livre remis");
        }));
        etape(1.2, t + " ouvrir le livre", mc -> {
            mc.player.getInventory().selected = 0;
            SoinShots.clicSouris(mc);
        });
        etape(1.0, t + " image livre 1", mc -> {
            if (!(mc.screen instanceof BookViewScreen)) {
                SoinShots.echec(t + " casier", "livre non ouvert : " + mc.screen);
                return;
            }
            lignes(mc, t);
            SoinShots.souris(mc, 2, 2);
            SoinShots.capturer(mc, t + "-j-extrait-1", "extrait de casier, page 1");
        });
        for (int p = 2; p <= 4; p++) {
            int page = p;
            etape(0.3, t + " tourner " + page, mc -> {
                if (mc.screen instanceof BookViewScreen livre) {
                    livre.keyPressed(GLFW.GLFW_KEY_PAGE_DOWN, 0, 0);
                }
            });
            etape(0.5, t + " image livre " + page, mc -> SoinShots.capturer(mc, t + "-j-extrait-" + page,
                    "extrait de casier, page " + page));
        }
        etape(0.3, t + " fermer le livre", mc -> {
            mc.setScreen(null);
            SoinShots.surLeServeur(mc, joueur -> {
                joueur.getInventory().clearContent();
                RestraintService.release(SoinShots.patient.joueur(), RestraintService.Reason.STAFF, null);
                ranger(joueur);
            });
        });
    }

    /** Une page de livre ne montre que 14 lignes de 114 pixels : compte les lignes avec la police du jeu. */
    private static void lignes(Minecraft mc, String t) {
        ItemStack livre = mc.player.getMainHandItem();
        ListTag pages = livre.getOrCreateTag().getList("pages", Tag.TAG_STRING);
        for (int p = 0; p < pages.size(); p++) {
            Component texte = Component.Serializer.fromJson(pages.getString(p));
            int vues = mc.font.split(texte, 114).size();
            int voulues = texte.getString().split("\n", -1).length;
            SoinShots.journal(t + " page " + (p + 1) + " : " + vues + " lignes à l'écran, " + voulues + " écrites");
            if (vues > 14) {
                SoinShots.echec(t + " page " + (p + 1), vues + " lignes : la fin est coupée");
            }
        }
    }
}
