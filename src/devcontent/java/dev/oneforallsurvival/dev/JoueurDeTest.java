package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.QueuePacket;
import dev.oneforallsurvival.bench.RecipeListPacket;
import dev.oneforallsurvival.debug.IslandDebugResponse;
import dev.oneforallsurvival.grid.SubscriberNamePacket;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.AttributeKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;

/**
 * Un vrai {@code ServerPlayer} sur une connexion Netty embarquée : le serveur le traite en joueur distant.
 * Ce qu'il envoie ressort de l'{@link EmbeddedChannel} en objets {@code Packet} ; ce que le client enverrait
 * rentre par {@link #envoyer}. Sur le thread du serveur seulement. Contenu de développement, jamais empaqueté.
 */
public final class JoueurDeTest {

    /** La marque de Forge qu'un client moddé porte ; certains contrôles de Forge la lisent sur le canal. */
    private static final AttributeKey<String> VERSION_FML = AttributeKey.valueOf("fml:netversion");

    private final EmbeddedChannel canal;
    private final ServerPlayer joueur;
    private final List<RecipeListPacket> listes = new ArrayList<>();
    private final List<QueuePacket> files = new ArrayList<>();
    /** Les ouvertures de l'écran d'inscription d'un abonné reçues. */
    private final List<SubscriberNamePacket.Open> ecransAbonne = new ArrayList<>();
    /** Les réponses du F3 reçues, décodées depuis les octets réellement envoyés. */
    private final List<IslandDebugResponse> reponsesDebug = new ArrayList<>();
    /** Les pages du registre d'un étal reçues, décodées depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.economy.stall.StallLedgerPacket> registresEtal = new ArrayList<>();
    /** Les ouvertures du formulaire de facture reçues, décodées depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.economy.invoice.InvoiceFormPacket> formulairesFacture = new ArrayList<>();
    /** Les instantanés des comptes de la ville reçus (tableau de la mairie), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.economy.town.TownFinancesPacket> finances = new ArrayList<>();
    private final List<dev.oneforallsurvival.economy.quest.QuestSyncPacket> etatsQuetes = new ArrayList<>();
    /** Les états du panneau du poste de fournisseur reçus, décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.grid.supplier.PowerPanelPacket> panneaux = new ArrayList<>();
    /** Les états du téléphone reçus, décodés depuis les octets réellement envoyés (vue réseau du lot T2 comprise). */
    private final List<dev.oneforallsurvival.phone.PhoneStatePacket> etatsTelephone = new ArrayList<>();
    /** Les vues du panneau de l'opérateur reçues (lot T2), décodées depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.net.OperatorView> panneauxOperateur = new ArrayList<>();
    /** Les octets de ces vues, tels qu'envoyés (sans le numéro du message) : pour y chercher ce qui ne doit pas y être. */
    private final List<byte[]> octetsPanneauxOperateur = new ArrayList<>();
    private final List<dev.oneforallsurvival.phone.net.OperatorNoticePacket> avisOperateur = new ArrayList<>();
    /** Les états d'appel reçus (lot T3), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.call.PhoneCallStatePacket> etatsAppel = new ArrayList<>();
    /** Les listes « Partager mon numéro » reçues (retours d'essai du 27/11), décodées depuis les octets envoyés. */
    private final List<dev.oneforallsurvival.phone.call.PhoneSharePacket> partages = new ArrayList<>();
    /** Les états de la messagerie reçus (lot T3, tâche 10), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.message.PhoneMessageStatePacket> etatsMessage = new ArrayList<>();
    private final List<dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket> etatsMedia = new ArrayList<>();
    /** Les morceaux de vocaux reçus (messages vocaux), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket> etatsVocal = new ArrayList<>();
    /** Les états d'Écho, d'Ombre et de l'App Store reçus (lot T5), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket> etatsEcho = new ArrayList<>();
    private final List<dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket> etatsOmbre = new ArrayList<>();
    private final List<dev.oneforallsurvival.phone.store.PhoneStoreStatePacket> etatsStore = new ArrayList<>();
    private final List<dev.oneforallsurvival.casino.roulette.RouletteSpinPacket> lancersRoulette = new ArrayList<>();
    /** Les réponses de l'appli Mairie (lot Maire M4), décodées depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.townhall.app.PhoneTownStatePacket> etatsMairie = new ArrayList<>();
    private final List<dev.oneforallsurvival.medical.CarePackets.Open> soinsOuverts = new ArrayList<>();
    private final List<dev.oneforallsurvival.medical.CarePackets.Progress> soinsAvances = new ArrayList<>();
    /** Les listes d'objets repris par le soin ciblé (lot M1, tâche 4), entrée en jeu comprise. */
    private final List<dev.oneforallsurvival.medical.CarePackets.Takeover> reprises = new ArrayList<>();
    /** Les listes de repères des joueurs à terre reçues (lot M2, tâche 4), dans l'ordre, décodées comme le client les lit. */
    private final List<dev.oneforallsurvival.medical.DownedMarkersPacket> reperes = new ArrayList<>();
    private final List<dev.oneforallsurvival.police.alert.AlertMarkersPacket> alertes = new ArrayList<>();
    private final List<dev.oneforallsurvival.medical.DiagnosisPacket> diagnostics = new ArrayList<>();
    /** Les pages de dossier médical et leurs avis (lot M3, tâche 7), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.medical.record.RecordPackets.Open> dossiers = new ArrayList<>();
    private final List<dev.oneforallsurvival.medical.record.RecordPackets.Notice> avisDossier = new ArrayList<>();
    /** Les octets des états d'Ombre, tels qu'envoyés (sans le numéro du message) : l'anonymat s'y cherche. */
    private final List<byte[]> octetsOmbre = new ArrayList<>();
    /** Les profils et poses FaceTime reçus (lot T4, tâche 8), décodés depuis les octets réellement envoyés. */
    private final List<dev.oneforallsurvival.phone.call.PhoneFaceTimePacket> facetimes = new ArrayList<>();
    /** Les images du monde de l'autre bout d'un appel (caméra d'appel) reçues, décodées depuis les octets envoyés. */
    private final List<dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket> imagesAppel = new ArrayList<>();
    /** Les noms des sons joués au joueur (« minecraft:block.note_block.bell »…), dans l'ordre. */
    private final List<String> sonsNommes = new ArrayList<>();
    /** Ceux que l'entrée en jeu elle-même a envoyés, avant qu'on ne les oublie. */
    private final List<dev.oneforallsurvival.economy.town.TownFinancesPacket> financesALaConnexion = new ArrayList<>();
    /** Les clés des messages (chat ou barre d'action) reçus, dans l'ordre ; un texte brut est gardé tel quel. */
    private final List<String> messages = new ArrayList<>();
    private final List<String> cles = new ArrayList<>();
    /** Les textes des messages reçus (chat ou barre d'action), traduits par la langue du serveur, dans l'ordre. */
    private final List<String> textes = new ArrayList<>();
    /** Les hauteurs des sons joués au joueur (paquets de son), dans l'ordre. */
    private final List<Float> sons = new ArrayList<>();
    /** Les paquets de synchronisation de menu (contenu, case, donnée), dans l'ordre d'envoi. */
    private final List<Packet<?>> menus = new ArrayList<>();
    /** Les paquets d'équipement d'autres entités (main, armure) reçus, dans l'ordre (tâche 15 du lot T2). */
    private final List<ClientboundSetEquipmentPacket> equipements = new ArrayList<>();
    /** Les paquets de particules reçus (gouttes de sang, lot M4), dans l'ordre. */
    private final List<net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket> particules = new ArrayList<>();
    /** Les paquets qui nomment des joueurs (liste des joueurs, chat de joueur, chat déguisé, mort), dans l'ordre (cagoule). */
    private final List<Packet<?>> paquetsNoms = new ArrayList<>();
    /** Les fragments du catalogue que l'entrée en jeu elle-même a envoyés, avant qu'on ne les oublie. */
    private final List<RecipeListPacket> listesALaConnexion = new ArrayList<>();
    /** Les clés des messages que l'entrée en jeu elle-même a envoyés (livraison en attente, avis), avant qu'on ne les oublie. */
    private final List<String> messagesALaConnexion = new ArrayList<>();
    /** Les textes des messages que l'entrée en jeu elle-même a envoyés, avant qu'on ne les oublie. */
    private final List<String> textesALaConnexion = new ArrayList<>();
    /** Les messages reçus tels quels (styles et liens cliquables compris), dans l'ordre. */
    private final List<Component> composants = new ArrayList<>();
    /** Ceux que l'entrée en jeu elle-même a envoyés, avant qu'on ne les oublie. */
    private final List<Component> composantsALaConnexion = new ArrayList<>();

