package dev.oneforallsurvival;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchConfig;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.BenchOverrides;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.WorkshopTicker;
import dev.oneforallsurvival.coast.CoastCommands;
import dev.oneforallsurvival.debug.IslandDebugRequest;
import dev.oneforallsurvival.economy.CommerceDelivery;
import dev.oneforallsurvival.economy.trade.TradeCommands;
import dev.oneforallsurvival.economy.trade.TradeService;
import dev.oneforallsurvival.economy.EconomyCommands;
import dev.oneforallsurvival.economy.town.TreasuryCommands;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.MoneyGuard;
import dev.oneforallsurvival.economy.SafeBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.StartingMoney;
import dev.oneforallsurvival.explore.ExploreCommands;
import dev.oneforallsurvival.explore.ExploreConfig;
import dev.oneforallsurvival.explore.ExploreRegistry;
import dev.oneforallsurvival.fence.FenceConfig;
import dev.oneforallsurvival.fence.FenceRegistry;
import dev.oneforallsurvival.food.FoodConfig;
import dev.oneforallsurvival.food.FoodEvents;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.grid.GridConfig;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.LightningEvents;
import dev.oneforallsurvival.light.LightConfig;
import dev.oneforallsurvival.light.LightRegistry;
import dev.oneforallsurvival.machine.MachineConfig;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.role.RoleCommands;
import dev.oneforallsurvival.role.RoleEvents;
import dev.oneforallsurvival.salvage.SalvageRegistry;
import dev.oneforallsurvival.town.TownConfig;
import dev.oneforallsurvival.town.TownRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(OneForAllSurvival.MODID)
public final class OneForAllSurvival {
    public static final String MODID = "oneforallsurvival";

    private static final Logger LOGGER = LogUtils.getLogger();

