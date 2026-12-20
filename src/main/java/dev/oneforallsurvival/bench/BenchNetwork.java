package dev.oneforallsurvival.bench;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.debug.IslandDebugRequest;
import dev.oneforallsurvival.debug.IslandDebugResponse;
import dev.oneforallsurvival.economy.PurseActionPacket;
import dev.oneforallsurvival.economy.SafeActionPacket;
import dev.oneforallsurvival.economy.quest.QuestActionPacket;
import dev.oneforallsurvival.economy.quest.QuestSyncPacket;
import dev.oneforallsurvival.economy.town.TownFinancesPacket;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.invoice.InvoiceFormPacket;
import dev.oneforallsurvival.economy.invoice.InvoiceIssuePacket;
import dev.oneforallsurvival.economy.invoice.InvoicePayPacket;
import dev.oneforallsurvival.economy.stall.StallActionPacket;
import dev.oneforallsurvival.economy.stall.StallCashPacket;
import dev.oneforallsurvival.economy.stall.StallLedgerPacket;
import dev.oneforallsurvival.economy.trade.TradeActionPacket;
import dev.oneforallsurvival.explore.ReceiverFrequencyPacket;
import dev.oneforallsurvival.grid.SubscriberNamePacket;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;

/**
 * Le canal réseau du mod (né avec l'établi), protocole « 28 » : client et serveur doivent concorder. Chaque paquet du
 * client est traité sur le thread du serveur, et revalide tout : rôle, distance, menu ouvert. Un client
 * n'est jamais cru sur parole.
 */
public final class BenchNetwork {

    public static final ResourceLocation CHANNEL_ID = new ResourceLocation(OneForAllSurvival.MODID, "bench");
    /** « 46 » : la caméra d'appel et les vidéos du téléphone (paquets 120 et 121, drapeau vidéo du paquet d'envoi des photos) ;
     * « 45 » : l'ouverture des documents de lore (paquet 149 ; une seule montée pour tout le plan des documents de lore,
     * qui réserve 149 à 153) ;
     * « 39 » : la machine à sous (lot casino C6 : paquets 138 et 139 ; le « 38 » est pris par le lot des dés, C5) ;
     * « 44 » depuis les boissons (cahier des substances : une recette de cave dit si tout le monde peut la lancer) ;
     * « 37 » : le blackjack (lot casino C4, paquets 134 et 135) ;
     *
     * « 31 » : serrures, mandats, bande et avis de recherche du policier (lot P3, paquets 74 à 78) ;
     *
     * « 30 » depuis l'appli Mairie du téléphone (lot maire M4 : paquets 72 et 73, appli d'office dans la vue du
     * téléphone) ;
     * « 29 » depuis les blocs d'Hospitals devenus des stations du coffret électrique (lot M5, tâche 2, une seule montée pour
     * le lot : liste des stations envoyée au client, gestes des stations, paquets 65 et suivants) ;
     * « 28 » depuis les blessures durables à l'écran (lot M4, tâche 8, une seule montée pour le lot : signes sur
     * l'ouverture du soin, blessures dans la fiche du stéthoscope, genres « fracture » et « infection » du dossier,
     * familles des pilules, paquet 64) ;
     * « 27 » depuis le motif aux panneaux du poste et de l'antenne (lot maire M3, tâche 2) ;
     * « 26 » depuis les écrans du carnet et de la cellule (lot police P2) ;
     * « 33 » depuis le grenier communal (métier d'agriculteur, lot A : paquets 80 et 81) ;
     * « 25 » depuis le bureau du maire à l'écran (lot maire M2, tâche 4, une seule montée pour le lot : paquets 58 et
     * 59) ;
     * « 24 » depuis le dossier médical à l'écran (lot M3, tâche 7 : paquets 53 à 57 ; le « 22 » du lot ne suffit plus,
     * le « 23 » ayant été pris entre-temps par le lot maire) ;
     * « 23 » depuis la dernière annonce au tableau de la mairie (métier de maire, lot M1, tâche 5 : le paquet des
     * comptes de la ville la porte ; le « 21 » qui lui était réservé n'a jamais été publié) ;
     * « 22 » depuis les établis par métier (lot M3, tâche 2, une seule montée pour le lot : le métier dans les paquets du
     * catalogue et de la file ; « 21 » est celui du lot maire) ;
     * « 20 » depuis les menottes chez le client (lot P1, tâche 5, une seule montée pour le lot : état de contrainte et touche
     * pour se débattre, paquets 51 et 52) ;
     * « 34 » depuis les alertes avec repère et l'enregistreur de passage (lot P5, une seule montée pour le lot : liste des
     * alertes, écran et réglage de l'enregistreur) ;
     * « 19 » depuis le repère des médecins (lot M2, tâche 4, une seule montée pour le lot : la liste des joueurs à terre) ;
     * « 18 » depuis le soin ciblé (lot M1, tâche 3, une seule montée pour le lot : ouverture, choix et avancement du
     * soin) ;
     * « 17 » depuis l'abonnement du téléphone (lot T6, tâche 4, une seule montée pour le lot : régime, impayés et taxe de
     * la vue de l'opérateur, abonnement de l'état du téléphone) ;
     * « 46 » depuis les messages vocaux et le bouton « + » de Messages (paquets 160 et 161, extras des lignes d'un fil) ;
     * « 43 » depuis les jetons posés sur les tables (tables de casino, paquet 148 ; 42 est au lot casino C8) ;
     * « 42 » depuis la triche des jeux et le contrôle d'équité (lot casino C8, paquets 142 à 146 ; 41 est au lot C3) ;
     * « 16 » depuis l'écosystème social (lot T5, tâche 8, une seule montée pour tout le lot : paquets 39 à 44, accueil de
     * l'état du téléphone, vignette au chemin de lecture des photos) ;
     * « 15 » depuis les photos (lot T4, tâche 3 : envoi par morceaux et état des photos, une seule montée pour tout le lot,
     * FaceTime compris : tâche 8, paquet 38 et caméras de l'état d'appel) ;
     * « 14 » depuis l'application Messages (lot T3, tâche 10 : gestes et état de la messagerie) ;
     * « 13 » depuis Face ID et « Partager mon numéro » (retours d'essai du 27/11 : état du téléphone, gestes, liste de
     * partage) ; « 12 » : les appels (lot T3, une seule montée pour tout le lot) ; « 11 » : vue réseau du téléphone, lot T2 ;
     * « 10 » : écran du téléphone, lot T1 ; « 9 » : panneau du poste de fournisseur, lot E6 ; « 8 » : écran des quêtes, lot E5) : un
     * client ou un serveur d'une autre version est refusé à la connexion.
     */
    private static final String PROTOCOL = "46";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(CHANNEL_ID, () -> PROTOCOL,
            PROTOCOL::equals, PROTOCOL::equals);

