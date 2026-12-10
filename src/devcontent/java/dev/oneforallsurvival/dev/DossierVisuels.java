package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.medical.record.RecordService;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.medical.record.client.RecordLayout;
import dev.oneforallsurvival.medical.record.client.RecordScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Captures du dossier médical (lot M3, tâche 7 ; {@code -PsoinShots -PsoinShotsDossier}) : le sien vide, celui d'un
 * patient bien rempli (survol compris), une note longue tapée puis ajoutée, la copie remise puis lue, son infobulle, et
 * le refus d'un citoyen. Les clics passent par le jeu (clic sur l'entité) et par l'écran (ses boutons).
 */
final class DossierVisuels {

    private static final String NOTE = "Allergie à la morphine, à ne jamais lui donner. Ancienne fracture du bras "
            + "gauche mal remise : revoir dans trois jours, sans forcer sur la marche.";

    private static volatile boolean rempli;

    private DossierVisuels() {}

    static void composer() {
        // En français, la langue la plus longue (en mémoire seulement).
        pas(0.5, "langue", mc -> {
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        deroule("1280x720", 1280, 720, 2);
        deroule("320x240", 640, 480, 2);
    }

    private static void deroule(String t, int largeur, int hauteur, int echelle) {
        pas(0.5, t + " préparer", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            serveur(mc, (serveur, joueur) -> {
                ServerPlayer p = SoinShots.patient.joueur();
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                BlesseGameTests.soigner(p);
                p.teleportTo(monde, 0.5, sol, 2.5, 180f, 0f);
                joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 25f);
                joueur.getInventory().clearContent();
                joueur.getInventory().setItem(0, new ItemStack(ForgeRegistries.ITEMS
                        .getValue(new ResourceLocation("oneforallsurvival", "test_record_tool"))));
                joueur.getInventory().selected = 0;
                role(serveur, joueur, RoleBook.DOCTOR_ROLE_ID);
                if (!rempli) {
                    rempli = true;
                    remplir(serveur, p, joueur);
                }
                RecordService.forgetDelays(joueur.getUUID());
                RecordService.forgetDelays(p.getUUID());
            });
        });
        pas(1.2, t + " mon dossier", mc -> {
            mc.player.getInventory().selected = 0;
            mc.player.setXRot(80f);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        image(t, "a-vide", "son propre dossier, vide", true);
        pas(0.8, t + " viser le patient", mc -> {
            mc.player.setXRot(15f);
            mc.player.setYRot(0f);
            clicPatient(mc);
        });
        image(t, "b-plein", "dossier d'un patient, première page", false);
        pas(0.4, t + " défiler et survoler", mc -> ecran(mc, e -> {
            e.mouseScrolled(0, 0, -100);
            RecordLayout.Box b = e.layout().older();
            SoinShots.souris(mc, b.x() + 8, b.y() + 8);
        }));
        image(t, "c-bas", "bas de la première page, survol de la page suivante", false);
        pas(0.4, t + " page suivante", mc -> ecran(mc, e -> clic(e, e.layout().older())));
        image(t, "d-page2", "seconde page", false);
        pas(0.4, t + " première page", mc -> ecran(mc, e -> clic(e, e.layout().newer())));
        pas(0.8, t + " taper la note", mc -> ecran(mc, e -> {
            for (char c : NOTE.toCharArray()) {
                e.charTyped(c, 0);
            }
            SoinShots.souris(mc, 4, 4);
        }));
        image(t, "e-saisie", "une note longue dans le champ", false);
        pas(0.4, t + " ajouter", mc -> ecran(mc, e -> clic(e, e.layout().add())));
        image(t, "f-ajoutee", "la note ajoutée, en haut de la liste", false);
        pas(0.4, t + " remettre une copie", mc -> ecran(mc, e -> clic(e, e.layout().copy())));
        image(t, "g-remise", "copie remise", false);
        pas(0.5, t + " passer la copie au joueur", mc -> {
            mc.setScreen(null);
            serveur(mc, (serveur, joueur) -> {
                var sac = SoinShots.patient.joueur().getInventory();
                for (int i = 0; i < sac.getContainerSize(); i++) {
                    if (sac.getItem(i).is(MedicalRegistry.MEDICAL_COPY.get())) {
                        joueur.getInventory().setItem(1, sac.removeItemNoUpdate(i));
                    }
                }
                joueur.inventoryMenu.broadcastChanges();
            });
        });
        pas(0.8, t + " tenir la copie", mc -> {
            if (!mc.player.getInventory().getItem(1).is(MedicalRegistry.MEDICAL_COPY.get())) {
                SoinShots.echec(t + " copie", "la copie n'est pas arrivée");
            }
            mc.player.getInventory().selected = 1;
            mc.player.setXRot(60f);
        });
        pas(0.8, t + " image en main", mc -> SoinShots.capturer(mc, t + "-h-main", "la copie en main"));
        pas(0.3, t + " inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.5, t + " survoler la copie", mc -> {
            if (mc.screen instanceof InventoryScreen e) {
                var s = e.getMenu().slots.get(37);
                SoinShots.souris(mc, e.getGuiLeft() + s.x + 8, e.getGuiTop() + s.y + 8);
            }
        });
        pas(0.5, t + " image infobulle", mc -> {
            SoinShots.capturer(mc, t + "-i-infobulle", "infobulle de la copie");
            mc.setScreen(null);
        });
        pas(0.5, t + " lire la copie", mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        image(t, "j-copie", "la copie lue", true);
        pas(0.5, t + " citoyen", mc -> {
            mc.player.getInventory().selected = 0;
            serveur(mc, (serveur, joueur) -> {
                role(serveur, joueur, RoleBook.DEFAULT_ROLE_ID);
                RecordService.forgetDelays(joueur.getUUID());
            });
        });
        pas(0.8, t + " clic du citoyen", mc -> {
            mc.player.setXRot(15f);
            mc.player.setYRot(0f);
            clicPatient(mc);
        });
        pas(0.8, t + " image refus", mc -> {
            if (mc.screen != null) {
                SoinShots.echec(t + " citoyen", "aucun écran attendu : " + mc.screen);
            }
            SoinShots.capturer(mc, t + "-k-citoyen", "refus d'un citoyen");
        });
    }

    private static void remplir(MinecraftServer serveur, ServerPlayer patient, ServerPlayer docteur) {
        long jour = serveur.overworld().getDayTime();
        MedicalRecords dossiers = MedicalRecords.get(serveur);
        ResourceLocation bandage = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
        for (int i = 0; i < 56; i++) {
            RecordText.Stamp at = new RecordText.Stamp(i, jour, System.currentTimeMillis() - (56 - i) * 3_600_000L);
            RecordLine ligne = switch (i % 4) {
                case 0 -> RecordText.downed(at);
                case 1 -> RecordText.revived(at, dev.oneforallsurvival.medical.DownedService.Revival.GUARD,
                        RecordLine.NOBODY, "");
                case 2 -> RecordText.care(at, UUID.randomUUID(), "Alex", dev.oneforallsurvival.medical.CareLevel.FIRST_AID,
                        bandage, "left_arm");
                default -> RecordText.care(at, docteur.getUUID(), "Robin",
                        dev.oneforallsurvival.medical.CareLevel.MEDICAL,
                        new ResourceLocation("firstaid", "plaster"), "right_leg");
            };
            MedicalRecords.write(patient, ligne);
        }
        dossiers.addNote(patient.getUUID(), docteur, "Revient souvent de la jungle : surveiller la jambe droite.");
    }

    private static void role(MinecraftServer serveur, ServerPlayer joueur, String role) {
        RoleSavedData.get(serveur).book().assign(joueur.getUUID(), role);
    }

    private static void clicPatient(Minecraft mc) {
        Player cible = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElse(null);
        if (cible == null) {
            SoinShots.echec("clic", "patient absent du client");
            return;
        }
        mc.gameMode.interact(mc.player, cible, InteractionHand.MAIN_HAND);
    }

    private static void image(String t, String id, String quoi, boolean copieOuSoi) {
        pas(1.2, t + " " + id + " image", mc -> {
            if (!(mc.screen instanceof RecordScreen e)) {
                SoinShots.echec(t + " " + id, "écran du dossier absent : " + mc.screen);
                return;
            }
            SoinShots.journal(t + " " + id + " : " + e.rows().size() + " rangées, page "
                    + (e.page() == null ? "copie" : e.page().page() + "/" + e.page().pages() + ", " + e.page().total()
                            + " lignes"));
            SoinShots.capturer(mc, t + "-" + id, quoi);
            if (copieOuSoi) {
                mc.setScreen(null);
            }
        });
    }

    private static void ecran(Minecraft mc, Consumer<RecordScreen> geste) {
        if (mc.screen instanceof RecordScreen e) {
            geste.accept(e);
        } else {
            SoinShots.echec("écran", "écran du dossier absent : " + mc.screen);
        }
    }

    private static void clic(RecordScreen e, RecordLayout.Box b) {
        e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }
}
