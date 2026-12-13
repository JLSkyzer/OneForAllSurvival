package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.LyingClient;
import dev.oneforallsurvival.hospital.client.PharmacyScreen;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyLayout;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.pharmacy.PillFlaskItem;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La chambre et la pharmacie à un vrai client, en conditions réelles (lot M6, tâches 11 et 12, {@code -PwithPack
 * -PsoinShots -PsoinShotsSejour}) : coffret câblé depuis une source, voyants des appareils, perfusion, vrai clic sur le
 * lit, vue depuis l'oreiller, bip du moniteur entendu, coupure ; puis la chaîne complète aux quatre machines par de
 * vrais clics de cases et de boutons (flèches et molette comprises), un flacon versé d'un vrai clic et une pilule avalée ;
 * enfin les écrans en anglais à 320 x 240.
 */
final class SejourVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static volatile String etatLu = "";
    private static final List<String> SONS = new ArrayList<>();
    private static final List<String> BARRES = new ArrayList<>();

    private SejourVisuels() {}

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void quand(String nom, Predicate<Minecraft> pret, double delai, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(0.2, nom, action, pret, delai));
    }

    private static void verifier(String nom, boolean ok, String detail) {
        SoinShots.journal((ok ? "OK " : "ECHEC ") + nom + " : " + detail);
        if (!ok) {
            SoinShots.echec(nom, detail);
        }
    }

    private static void capture(String nom, String quoi) {
        pas(0.8, "capture " + nom, mc -> SoinShots.capturer(mc, nom, quoi));
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static Item objet(String id) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        if (item == null || item == Items.AIR) {
            throw new IllegalStateException("objet absent : " + id);
        }
        return item;
    }

    private static Vec3 point(double x, double y, double z) {
        return new Vec3(ORIGINE[0].getX() + x, ORIGINE[0].getY() + y, ORIGINE[0].getZ() + z);
    }

    /** Se place (par le serveur, en vol) et regarde un point, tous deux relatifs à la scène. */
    private static void voir(Minecraft mc, double x, double y, double z, double cx, double cy, double cz) {
        Vec3 ou = point(x, y, z);
        Vec3 d = point(cx, cy, cz).subtract(ou.add(0, 1.62, 0));
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        serveur(mc, (serveur, joueur) -> {
            joueur.getAbilities().flying = y > 0;
            joueur.onUpdateAbilities();
            joueur.teleportTo(joueur.serverLevel(), ou.x, ou.y, ou.z, lacet, tangage);
        });
    }

    /** Devant le bloc, au sol, le viseur en son milieu (assez bas pour toucher aussi les petits appareils). */
    private static void devant(Minecraft mc, BlockPos bloc) {
        voir(mc, bloc.getX() + 0.5, 0.0, bloc.getZ() - 1.1, bloc.getX() + 0.5, 0.45, bloc.getZ() + 0.5);
    }

    private static void clicDroit(Minecraft mc) {
        try {
            var m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void taille(int largeur, int hauteur) {
        pas(0.4, "fenêtre " + largeur + " x " + hauteur, mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
        });
    }

    private static void langue(String code) {
        pas(0.5, "langue " + code, mc -> {
            mc.getLanguageManager().setSelected(code);
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
    }

    /** La souris vue par le jeu (pas le curseur du système), aux coordonnées de l'interface. */
    private static void survol(Minecraft mc, double x, double y) {
        try {
            var fx = mc.mouseHandler.getClass().getDeclaredField("xpos");
            var fy = mc.mouseHandler.getClass().getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(mc.mouseHandler, x * mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth());
            fy.setDouble(mc.mouseHandler,
                    y * mc.getWindow().getScreenHeight() / (double) mc.getWindow().getGuiScaledHeight());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- Les machines ----------------------------------------------------------------------------------------------

    private static PharmacyMenu menu(Minecraft mc) {
        return mc.player.containerMenu instanceof PharmacyMenu m ? m : null;
    }

    private static void ouvrir(String nom, BlockPos machine) {
        pas(0.4, "fermer avant " + nom, mc -> {
            mc.player.closeContainer();
            devant(mc, machine);
        });
        pas(1.0, "clic sur " + nom, SejourVisuels::clicDroit);
        quand("écran " + nom, mc -> mc.screen instanceof PharmacyScreen && menu(mc) != null, 6,
                mc -> verifier("écran de " + nom + " ouvert par un clic", true, mc.screen.getTitle().getString()));
    }

    /** Maj + clic sur la première case de l'inventaire qui porte cet objet : la pile entière part dans la machine. */
    private static void verser(String nom, Item objet) {
        pas(0.4, "maj-clic " + nom, mc -> {
            PharmacyMenu m = menu(mc);
            int machine = m.kind().slots();
            for (int i = machine; i < m.slots.size(); i++) {
                if (m.getSlot(i).getItem().is(objet)) {
                    mc.gameMode.handleInventoryMouseClick(m.containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                    return;
                }
            }
            verifier("maj-clic " + nom, false, "pas dans l'inventaire");
        });
    }

    private static int gauche(Minecraft mc) {
        return ((PharmacyScreen) mc.screen).getGuiLeft();
    }

    private static int haut(Minecraft mc) {
        return ((PharmacyScreen) mc.screen).getGuiTop();
    }

    private static void appuyer(Minecraft mc, int x, int y) {
        mc.screen.mouseClicked(gauche(mc) + x, haut(mc) + y, 0);
        mc.screen.mouseReleased(gauche(mc) + x, haut(mc) + y, 0);
    }

    /** Un appui sur « Lancer » (80, 92 au milieu du bouton), puis l'attente de {@code attendu} objets en sortie. */
    private static void lancer(String nom, int attendu, double delai) {
        pas(0.6, "Lancer " + nom, mc -> appuyer(mc, 88, 94));
        quand("sortie " + nom + " à " + attendu, mc -> menu(mc) != null
                && produit(mc).getCount() >= attendu, delai,
                mc -> verifier(nom + " produit par un clic sur Lancer", true,
                        produit(mc).toString()));
    }

    /** La case du produit : la première après les entrées. */
    private static ItemStack produit(Minecraft mc) {
        return menu(mc).getSlot(PharmacyStations.inputs(menu(mc).kind())).getItem();
    }

    private static void reprendre(String nom) {
        pas(0.6, "reprendre " + nom, mc -> {
            PharmacyMenu m = menu(mc);
            // Le produit, puis les récipients rendus (la balance en a une case à part).
            for (int i = PharmacyStations.inputs(m.kind()); i < m.kind().slots(); i++) {
                mc.gameMode.handleInventoryMouseClick(m.containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
            }
        });
    }

    private static int compte(Minecraft mc, Item objet) {
        return mc.player.getInventory().items.stream().filter(s -> s.is(objet)).mapToInt(ItemStack::getCount).sum();
    }

    static void composer() {
        MinecraftForge.EVENT_BUS.addListener((PlaySoundEvent e) -> {
            if (e.getName().equals("block.note_block.bit")) {
                SONS.add(e.getName());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System e) -> {
            if (e.isOverlay()) {
                BARRES.add(e.getMessage().getString());
            }
        });
        taille(1280, 720);
        langue("fr_fr");
        pas(1.0, "scène", mc -> serveur(mc, (serveur, joueur) -> {
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            SejourScene.construire(joueur.serverLevel(), o);
            joueur.setGameMode(GameType.SURVIVAL);
            RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
            joueur.getAbilities().mayfly = true;
            joueur.onUpdateAbilities();
            joueur.getInventory().clearContent();
            SejourScene.cabler(joueur.serverLevel(), o).forEach(SoinShots::journal);
        }));
        quand("le coffret alimente la chambre par son fil", mc -> {
            serveur(mc, (serveur, joueur) -> {
                CabinetBlockEntity c = SejourScene.coffret(joueur.serverLevel(), ORIGINE[0]);
                etatLu = c == null ? "absent" : c.state() + " " + c.room().size();
            });
            return etatLu.equals(MachineState.RUNNING.name() + " 6");
        }, 20, mc -> verifier("six appareils alimentés par le fil", true, etatLu));
        pas(2.0, "les appareils", mc -> {
            mc.gui.getChat().clearMessages(false);
            voir(mc, 0.5, 1.4, -2.6, 0.5, 0.4, 4.0);
        });
        capture("00-chambre", "la chambre : lit, moniteur, perche, LED vertes");
        pas(0.4, "le moniteur de près", mc -> voir(mc, -0.5, 0.0, 2.7, -0.5, 1.2, 4.5));
        capture("01-led-moniteur", "LED sur le moniteur");
        pas(0.4, "la pharmacie, ouest", mc -> voir(mc, -4.5, 0.6, 1.4, -4.5, 0.6, 4.5));
        capture("02-led-balance-isolateur", "LED de la balance et de l'isolateur");
        pas(0.4, "la pharmacie, est", mc -> voir(mc, 5.5, 0.6, 1.4, 5.5, 0.4, 4.5));
        capture("03-led-gelules-embouteilleuse", "LED de la machine à gélules et de l'embouteilleuse");

        // La perfusion, d'un vrai clic sur la perche.
        pas(0.4, "kit en main", mc -> serveur(mc, (serveur, joueur) -> {
            joueur.getInventory().selected = 0;
            joueur.getInventory().setItem(0, new ItemStack(objet("hospitals:iv_kit")));
            joueur.inventoryMenu.broadcastChanges();
        }));
        pas(0.6, "devant la perche", mc -> devant(mc, SejourScene.PERCHE));
        pas(0.8, "clic sur la perche", SejourVisuels::clicDroit);
        pas(1.2, "perche de près", mc -> {
            verifier("kit posé d'un clic", mc.player.getMainHandItem().isEmpty(), mc.player.getMainHandItem().toString());
            voir(mc, 1.5, 0.0, 3.0, 1.5, 1.25, 4.45);
        });
        capture("04-led-perche", "LED verte et bleue sur la pompe");

        // Le lit : vrai clic, vue depuis l'oreiller, moniteur et bip.
        pas(0.6, "devant le lit", mc -> {
            mc.gui.getChat().clearMessages(false);
            devant(mc, SejourScene.LIT);
        });
        pas(1.0, "clic sur le lit", mc -> {
            SONS.clear();
            clicDroit(mc);
        });
        quand("allongé", mc -> LyingClient.isLying(mc.player), 6, mc -> {
        });
        pas(3.5, "bip et oreiller", mc -> {
            verifier("le bip du moniteur arrive au client", SONS.size() >= 2, SONS.size() + " bips en 3,5 s");
            Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
            double tete = camera.z - mc.player.getZ();
            double haut = camera.y - mc.player.getY();
            verifier("la vue part de l'oreiller", tete > 0.6 && tete < 0.95, String.format(Locale.ROOT,
                    "caméra à %.2f du milieu vers la tête, %.2f au-dessus des pieds", tete, haut));
        });
        pas(0.3, "regard vers les pieds", mc -> {
            mc.player.setYRot(180f);
            mc.player.setXRot(25f);
        });
        capture("05-oreiller", "vue du patient depuis l'oreiller");
        // Le moniteur a son écran du côté des pieds : la troisième personne de face le montre.
        pas(0.3, "3e personne", mc -> {
            mc.player.setYRot(180f);
            mc.player.setXRot(30f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        capture("06-allonge-de-face", "troisième personne, de face");
        quand("un battement", mc -> mc.level.getGameTime() % 20 == 1, 4, mc -> {
        });
        pas(0.05, "capture battement", mc -> SoinShots.capturer(mc, "07-moniteur-battement", "le tracé au bip"));
        quand("entre deux battements", mc -> mc.level.getGameTime() % 20 == 12, 4, mc -> {
        });
        pas(0.05, "capture tracé", mc -> SoinShots.capturer(mc, "08-moniteur-entre-deux", "le tracé entre deux bips"));
        pas(0.3, "1re personne", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        taille(640, 480);
        pas(0.3, "regard moniteur petit", mc -> {
            mc.player.setYRot(80f);
            mc.player.setXRot(-5f);
        });
        capture("09-petit-patient", "le patient à 320 x 240");
        // Chat plein : le HUD de santé, les icônes et l'écran du moniteur restent lisibles.
        pas(0.3, "chat plein", mc -> serveur(mc, (serveur, joueur) -> {
            for (int i = 1; i <= 10; i++) {
                joueur.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "Maëlle : je reviens dans une minute, ne bougez pas (" + i + ")"));
            }
        }));
        capture("09b-petit-chat-plein", "le patient, chat plein, à 320 x 240");
        taille(1280, 720);

        // La coupure : tracé et LED s'arrêtent, le bip se tait.
        pas(0.3, "coupure", mc -> {
            mc.gui.getChat().clearMessages(false);
            serveur(mc, (serveur, joueur) -> SejourScene.couper(joueur.serverLevel(), ORIGINE[0]));
        });
        pas(2.5, "silence", mc -> SONS.clear());
        pas(2.5, "après la coupure", mc -> {
            verifier("coupure : plus de bip, toujours couché", SONS.isEmpty() && LyingClient.isLying(mc.player),
                    SONS.size() + " bips");
            verifier("coupure : plus de bonus", !mc.player.hasEffect(HospitalRegistry.MONITORED.get())
                    && !mc.player.hasEffect(HospitalRegistry.PERFUSED.get()), mc.player.getActiveEffects().toString());
            mc.player.setYRot(80f);
            mc.player.setXRot(-5f);
        });
        capture("10-coupure-patient", "coupure vue du patient : écran éteint, LED rouge");
        pas(0.3, "relève", mc -> mc.options.keyShift.setDown(true));
        quand("relevé", mc -> !LyingClient.isLying(mc.player), 6, mc -> mc.options.keyShift.setDown(false));
        pas(0.8, "LED rouges", mc -> voir(mc, 1.5, 0.0, 3.0, 1.5, 1.25, 4.45));
        capture("11-coupure-perche", "sans courant : LED rouge sur la pompe");
        pas(0.3, "courant rendu", mc -> serveur(mc,
                (serveur, joueur) -> SejourScene.retablir(joueur.serverLevel(), ORIGINE[0])));

        chaine();
        anglais();
    }

    /** La chaîne complète, au médecin, par de vrais clics. */
    private static void chaine() {
        pas(3.0, "les ingrédients", mc -> serveur(mc, (serveur, joueur) -> {
            joueur.getInventory().clearContent();
            joueur.getInventory().setItem(9, new ItemStack(Items.DANDELION, 4));
            joueur.getInventory().setItem(10, new ItemStack(Items.HONEY_BOTTLE, 2));
            joueur.getInventory().setItem(11, new ItemStack(objet("oneforallsurvival:salt"), 2));
            joueur.getInventory().setItem(12, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get()));
            joueur.inventoryMenu.broadcastChanges();
        }));
        ouvrir("la balance", SejourScene.BALANCE);
        verser("les fleurs", Items.DANDELION);
        verser("le miel", Items.HONEY_BOTTLE);
        pas(0.4, "le sel", mc -> {
        });
        verser("le sel", objet("oneforallsurvival:salt"));
        capture("20-balance-prete", "balance garnie");
        lancer("la préparation (1)", 1, 15);
        lancer("la préparation (2)", 2, 15);
        capture("21-balance-fini", "deux préparations");
        reprendre("les préparations");

        ouvrir("l'isolateur", SejourScene.ISOLATEUR);
        pas(0.4, "préparations", mc -> {
        });
        verser("les préparations", PharmacyRegistry.PREPARATION.get());
        lancer("la substance (1)", 1, 30);
        lancer("la substance (2)", 2, 30);
        capture("22-isolateur-fini", "deux substances");
        reprendre("les substances");

        ouvrir("la machine à gélules", SejourScene.GELULES);
        verser("les substances", PharmacyRegistry.SUBSTANCE.get());
        int[] choix = new int[3];
        pas(0.6, "flèche >", mc -> {
            choix[0] = menu(mc).choice();
            appuyer(mc, 162, 62);
        });
        pas(0.8, "molette", mc -> {
            choix[1] = menu(mc).choice();
            verifier("la flèche > choisit une pilule", choix[1] >= 0 && choix[1] != choix[0],
                    choix[0] + " puis " + choix[1]);
            mc.screen.mouseScrolled(gauche(mc) + 88, haut(mc) + 62, -1);
        });
        pas(0.8, "flèche <", mc -> {
            choix[2] = menu(mc).choice();
            verifier("la molette change la pilule", choix[2] != choix[1], choix[1] + " puis " + choix[2]);
            appuyer(mc, 14, 62);
        });
        pas(0.8, "retour", mc -> {
            verifier("la flèche < revient", menu(mc).choice() == choix[1], menu(mc).choice() + " / " + choix[1]);
            mc.gui.getChat().clearMessages(false);
        });
        capture("23-gelules-choix", "pilule choisie");
        lancer("les pilules (1)", 8, 25);
        lancer("les pilules (2)", 16, 25);
        capture("24-gelules-fini", "seize pilules");
        reprendre("les pilules");

        Item[] pilule = new Item[1];
        ouvrir("l'embouteilleuse", SejourScene.EMBOUTEILLEUSE);
        pas(0.4, "la sorte de pilule", mc -> {
            PharmacyMenu m = menu(mc);
            for (int i = m.kind().slots(); i < m.slots.size(); i++) {
                ItemStack s = m.getSlot(i).getItem();
                if (s.getCount() == 16) {
                    pilule[0] = s.getItem();
                }
            }
            verifier("seize pilules en poche", pilule[0] != null, String.valueOf(pilule[0]));
        });
        pas(0.4, "maj-clic pilules", mc -> {
            PharmacyMenu m = menu(mc);
            for (int i = m.kind().slots(); i < m.slots.size(); i++) {
                if (m.getSlot(i).getItem().is(pilule[0])) {
                    mc.gameMode.handleInventoryMouseClick(m.containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                    return;
                }
            }
        });
        verser("le flacon vide", PharmacyRegistry.EMPTY_FLASK.get());
        lancer("le flacon", 1, 20);
        capture("25-embouteilleuse-fini", "flacon plein");
        reprendre("le flacon");

        // Verser le flacon d'un vrai clic, puis avaler une pilule.
        pas(0.6, "flacon en main", mc -> {
            mc.player.closeContainer();
            serveur(mc, (serveur, joueur) -> {
                var inv = joueur.getInventory();
                for (int i = 0; i < inv.items.size(); i++) {
                    ItemStack s = inv.getItem(i);
                    if (s.is(PharmacyRegistry.FLASK.get())) {
                        ItemStack autre = inv.getItem(0).copy();
                        inv.setItem(0, s.copy());
                        inv.setItem(i, autre);
                        break;
                    }
                }
                inv.selected = 0;
                joueur.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
                joueur.inventoryMenu.broadcastChanges();
                joueur.teleportTo(joueur.serverLevel(), ORIGINE[0].getX() + 0.5, ORIGINE[0].getY(),
                        ORIGINE[0].getZ() - 2.5, 180f, -10f);
            });
        });
        pas(1.0, "accroupi", mc -> {
            verifier("flacon plein en main", PillFlaskItem.countOf(mc.player.getMainHandItem()) == 16,
                    mc.player.getMainHandItem().toString());
            mc.options.keyShift.setDown(true);
        });
        pas(0.8, "clic droit : verser", mc -> {
            BARRES.clear();
            clicDroit(mc);
        });
        pas(1.2, "versé", mc -> {
            mc.options.keyShift.setDown(false);
            verifier("seize pilules versées d'un clic", compte(mc, pilule[0]) == 16
                    && mc.player.getMainHandItem().is(PharmacyRegistry.EMPTY_FLASK.get()),
                    compte(mc, pilule[0]) + " pilules, main " + mc.player.getMainHandItem());
            verifier("message du versement", BARRES.stream().anyMatch(b -> b.contains("16")), BARRES.toString());
        });
        capture("26-verse", "flacon versé : message");
        pas(0.6, "pilule en main", mc -> {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(pilule[0])) {
                    mc.player.getInventory().selected = i;
                    return;
                }
            }
            verifier("pilule dans la barre", false, "absente");
        });
        pas(0.8, "avaler", mc -> {
            mc.options.keyUse.setDown(true);
            clicDroit(mc);
        });
        quand("avalée", mc -> compte(mc, pilule[0]) == 15, 8, mc -> {
            mc.options.keyUse.setDown(false);
            verifier("une pilule avalée", true, "reste 15");
        });
    }

    /** Les quatre écrans et le rappel des compositions en anglais, à 320 x 240. */
    private static void anglais() {
        langue("en_us");
        taille(640, 480);
        ouvrir("balance (anglais)", SejourScene.BALANCE);
        capture("30-en-balance", "balance en anglais à 320 x 240");
        pas(0.3, "survol ?", mc -> survol(mc, gauche(mc) + 162, haut(mc) + 10));
        capture("31-en-compositions", "compositions en anglais à 320 x 240");
        ouvrir("isolateur (anglais)", SejourScene.ISOLATEUR);
        pas(0.2, "survol ailleurs", mc -> survol(mc, 2, 2));
        capture("32-en-isolateur", "isolateur en anglais");
        ouvrir("gélules (anglais)", SejourScene.GELULES);
        capture("33-en-gelules", "machine à gélules en anglais");
        ouvrir("embouteilleuse (anglais)", SejourScene.EMBOUTEILLEUSE);
        capture("34-en-embouteilleuse", "embouteilleuse en anglais");
        langue("fr_fr");
        ouvrir("balance (français)", SejourScene.BALANCE);
        pas(0.3, "survol ?", mc -> survol(mc, gauche(mc) + 162, haut(mc) + 10));
        capture("35-fr-compositions", "compositions en français à 320 x 240");
        pas(0.3, "fermer", mc -> {
            survol(mc, 2, 2);
            mc.player.closeContainer();
        });
        taille(1280, 720);
    }
}