    /** Numéros des messages sur le canal (premier octet de chaque paquet). */
    public static final int ID_ORDER = 0;
    public static final int ID_CANCEL = 1;
    public static final int ID_OPEN_STOCK = 2;
    public static final int ID_RECIPE_LIST = 3;
    public static final int ID_QUEUE = 4;
    public static final int ID_OPEN_BENCH = 5;
    /** Gestion du réseau : inscrire l'abonné d'un compteur ou d'un disjoncteur, et en ouvrir l'écran. */
    public static final int ID_SUBSCRIBER_NAME = 6;
    public static final int ID_SUBSCRIBER_SCREEN = 7;
    /** Le F3 : demande des données Lost Island, et réponse filtrée selon le rôle. */
    public static final int ID_ISLAND_DEBUG_REQUEST = 8;
    public static final int ID_ISLAND_DEBUG_RESPONSE = 9;
    /** Le récepteur de signaux : régler sa fréquence. */
    public static final int ID_RECEIVER_FREQUENCY = 10;
    /** Le coffre-fort personnel : déposer, retirer, regrouper. */
    public static final int ID_SAFE_ACTION = 11;
    public static final int ID_PURSE_ACTION = 12;
    /** La fenêtre d'échange : confirmer, cocher le reçu, verser des pièces, annuler. */
    public static final int ID_TRADE_ACTION = 13;
    /** La caisse d'un étal : déposer, retirer, regrouper. */
    public static final int ID_STALL_CASH = 14;
    /** L'étal : acheter, revendre, écrire une offre, demander le registre. */
    public static final int ID_STALL_ACTION = 15;
    /** Une page du registre d'un étal, pour celui qui le gère. */
    public static final int ID_STALL_LEDGER = 16;
    /** La facture : ouvrir le formulaire (serveur vers client), émettre, payer (client vers serveur). */
    public static final int ID_INVOICE_FORM = 17;
    public static final int ID_INVOICE_ISSUE = 18;
    public static final int ID_INVOICE_PAY = 19;
    /** Lot E3 : une opération sur le trésor (dépôt, dépense motivée, change). */
    public static final int ID_TREASURY_ACTION = 20;
    /** Lot E3 : les comptes publics de la ville (solde du trésor, salaires dus), pour le tableau de la mairie. */
    public static final int ID_TOWN_FINANCES = 21;
    /** Lot E5 : l'état des quêtes d'un joueur (serveur vers client) et un geste de son écran (client vers serveur). */
    public static final int ID_QUEST_SYNC = 22;
    public static final int ID_QUEST_ACTION = 23;
    /** Lot E6 : le panneau du poste de fournisseur (serveur vers client) et un geste du panneau (client vers serveur). */
    public static final int ID_POWER_PANEL = 24;
    public static final int ID_POWER_ACTION = 25;
    /** L'écran du téléphone (lot T1) : son état, serveur vers client ; ses gestes, client vers serveur. */
    public static final int ID_PHONE_STATE = 26;
    public static final int ID_PHONE_ACTION = 27;
    /** Le panneau de l'opérateur (lot T2) : sa vue, serveur vers client ; ses gestes, client vers serveur. */
    public static final int ID_OPERATOR_PANEL = 28;
    public static final int ID_OPERATOR_ACTION = 29;
    /** Lot T2, tâche 10 : le retour d'un geste et la fermeture d'un panneau de l'opérateur (serveur vers client). */
    public static final int ID_OPERATOR_NOTICE = 30;
    /** Lot T3 : un geste d'appel ou de carnet (client vers serveur) et l'état d'appel d'un porteur (serveur vers client). */
    public static final int ID_PHONE_CALL_ACTION = 31;
    public static final int ID_PHONE_CALL_STATE = 32;
    /** Retours d'essai du 27/11 : la liste « Partager mon numéro » et le mot d'un envoi (serveur vers client). */
    public static final int ID_PHONE_SHARE = 33;
    /** Lot T3, tâche 10 : un geste de l'application Messages (client vers serveur) et l'état de la messagerie (serveur vers client). */
    public static final int ID_PHONE_MESSAGE_ACTION = 34;
    public static final int ID_PHONE_MESSAGE_STATE = 35;
    /** Lot T4, tâche 3 : l'envoi d'une photo par morceaux (client vers serveur) et l'état des photos (serveur vers client). */
    public static final int ID_PHONE_MEDIA_UPLOAD = 36;
    public static final int ID_PHONE_MEDIA_STATE = 37;
    /** FaceTime (lot T4, tâche 8) : profil puis pose de tête de l'autre bout, serveur vers client. */
    public static final int ID_PHONE_FACETIME = 38;
    /**
     * Caméra d'appel (« Caméra : voir le monde ») : une image de ce que la caméra d'un joueur voit, client vers serveur,
     * puis relayée à l'autre bout de l'appel, serveur vers client.
     */
    public static final int ID_PHONE_CALL_FRAME_UP = 120;
    public static final int ID_PHONE_CALL_FRAME_DOWN = 121;
    /** Écho, Ombre, App Store et applis (lot T5, tâche 8) : geste puis état, par application. */
    public static final int ID_PHONE_ECHO_ACTION = 39;
    public static final int ID_PHONE_ECHO_STATE = 40;
    public static final int ID_PHONE_SHADOW_ACTION = 41;
    public static final int ID_PHONE_SHADOW_STATE = 42;
    public static final int ID_PHONE_STORE_ACTION = 43;
    public static final int ID_PHONE_STORE_STATE = 44;
    /** Soin ciblé (lot M1, tâche 3) : ouverture et avancement (serveur vers client), choix de la partie (client vers serveur). */
    public static final int ID_CARE_OPEN = 45;
    public static final int ID_CARE_CHOOSE = 46;
    public static final int ID_CARE_PROGRESS = 47;
    /** Lot M1, tâche 4 : les objets dont le mod prend le soin sur un joueur (serveur vers client). */
    public static final int ID_CARE_TAKEOVER = 48;
    /** Lot M2, tâche 4 : les joueurs à terre que ce médecin doit voir (serveur vers client). */
    public static final int ID_DOWNED_MARKERS = 49;
    /** Lot M2, tâche 7 : la fiche du stéthoscope d'un médecin (serveur vers client), même protocole que le repère. */
    public static final int ID_DIAGNOSIS = 50;
    /** Lot P1, tâche 5 : l'état de contrainte (serveur vers client) et la touche « se débattre » (client vers serveur). */
    public static final int ID_RESTRAINT_STATE = 51;
    public static final int ID_STRUGGLE = 52;
    /** Lot M3, tâche 7 : le dossier médical à l'écran du médecin (deux envois) et ses gestes (trois). */
    public static final int ID_RECORD_OPEN = 53;
    public static final int ID_RECORD_NOTICE = 54;
    public static final int ID_RECORD_ADD_NOTE = 55;
    public static final int ID_RECORD_GIVE_COPY = 56;
    public static final int ID_RECORD_ASK_PAGE = 57;
    /** Lot maire M2 : un geste du bureau du maire (client vers serveur) et l'instantané d'un onglet (retour). */
    public static final int ID_DESK_ACTION = 58;
    public static final int ID_DESK_STATE = 59;
    /** Lot P2, tâche 7 : le carnet de contraventions et la porte de cellule, ouverture puis geste. */
    public static final int ID_FINE_OPEN = 60;
    public static final int ID_FINE_ISSUE = 61;
    public static final int ID_CELL_OPEN = 62;
    public static final int ID_CELL_ACTION = 63;
    /** Lot M4, tâche 8 : les familles des pilules utiles, pour les infobulles (serveur vers client). */
    public static final int ID_PILL_FAMILIES = 64;

