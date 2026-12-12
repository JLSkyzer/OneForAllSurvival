package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.OperationClient;
import dev.oneforallsurvival.hospital.client.OperationScreen;
import dev.oneforallsurvival.hospital.client.StationScreen;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.lying.LyingState;
import dev.oneforallsurvival.hospital.sterile.AutoclaveMenu;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * La salle d'hôpital en conditions réelles (lot M5, tâche 11, {@code -PwithPack -PsoinShots -PsoinShotsHopital}) : le
 * joueur du client est le médecin, un joueur d'essai le patient, dans la salle de {@link HopitalScene}. Le coffret n'a
 * du courant que par le fil ; le médecin radiographie d'un vrai clic, pose le cliché au négatoscope, coupe le courant,
 * anesthésie et opère (vrais clics sur la machine et la table), met les instruments sales à l'autoclave rempli par un
 * vrai tuyau de Create, puis lance la centrifugeuse d'un vrai clic sur « Lancer ». Chaque état est capturé.
 */
final class HopitalVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final String PATIENT = "Camille_Roux";
    private static final List<String> CLES = new ArrayList<>();

    private static volatile JoueurDeTest patient;
    private static volatile Map<String, String> lu = Map.of();
    private static volatile String serveurLu = "";
    private static volatile boolean posee;

    private HopitalVisuels() {}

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

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static void monde(Minecraft mc, BiConsumer<ServerLevel, ServerPlayer> action) {
        serveur(mc, (s, joueur) -> action.accept(joueur.serverLevel(), joueur));
    }

    /** L'état de la salle lu sur le fil du serveur ; il arrive une image plus tard. */
    private static Map<String, String> etat(Minecraft mc) {
        monde(mc, (m, joueur) -> {
            Map<String, String> out = new LinkedHashMap<>();
            for (String mot : HopitalScene.etat(m, ORIGINE[0]).split(" ")) {
                int i = mot.indexOf('=');
                if (i > 0) {
                    out.put(mot.substring(0, i), mot.substring(i + 1));
                }
            }
            lu = out;
        });
        return lu;
    }

    private static boolean etatVaut(Minecraft mc, String cle, String valeur) {
        return valeur.equals(etat(mc).get(cle));
    }

    private static int entier(Minecraft mc, String cle) {
        String v = etat(mc).get(cle);
        return v == null ? -1 : Integer.parseInt(v);
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setYHeadRot(mc.player.getYRot());
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    private static Vec3 centre(BlockPos relatif, double haut) {
        BlockPos p = ORIGINE[0].offset(relatif);
        return new Vec3(p.getX() + 0.5, p.getY() + haut, p.getZ() + 0.5);
    }

    /** Debout à 1,6 bloc devant la colonne du bloc (vers le nord), les yeux dessus. */
    private static void devant(Minecraft mc, BlockPos relatif, double haut) {
        mc.player.moveTo(ORIGINE[0].getX() + relatif.getX() + 0.5, ORIGINE[0].getY(),
                ORIGINE[0].getZ() + relatif.getZ() - 1.6, 0f, 0f);
        viser(mc, centre(relatif, haut));
    }

    private static void vue(Minecraft mc, double x, double y, double z, BlockPos cible, double haut) {
        mc.player.moveTo(ORIGINE[0].getX() + x, ORIGINE[0].getY() + y, ORIGINE[0].getZ() + z, 0f, 0f);
        viser(mc, centre(cible, haut));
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

    /** Se placer d'abord, cliquer à l'étape suivante : la cible du clic est celle de la dernière image. */
    private static void cliquer(String nom, BlockPos relatif, double haut) {
        pas(0.3, nom + " : se placer", mc -> devant(mc, relatif, haut));
        pas(0.5, nom + " : clic", mc -> {
            SoinShots.journal(nom + " visé : " + (mc.hitResult instanceof BlockHitResult h
                    ? h.getBlockPos().subtract(ORIGINE[0]).toShortString() : String.valueOf(mc.hitResult)));
            clicDroit(mc);
        });
    }

    private static boolean recu(String cle) {
        return CLES.stream().anyMatch(c -> c.equals(cle));
    }

    private static void image(Minecraft mc, String nom, String legende) {
        SoinShots.capturer(mc, nom, legende);
    }

    private static void selectionner(Minecraft mc, Predicate<ItemStack> voulu, String quoi) {
        for (int i = 0; i < 9; i++) {
            if (voulu.test(mc.player.getInventory().getItem(i))) {
                mc.player.getInventory().selected = i;
                mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(i));
                return;
            }
        }
        verifier("sélectionner " + quoi, false, "absent de la barre");
    }

    private static boolean dansInventaire(Minecraft mc, Predicate<ItemStack> voulu) {
        return mc.player.getInventory().items.stream().anyMatch(voulu);
    }

    private static Item objet(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id);
    }

    private static Item hopital(String nom) {
        Item item = BuiltInRegistries.ITEM.get(new ResourceLocation("hospitals", nom));
        if (item == Items.AIR) {
            verifier("objet hospitals:" + nom, false, "absent");
        }
        return item;
    }

    private static OperationType interne() {
        return OperationTypes.all().stream().filter(t -> t.treats() == OperationType.Treats.INTERNAL_BLEEDING)
                .findFirst().orElseThrow();
    }

    /** Envoie les piles voulues de l'inventaire du client vers le bloc ouvert, par un clic avec maj. */
    private static void deposer(Minecraft mc, Predicate<ItemStack> voulu) {
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() && voulu.test(slot.getItem())) {
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot.index, 0,
                        ClickType.QUICK_MOVE, mc.player);
            }
        }
    }

    static void composer() {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && patient != null && patient.connecte()) {
                patient.joueur().doTick();
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System e) -> {
            if (e.getMessage().getContents() instanceof TranslatableContents t) {
                CLES.add(t.getKey());
            }
        });
        pas(0.5, "langue", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.5, "scène", mc -> serveur(mc, (s, joueur) -> {
            ServerLevel m = joueur.serverLevel();
            BlockPos o = joueur.blockPosition().above(2);
            ORIGINE[0] = o;
            HopitalScene.construire(m, o);
            m.setDayTime(6000);
            joueur.setGameMode(GameType.SURVIVAL);
            joueur.getInventory().clearContent();
            RoleSavedData.get(s).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
            joueur.teleportTo(m, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0f, 0f);
            patient = JoueurDeTest.rejoindre(m, PATIENT, new Vec3(o.getX() - 2.5, o.getY(), o.getZ() + 3.5));
            patient.joueur().setGameMode(GameType.SURVIVAL);
            patient.joueur().teleportTo(m, o.getX() - 2.5, o.getY(), o.getZ() + 3.5, 0f, 0f);
            posee = true;
        }));
        // Le premier essai a vu le serveur en retard de 8 s à cet endroit : on attend la salle, pas une durée.
        quand("la salle est posée", mc -> posee && mc.player.onGround()
                && mc.player.blockPosition().equals(ORIGINE[0]), 60, mc -> { });
        pas(3.0, "sans fil", mc -> etat(mc));
        pas(0.5, "sans fil : vide", mc -> verifier("sans fil, le coffret est vide",
                entier(mc, "energie") == 0, "état " + lu));
        cliquer("radio sans courant", HopitalScene.RADIO, 0.5);
        pas(1.0, "radio refusée", mc -> {
            verifier("radio sans courant refusée", recu("message.oneforallsurvival.hospital.no_power"),
                    "messages " + CLES);
            image(mc, "1-sans-courant", "coffret sans fil : la radio refuse");
        });
        pas(0.3, "tirer le fil", mc -> monde(mc, (m, j) ->
                SoinShots.journal("câblage : " + HopitalScene.cabler(m, ORIGINE[0]))));
        quand("coffret alimenté par le fil", mc -> entier(mc, "energie") >= 1000 && entier(mc, "salle") >= 5, 30,
                mc -> verifier("le fil recharge le coffret", true, "état " + lu));
        pas(0.3, "vue de la salle", mc -> vue(mc, 2.0, 1.2, -3.0, new BlockPos(0, 0, 5), 0.5));
        pas(1.0, "salle", mc -> image(mc, "2-salle", "la salle : coffret, câble, blocs d'Hospitals"));
        pas(0.3, "vue du câble", mc -> vue(mc, 2.0, 2.0, 3.5, new BlockPos(2, 0, 7), 0.8));
        pas(1.0, "câble", mc -> image(mc, "2b-cable", "le fil de la source au coffret"));

        // La radiographie.
        pas(0.3, "radio : patient au support", mc -> {
            CLES.clear();
            mc.player.getInventory().selected = 0;
        });
        cliquer("radio", HopitalScene.RADIO, 0.5);
        pas(0.6, "pose en cours", mc -> {
            vue(mc, -1.0, 0.8, 1.0, HopitalScene.SUPPORT, 1.0);
            image(mc, "3-pose", "pose : le patient immobile devant le support");
        });
        quand("le cliché arrive", mc -> dansInventaire(mc, x -> x.is(HospitalRegistry.CLICHE.get())), 12, mc -> {
            verifier("le médecin reçoit le cliché", true, "messages " + CLES);
        });
        pas(0.3, "tenir le cliché", mc -> selectionner(mc, x -> x.is(HospitalRegistry.CLICHE.get()), "cliché"));
        cliquer("négatoscope", HopitalScene.NEGATOSCOPE, 0.5);
        quand("cadre posé et allumé", mc -> etatVaut(mc, "cliche", "true") && etatVaut(mc, "allume", "true"), 8,
                mc -> verifier("cliché au négatoscope, allumé", true, "état " + lu));
        pas(0.3, "de près", mc -> devant(mc, HopitalScene.NEGATOSCOPE, 0.5));
        pas(1.0, "image allumée", mc -> {
            ClicheFrameEntity cadre = cadre(mc);
            verifier("le client voit le cadre allumé", cadre != null && cadre.isPowered(), "cadre " + cadre);
            image(mc, "4-negatoscope-allume", "cliché au négatoscope, courant là");
        });
        pas(0.3, "couper le courant", mc -> monde(mc, (m, j) -> HopitalScene.couper(m, ORIGINE[0])));
        quand("le négatoscope s'éteint", mc -> cadre(mc) != null && !cadre(mc).isPowered(), 12, mc -> { });
        pas(1.0, "éteint", mc -> image(mc, "5-negatoscope-eteint", "courant coupé : négatoscope éteint"));
        pas(0.3, "rétablir", mc -> monde(mc, (m, j) -> HopitalScene.retablir(m, ORIGINE[0])));
        quand("le courant revient par le fil", mc -> cadre(mc) != null && cadre(mc).isPowered()
                && entier(mc, "energie") > 0, 20, mc -> verifier("courant revenu par le fil", true, "état " + lu));

        // La table : le patient s'y allonge lui-même.
        pas(0.3, "allonger", mc -> {
            CLES.clear();
            monde(mc, (m, j) -> {
                ServerPlayer p = patient.joueur();
                BlockPos table = ORIGINE[0].offset(HopitalScene.TABLE);
                p.teleportTo(m, table.getX() + 0.5, table.getY(), table.getZ() - 0.8, 0f, 30f);
                p.gameMode.useItemOn(p, m, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false));
                BodyWounds.add(p, new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL,
                        p.server.overworld().getGameTime(), 0, 0));
            });
        });
        quand("allongé sur la table", mc -> {
            monde(mc, (m, j) -> serveurLu = LyingState.get(patient.joueur()).map(s -> s.cause().name()).orElse("debout"));
            return "TABLE".equals(serveurLu);
        }, 8, mc -> verifier("le patient est allongé sur la table", true, serveurLu));
        pas(0.3, "vue de la table", mc -> vue(mc, 2.0, 0.8, 2.0, HopitalScene.TABLE, 0.9));
        pas(1.5, "patient vu allongé", mc -> {
            RemotePlayer vu = distant(mc);
            verifier("le client voit le patient allongé", vu != null && vu.getPose() == Pose.SLEEPING,
                    vu == null ? "patient absent" : "pose " + vu.getPose());
            image(mc, "6-allonge", "patient allongé sur la table");
        });

        // L'opération : la machine, le consentement, les instruments sur la table.
        pas(0.3, "instruments", mc -> monde(mc, (m, j) -> {
            j.getInventory().clearContent();
            int i = 1;
            for (ResourceLocation id : interne().steps()) {
                j.getInventory().setItem(i++, new ItemStack(objet(id)));
            }
        }));
        quand("instruments en main", mc -> mc.player.getInventory().getItem(1).is(objet(interne().steps().get(0))), 8,
                mc -> mc.player.getInventory().selected = 0);
        pas(0.3, "main vide", mc -> {
            mc.player.getInventory().selected = 0;
            mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
        });
        cliquer("anesthésie", HopitalScene.ANESTHESIE, 0.6);
        quand("la proposition part", mc -> {
            monde(mc, (m, j) -> serveurLu = String.valueOf(OperationService.isOffered(patient.uuid())));
            return "true".equals(serveurLu);
        }, 8, mc -> monde(mc, (m, j) -> patient.envoyer(new OperationPackets.Consent(true))));
        quand("la fiche s'ouvre", mc -> mc.screen instanceof OperationScreen, 8, mc -> { });
        pas(1.0, "fiche", mc -> image(mc, "7-fiche", "fiche d'opération"));
        pas(0.3, "fermer la fiche", mc -> mc.setScreen(null));
        List<ResourceLocation> etapes = interne().steps();
        for (int k = 0; k < etapes.size(); k++) {
            int rang = k;
            ResourceLocation id = etapes.get(k);
            pas(0.3, "tenir " + id, mc -> selectionner(mc, x -> x.is(objet(id)), id.toString()));
            cliquer("étape " + (k + 1) + " sur la table", HopitalScene.TABLE, 0.6);
            quand("étape " + (k + 1) + " faite", mc -> {
                monde(mc, (m, j) -> serveurLu = OperationService.isPatient(patient.uuid())
                        ? String.valueOf(OperationService.stepsDone(patient.uuid())) : "fini");
                return rang + 1 == etapes.size() ? "fini".equals(serveurLu) : String.valueOf(rang + 1).equals(serveurLu);
            }, 8, mc -> { });
            if (k == 1) {
                pas(0.3, "pendant l'opération", mc -> vue(mc, 2.0, 0.8, 2.0, HopitalScene.TABLE, 0.9));
                pas(1.0, "image opération", mc -> image(mc, "8-operation", "opération en cours, instrument sur la table"));
            }
        }
        quand("le patient se réveille en convalescence", mc -> {
            monde(mc, (m, j) -> {
                ServerPlayer p = patient.joueur();
                serveurLu = (LyingState.get(p).isEmpty() && !LyingService.isAnaesthetised(p)) + "/"
                        + p.hasEffect(MedicalRegistry.CONVALESCENT.get()) + "/" + BodyWounds.get(p).size() + "/"
                        + DownedService.isDowned(p);
            });
            return "true/true/0/false".equals(serveurLu);
        }, 10, mc -> verifier("réveillé, convalescent, saignement interne traité", true, serveurLu));
        pas(0.3, "vue du patient debout", mc -> vue(mc, 2.0, 0.8, 1.0, HopitalScene.TABLE, 0.8));
        pas(1.0, "convalescence", mc -> image(mc, "9-convalescence", "patient réveillé à côté de la table"));

        // L'autoclave : les instruments sont sales ; l'eau n'arrive que par le tuyau, quand le moteur tourne.
        pas(0.3, "eau au réservoir", mc -> monde(mc, (m, j) -> SoinShots.journal("réservoir : "
                + HopitalScene.remplirReservoir(m, ORIGINE[0]) + " mB d'eau potable")));
        pas(3.0, "sans moteur", mc -> etat(mc));
        pas(0.3, "sans moteur : autoclave vide", mc -> verifier("sans moteur, l'eau n'arrive pas", entier(mc, "eau") == 0,
                "état " + lu));
        pas(0.3, "main vide autoclave", mc -> {
            mc.player.getInventory().selected = 0;
            mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
        });
        cliquer("autoclave", HopitalScene.AUTOCLAVE, 0.5);
        quand("l'autoclave s'ouvre", mc -> mc.player.containerMenu instanceof AutoclaveMenu, 8, mc -> { });
        pas(0.5, "déposer les instruments sales", mc -> {
            verifier("instruments sales en main", dansInventaire(mc, Sterility::isDirty), "inventaire");
            deposer(mc, Sterility::isDirty);
        });
        quand("instruments dans l'autoclave", mc -> entier(mc, "sales") >= etapes.stream()
                .filter(id -> Sterility.isInstrument(new ItemStack(objet(id)))).distinct().count(), 8,
                mc -> verifier("instruments sales dans l'autoclave", true, "état " + lu));
        pas(1.0, "sans eau", mc -> image(mc, "10-autoclave-sans-eau", "autoclave chargé, sans eau"));
        pas(0.3, "moteur", mc -> monde(mc, (m, j) -> HopitalScene.moteur(m, ORIGINE[0])));
        quand("l'eau arrive par le tuyau de Create", mc -> entier(mc, "eau") >= 250, 90,
                mc -> verifier("eau par le tuyau", true, "état " + lu));
        quand("l'autoclave tourne", mc -> etatVaut(mc, "autoclave", "RUNNING"), 20, mc -> { });
        pas(5.0, "en marche", mc -> image(mc, "11-autoclave-marche", "autoclave en marche, eau par le tuyau"));
        quand("instruments stérilisés", mc -> entier(mc, "sales") == 0, 60,
                mc -> verifier("instruments stériles après un cycle", true, "état " + lu));
        pas(1.0, "fini", mc -> {
            image(mc, "12-autoclave-fini", "cycle fini, instruments propres");
            mc.player.closeContainer();
        });

        // La centrifugeuse, d'un vrai clic sur « Lancer ».
        pas(0.3, "sang et seringues", mc -> monde(mc, (m, j) -> {
            j.getInventory().clearContent();
            j.getInventory().setItem(1, new ItemStack(hopital("bloodbagopositive")));
            j.getInventory().setItem(2, new ItemStack(hopital("empty_syringe"), 4));
        }));
        quand("sang en poche", mc -> mc.player.getInventory().getItem(1).is(hopital("bloodbagopositive")), 8,
                mc -> mc.player.getInventory().selected = 0);
        pas(0.3, "main vide centrifugeuse", mc -> mc.player.connection.send(
                new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0)));
        cliquer("centrifugeuse", HopitalScene.CENTRIFUGEUSE, 0.5);
        quand("la centrifugeuse s'ouvre", mc -> mc.screen instanceof StationScreen, 8, mc -> { });
        pas(0.5, "charger", mc -> deposer(mc, x -> x.is(hopital("bloodbagopositive"))
                || x.is(hopital("empty_syringe"))));
        pas(1.5, "chargée", mc -> image(mc, "13-centrifugeuse-chargee", "poche et seringues en place"));
        pas(0.3, "clic sur Lancer", mc -> {
            if (mc.screen instanceof StationScreen e) {
                e.mouseClicked(e.getGuiLeft() + 52 + 36, e.getGuiTop() + 84 + 8, 0);
            }
        });
        quand("la centrifugeuse tourne", mc -> etatVaut(mc, "tourne", "true"), 8,
                mc -> verifier("le clic sur Lancer lance le traitement", true, "état " + lu));
        pas(8.0, "en cours", mc -> image(mc, "14-centrifugeuse-encours", "traitement en cours"));
        quand("traitement fini", mc -> etatVaut(mc, "tourne", "false") && etatVaut(mc, "sorties", "true"), 60,
                mc -> verifier("résultat dans les cases de sortie", true, "état " + lu));
        pas(1.0, "résultat", mc -> {
            image(mc, "15-centrifugeuse-finie", "traitement fini : le résultat");
            mc.player.closeContainer();
        });
        pas(0.3, "fin", mc -> mc.setScreen(null));
    }

    private static ClicheFrameEntity cadre(Minecraft mc) {
        return mc.level.getEntitiesOfClass(ClicheFrameEntity.class,
                new AABB(ORIGINE[0].offset(HopitalScene.NEGATOSCOPE)).inflate(0.2)).stream().findFirst().orElse(null);
    }

    private static RemotePlayer distant(Minecraft mc) {
        return mc.level.players().stream().filter(p -> p instanceof RemotePlayer r
                && r.getGameProfile().getName().equals(PATIENT)).map(p -> (RemotePlayer) p).findFirst().orElse(null);
    }
}