    public OneForAllSurvival(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(FoodRegistry::onCommonSetup);
        BenchRegistry.register(modEventBus);
        RepairRegistry.register(modEventBus);
        SalvageRegistry.register(modEventBus);
        FoodRegistry.register(modEventBus);
        GridRegistry.register(modEventBus);
        FenceRegistry.register(modEventBus);
        TownRegistry.register(modEventBus);
        LightRegistry.register(modEventBus);
        ExploreRegistry.register(modEventBus);
        EconomyRegistry.register(modEventBus);
        dev.oneforallsurvival.casino.CasinoRegistry.register(modEventBus);
        dev.oneforallsurvival.companion.CompanionRegistry.register(modEventBus);
        dev.oneforallsurvival.phone.PhoneRegistry.register(modEventBus);
        dev.oneforallsurvival.identity.IdentityRegistry.register(modEventBus);
        // Lot M1 : objets de soin en données, soins médicaux réservés au médecin.
        dev.oneforallsurvival.medical.MedicalRegistry.register(modEventBus);
        // Lot P1 : réserve par rôle, journal et casier de la police, matériel.
        dev.oneforallsurvival.police.PoliceRegistry.register(modEventBus);
        // Lot M5 : le coffret électrique médical et l'hôpital qui dépend du courant.
        dev.oneforallsurvival.hospital.HospitalRegistry.register(modEventBus);
        // Lot A de l'agriculteur : faucille, faux, grenier communal.
        dev.oneforallsurvival.farm.FarmRegistry.register(modEventBus);
        // Lot D de l'agriculteur : le contrôleur de serre.
        dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry.register(modEventBus);
        // Lot C de l'agriculteur : tonneau de fermentation, presse à fromage, meule.
        dev.oneforallsurvival.farm.cellar.CellarRegistry.register(modEventBus);
        // Tout ce qui se fume : la particule commune, puis la chicha (features 124 à 128 et 139).
        dev.oneforallsurvival.smoking.SmokingRegistry.register(modEventBus);
        // Lots S1 à S4 : tabac, alcool et drogues.
        dev.oneforallsurvival.substance.SubstanceRegistry.register(modEventBus);
        dev.oneforallsurvival.smoking.hookah.HookahRegistry.register(modEventBus);
        // Documents de lore : document posé, onglet du staff (le post-it et l'ordinateur suivent).
        dev.oneforallsurvival.lore.LoreRegistry.register(modEventBus);
        // La mine : portail, dimension à reset quotidien.
        dev.oneforallsurvival.mine.MineRegistry.register(modEventBus);
        BenchNetwork.register();
        MinecraftForge.EVENT_BUS.register(new RoleEvents());
        MinecraftForge.EVENT_BUS.register(new RoleCommands());
        MinecraftForge.EVENT_BUS.register(new CoastCommands());
        MinecraftForge.EVENT_BUS.register(new ExploreCommands());
        MinecraftForge.EVENT_BUS.register(new EconomyCommands());
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.phone.PhoneCommands());
        MinecraftForge.EVENT_BUS.register(new TreasuryCommands());
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.townhall.TownHallCommands());
        MinecraftForge.EVENT_BUS.register(new MoneyGuard());
        MinecraftForge.EVENT_BUS.register(new TradeService.Events());
        MinecraftForge.EVENT_BUS.register(new TradeCommands());
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.economy.invoice.InvoiceCommands());
        MinecraftForge.EVENT_BUS.register(new WorkshopTicker());
        MinecraftForge.EVENT_BUS.register(new FoodEvents());
        MinecraftForge.EVENT_BUS.register(new LightningEvents());
        context.registerConfig(ModConfig.Type.COMMON, BenchConfig.SPEC);
        context.registerConfig(ModConfig.Type.COMMON, MachineConfig.SPEC, "oneforallsurvival-machines.toml");
        // SERVER : Forge synchronise ce fichier vers les clients, pour que l'infobulle suive le serveur.
        context.registerConfig(ModConfig.Type.SERVER, FoodConfig.SPEC, "oneforallsurvival-food.toml");
        context.registerConfig(ModConfig.Type.SERVER, GridConfig.SPEC, "oneforallsurvival-grid.toml");
        context.registerConfig(ModConfig.Type.SERVER, FenceConfig.SPEC, "oneforallsurvival-fence.toml");
        context.registerConfig(ModConfig.Type.SERVER, TownConfig.SPEC, "oneforallsurvival-town.toml");
        context.registerConfig(ModConfig.Type.SERVER, LightConfig.SPEC, "oneforallsurvival-light.toml");
        context.registerConfig(ModConfig.Type.SERVER, ExploreConfig.SPEC, "oneforallsurvival-explore.toml");
        context.registerConfig(ModConfig.Type.SERVER, EconomyConfig.SPEC, "oneforallsurvival-economy.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.casino.CasinoConfig.SPEC, "oneforallsurvival-casino.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.phone.PhoneConfig.SPEC, "oneforallsurvival-phone.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.nickname.NicknameConfig.SPEC, "oneforallsurvival-nickname.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.medical.MedicalConfig.SPEC, "oneforallsurvival-medical.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.police.PoliceConfig.SPEC, "oneforallsurvival-police.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.police.alert.AlertConfig.SPEC, "oneforallsurvival-police-alerts.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.hospital.HospitalConfig.SPEC, "oneforallsurvival-hospital.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.farm.FarmConfig.SPEC, "oneforallsurvival-farm.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.farm.greenhouse.GreenhouseConfig.SPEC, "oneforallsurvival-greenhouse.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.farm.cellar.CellarConfig.SPEC, "oneforallsurvival-cellar.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.substance.SubstanceConfig.SPEC, "oneforallsurvival-substances.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.mobs.MobsConfig.SPEC, "oneforallsurvival-mobs.toml");
        context.registerConfig(ModConfig.Type.SERVER, dev.oneforallsurvival.mine.MineConfig.SPEC, "oneforallsurvival-mine.toml");
        modEventBus.addListener(ExploreConfig::onConfigLoad);
        modEventBus.addListener(EconomyConfig::onConfigEvent);
        MinecraftForge.EVENT_BUS.addListener(StartingMoney::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(CommerceDelivery::onLoggedIn);
        // Après la livraison des attentes : l'avis d'un paiement reçu peut dire « en attente ».
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.invoice.InvoiceService::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.invoice.InvoiceService::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(CommerceDelivery::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(CommerceDelivery::onServerTick);
        // Temps passé dans un rôle payé : départ à la connexion, crédit à la déconnexion ; l'échantillon de chaque
        // seconde et la paie de minuit passent par le tick de PayrollService (échantillon, clôture, dettes).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.PayrollService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.PayrollService::onServerStarted);
        // Prélèvement de minuit (E6) : inscrit juste après la paie (même priorité, donc appelé après elle) ; il lit la
        // pause posée par la vérification d'horloge de la paie au même tic, et rattrape au démarrage après elle.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.debit.DailyDebit::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.debit.DailyDebit::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.debit.DirectDebit::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerCommands::onServerStopped);
        // Après la livraison des attentes (CommerceDelivery::onLoggedIn, plus haut) : salaires versés pendant
        // l'absence, dettes dues au joueur.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.PayrollService::onLoggedIn);
        // Prélèvements refusés non lus, et prélevés pendant l'absence.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.debit.DirectDebit::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.RoleTimeTracker::onLoggedInEvent);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.RoleTimeTracker::onLoggedOutEvent);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.payroll.RoleTimeTracker::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(SafeBlock::onBreak);
        // Lot casino C1 : coffre du casino (casse), alerte de trésorerie (rappels, avis des absents), sélection.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.CasinoVaultBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.fairness.FairnessControl::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.fairness.FairnessControl::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.CasinoAlerts::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.CasinoAlerts::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.CasinoSelection::onLoggedOut);
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.casino.CasinoCommands());
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.companion.CompanionCommand());
        // Lot casino C7 : l'alerte de trésorerie sur Discord (fichier du serveur, envoi hors du fil du serveur).
        dev.oneforallsurvival.casino.discord.DiscordAlerts.register();
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.discord.DiscordAlerts::onServerStarting);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.discord.DiscordAlerts::onServerStopped);
        // Lot casino C2 : la roulette (tirage et paiement au tic du serveur, gains gardés pour un absent, casse réservée à l'équipe).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.roulette.RouletteTables::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.roulette.RouletteTables::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.roulette.RouletteTables::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.roulette.RouletteTableBlock::onBreak);
        // Lot casino C4 : le blackjack (cartes, tours et paiement au tic du serveur, gains gardés pour un absent, casse réservée à l'équipe).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.blackjack.BlackjackTables::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.blackjack.BlackjackTables::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.blackjack.BlackjackTables::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock::onBreak);
        // Lot casino C6 : la machine à sous (paiement à la fin du tour, jackpot gardé, gains gardés pour un absent, casse réservée à l'équipe).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.slots.SlotMachines::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.slots.SlotMachines::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.slots.SlotMachines::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.slots.SlotMachineBlock::onBreak);
        // Lot casino C5 : le duel de dés (offre, lancers, commission et paiement au tic du serveur, gains gardés pour un absent).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.dice.DiceTables::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.dice.DiceTables::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.dice.DiceTables::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.casino.dice.DiceTableBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.farm.granary.GranaryBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.farm.granary.GranaryCompression::onReload);
        MinecraftForge.EVENT_BUS.addListener(MarketStallBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.town.TreasuryBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.town.TownBoardBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerStationBlock::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.AntennaBlock::onBreak);
        // Lot E6, tâche 3 : compteurs et disjoncteurs jumelés à un fournisseur, accord des clients.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerPairing::onBreak);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerPairing::onLoggedIn);
        // Lot maire M3 : le bris d'un bloc de réseau par la mairie, au registre ; en dernier, un bris annulé n'arrive pas.
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.townhall.FieldDecisions::onBreak);
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.grid.supplier.PowerCommands());
        // Lot E6, tâche 4 : la facture quotidienne d'électricité, créancier et émetteur du prélèvement de minuit ; les
        // impayés des clients rappelés au fondateur à sa connexion.
        dev.oneforallsurvival.grid.supplier.PowerBilling.install(dev.oneforallsurvival.grid.supplier.PowerBilling.SERVER);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerBilling::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.grid.supplier.PowerActionPacket::onLoggedOut);
        // Téléphone : sessions ouvertes (tic serveur) et départ du joueur (session et frein oubliés).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.PhoneService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.PhoneService::onLoggedOut);
        // Lot T2, tâche 9 : le panneau de l'opérateur (renvoi périodique, fermeture et frein au départ), la clôture de
        // minuit du téléphone (tarifs du lendemain, consommation des antennes ; aucune facture avant le lot T6) et les
        // avis du téléphone gardés pour les absents, donnés à la connexion.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorPanels::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorPanels::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorActions::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorDay::onLoggedIn);
        // Lot T6 : l'abonnement, créancier du genre « phone » ; ses factures sont émises par la clôture du téléphone.
        dev.oneforallsurvival.phone.net.PhoneBilling.install(dev.oneforallsurvival.phone.net.PhoneBilling.SERVER);
        dev.oneforallsurvival.phone.net.OperatorDay.install(dev.oneforallsurvival.phone.net.OperatorDay.SERVER);
        // Lot P2 : les contraventions, factures publiques au profit du trésor (sans émetteur quotidien).
        dev.oneforallsurvival.economy.debit.DebitPayees.register(dev.oneforallsurvival.police.FinePayee.KIND,
                dev.oneforallsurvival.police.FinePayee.INSTANCE);
        // Après l'électricité et le téléphone : la taxe sur les ventes du lendemain (mairie).
        dev.oneforallsurvival.townhall.TownDay.install();
        // Les jours d'impôt manqués se règlent avant toute livraison à la connexion (sinon l'attente serait imposée deux fois).
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST,
                dev.oneforallsurvival.townhall.TownLevy::onPlayerLoggedIn);
        // Les versements du bureau reçus par un absent : dits à sa connexion.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.townhall.desk.TownPaymentNotices::onLoggedIn);
        // Annonces de la mairie : composées d'après les décisions du registre ; à la connexion après les autres avis.
        dev.oneforallsurvival.townhall.TownHall
                .setAutoAnnouncer(dev.oneforallsurvival.townhall.AnnouncementDelivery::afterDecision);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW,
                dev.oneforallsurvival.townhall.AnnouncementDelivery::onLoggedIn);
        // Après les avis gardés (OperatorDay::onLoggedIn) : les impayés des abonnés rappelés au fondateur.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.PhoneBilling::onLoggedIn);
        // Lot T4, tâche 1 et 2 : les photos du téléphone (résultats des entrées-sorties publiés au tic suivant, balayage au
        // démarrage et à chaque minuit, écritures finies avant la sauvegarde) et l'avis de retrait donné à la connexion.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoStore::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoStore::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoStore::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoRemovals::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoActions::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoActions::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoActions::onChangedDimension);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.photo.PhotoActions::onServerStopping);
        // Lot T2, tâche 11 : /operator, les gestes du maire et de l'équipe sur les opérateurs (confirmations oubliées à
        // l'arrêt du serveur).
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.phone.net.OperatorCommands());
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorCommands::onServerStopped);
        // Revue finale du lot T2 (m3) : les panneaux de l'opérateur ouverts sont oubliés à l'arrêt du serveur.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.OperatorPanels::onServerStopped);
        // Retours d'essai du 27/11 : les jetons de carte SIM vus chez un joueur créatif, oubliés à son départ et à l'arrêt.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.CreativeSims::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.net.CreativeSims::onServerStopped);
        // Lot T3, tâche 3 : les appels (relevé toutes les 20 tics, départ, mort avant les lâchers, dimension, arrêt du
        // serveur, où tout appel finit et sa poignée de trafic se ferme). Un seul point d'inscription, rejoué par les
        // essais sur un bus à part (revue de la tâche 3, I3).
        dev.oneforallsurvival.phone.call.CallService.register(MinecraftForge.EVENT_BUS);
        // Lot T3, tâche 9 : les messages (oubli des freins d'envoi et de saisie, arrêt du serveur).
        dev.oneforallsurvival.phone.message.MessageService.register(MinecraftForge.EVENT_BUS);
        // Lot T3, tâche 10 : la liste des conversations poussée à la livraison, « X écrit… », barre d'action.
        dev.oneforallsurvival.phone.message.MessageUpdates.install();
        // Messages vocaux : envoi par morceaux, écoute sous contrôle de droit, balayage des fichiers sans message.
        dev.oneforallsurvival.phone.vocal.VoiceNotes.register(MinecraftForge.EVENT_BUS);
        dev.oneforallsurvival.phone.photo.PhotoActions.install();
        // Lot T5, tâche 4 : Ombre (balayage des messages de 24 heures, au démarrage puis chaque minute).
        dev.oneforallsurvival.phone.shadow.ShadowService.install();
        // Lot T3, tâche 4a : l'état d'appel poussé aux porteurs, la sonnerie et la batterie pendant l'appel.
        dev.oneforallsurvival.phone.call.CallUpdates.install();
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.call.CallUpdates::onServerTick);
        // Retours d'essai du 27/11 : « Partager mon numéro » (expiration des demandes, départ, arrêt) et la commande des
        // liens du chat, ouverte à tous mais qui ne sert qu'au destinataire.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.call.ShareService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.call.ShareService::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.phone.call.ShareService::onServerStopped);
        MinecraftForge.EVENT_BUS.register(new dev.oneforallsurvival.phone.call.ShareCommands());
        // Lot T3, tâches 5 et 6 : la voix des appels (routes publiées par le tic au greffon de Simple Voice Chat).
        dev.oneforallsurvival.phone.voice.VoiceService.register(MinecraftForge.EVENT_BUS);
        // Le tableau de la mairie : les comptes publics partent à la connexion puis quand ils changent (1 fois par seconde).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.town.TownFinances::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.town.TownFinances::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.town.TownFinances::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(BenchCatalog::onAddReloadListener);
        // Le butin des mobs : table de données, rechargée avec /reload.
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.loot.MobCoinTables::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.loot.MobCoinTables::onTagsUpdated);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestTemplates::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestTemplates::onTagsUpdated);
        // Quêtes du joueur : séries renouvelées à la connexion et par un tic de contrôle (toutes les 20 ticks).
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestService::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestService::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestService::onLoggedOut);
        // Progression des quêtes par les gestes : les derniers à parler, jamais sur un geste annulé (le combat
        // excepté : un mod qui annule les objets lâchés n'annule pas la mort). Marque « posé » dans chaque chunk.
        modEventBus.addListener(dev.oneforallsurvival.economy.quest.PlacedBlocks::onRegisterCapabilities);
        MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.world.level.chunk.LevelChunk.class,
                dev.oneforallsurvival.economy.quest.PlacedBlocks::onAttachChunk);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onBreak);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onPlace);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onFluidPlace);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onPiston);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, true,
                dev.oneforallsurvival.economy.quest.QuestProgress::onLivingDrops);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onFished);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.quest.QuestProgress::onBabySpawn);
        MinecraftForge.EVENT_BUS.addListener(dev.oneforallsurvival.economy.quest.QuestProgress::onServerStopped);
        // Mobs interdits (phantom, Vampire Biter...) : entrée dans le monde annulée, chunks déjà sauvegardés compris.
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST,
                dev.oneforallsurvival.mobs.MobsEvents::onEntityJoin);
        // Origine des mobs : la dernière à parler, et même sur un événement annulé (le générateur fait quand même
        // apparaître son mob, avec son NBT, qu'il faut effacer).
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, true,
                dev.oneforallsurvival.economy.loot.MobOrigin::onFinalizeSpawn);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.loot.MobOrigin::onConversion);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.loot.MobOrigin::onBabySpawn);
        // Raid d'un pillard recruté : noté au coup, avant que la mort ne le retire de son raid.
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.loot.MobOrigin::onLivingDamage);
        // Butin des mobs : le dernier à parler, jamais sur des objets déjà annulés (rien n'est alors lâché ni compté).
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                dev.oneforallsurvival.economy.loot.MobLoot::onLivingDrops);
        MinecraftForge.EVENT_BUS.addListener(BenchOverrides::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(BenchCatalog::onTagsUpdated);
        MinecraftForge.EVENT_BUS.addListener(BenchNetwork::onDatapackSync);
        MinecraftForge.EVENT_BUS.addListener(BenchNetwork::onLogout);
        MinecraftForge.EVENT_BUS.addListener(IslandDebugRequest::onLogout);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("One For All Survival loaded");
        // Tickets de chunk des antennes (lot T2) : revus au chargement de chaque monde, avant d'être remis ; Forge
        // demande que le rappel s'inscrive ici, sur le fil principal.
        event.enqueueWork(() -> net.minecraftforge.common.world.ForgeChunkManager.setForcedChunkLoadingCallback(MODID,
                dev.oneforallsurvival.phone.net.AntennaChunks::validate));
    }
}
