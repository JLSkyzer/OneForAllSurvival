package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallActionPacket;
import dev.oneforallsurvival.economy.stall.StallOwnerMenu;
import dev.oneforallsurvival.economy.town.TownBoardBlock;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimCardItem;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'essai de bout en bout de la mairie (lot maire M1, tâche 6 ; développement seulement, jamais
 * empaqueté). Commandes {@code e2emairie} réservées à la console (niveau 4). Les joueurs simulés ({@code Maire}, le
 * maire ; {@code Absent} et {@code Tard}, qui n'entrent qu'après une annonce) sont des {@link JoueurDeTest} : ils
 * passent par les mêmes événements de connexion qu'un vrai joueur, et leurs gestes par les mêmes chemins (commandes en
 * leur nom, clics de menu, paquets du trésor). Chaque réponse se termine par {@code FIN_E2E}.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eMairieServeur {

    static final String ANNONCE = "message.oneforallsurvival.townhall.announcement";
    private static final String FIN = " FIN_E2E";
    private static final String MAIRE = "Maire";
    private static final String MESSAGE = "message.oneforallsurvival.";

    private static final Map<String, JoueurDeTest> PRESENTS = new HashMap<>();
    private static final Map<String, List<ItemStack>> INVENTAIRES = new HashMap<>();

    private E2eMairieServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2emairie").requires(s -> s.hasPermission(4))
                .then(Commands.literal("entrer").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(E2eMairieServeur::entrer))))
                .then(Commands.literal("quitter").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::quitter)))
                .then(Commands.literal("commande").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("texte", StringArgumentType.greedyString())
                                .executes(E2eMairieServeur::commande))))
                .then(Commands.literal("tableau").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eMairieServeur::tableau)))
                .then(Commands.literal("tresor").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eMairieServeur::tresor)))
                .then(Commands.literal("etal").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eMairieServeur::etal)))
                .then(Commands.literal("depense").then(Commands.argument("motif", StringArgumentType.greedyString())
                        .executes(E2eMairieServeur::depense)))
                .then(Commands.literal("etat").executes(E2eMairieServeur::etat))
                .then(Commands.literal("salaire").executes(ctx -> dire(ctx, "SALAIRE maire=" + EconomyConfig.mayorSalaryPerHour())))
                .then(Commands.literal("registre").then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(E2eMairieServeur::registre)))
                .then(Commands.literal("echo").executes(E2eMairieServeur::echo))
                .then(Commands.literal("bureau").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::bureau)))
                .then(Commands.literal("frein").executes(ctx -> {
                    Announcements.get(ctx.getSource().getServer()).resetAutoBrakeForTests();
                    return dire(ctx, "FREIN remis");
                }))
                .then(Commands.literal("operateur").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::operateur)))
                .then(Commands.literal("fournisseur").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::fournisseur)))
                .then(Commands.literal("telephone").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::telephone)))
                .then(Commands.literal("reseaux").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("poste", BlockPosArgument.blockPos())
                                .then(Commands.argument("antenne", BlockPosArgument.blockPos())
                                        .then(Commands.argument("fournisseur", StringArgumentType.word())
                                                .then(Commands.argument("operateur", StringArgumentType.word())
                                                        .executes(E2eMairieServeur::reseaux)))))))
                .then(Commands.literal("role").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eMairieServeur::role)))
                .then(Commands.literal("inventaire")
                        .then(Commands.literal("noter").then(Commands.argument("nom", StringArgumentType.word())
                                .executes(E2eMairieServeur::noterInventaire)))
                        .then(Commands.literal("rendre").then(Commands.argument("nom", StringArgumentType.word())
                                .executes(E2eMairieServeur::rendreInventaire)))));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte + FIN), false);
        return 1;
    }

    private static JoueurDeTest present(String nom) {
        JoueurDeTest j = PRESENTS.get(nom);
        return j != null && j.connecte() && j.joueur().server.getPlayerList().getPlayer(j.uuid()) == j.joueur() ? j : null;
    }

    private static String nom(CommandContext<CommandSourceStack> ctx) {
        return StringArgumentType.getString(ctx, "nom");
    }

    /** Les titres des annonces de la mairie reçues dans ces messages, séparés par « ; », espaces remplacés par « _ ». */
    private static String annonces(List<Component> messages) {
        return messages.stream()
                .filter(c -> c.getContents() instanceof TranslatableContents t && ANNONCE.equals(t.getKey()))
                .map(c -> {
                    Object titre = ((TranslatableContents) c.getContents()).getArgs()[0];
                    return (titre instanceof Component k ? k.getString() : String.valueOf(titre)).replace(' ', '_');
                })
                .collect(Collectors.joining(";"));
    }

    /** Les clés des autres messages du mod (sans leur préfixe), séparées par « ; » : les avis gardés pendant l'absence. */
    private static String avis(List<Component> messages) {
        return messages.stream()
                .filter(c -> c.getContents() instanceof TranslatableContents t && t.getKey().startsWith(MESSAGE)
                        && !ANNONCE.equals(t.getKey()))
                .map(c -> ((TranslatableContents) c.getContents()).getKey().substring(MESSAGE.length()))
                .collect(Collectors.joining(";"));
    }

    /** Entrée en jeu d'un joueur simulé : ce qu'il a reçu à la connexion est dit tout de suite. */
    private static int entrer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String nom = nom(ctx);
        if (present(nom) != null) {
            return dire(ctx, "ENTRER refus=deja_connecte");
        }
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        JoueurDeTest j = JoueurDeTest.rejoindre(monde, nom, Vec3.atBottomCenterOf(pos), false, p -> p.setYRot(180F));
        // L'entrée en jeu relit la position du playerdata : le joueur est ramené ici.
        j.joueur().teleportTo(monde, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180F, 0F);
        PRESENTS.put(nom, j);
        return dire(ctx, "ENTRER nom=" + nom + " annonces=[" + annonces(j.composantsALaConnexion()) + "] avis=["
                + avis(j.composantsALaConnexion()) + "]");
    }

    private static int quitter(CommandContext<CommandSourceStack> ctx) {
        JoueurDeTest j = present(nom(ctx));
        PRESENTS.remove(nom(ctx));
        if (j == null) {
            return dire(ctx, "QUITTER absent=true");
        }
        j.quitter();
        return dire(ctx, "QUITTER nom=" + nom(ctx));
    }

    /** La commande tapée par le joueur simulé, avec ses droits. */
    private static int commande(CommandContext<CommandSourceStack> ctx) {
        JoueurDeTest j = present(nom(ctx));
        if (j == null) {
            return dire(ctx, "COMMANDE absent=true");
        }
        ServerPlayer p = j.joueur();
        String texte = StringArgumentType.getString(ctx, "texte");
        int resultat = p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), texte);
        return dire(ctx, "COMMANDE resultat=" + resultat);
    }

    private static int tableau(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ((TownBoardBlock) EconomyRegistry.TOWN_BOARD.get()).placeWhole(ctx.getSource().getLevel(), pos, Direction.SOUTH);
        return dire(ctx, "TABLEAU pose=" + ctx.getSource().getLevel().getBlockState(pos).is(EconomyRegistry.TOWN_BOARD.get()));
    }

    /** Pose par le joueur simulé, avec l'objet en main, sur le sol sous {@code pos}. */
    private static boolean poser(ServerPlayer p, ServerLevel monde, BlockPos pos, ItemStack objet) {
        p.teleportTo(monde, pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180F, 30F);
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getItem(i).isEmpty()) {
                p.getInventory().selected = i;
                p.getInventory().setItem(i, objet);
                BlockPos sol = pos.below();
                p.gameMode.useItemOn(p, monde, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false));
                return true;
            }
        }
        return false;
    }

    /** Le trésor de la ville : s'il n'y en a pas (étape jouée seule), le maire le pose. Dit où il est. */
    private static int tresor(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        TreasuryAccount compte = TreasuryAccount.get(monde.getServer());
        boolean pose = false;
        if (compte.position().isEmpty()) {
            JoueurDeTest j = present(MAIRE);
            if (j == null || !poser(j.joueur(), monde, pos, new ItemStack(EconomyRegistry.TREASURY.get()))) {
                return dire(ctx, "TRESOR refus=maire_absent_ou_barre_pleine");
            }
            pose = true;
        }
        String ou = compte.position().map(g -> g.pos().getX() + "," + g.pos().getY() + "," + g.pos().getZ()).orElse("aucune");
        return dire(ctx, "TRESOR position=" + ou + " pose=" + pose + " total=" + compte.total());
    }

    /** L'étal du maire : posé avec l'objet, 4 pains pour 100 cuivres, 12 pains au stock (trois ventes). */
    private static int etal(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        JoueurDeTest j = present(MAIRE);
        if (j == null) {
            return dire(ctx, "ETAL refus=maire_absent");
        }
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ServerPlayer p = j.joueur();
        if (!poser(p, monde, pos, new ItemStack(EconomyRegistry.MARKET_STALL_ITEM.get()))) {
            return dire(ctx, "ETAL refus=barre_pleine");
        }
        if (!p.getInventory().add(new ItemStack(Items.BREAD, 12)) || !MarketStallBlock.openManage(p, pos)
                || !(p.containerMenu instanceof StallOwnerMenu menu)) {
            return dire(ctx, "ETAL refus=gestion");
        }
        int pain = -1;
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).is(Items.BREAD)) {
                pain = i;
                break;
            }
        }
        int casePain = StallOwnerMenu.INVENTORY_START + (pain < 9 ? 27 + pain : pain - 9);
        menu.clicked(casePain, 0, ClickType.PICKUP, p);
        var offre = StallActionPacket.apply(p, StallActionPacket.setOffer(pos, 0, 4, 100L));
        menu.clicked(casePain, 0, ClickType.PICKUP, p);
        menu.clicked(casePain, 0, ClickType.QUICK_MOVE, p);
        menu.broadcastChanges();
        p.closeContainer();
        int stock = 0;
        if (monde.getBlockEntity(pos) instanceof MarketStallBlockEntity be) {
            for (int i = 0; i < be.stock().getSlots(); i++) {
                stock += be.stock().getStackInSlot(i).getCount();
            }
        }
        return dire(ctx, "ETAL offre=" + offre + " stock=" + stock);
    }

    /**
     * Point 5 : la console met 1000 cuivres au trésor et le maire les retire par le vrai paquet du trésor, dans la même
     * commande : aucun tick entre les deux, la paie en retard (dettes de l'étape du trésor) ne peut pas les prendre.
     */
    private static int depense(CommandContext<CommandSourceStack> ctx) {
        JoueurDeTest j = present(MAIRE);
        if (j == null) {
            return dire(ctx, "DEPENSE refus=maire_absent");
        }
        MinecraftServer serveur = ctx.getSource().getServer();
        TreasuryAccount compte = TreasuryAccount.get(serveur);
        var ou = compte.position().orElse(null);
        if (ou == null) {
            return dire(ctx, "DEPENSE refus=pas_de_tresor");
        }
        ServerLevel monde = serveur.getLevel(ou.dimension());
        BlockPos pos = ou.pos();
        ServerPlayer p = j.joueur();
        p.teleportTo(monde, pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180F, 20F);
        long avant = compte.total();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack(), "eco treasury give 1000 Fonds de la ville");
        long credite = compte.total() - avant;
        boolean ouvert = TreasuryBlock.open(p, pos);
        j.envoyer(new TreasuryActionPacket(pos, CoinRequest.withdraw(Coin.EMERALD, 1),
                StringArgumentType.getString(ctx, "motif")));
        p.closeContainer();
        return dire(ctx, "DEPENSE ouvert=" + ouvert + " avant=" + avant + " credite=" + credite + " apres=" + compte.total());
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        TreasuryAccount t = TreasuryAccount.get(serveur);
        TownTaxes taxes = TownTaxes.get(serveur);
        String annonces = Announcements.get(serveur).recent(20).stream()
                .map(a -> a.title().replace(' ', '_')).collect(Collectors.joining(";"));
        return dire(ctx, "ETAT tresor=" + t.total() + " taxe=" + taxes.salesPercent() + " demain="
                + taxes.nextSalesPercent().orElse(taxes.salesPercent()) + " lignes=" + TownRecord.get(serveur).lastSeq()
                + " annonces=[" + annonces + "]");
    }

    /** L'impôt, le trésor et tout l'argent d'un joueur, présent ou non (lot M2). */
    private static int bureau(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        TownTaxes taxes = TownTaxes.get(serveur);
        ServerPlayer p = serveur.getPlayerList().getPlayerByName(nom(ctx));
        UUID uuid = p != null ? p.getUUID() : E2eTresorServeur.uuidDe(nom(ctx));
        long porte = p == null ? 0L : CoinMath.valueOf(PlayerCoins.held(p));
        long coffre = SafeAccounts.get(serveur).total(uuid);
        long attente = CoinMath.valueOf(HeldGoods.get(serveur).pendingFor(uuid).coins());
        var amende = TownFines.get(serveur).motifs().get(0);
        return dire(ctx, "BUREAU present=" + (p != null) + " porte=" + porte + " coffre=" + coffre + " attente=" + attente
                + " tresor=" + TreasuryAccount.get(serveur).total() + " impot=" + taxes.wealthPercent() + " impotDemain="
                + taxes.nextWealthPercent().orElse(taxes.wealthPercent()) + " taxe=" + taxes.salesPercent()
                + " demain=" + taxes.nextSalesPercent().orElse(taxes.salesPercent()) + " amende=" + amende.amount() + " amendeDemain="
                + amende.next().orElse(amende.amount()));
    }

    /** Un opérateur : s'il existe, son fondateur et ses forfaits (lot M2). */
    private static int operateur(CommandContext<CommandSourceStack> ctx) {
        var o = PhoneOperators.get(ctx.getSource().getServer()).byName(nom(ctx)).orElse(null);
        return dire(ctx, o == null ? "OPERATEUR existe=false" : "OPERATEUR existe=true fondateur=" + o.founderName()
                + " tarif=" + o.tariff() + " tarifDemain=" + (o.nextTariff() != null ? o.nextTariff() : o.tariff()));
    }

    /**
     * Un fournisseur (banc {@code duo-reseaux}) : fondateur, tarifs, plafond de demain, caisse et chaque client
     * ({@code abonné:état:coupé}).
     */
    private static int fournisseur(CommandContext<CommandSourceStack> ctx) {
        PowerSuppliers registre = PowerSuppliers.get(ctx.getSource().getServer());
        PowerSupplier f = registre.byName(nom(ctx)).orElse(null);
        long plafondDemain = registre.nextPriceCap().orElse(registre.priceCap());
        if (f == null) {
            return dire(ctx, "FOURNISSEUR existe=false plafondDemain=" + plafondDemain);
        }
        String clients = registre.clients(f.id()).stream()
                .map(c -> c.subscriber() + ":" + c.state() + ":" + c.cut()).collect(Collectors.joining(";"));
        return dire(ctx, "FOURNISSEUR existe=true fondateur=" + f.founderName() + " prix=" + f.price() + " prixDemain="
                + (f.nextPrice() != null ? f.nextPrice() : f.price()) + " abonnement=" + f.subscription()
                + " plafondDemain=" + plafondDemain + " caisse=" + f.tillValue() + " clients=[" + clients + "]");
    }

    /** Une page du registre public (la plus récente d'abord), telle que {@code /townhall log} l'écrit. */
    private static int registre(CommandContext<CommandSourceStack> ctx) {
        TownRecord r = TownRecord.get(ctx.getSource().getServer());
        String lignes = r.page(IntegerArgumentType.getInteger(ctx, "page") - 1).stream().map(RecordText::line)
                .collect(Collectors.joining(" || "));
        return dire(ctx, "REGISTRE pages=" + r.pageCount() + " | " + lignes);
    }

    /**
     * Un téléphone et une carte de Mairie que le joueur détient déjà (aucune carte émise : un abonnement de plus fausserait
     * les comptes relus à la relance) dans deux cases vides de sa barre. Dit la case du téléphone.
     */
    private static int telephone(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerPlayer p = serveur.getPlayerList().getPlayerByName(nom(ctx));
        PhoneOperators operateurs = PhoneOperators.get(serveur);
        var mairie = operateurs.byName("Mairie").orElse(null);
        if (p == null || mairie == null) {
            return dire(ctx, "TELEPHONE refus=joueur_ou_operateur_absent");
        }
        SimCard carte = operateurs.cardsOf(mairie.id()).stream()
                .filter(c -> p.getUUID().equals(c.holder()) && c.state() == SimCard.State.ACTIVE)
                .reduce((a, b) -> b).orElse(null);
        if (carte == null) {
            return dire(ctx, "TELEPHONE refus=aucune_carte_active");
        }
        int telephone = -1;
        for (int i = 0; i < 9 && telephone < 0; i++) {
            if (p.getInventory().getItem(i).isEmpty()) {
                telephone = i;
                ItemStack neuf = new ItemStack(PhoneRegistry.PHONE.get());
                // Un téléphone neuf est vide : sans charge, il ne s'ouvre pas.
                PhoneItem.store(neuf, 10_000);
                p.getInventory().setItem(i, neuf);
            }
        }
        boolean mise = p.getInventory().add(SimCardItem.create(carte, mairie.name()));
        p.containerMenu.broadcastChanges();
        return dire(ctx, "TELEPHONE case=" + telephone + " carte=" + mise);
    }

    /** Les publications officielles d'Écho, de la plus ancienne à la plus récente. */
    private static int echo(CommandContext<CommandSourceStack> ctx) {
        String textes = EchoBook.get(ctx.getSource().getServer()).all().stream().filter(EchoPost::official)
                .map(EchoPost::text).collect(Collectors.joining(" || "));
        return dire(ctx, "ECHO | " + textes);
    }

    /**
     * Les deux réseaux d'un joueur simulé présent (lot maire M3) : poste et antenne posés par lui, fondés par les mêmes
     * méthodes que ses panneaux (le métier d'ingénieur est donné par l'appelant), et son prix de demain mis au plafond,
     * pour qu'une baisse du plafond le touche. Rien n'est inscrit au registre : il est chez lui.
     */
    private static int reseaux(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        JoueurDeTest j = present(nom(ctx));
        if (j == null) {
            return dire(ctx, "RESEAUX refus=absent");
        }
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos poste = BlockPosArgument.getLoadedBlockPos(ctx, "poste");
        BlockPos antenne = BlockPosArgument.getLoadedBlockPos(ctx, "antenne");
        String fournisseur = StringArgumentType.getString(ctx, "fournisseur");
        String operateur = StringArgumentType.getString(ctx, "operateur");
        ServerPlayer p = j.joueur();
        if (!poser(p, monde, poste, new ItemStack(GridRegistry.POWER_STATION.get()))
                || !poser(p, monde, antenne, new ItemStack(PhoneRegistry.ANTENNA.get()))) {
            return dire(ctx, "RESEAUX refus=barre_pleine");
        }
        p.teleportTo(monde, poste.getX() + 0.5, poste.getY(), poste.getZ() + 2.5, 180F, 30F);
        var f = PowerStationBlock.found(p, poste, fournisseur);
        p.teleportTo(monde, antenne.getX() + 0.5, antenne.getY(), antenne.getZ() + 2.5, 180F, 30F);
        var o = AntennaBlock.found(p, antenne, operateur);
        PowerSuppliers registre = PowerSuppliers.get(monde.getServer());
        PowerSupplier cree = registre.byName(fournisseur).orElse(null);
        long prix = registre.nextPriceCap().orElse(registre.priceCap());
        boolean fixe = cree != null && registre.setNextPrice(cree.id(), prix);
        return dire(ctx, "RESEAUX fournisseur=" + f.map(r -> r.founded()).orElse(false) + " operateur="
                + o.map(r -> r.founded()).orElse(false) + " prix=" + prix + " prixFixe=" + fixe);
    }

    /** Le métier d'un joueur, connecté ou non. */
    private static int role(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerPlayer p = serveur.getPlayerList().getPlayerByName(nom(ctx));
        UUID uuid = p != null ? p.getUUID() : E2eTresorServeur.uuidDe(nom(ctx));
        return dire(ctx, "ROLE id=" + RoleSavedData.get(serveur).book().roleOf(uuid).id());
    }

    /** L'inventaire entier du joueur, case par case, gardé pour le lui rendre tel quel. */
    private static int noterInventaire(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayerByName(nom(ctx));
        if (p == null) {
            return dire(ctx, "INVENTAIRE refus=absent");
        }
        List<ItemStack> copie = new ArrayList<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            copie.add(p.getInventory().getItem(i).copy());
        }
        INVENTAIRES.put(nom(ctx), copie);
        return dire(ctx, "INVENTAIRE cases=" + copie.size() + " pleines=" + copie.stream().filter(s -> !s.isEmpty()).count());
    }

    /** Rend l'inventaire gardé, puis dit combien de cases diffèrent encore de la copie (0 attendu). */
    private static int rendreInventaire(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayerByName(nom(ctx));
        List<ItemStack> copie = INVENTAIRES.remove(nom(ctx));
        if (p == null || copie == null) {
            return dire(ctx, "INVENTAIRE refus=rien_a_rendre");
        }
        for (int i = 0; i < copie.size(); i++) {
            p.getInventory().setItem(i, copie.get(i).copy());
        }
        p.containerMenu.broadcastChanges();
        int ecarts = 0;
        for (int i = 0; i < copie.size(); i++) {
            if (!ItemStack.matches(p.getInventory().getItem(i), copie.get(i))) {
                ecarts++;
            }
        }
        return dire(ctx, "INVENTAIRE cases=" + copie.size() + " ecarts=" + ecarts);
    }
}