    /** Lot M5, tâche 2 : les stations d'Hospitals (liste vers le client, gestes vers le serveur). */
    public static final int ID_STATION_CATALOG = 65;
    public static final int ID_STATION_ACTION = 66;
    /** Lot M5, tâche 3 : un joueur allongé (ou relevé), vu des autres joueurs (serveur vers client). */
    public static final int ID_LYING_MARK = 67;
    /** Lot M5, tâche 9 : l'opération (proposition au patient, sa réponse, chaque geste et la fiche du médecin). */
    public static final int ID_OPERATION_OFFER = 68;
    public static final int ID_OPERATION_CONSENT = 69;
    public static final int ID_OPERATION_STEP = 70;
    public static final int ID_OPERATION_STATE = 71;
    /** L'appli Mairie du téléphone (lot Maire M4). */
    public static final int ID_TOWN_APP_ACTION = 72;
    public static final int ID_TOWN_APP_STATE = 73;
    /** Pharmacie (lot M6) : compositions et pilules, serveur vers client. */
    public static final int ID_PHARMACY_DATA = 74;
    /** Messages vocaux (téléphone) : envoi par morceaux et écoute (client vers serveur), morceaux reçus (serveur vers client). */
    public static final int ID_PHONE_VOICE_UPLOAD = 160;
    public static final int ID_PHONE_VOICE_STATE = 161;

    /** Les serrures d'un morceau (lot P3). */
    public static final int ID_LOCK_SYNC = 75;
    /** Les bandes de scène de crime d'une dimension, et le clic sur l'une d'elles. */
    public static final int ID_TAPE_SYNC = 76;
    public static final int ID_TAPE_ACTION = 77;
    /** L'écran d'un avis de recherche et son formulaire. */
    public static final int ID_POSTER_OPEN = 78;
    public static final int ID_POSTER_SUBMIT = 79;
    /** Grenier communal (agriculteur, lot A) : les onglets, et les gestes faits à ces onglets. */
    public static final int ID_GRANARY_DATA = 80;
    public static final int ID_GRANARY_ACTION = 81;