    private JoueurDeTest(EmbeddedChannel canal, ServerPlayer joueur) {
        this.canal = canal;
        this.joueur = joueur;
    }

    /** Fait entrer le joueur ; son identifiant découle du nom, comme sur un serveur hors ligne. */
    public static JoueurDeTest rejoindre(ServerLevel level, String nom, Vec3 position) {
        return rejoindre(level, nom, position, true, joueur -> {});
    }

    /**
     * Comme {@link #rejoindre(ServerLevel, String, Vec3)}, avec deux choix : {@code vider} faux garde l'inventaire que
     * l'entrée en jeu a laissé (ce que le joueur a reçu en se connectant, par exemple la somme de départ), et
     * {@code avantEntree} prépare le joueur (son inventaire, par exemple) avant la connexion.
     */
    public static JoueurDeTest rejoindre(ServerLevel level, String nom, Vec3 position, boolean vider,
            java.util.function.Consumer<ServerPlayer> avantEntree) {
        Connection connexion = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel canal = new EmbeddedChannel(connexion);
        canal.attr(VERSION_FML).set("FML3");
        UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nom).getBytes(StandardCharsets.UTF_8));
        ServerPlayer joueur = new ServerPlayer(level.getServer(), level, new GameProfile(uuid, nom));
        joueur.moveTo(position.x, position.y, position.z, 0f, 0f);
        avantEntree.accept(joueur);
        level.getServer().getPlayerList().placeNewPlayer(connexion, joueur);
        // L'UUID découle du nom : placeNewPlayer relit le playerdata d'un joueur d'essai du même nom. On repart à vide.
        if (vider) {
            joueur.getInventory().clearContent();
        }
        JoueurDeTest simule = new JoueurDeTest(canal, joueur);
        simule.lire();
        // L'entrée en jeu a envoyé son lot de paquets : on ne garde que ce qui suit.
        simule.listesALaConnexion.addAll(simule.listes);
        simule.messagesALaConnexion.addAll(simule.messages);
        simule.textesALaConnexion.addAll(simule.textes);
        simule.composantsALaConnexion.addAll(simule.composants);
        simule.composants.clear();
        simule.financesALaConnexion.addAll(simule.finances);
        simule.finances.clear();
        simule.listes.clear();
        simule.files.clear();
        simule.ecransAbonne.clear();
        simule.formulairesFacture.clear();
        simule.menus.clear();
        simule.messages.clear();
        simule.cles.clear();
        simule.textes.clear();
        return simule;
    }

    /** Les fragments du catalogue reçus pendant l'entrée en jeu (la connexion réelle, pas un rejeu). */
    public List<RecipeListPacket> listesALaConnexion() {
        return List.copyOf(listesALaConnexion);
    }

    /** Les clés des messages reçus pendant l'entrée en jeu (la connexion réelle, pas un rejeu). */
    public List<String> messagesALaConnexion() {
        return List.copyOf(messagesALaConnexion);
    }

    /** Les textes des messages reçus pendant l'entrée en jeu. */
    public List<String> textesALaConnexion() {
        return List.copyOf(textesALaConnexion);
    }

    /** Les messages reçus pendant l'entrée en jeu, tels quels (liens cliquables compris). */
    public List<Component> composantsALaConnexion() {
        return List.copyOf(composantsALaConnexion);
    }

    /** Les messages reçus depuis le dernier appel, tels quels (liens cliquables compris), retirés. */
    public List<Component> composantsRecus() {
        lire();
        List<Component> out = new ArrayList<>(composants);
        composants.clear();
        return out;
    }

    /**
     * Les commandes des liens cliquables de ce message ({@code ClickEvent}, lancer ou proposer), de ses enfants et de ses
     * arguments, dans l'ordre.
     */
    public static List<String> commandes(Component message) {
        List<String> out = new ArrayList<>();
        commandes(message, out);
        return out;
    }

    private static void commandes(Component c, List<String> out) {
        net.minecraft.network.chat.ClickEvent clic = c.getStyle().getClickEvent();
        if (clic != null) {
            out.add(clic.getValue());
        }
        if (c.getContents() instanceof TranslatableContents t) {
            for (Object arg : t.getArgs()) {
                if (arg instanceof Component inner) {
                    commandes(inner, out);
                }
            }
        }
        for (Component enfant : c.getSiblings()) {
            commandes(enfant, out);
        }
    }

    /** Les instantanés des comptes de la ville reçus pendant l'entrée en jeu (la connexion réelle). */
    public List<dev.oneforallsurvival.economy.town.TownFinancesPacket> financesALaConnexion() {
        return List.copyOf(financesALaConnexion);
    }

    /** Les instantanés des comptes de la ville reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.economy.town.TownFinancesPacket> financesRecues() {
        lire();
        List<dev.oneforallsurvival.economy.town.TownFinancesPacket> out = new ArrayList<>(finances);
        finances.clear();
        return out;
    }

    /** Les états des quêtes reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.economy.quest.QuestSyncPacket> etatsQuetesRecus() {
        lire();
        List<dev.oneforallsurvival.economy.quest.QuestSyncPacket> out = new ArrayList<>(etatsQuetes);
        etatsQuetes.clear();
        return out;
    }

    /** Les textes des messages reçus depuis le dernier appel (traduits côté serveur), retirés. */
    public List<String> textesRecus() {
        lire();
        List<String> out = new ArrayList<>(textes);
        textes.clear();
        return out;
    }

    public ServerPlayer joueur() {
        return joueur;
    }

    public UUID uuid() {
        return joueur.getUUID();
    }

    /** Lit ce que le serveur a envoyé depuis le dernier appel, comme le client le lirait. */
    public void lire() {
        Object message;
        while ((message = canal.readOutbound()) != null) {
            lire(message);
        }
    }

    private void lire(Object message) {
        if (message instanceof BundlePacket<?> groupe) {
            for (Packet<?> paquet : groupe.subPackets()) {
                lire(paquet);
            }
        } else if (message instanceof ClientboundSystemChatPacket chat) {
            messages.add(chat.content().getContents() instanceof TranslatableContents t ? t.getKey()
                    : chat.content().getString());
            cles(chat.content(), cles);
            textes.add(chat.content().getString());
            composants.add(chat.content());
        } else if (message instanceof ClientboundSetEquipmentPacket equipement) {
            equipements.add(equipement);
        } else if (message instanceof net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
                || message instanceof net.minecraft.network.protocol.game.ClientboundPlayerChatPacket
                || message instanceof net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket
                || message instanceof net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket) {
            paquetsNoms.add((Packet<?>) message);
        } else if (message instanceof net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket p) {
            particules.add(p);
        } else if (message instanceof ClientboundSoundPacket son) {
            sons.add(son.getPitch());
            sonsNommes.add(son.getSound().unwrapKey().map(k -> k.location().toString()).orElse("?"));
        } else if (message instanceof ClientboundContainerSetContentPacket
                || message instanceof ClientboundContainerSetSlotPacket
                || message instanceof ClientboundContainerSetDataPacket) {
            menus.add((Packet<?>) message);
        } else if (message instanceof ClientboundCustomPayloadPacket charge
                && BenchNetwork.CHANNEL_ID.equals(charge.getIdentifier())) {
            FriendlyByteBuf donnees = charge.getData();
            try {
                int discriminant = donnees.readUnsignedByte();
                if (discriminant == BenchNetwork.ID_RECIPE_LIST) {
                    listes.add(RecipeListPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_QUEUE) {
                    files.add(QueuePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_SUBSCRIBER_SCREEN) {
                    ecransAbonne.add(SubscriberNamePacket.Open.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_ISLAND_DEBUG_RESPONSE) {
                    reponsesDebug.add(IslandDebugResponse.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_STALL_LEDGER) {
                    registresEtal.add(dev.oneforallsurvival.economy.stall.StallLedgerPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_TOWN_FINANCES) {
                    finances.add(dev.oneforallsurvival.economy.town.TownFinancesPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_QUEST_SYNC) {
                    etatsQuetes.add(dev.oneforallsurvival.economy.quest.QuestSyncPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_POWER_PANEL) {
                    panneaux.add(dev.oneforallsurvival.grid.supplier.PowerPanelPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_STATE) {
                    etatsTelephone.add(dev.oneforallsurvival.phone.PhoneStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_OPERATOR_PANEL) {
                    byte[] octets = new byte[donnees.readableBytes()];
                    donnees.getBytes(donnees.readerIndex(), octets);
                    octetsPanneauxOperateur.add(octets);
                    panneauxOperateur.add(dev.oneforallsurvival.phone.net.OperatorPanelPacket.decode(donnees).view());
                } else if (discriminant == BenchNetwork.ID_PHONE_CALL_STATE) {
                    etatsAppel.add(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_MESSAGE_STATE) {
                    etatsMessage.add(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_ECHO_STATE) {
                    etatsEcho.add(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_SHADOW_STATE) {
                    byte[] brut = new byte[donnees.readableBytes()];
                    donnees.getBytes(donnees.readerIndex(), brut);
                    octetsOmbre.add(brut);
                    etatsOmbre.add(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_STORE_STATE) {
                    etatsStore.add(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_ROULETTE_SPIN) {
                    lancersRoulette.add(dev.oneforallsurvival.casino.roulette.RouletteSpinPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_TOWN_APP_STATE) {
                    etatsMairie.add(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_CARE_OPEN) {
                    soinsOuverts.add(dev.oneforallsurvival.medical.CarePackets.Open.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_CARE_PROGRESS) {
                    soinsAvances.add(dev.oneforallsurvival.medical.CarePackets.Progress.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_DOWNED_MARKERS) {
                    reperes.add(dev.oneforallsurvival.medical.DownedMarkersPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_ALERT_MARKERS) {
                    alertes.add(dev.oneforallsurvival.police.alert.AlertMarkersPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_LORE_OPEN) {
                    ouverturesLore.add(dev.oneforallsurvival.lore.LoreNetwork.OpenPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_RECORDER_OPEN) {
                    lectures.add(dev.oneforallsurvival.police.recorder.RecorderOpenPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_RESTRAINT_STATE) {
                    contraintes.add(dev.oneforallsurvival.police.RestraintStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_DIAGNOSIS) {
                    diagnostics.add(dev.oneforallsurvival.medical.DiagnosisPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_RECORD_OPEN) {
                    dossiers.add(dev.oneforallsurvival.medical.record.RecordPackets.Open.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_RECORD_NOTICE) {
                    avisDossier.add(dev.oneforallsurvival.medical.record.RecordPackets.Notice.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_STATION_CATALOG) {
                    stations.add(dev.oneforallsurvival.hospital.HospitalPackets.Catalog.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_OPERATION_OFFER) {
                    offresOperation.add(dev.oneforallsurvival.hospital.surgery.OperationPackets.Offer.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_OPERATION_STEP) {
                    gestesOperation.add(dev.oneforallsurvival.hospital.surgery.OperationPackets.Step.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_OPERATION_STATE) {
                    fichesOperation.add(dev.oneforallsurvival.hospital.surgery.OperationPackets.State.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_LYING_MARK) {
                    marquesAllonge.add(dev.oneforallsurvival.hospital.HospitalPackets.LyingMark.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PILL_FAMILIES) {
                    pilules.add(dev.oneforallsurvival.medical.PillFamiliesPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_CARE_TAKEOVER) {
                    reprises.add(dev.oneforallsurvival.medical.CarePackets.Takeover.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_FACETIME) {
                    facetimes.add(dev.oneforallsurvival.phone.call.PhoneFaceTimePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_CALL_FRAME_DOWN) {
                    imagesAppel.add(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_MEDIA_STATE) {
                    etatsMedia.add(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_VOICE_STATE) {
                    etatsVocal.add(dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_PHONE_SHARE) {
                    partages.add(dev.oneforallsurvival.phone.call.PhoneSharePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_OPERATOR_NOTICE) {
                    avisOperateur.add(dev.oneforallsurvival.phone.net.OperatorNoticePacket.decode(donnees));
                } else if (discriminant == BenchNetwork.ID_INVOICE_FORM) {
                    formulairesFacture.add(dev.oneforallsurvival.economy.invoice.InvoiceFormPacket.decode(donnees));
                }
            } finally {
                donnees.release();
            }
        }
    }

    /** Les mots du serveur au panneau de l'opérateur (retours de gestes, fermetures) reçus depuis le dernier appel. */
    public List<dev.oneforallsurvival.phone.net.OperatorNoticePacket> avisOperateurRecus() {
        lire();
        List<dev.oneforallsurvival.phone.net.OperatorNoticePacket> out = new ArrayList<>(avisOperateur);
        avisOperateur.clear();
        return out;
    }

    /** Les états d'appel reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.phone.call.PhoneCallStatePacket> etatsAppelRecus() {
        lire();
        List<dev.oneforallsurvival.phone.call.PhoneCallStatePacket> out = new ArrayList<>(etatsAppel);
        etatsAppel.clear();
        return out;
    }

    /** Les états de la messagerie reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.phone.message.PhoneMessageStatePacket> etatsMessageRecus() {
        lire();
        List<dev.oneforallsurvival.phone.message.PhoneMessageStatePacket> out = new ArrayList<>(etatsMessage);
        etatsMessage.clear();
        return out;
    }

    /** Les états d'Écho reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket> etatsEchoRecus() {
        lire();
        List<dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket> out = new ArrayList<>(etatsEcho);
        etatsEcho.clear();
        return out;
    }

    /** Les états d'Ombre reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket> etatsOmbreRecus() {
        lire();
        List<dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket> out = new ArrayList<>(etatsOmbre);
        etatsOmbre.clear();
        return out;
    }

    /** Les octets des états d'Ombre reçus depuis le dernier appel, retirés. */
    public List<byte[]> octetsOmbreRecus() {
        lire();
        List<byte[]> out = new ArrayList<>(octetsOmbre);
        octetsOmbre.clear();
        return out;
    }

    /** Ce que la roue des tables proches a envoyé depuis le dernier appel, retiré. */
    public List<dev.oneforallsurvival.casino.roulette.RouletteSpinPacket> lancersRouletteRecus() {
        lire();
        List<dev.oneforallsurvival.casino.roulette.RouletteSpinPacket> out = new ArrayList<>(lancersRoulette);
        lancersRoulette.clear();
        return out;
    }

    /** Les états de l'App Store et de ses applis reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.phone.store.PhoneStoreStatePacket> etatsStoreRecus() {
        lire();
        List<dev.oneforallsurvival.phone.store.PhoneStoreStatePacket> out = new ArrayList<>(etatsStore);
        etatsStore.clear();
        return out;
    }

    /** Les réponses de l'appli Mairie reçues depuis le dernier appel, retirées. */
    public List<dev.oneforallsurvival.townhall.app.PhoneTownStatePacket> etatsMairieRecus() {
        lire();
        List<dev.oneforallsurvival.townhall.app.PhoneTownStatePacket> out = new ArrayList<>(etatsMairie);
        etatsMairie.clear();
        return out;
    }

    /** Les ouvertures de soin ciblé reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.medical.CarePackets.Open> soinsOuvertsRecus() {
        lire();
        List<dev.oneforallsurvival.medical.CarePackets.Open> out = new ArrayList<>(soinsOuverts);
        soinsOuverts.clear();
        return out;
    }

    /** Les avancements de soin reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    /** Les listes d'objets repris reçues depuis l'entrée en jeu (comprise), puis oubliées. */
    public List<dev.oneforallsurvival.medical.CarePackets.Takeover> reprisesRecues() {
        lire();
        List<dev.oneforallsurvival.medical.CarePackets.Takeover> out = new ArrayList<>(reprises);
        reprises.clear();
        return out;
    }

    private final List<dev.oneforallsurvival.medical.PillFamiliesPacket> pilules = new ArrayList<>();
    private final List<dev.oneforallsurvival.hospital.HospitalPackets.Catalog> stations = new ArrayList<>();

    private final List<dev.oneforallsurvival.hospital.HospitalPackets.LyingMark> marquesAllonge = new ArrayList<>();

    private final List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Offer> offresOperation = new ArrayList<>();
    private final List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Step> gestesOperation = new ArrayList<>();
    private final List<dev.oneforallsurvival.hospital.surgery.OperationPackets.State> fichesOperation = new ArrayList<>();

    /** Les propositions d'opération reçues depuis le dernier appel, retirées (lot M5, tâche 9). */
    public List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Offer> offresOperationRecues() {
        lire();
        List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Offer> out = new ArrayList<>(offresOperation);
        offresOperation.clear();
        return out;
    }

    /** Les gestes d'opération reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Step> gestesOperationRecus() {
        lire();
        List<dev.oneforallsurvival.hospital.surgery.OperationPackets.Step> out = new ArrayList<>(gestesOperation);
        gestesOperation.clear();
        return out;
    }

    /** Les fiches d'opération reçues depuis le dernier appel, retirées. */
    public List<dev.oneforallsurvival.hospital.surgery.OperationPackets.State> fichesOperationRecues() {
        lire();
        List<dev.oneforallsurvival.hospital.surgery.OperationPackets.State> out = new ArrayList<>(fichesOperation);
        fichesOperation.clear();
        return out;
    }

    /** Les marques « allongé / relevé » reçues depuis le dernier appel, retirées (lot M5, tâche 3). */
    public List<dev.oneforallsurvival.hospital.HospitalPackets.LyingMark> marquesAllongeRecues() {
        lire();
        List<dev.oneforallsurvival.hospital.HospitalPackets.LyingMark> out = new ArrayList<>(marquesAllonge);
        marquesAllonge.clear();
        return out;
    }

    /** Les listes de stations d'Hospitals reçues depuis l'entrée en jeu (comprise), puis oubliées (lot M5, tâche 2). */
    public List<dev.oneforallsurvival.hospital.HospitalPackets.Catalog> stationsRecues() {
        lire();
        List<dev.oneforallsurvival.hospital.HospitalPackets.Catalog> out = new ArrayList<>(stations);
        stations.clear();
        return out;
    }

    /** Les listes des pilules classées reçues depuis l'entrée en jeu (comprise), puis oubliées. */
    public List<dev.oneforallsurvival.medical.PillFamiliesPacket> pilulesRecues() {
        lire();
        List<dev.oneforallsurvival.medical.PillFamiliesPacket> out = new ArrayList<>(pilules);
        pilules.clear();
        return out;
    }

    /** Les listes de repères reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.medical.DownedMarkersPacket> reperesRecus() {
        lire();
        List<dev.oneforallsurvival.medical.DownedMarkersPacket> out = new ArrayList<>(reperes);
        reperes.clear();
        return out;
    }

    private final List<dev.oneforallsurvival.police.recorder.RecorderOpenPacket> lectures = new ArrayList<>();
    private final List<dev.oneforallsurvival.lore.LoreNetwork.OpenPacket> ouverturesLore = new ArrayList<>();

    /** Les ouvertures de document de lore reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.lore.LoreNetwork.OpenPacket> ouverturesLoreRecues() {
        lire();
        List<dev.oneforallsurvival.lore.LoreNetwork.OpenPacket> out = new ArrayList<>(ouverturesLore);
        ouverturesLore.clear();
        return out;
    }

    /** Les listes de repères d'alerte reçues depuis le dernier appel (lot P5, décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.police.alert.AlertMarkersPacket> alertesRecues() {
        lire();
        List<dev.oneforallsurvival.police.alert.AlertMarkersPacket> out = new ArrayList<>(alertes);
        alertes.clear();
        return out;
    }

    /** Les écrans d'enregistreur reçus depuis le dernier appel (lot P5), retirés. */
    public List<dev.oneforallsurvival.police.recorder.RecorderOpenPacket> lecturesRecues() {
        lire();
        List<dev.oneforallsurvival.police.recorder.RecorderOpenPacket> out = new ArrayList<>(lectures);
        lectures.clear();
        return out;
    }

    private final List<dev.oneforallsurvival.police.RestraintStatePacket> contraintes = new ArrayList<>();

    /** Les états de contrainte reçus depuis le dernier appel (lot P1, décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.police.RestraintStatePacket> contraintesRecues() {
        lire();
        List<dev.oneforallsurvival.police.RestraintStatePacket> out = new ArrayList<>(contraintes);
        contraintes.clear();
        return out;
    }

    /** Les fiches du stéthoscope reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.medical.DiagnosisPacket> diagnosticsRecus() {
        lire();
        List<dev.oneforallsurvival.medical.DiagnosisPacket> out = new ArrayList<>(diagnostics);
        diagnostics.clear();
        return out;
    }

    /** Les pages de dossier reçues depuis le dernier appel, retirées. */
    public List<dev.oneforallsurvival.medical.record.RecordPackets.Open> dossiersRecus() {
        lire();
        List<dev.oneforallsurvival.medical.record.RecordPackets.Open> out = new ArrayList<>(dossiers);
        dossiers.clear();
        return out;
    }

    /** Les avis de dossier reçus depuis le dernier appel (leurs clés), retirés. */
    public List<String> avisDossierRecus() {
        lire();
        List<String> out = avisDossier.stream().map(a -> a.key()).toList();
        avisDossier.clear();
        return out;
    }

    public List<dev.oneforallsurvival.medical.CarePackets.Progress> soinsAvancesRecus() {
        lire();
        List<dev.oneforallsurvival.medical.CarePackets.Progress> out = new ArrayList<>(soinsAvances);
        soinsAvances.clear();
        return out;
    }

    /** Les images d'appel reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket> imagesAppelRecues() {
        lire();
        List<dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket> out = new ArrayList<>(imagesAppel);
        imagesAppel.clear();
        return out;
    }

    /** Les paquets FaceTime reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.phone.call.PhoneFaceTimePacket> facetimesRecus() {
        lire();
        List<dev.oneforallsurvival.phone.call.PhoneFaceTimePacket> out = new ArrayList<>(facetimes);
        facetimes.clear();
        return out;
    }

    /** Les états de photos reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket> etatsMediaRecus() {
        lire();
        List<dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket> out = new ArrayList<>(etatsMedia);
        etatsMedia.clear();
        return out;
    }

    /** Les morceaux de vocaux reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket> etatsVocalRecus() {
        lire();
        List<dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket> out = new ArrayList<>(etatsVocal);
        etatsVocal.clear();
        return out;
    }

    /** Les listes « Partager mon numéro » reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.phone.call.PhoneSharePacket> partagesRecus() {
        lire();
        List<dev.oneforallsurvival.phone.call.PhoneSharePacket> out = new ArrayList<>(partages);
        partages.clear();
        return out;
    }

    /** Les noms des sons reçus depuis le dernier appel, retirés (indépendamment de {@link #sonsRecus}). */
    public List<String> sonsNommesRecus() {
        lire();
        List<String> out = new ArrayList<>(sonsNommes);
        sonsNommes.clear();
        return out;
    }

    /** Les paquets d'équipement reçus depuis le dernier appel (objets tenus et portés par d'autres entités), retirés. */
    /** Les paquets qui nomment des joueurs reçus depuis le dernier appel (Tab, chat, mort), retirés. */
    public List<Packet<?>> paquetsNomsRecus() {
        lire();
        List<Packet<?>> out = new ArrayList<>(paquetsNoms);
        paquetsNoms.clear();
        return out;
    }

    public List<ClientboundSetEquipmentPacket> equipementsRecus() {
        lire();
        List<ClientboundSetEquipmentPacket> out = new ArrayList<>(equipements);
        equipements.clear();
        return out;
    }

    /** Les particules reçues depuis le dernier appel, retirées. */
    public List<net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket> particulesRecues() {
        lire();
        var out = new ArrayList<>(particules);
        particules.clear();
        return out;
    }

    /** Les hauteurs des sons reçus depuis le dernier appel, retirées. */
    public List<Float> sonsRecus() {
        lire();
        List<Float> out = new ArrayList<>(sons);
        sons.clear();
        return out;
    }

    /** Les clés de langue de ce composant, de ses enfants et de ses arguments, dans l'ordre. */
    private static void cles(net.minecraft.network.chat.Component c, List<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object arg : t.getArgs()) {
                if (arg instanceof net.minecraft.network.chat.Component inner) {
                    cles(inner, out);
                }
            }
        }
        for (net.minecraft.network.chat.Component enfant : c.getSiblings()) {
            cles(enfant, out);
        }
    }

    /**
     * Toutes les clés de langue des messages reçus depuis le dernier appel (y compris celles qu'enveloppe
     * {@code sendFailure}), retirées.
     */
    public List<String> clesRecues() {
        lire();
        List<String> out = new ArrayList<>(cles);
        cles.clear();
        return out;
    }

    /** Les clés des messages reçus depuis le dernier appel, retirées. */
    public List<String> messagesRecus() {
        lire();
        List<String> out = new ArrayList<>(messages);
        messages.clear();
        return out;
    }

    /** Les fragments du catalogue reçus depuis le dernier appel, retirés. */
    public List<RecipeListPacket> listesRecues() {
        lire();
        List<RecipeListPacket> out = new ArrayList<>(listes);
        listes.clear();
        return out;
    }

    /** Les files reçues depuis le dernier appel, retirées. */
    public List<QueuePacket> filesRecues() {
        lire();
        List<QueuePacket> out = new ArrayList<>(files);
        files.clear();
        return out;
    }

    /** Les ouvertures de l'écran d'inscription d'un abonné reçues depuis le dernier appel, retirées. */
    public List<SubscriberNamePacket.Open> ecransAbonneRecus() {
        lire();
        List<SubscriberNamePacket.Open> out = new ArrayList<>(ecransAbonne);
        ecransAbonne.clear();
        return out;
    }

    /** Les réponses du F3 reçues depuis le dernier appel, retirées. */
    public List<IslandDebugResponse> reponsesDebugRecues() {
        lire();
        List<IslandDebugResponse> out = new ArrayList<>(reponsesDebug);
        reponsesDebug.clear();
        return out;
    }

    /** Les pages du registre d'un étal reçues depuis le dernier appel, retirées. */
    public List<dev.oneforallsurvival.economy.stall.StallLedgerPacket> registresEtalRecus() {
        lire();
        List<dev.oneforallsurvival.economy.stall.StallLedgerPacket> out = new ArrayList<>(registresEtal);
        registresEtal.clear();
        return out;
    }

    /** Les états du panneau du poste reçus depuis le dernier appel, retirés. */
    public List<dev.oneforallsurvival.grid.supplier.PowerPanelPacket> panneauxRecus() {
        lire();
        List<dev.oneforallsurvival.grid.supplier.PowerPanelPacket> out = new ArrayList<>(panneaux);
        panneaux.clear();
        return out;
    }

    /** Les états du téléphone reçus depuis le dernier appel (décodés comme le client les lit), retirés. */
    public List<dev.oneforallsurvival.phone.PhoneStatePacket> etatsTelephoneRecus() {
        lire();
        List<dev.oneforallsurvival.phone.PhoneStatePacket> out = new ArrayList<>(etatsTelephone);
        etatsTelephone.clear();
        return out;
    }

    /** Les vues du panneau de l'opérateur reçues depuis le dernier appel (décodées comme le client les lit), retirées. */
    public List<dev.oneforallsurvival.phone.net.OperatorView> panneauxOperateurRecus() {
        lire();
        List<dev.oneforallsurvival.phone.net.OperatorView> out = new ArrayList<>(panneauxOperateur);
        panneauxOperateur.clear();
        octetsPanneauxOperateur.clear();
        return out;
    }

    /** Les octets des vues du panneau de l'opérateur reçues depuis le dernier appel, retirés (avec leurs vues). */
    public List<byte[]> octetsPanneauxOperateurRecus() {
        lire();
        List<byte[]> out = new ArrayList<>(octetsPanneauxOperateur);
        octetsPanneauxOperateur.clear();
        panneauxOperateur.clear();
        return out;
    }

    /** Les ouvertures du formulaire de facture reçues depuis le dernier appel, retirées. */
    public List<dev.oneforallsurvival.economy.invoice.InvoiceFormPacket> formulairesFactureRecus() {
        lire();
        List<dev.oneforallsurvival.economy.invoice.InvoiceFormPacket> out = new ArrayList<>(formulairesFacture);
        formulairesFacture.clear();
        return out;
    }

    /**
     * Rejoue sur {@code client} (un menu du même type, d'un autre inventaire) ce que le serveur a envoyé pour
     * lui depuis le dernier appel : c'est ce que fait le client vanille à la réception.
     */
    public void synchroniser(AbstractContainerMenu client) {
        lire();
        for (Packet<?> paquet : menus) {
            if (paquet instanceof ClientboundContainerSetContentPacket p && p.getContainerId() == client.containerId) {
                client.initializeContents(p.getStateId(), p.getItems(), p.getCarriedItem());
            } else if (paquet instanceof ClientboundContainerSetSlotPacket p
                    && p.getContainerId() == client.containerId) {
                client.setItem(p.getSlot(), p.getStateId(), p.getItem());
            } else if (paquet instanceof ClientboundContainerSetDataPacket p
                    && p.getContainerId() == client.containerId) {
                client.setData(p.getId(), p.getValue());
            }
        }
        menus.clear();
    }

    /** Les paquets de menu (contenu, case, donnée) reçus depuis le dernier appel, retirés. */
    public List<Packet<?>> menusRecus() {
        lire();
        List<Packet<?>> out = new ArrayList<>(menus);
        menus.clear();
        return out;
    }

    /** Envoie au serveur un paquet du mod, comme le ferait le client. */
    public void envoyer(Object message) {
        canal.writeInbound(BenchNetwork.CHANNEL.toVanillaPacket(message, NetworkDirection.PLAY_TO_SERVER));
    }

    /**
     * Envoie au serveur un paquet de Minecraft tel que le client l'envoie : le paquet est écrit dans un tampon puis relu
     * (ce que le serveur décode d'une vraie connexion), et traité par la connexion du joueur.
     */
    public void envoyerVanille(Packet<?> paquet, java.util.function.Function<FriendlyByteBuf, Packet<?>> lecture) {
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            paquet.write(buf);
            canal.writeInbound(lecture.apply(buf));
        } finally {
            buf.release();
        }
    }

    public boolean connecte() {
        return canal.isOpen();
    }

    /** Quitte comme un client qui se déconnecte : Minecraft retire le joueur, Forge publie sa sortie. */
    public void quitter() {
        joueur.connection.disconnect(Component.literal("fin du joueur d'essai"));
        if (joueur.getServer().getPlayerList().getPlayer(joueur.getUUID()) == joueur) {
            joueur.getServer().getPlayerList().remove(joueur);
        }
        canal.finishAndReleaseAll();
    }
}