    /** Alertes avec repère (lot P5) : la liste des alertes d'un rôle, serveur vers client. */
    public static final int ID_ALERT_MARKERS = 90;
    /** Enregistreur de passage (lot P5) : l'écran de lecture, puis le réglage de la zone. */
    public static final int ID_RECORDER_OPEN = 91;
    public static final int ID_RECORDER_SET = 92;
    /** Lot P4 : le constat d'agression demandé depuis l'écran du dossier médical. */
    public static final int ID_RECORD_GIVE_REPORT = 100;
    /** Lot casino C1 : les opérations du coffre du casino et les échanges des PNJ. */
    public static final int ID_CASINO_VAULT_ACTION = 130;
    public static final int ID_CASINO_SHOP = 131;
    /** Lot casino C2 : les gestes à la table de roulette (client vers serveur) et son état (serveur vers client). */
    public static final int ID_ROULETTE_ACTION = 132;
    public static final int ID_ROULETTE_STATE = 133;
    /** Lot casino C4 : les gestes à la table de blackjack (client vers serveur) et son état public (serveur vers client). */
    public static final int ID_BLACKJACK_ACTION = 134;
    public static final int ID_BLACKJACK_STATE = 135;
    /** Lot casino C6 : les gestes à la machine à sous (client vers serveur) et son état (serveur vers client). */
    public static final int ID_SLOT_ACTION = 138;
    public static final int ID_SLOT_STATE = 139;
    /** Lot casino C5 : les gestes à la table de dés (client vers serveur) et son état public (serveur vers client). */
    public static final int ID_DICE_ACTION = 140;
    public static final int ID_DICE_STATE = 141;
    /** Lot casino C3 : de quoi dessiner la roue et la bille d'une table (serveur vers client, joueurs proches). */
    public static final int ID_ROULETTE_SPIN = 142;

    /** La triche des jeux et le contrôle d'équité (lot casino C8). */
    public static final int ID_RIG_QUERY = 143;
    public static final int ID_RIG_SET = 144;
    public static final int ID_RIG_STATE = 145;
    public static final int ID_FAIR_REPORT = 146;
    public static final int ID_FAIR_SEAL = 147;

    /** Les jetons posés sur une table de roulette et le temps avant le lancer (143 à 147 sont au lot casino C8). */
    public static final int ID_ROULETTE_BOARD = 148;

    /** Documents de lore : ouvrir un document chez le joueur (serveur vers client). 150 à 153 sont réservés aux tâches 4 à 6. */
    public static final int ID_LORE_OPEN = 149;
    public static final int ID_POSTIT_EDIT = 150;
    public static final int ID_COMPUTER_VIEW = 151;
    public static final int ID_COMPUTER_ACTION = 152;
    public static final int ID_COMPUTER_FILE = 153;

    /** Début de la clé d'un refus ; la clé entière vient de {@link OrderResult#refusalKey}. */
    public static final String REFUSED_KEY = OrderResult.REFUSED_KEY;

    /** Dernière génération du catalogue envoyée à chaque joueur connecté. */
    private static final Map<UUID, Integer> CATALOG_SENT = new ConcurrentHashMap<>();

    private static final Logger LOGGER = LogUtils.getLogger();

    private BenchNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(dev.oneforallsurvival.lore.LoreNetwork.OpenPacket.class, ID_LORE_OPEN,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.lore.LoreNetwork.OpenPacket::encode)
                .decoder(dev.oneforallsurvival.lore.LoreNetwork.OpenPacket::decode)
                .consumerMainThread((paquet, contexte) -> paquet.handle(contexte)).add();
        CHANNEL.messageBuilder(OrderPacket.class, ID_ORDER, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OrderPacket::encode).decoder(OrderPacket::decode)
                .consumerMainThread(BenchNetwork::onOrder).add();
        CHANNEL.messageBuilder(CancelPacket.class, ID_CANCEL, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CancelPacket::encode).decoder(CancelPacket::decode)
                .consumerMainThread(BenchNetwork::onCancel).add();
        CHANNEL.messageBuilder(OpenStockPacket.class, ID_OPEN_STOCK, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenStockPacket::encode).decoder(OpenStockPacket::decode)
                .consumerMainThread(BenchNetwork::onOpenStock).add();
        CHANNEL.messageBuilder(OpenBenchPacket.class, ID_OPEN_BENCH, NetworkDirection.PLAY_TO_SERVER)
                .encoder(OpenBenchPacket::encode).decoder(OpenBenchPacket::decode)
                .consumerMainThread(BenchNetwork::onOpenBench).add();
        CHANNEL.messageBuilder(RecipeListPacket.class, ID_RECIPE_LIST, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RecipeListPacket::encode).decoder(RecipeListPacket::decode)
                .consumerMainThread(BenchNetwork::onRecipeList).add();
        CHANNEL.messageBuilder(QueuePacket.class, ID_QUEUE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(QueuePacket::encode).decoder(QueuePacket::decode)
                .consumerMainThread(BenchNetwork::onQueue).add();
        CHANNEL.messageBuilder(SubscriberNamePacket.class, ID_SUBSCRIBER_NAME, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SubscriberNamePacket::encode).decoder(SubscriberNamePacket::decode)
                .consumerMainThread(SubscriberNamePacket::handle).add();
        CHANNEL.messageBuilder(SubscriberNamePacket.Open.class, ID_SUBSCRIBER_SCREEN, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SubscriberNamePacket.Open::encode).decoder(SubscriberNamePacket.Open::decode)
                .consumerMainThread(SubscriberNamePacket.Open::handle).add();
        CHANNEL.messageBuilder(IslandDebugRequest.class, ID_ISLAND_DEBUG_REQUEST, NetworkDirection.PLAY_TO_SERVER)
                .encoder(IslandDebugRequest::encode).decoder(IslandDebugRequest::decode)
                .consumerMainThread(IslandDebugRequest::handle).add();
        CHANNEL.messageBuilder(IslandDebugResponse.class, ID_ISLAND_DEBUG_RESPONSE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(IslandDebugResponse::encode).decoder(IslandDebugResponse::decode)
                .consumerMainThread(IslandDebugResponse::handle).add();
        CHANNEL.messageBuilder(ReceiverFrequencyPacket.class, ID_RECEIVER_FREQUENCY, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ReceiverFrequencyPacket::encode).decoder(ReceiverFrequencyPacket::decode)
                .consumerMainThread(ReceiverFrequencyPacket::handle).add();
        CHANNEL.messageBuilder(SafeActionPacket.class, ID_SAFE_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SafeActionPacket::encode).decoder(SafeActionPacket::decode)
                .consumerMainThread(SafeActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.CasinoVaultActionPacket.class, ID_CASINO_VAULT_ACTION,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.CasinoVaultActionPacket::encode)
                .decoder(dev.oneforallsurvival.casino.CasinoVaultActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.CasinoVaultActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.CasinoShopPacket.class, ID_CASINO_SHOP,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.CasinoShopPacket::encode)
                .decoder(dev.oneforallsurvival.casino.CasinoShopPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.CasinoShopPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.roulette.RouletteActionPacket.class, ID_ROULETTE_ACTION,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.roulette.RouletteActionPacket::encode)
                .decoder(dev.oneforallsurvival.casino.roulette.RouletteActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.roulette.RouletteActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.roulette.RouletteStatePacket.class, ID_ROULETTE_STATE,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.roulette.RouletteStatePacket::encode)
                .decoder(dev.oneforallsurvival.casino.roulette.RouletteStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.roulette.RouletteStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket.class, ID_BLACKJACK_ACTION,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket::encode)
                .decoder(dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket.class, ID_BLACKJACK_STATE,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket::encode)
                .decoder(dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.roulette.RouletteSpinPacket.class, ID_ROULETTE_SPIN,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.roulette.RouletteSpinPacket::encode)
                .decoder(dev.oneforallsurvival.casino.roulette.RouletteSpinPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.roulette.RouletteSpinPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.roulette.RouletteBoardPacket.class, ID_ROULETTE_BOARD,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.roulette.RouletteBoardPacket::encode)
                .decoder(dev.oneforallsurvival.casino.roulette.RouletteBoardPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.roulette.RouletteBoardPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.slots.SlotActionPacket.class, ID_SLOT_ACTION,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.slots.SlotActionPacket::encode)
                .decoder(dev.oneforallsurvival.casino.slots.SlotActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.slots.SlotActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.slots.SlotStatePacket.class, ID_SLOT_STATE,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.slots.SlotStatePacket::encode)
                .decoder(dev.oneforallsurvival.casino.slots.SlotStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.slots.SlotStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.dice.DiceActionPacket.class, ID_DICE_ACTION,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.dice.DiceActionPacket::encode)
                .decoder(dev.oneforallsurvival.casino.dice.DiceActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.dice.DiceActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.dice.DiceStatePacket.class, ID_DICE_STATE,
                NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.dice.DiceStatePacket::encode)
                .decoder(dev.oneforallsurvival.casino.dice.DiceStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.dice.DiceStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Query.class, ID_RIG_QUERY, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Query::encode).decoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Query::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.fairness.RiggingPackets.Query::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Set.class, ID_RIG_SET, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Set::encode).decoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Set::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.fairness.RiggingPackets.Set::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.fairness.RiggingPackets.State.class, ID_RIG_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.State::encode).decoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.State::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.fairness.RiggingPackets.State::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Report.class, ID_FAIR_REPORT, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Report::encode).decoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Report::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.fairness.RiggingPackets.Report::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Seal.class, ID_FAIR_SEAL, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Seal::encode).decoder(dev.oneforallsurvival.casino.fairness.RiggingPackets.Seal::decode)
                .consumerMainThread(dev.oneforallsurvival.casino.fairness.RiggingPackets.Seal::handle).add();
        CHANNEL.messageBuilder(PurseActionPacket.class, ID_PURSE_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PurseActionPacket::encode).decoder(PurseActionPacket::decode)
                .consumerMainThread(PurseActionPacket::handle).add();
        CHANNEL.messageBuilder(TradeActionPacket.class, ID_TRADE_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TradeActionPacket::encode).decoder(TradeActionPacket::decode)
                .consumerMainThread(TradeActionPacket::handle).add();
        CHANNEL.messageBuilder(StallCashPacket.class, ID_STALL_CASH, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StallCashPacket::encode).decoder(StallCashPacket::decode)
                .consumerMainThread(StallCashPacket::handle).add();
        CHANNEL.messageBuilder(StallActionPacket.class, ID_STALL_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StallActionPacket::encode).decoder(StallActionPacket::decode)
                .consumerMainThread(StallActionPacket::handle).add();
        CHANNEL.messageBuilder(StallLedgerPacket.class, ID_STALL_LEDGER, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StallLedgerPacket::encode).decoder(StallLedgerPacket::decode)
                .consumerMainThread(StallLedgerPacket::handle).add();
        CHANNEL.messageBuilder(InvoiceFormPacket.class, ID_INVOICE_FORM, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(InvoiceFormPacket::encode).decoder(InvoiceFormPacket::decode)
                .consumerMainThread(InvoiceFormPacket::handle).add();
        CHANNEL.messageBuilder(InvoiceIssuePacket.class, ID_INVOICE_ISSUE, NetworkDirection.PLAY_TO_SERVER)
                .encoder(InvoiceIssuePacket::encode).decoder(InvoiceIssuePacket::decode)
                .consumerMainThread(InvoiceIssuePacket::handle).add();
        CHANNEL.messageBuilder(InvoicePayPacket.class, ID_INVOICE_PAY, NetworkDirection.PLAY_TO_SERVER)
                .encoder(InvoicePayPacket::encode).decoder(InvoicePayPacket::decode)
                .consumerMainThread(InvoicePayPacket::handle).add();
        CHANNEL.messageBuilder(TreasuryActionPacket.class, ID_TREASURY_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TreasuryActionPacket::encode).decoder(TreasuryActionPacket::decode)
                .consumerMainThread(TreasuryActionPacket::handle).add();
        CHANNEL.messageBuilder(TownFinancesPacket.class, ID_TOWN_FINANCES, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TownFinancesPacket::encode).decoder(TownFinancesPacket::decode)
                .consumerMainThread(TownFinancesPacket::handle).add();
        CHANNEL.messageBuilder(QuestSyncPacket.class, ID_QUEST_SYNC, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(QuestSyncPacket::encode).decoder(QuestSyncPacket::decode)
                .consumerMainThread(QuestSyncPacket::handle).add();
        CHANNEL.messageBuilder(QuestActionPacket.class, ID_QUEST_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(QuestActionPacket::encode).decoder(QuestActionPacket::decode)
                .consumerMainThread(QuestActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.grid.supplier.PowerPanelPacket.class, ID_POWER_PANEL,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.grid.supplier.PowerPanelPacket::encode)
                .decoder(dev.oneforallsurvival.grid.supplier.PowerPanelPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.grid.supplier.PowerPanelPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.grid.supplier.PowerActionPacket.class, ID_POWER_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.grid.supplier.PowerActionPacket::encode)
                .decoder(dev.oneforallsurvival.grid.supplier.PowerActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.grid.supplier.PowerActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.PhoneStatePacket.class, ID_PHONE_STATE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.PhoneStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.PhoneStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.PhoneStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.PhoneActionPacket.class, ID_PHONE_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.PhoneActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.PhoneActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.PhoneActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.net.OperatorPanelPacket.class, ID_OPERATOR_PANEL,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.net.OperatorPanelPacket::encode)
                .decoder(dev.oneforallsurvival.phone.net.OperatorPanelPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.net.OperatorPanelPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.net.OperatorActionPacket.class, ID_OPERATOR_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.net.OperatorActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.net.OperatorActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.net.OperatorActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.net.OperatorNoticePacket.class, ID_OPERATOR_NOTICE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.net.OperatorNoticePacket::encode)
                .decoder(dev.oneforallsurvival.phone.net.OperatorNoticePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.net.OperatorNoticePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneCallActionPacket.class, ID_PHONE_CALL_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.call.PhoneCallActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneCallActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneCallActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.class, ID_PHONE_CALL_STATE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.call.PhoneCallStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneCallStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneCallStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneSharePacket.class, ID_PHONE_SHARE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.call.PhoneSharePacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneSharePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneSharePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.class,
                        ID_PHONE_MESSAGE_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.message.PhoneMessageActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.message.PhoneMessageActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.message.PhoneMessageActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.class,
                        ID_PHONE_MESSAGE_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.class,
                        ID_PHONE_MEDIA_UPLOAD, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket::encode)
                .decoder(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket.class,
                        ID_PHONE_MEDIA_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket.class,
                        ID_PHONE_VOICE_UPLOAD, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket::encode)
                .decoder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket.class,
                        ID_PHONE_VOICE_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneFaceTimePacket.class,
                        ID_PHONE_FACETIME, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.call.PhoneFaceTimePacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneFaceTimePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneFaceTimePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket.class,
                        ID_PHONE_CALL_FRAME_UP, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket.class,
                        ID_PHONE_CALL_FRAME_DOWN, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket::encode)
                .decoder(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.class,
                        ID_PHONE_ECHO_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.class,
                        ID_PHONE_ECHO_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.class,
                        ID_PHONE_SHADOW_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.class,
                        ID_PHONE_SHADOW_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.store.PhoneStoreActionPacket.class,
                        ID_PHONE_STORE_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.phone.store.PhoneStoreActionPacket::encode)
                .decoder(dev.oneforallsurvival.phone.store.PhoneStoreActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.store.PhoneStoreActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.class,
                        ID_PHONE_STORE_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket::encode)
                .decoder(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.CarePackets.Open.class, ID_CARE_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.CarePackets.Open::encode)
                .decoder(dev.oneforallsurvival.medical.CarePackets.Open::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.CarePackets.Open::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.CarePackets.Choose.class, ID_CARE_CHOOSE,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.medical.CarePackets.Choose::encode)
                .decoder(dev.oneforallsurvival.medical.CarePackets.Choose::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.CarePackets.Choose::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.CarePackets.Progress.class, ID_CARE_PROGRESS,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.CarePackets.Progress::encode)
                .decoder(dev.oneforallsurvival.medical.CarePackets.Progress::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.CarePackets.Progress::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.CarePackets.Takeover.class, ID_CARE_TAKEOVER,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.CarePackets.Takeover::encode)
                .decoder(dev.oneforallsurvival.medical.CarePackets.Takeover::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.CarePackets.Takeover::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.PillFamiliesPacket.class, ID_PILL_FAMILIES,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.PillFamiliesPacket::encode)
                .decoder(dev.oneforallsurvival.medical.PillFamiliesPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.PillFamiliesPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.DownedMarkersPacket.class, ID_DOWNED_MARKERS,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.DownedMarkersPacket::encode)
                .decoder(dev.oneforallsurvival.medical.DownedMarkersPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.DownedMarkersPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.DiagnosisPacket.class, ID_DIAGNOSIS,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.DiagnosisPacket::encode)
                .decoder(dev.oneforallsurvival.medical.DiagnosisPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.DiagnosisPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.RestraintStatePacket.class, ID_RESTRAINT_STATE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.RestraintStatePacket::encode)
                .decoder(dev.oneforallsurvival.police.RestraintStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.RestraintStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.StrugglePacket.class, ID_STRUGGLE,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.StrugglePacket::encode)
                .decoder(dev.oneforallsurvival.police.StrugglePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.StrugglePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.Open.class, ID_RECORD_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.Open::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.Open::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.Open::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.Notice.class, ID_RECORD_NOTICE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.Notice::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.Notice::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.Notice::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.AddNote.class, ID_RECORD_ADD_NOTE,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.AddNote::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.AddNote::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.AddNote::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.GiveReport.class, ID_RECORD_GIVE_REPORT,
                NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.GiveReport::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.GiveReport::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.GiveReport::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.GiveCopy.class, ID_RECORD_GIVE_COPY,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.GiveCopy::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.GiveCopy::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.GiveCopy::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.medical.record.RecordPackets.AskPage.class, ID_RECORD_ASK_PAGE,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.medical.record.RecordPackets.AskPage::encode)
                .decoder(dev.oneforallsurvival.medical.record.RecordPackets.AskPage::decode)
                .consumerMainThread(dev.oneforallsurvival.medical.record.RecordPackets.AskPage::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.townhall.desk.TownDeskActionPacket.class, ID_DESK_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.townhall.desk.TownDeskActionPacket::encode)
                .decoder(dev.oneforallsurvival.townhall.desk.TownDeskActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.townhall.desk.TownDeskActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.townhall.desk.TownDeskStatePacket.class, ID_DESK_STATE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.townhall.desk.TownDeskStatePacket::encode)
                .decoder(dev.oneforallsurvival.townhall.desk.TownDeskStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.townhall.desk.TownDeskStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.FineOpenPacket.class, ID_FINE_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.FineOpenPacket::encode)
                .decoder(dev.oneforallsurvival.police.FineOpenPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.FineOpenPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.FineIssuePacket.class, ID_FINE_ISSUE,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.FineIssuePacket::encode)
                .decoder(dev.oneforallsurvival.police.FineIssuePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.FineIssuePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.cell.CellOpenPacket.class, ID_CELL_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.cell.CellOpenPacket::encode)
                .decoder(dev.oneforallsurvival.police.cell.CellOpenPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.cell.CellOpenPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.cell.CellActionPacket.class, ID_CELL_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.cell.CellActionPacket::encode)
                .decoder(dev.oneforallsurvival.police.cell.CellActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.cell.CellActionPacket::handle).add();
        dev.oneforallsurvival.hospital.HospitalPackets.register();
        CHANNEL.messageBuilder(dev.oneforallsurvival.townhall.app.PhoneTownActionPacket.class, ID_TOWN_APP_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.townhall.app.PhoneTownActionPacket::encode)
                .decoder(dev.oneforallsurvival.townhall.app.PhoneTownActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.townhall.app.PhoneTownActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket.class, ID_TOWN_APP_STATE,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket::encode)
                .decoder(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket::decode)
                .consumerMainThread(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.lock.LockSyncPacket.class, ID_LOCK_SYNC,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.lock.LockSyncPacket::encode)
                .decoder(dev.oneforallsurvival.police.lock.LockSyncPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.lock.LockSyncPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.tape.TapeSyncPacket.class, ID_TAPE_SYNC,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.tape.TapeSyncPacket::encode)
                .decoder(dev.oneforallsurvival.police.tape.TapeSyncPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.tape.TapeSyncPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.tape.TapeActionPacket.class, ID_TAPE_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.tape.TapeActionPacket::encode)
                .decoder(dev.oneforallsurvival.police.tape.TapeActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.tape.TapeActionPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.poster.PosterOpenPacket.class, ID_POSTER_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.poster.PosterOpenPacket::encode)
                .decoder(dev.oneforallsurvival.police.poster.PosterOpenPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.poster.PosterOpenPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.poster.PosterSubmitPacket.class, ID_POSTER_SUBMIT,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.poster.PosterSubmitPacket::encode)
                .decoder(dev.oneforallsurvival.police.poster.PosterSubmitPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.poster.PosterSubmitPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.alert.AlertMarkersPacket.class, ID_ALERT_MARKERS,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.alert.AlertMarkersPacket::encode)
                .decoder(dev.oneforallsurvival.police.alert.AlertMarkersPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.alert.AlertMarkersPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.recorder.RecorderOpenPacket.class, ID_RECORDER_OPEN,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.police.recorder.RecorderOpenPacket::encode)
                .decoder(dev.oneforallsurvival.police.recorder.RecorderOpenPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.recorder.RecorderOpenPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.police.recorder.RecorderSetPacket.class, ID_RECORDER_SET,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.police.recorder.RecorderSetPacket::encode)
                .decoder(dev.oneforallsurvival.police.recorder.RecorderSetPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.police.recorder.RecorderSetPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.farm.granary.GranaryDataPacket.class, ID_GRANARY_DATA,
                        NetworkDirection.PLAY_TO_CLIENT)
                .encoder(dev.oneforallsurvival.farm.granary.GranaryDataPacket::encode)
                .decoder(dev.oneforallsurvival.farm.granary.GranaryDataPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.farm.granary.GranaryDataPacket::handle).add();
        CHANNEL.messageBuilder(dev.oneforallsurvival.farm.granary.GranaryActionPacket.class, ID_GRANARY_ACTION,
                        NetworkDirection.PLAY_TO_SERVER)
                .encoder(dev.oneforallsurvival.farm.granary.GranaryActionPacket::encode)
                .decoder(dev.oneforallsurvival.farm.granary.GranaryActionPacket::decode)
                .consumerMainThread(dev.oneforallsurvival.farm.granary.GranaryActionPacket::handle).add();
    }

    // --- Serveur vers client -----------------------------------------------------------------

    /**
     * Envoie le catalogue (en fragments) si le joueur n'a pas celui de la génération courante. Le serveur
     * retient ce qu'il a envoyé ; un client qui se reconnecte le reçoit de nouveau.
     */
    public static void sendCatalogIfNeeded(ServerPlayer player) {
        int generation = BenchCatalog.generation();
        Integer sent = CATALOG_SENT.get(player.getUUID());
        if (sent != null && sent == generation) {
            return;
        }
        // Tous les métiers : le client (JEI en tête) en a besoin avant d'approcher d'un établi, et le rôle change.
        for (BenchKind kind : BenchKind.values()) {
            for (RecipeListPacket fragment : RecipeListPacket.fragments(generation, kind,
                    BenchCatalog.current().recipes(kind))) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), fragment);
            }
        }
        CATALOG_SENT.put(player.getUUID(), generation);
    }

    public static void sendQueue(ServerPlayer player, BenchKind kind) {
        PlayerWorkshop workshop = WorkshopSavedData.get(player.server).of(player.getUUID(), kind);
        LOGGER.debug("File {} envoyee a {} : {} entree(s), {} objet(s) en stock", kind.id(),
                player.getGameProfile().getName(), workshop.queue().size(), workshop.stock().size());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), QueuePacket.of(workshop));
    }

    /**
     * Synchronisation des données : le catalogue part tout de suite, sans attendre la première ouverture d'un
     * établi (les compléments client, JEI en tête, en ont besoin avant que le joueur n'approche d'un établi).
     * Forge publie cet événement à l'entrée d'un joueur ({@code getPlayer()} le désigne) et à chaque
     * {@code /reload} ({@code getPlayer()} est nul : tous les joueurs connectés). Lu dans le bytecode : au
     * rechargement, {@code updateRegistryTags} (qui installe le nouveau catalogue) précède
     * {@code PlayerList.reloadResources}, qui publie l'événement avant d'envoyer recettes et étiquettes.
     */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ServerPlayer target = event.getPlayer();
        if (target != null) {
            sendCatalogIfNeeded(target);
            return;
        }
        for (ServerPlayer player : event.getPlayerList().getPlayers()) {
            sendCatalogIfNeeded(player);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CATALOG_SENT.remove(event.getEntity().getUUID());
    }

    // --- Client vers serveur : tout est revalidé ---------------------------------------------

    /** Le menu de l'établi que le joueur a ouvert ; sans lui, un paquet du client est ignoré. */
    private static BenchMenu openMenu(ServerPlayer player) {
        return player.containerMenu instanceof BenchMenu menu && menu.stillValid(player) ? menu : null;
    }

    private static void onOrder(OrderPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        LOGGER.debug("Commande recue de {} : {} x{} a {}", sender == null ? "?" : sender.getGameProfile().getName(),
                packet.recipe(), packet.count(), packet.bench());
        if (sender == null) {
            return;
        }
        BenchMenu menu = openMenu(sender);
        if (menu == null || !menu.pos().equals(packet.bench())) {
            LOGGER.debug("Commande de {} ignoree : menu ouvert {}, etabli demande {}", sender.getGameProfile().getName(),
                    sender.containerMenu.getClass().getSimpleName(), packet.bench());
            return;
        }
        OrderResult result = BenchOrders.order(sender, packet.recipe(), packet.count(), packet.bench());
        LOGGER.debug("Commande de {} : {} x{} -> {}", sender.getGameProfile().getName(), packet.recipe(), packet.count(),
                result);
        if (result != OrderResult.OK) {
            // Le refus nomme le métier de l'établi quand il le faut.
            sender.sendSystemMessage(Component.translatable(
                    result.refusalKey(BenchOrders.kindAt(sender, packet.bench()))));
        }
    }

    private static void onCancel(CancelPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        BenchMenu menu = sender == null ? null : openMenu(sender);
        if (menu == null) {
            return;
        }
        // Depuis l'établi d'un métier, on n'annule que dans la file de ce métier.
        BenchOrders.cancel(sender, menu.kind(), packet.entry());
    }

    private static void onOpenStock(OpenStockPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        BenchMenu menu = openMenu(sender);
        if (menu == null || !menu.pos().equals(packet.bench())) {
            return;
        }
        BenchStockMenu.open(sender, menu.pos(), menu.kind());
    }

    /** Retour du stock à l'établi : seulement depuis un stock ouvert, valide, ouvert depuis cet établi. */
    private static void onOpenBench(OpenBenchPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null || !(sender.containerMenu instanceof BenchStockMenu menu) || !menu.stillValid(sender)
                || !menu.pos().equals(packet.bench())) {
            return;
        }
        // Le menu du stock reste valide : le bloc de son métier est bien là.
        ((JobBenchBlock) BenchRegistry.block(menu.kind())).open(sender, menu.pos());
    }

    // --- Serveur vers client : réception, côté client seulement ------------------------------

    private static void onRecipeList(RecipeListPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BenchClientState.acceptFragment(packet));
    }

    private static void onQueue(QueuePacket packet, Supplier<NetworkEvent.Context> context) {
        LOGGER.debug("File recue : {} entree(s)", packet.rows().size());
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BenchClientState.acceptQueue(packet));
    }
}
