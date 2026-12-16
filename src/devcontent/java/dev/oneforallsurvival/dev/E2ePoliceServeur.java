package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.economy.payroll.SalaryRates;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.police.BatonItem;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EscortService;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.FinePayee;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.evidence.BloodStains;
import dev.oneforallsurvival.police.evidence.UvLampItem;
import dev.oneforallsurvival.police.cell.Detention;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.StunEffect;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les relevés de la police pour les essais réels (lot P1, tâche 11 : banc à deux clients et bout en bout), par la console
 * du serveur ({@code /e2epolice}) : l'état de contrainte, l'inventaire case par case, le casier, le journal, les sacs de
 * preuves, les objets au sol, un bloc. Deux commandes agissent sur les tirages d'essai : {@code lutte} (se débattre) et
 * {@code matraque} (étourdir). Réponses en {@code clé=valeur}, sans espace dans les valeurs.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2ePoliceServeur {

    /** Les poches mises de côté le temps de l'étape, par joueur : le passage complet arrive la barre pleine. */
    private static final Map<UUID, List<ItemStack>> POCHES = new HashMap<>();

    /** Le taux de la police mis à zéro le temps de l'étape : {@code -1} quand rien n'est mis de côté. */
    private static long tauxPolice = -1;

    private E2ePoliceServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2epolice").requires(s -> s.hasPermission(4))
                .then(parNom("etat", E2ePoliceServeur::etat))
                .then(parNom("inv", E2ePoliceServeur::inventaire))
                .then(parNom("casier", E2ePoliceServeur::casier))
                .then(parNom("journal", E2ePoliceServeur::journal))
                .then(parNom("sacs", E2ePoliceServeur::sacs))
                .then(parNom("sol", E2ePoliceServeur::sol))
                .then(parNom("resync", E2ePoliceServeur::resync))
                .then(parNom("poches", E2ePoliceServeur::poches))
                .then(parNom("rendre", E2ePoliceServeur::rendre))
                // Les relevés du lot P2 : la peine, les amendes et les pièces portées.
                .then(parNom("detention", E2ePoliceServeur::detention))
                .then(parNom("amende", E2ePoliceServeur::amende))
                .then(parNom("pieces", E2ePoliceServeur::pieces))
                // Les relevés du lot P4 : taches de sang, écouvillons, échantillons, constats ; une tache posée à la main.
                .then(parNom("preuves", E2ePoliceServeur::preuves))
                .then(parNom("constat", E2ePoliceServeur::constat))
                .then(Commands.literal("purge-taches").executes(ctx -> {
                    BloodStains.get(ctx.getSource().getServer()).clear();
                    return dire(ctx, "POLICE_PURGE taches=0");
                }))
                .then(Commands.literal("tache").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2ePoliceServeur::tache)))
                // Le temps avancé : il ne reste que ces secondes de peine (le compte, lui, ne saute jamais).
                .then(Commands.literal("peine").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("secondes", DoubleArgumentType.doubleArg(0, 3600))
                                .executes(E2ePoliceServeur::peine))))
                .then(Commands.literal("bloc").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2ePoliceServeur::bloc)))
                .then(Commands.literal("lutte")
                        .then(Commands.argument("tirage", DoubleArgumentType.doubleArg(0, 100)).executes(ctx -> {
                            double v = DoubleArgumentType.getDouble(ctx, "tirage");
                            RestraintService.useRoll(() -> v);
                            return dire(ctx, "POLICE_LUTTE tirage=" + v);
                        })))
                .then(Commands.literal("matraque")
                        .then(Commands.argument("tirage", DoubleArgumentType.doubleArg(0, 99)).executes(ctx -> {
                            int v = (int) DoubleArgumentType.getDouble(ctx, "tirage");
                            BatonItem.useRoll(() -> v);
                            return dire(ctx, "POLICE_MATRAQUE tirage=" + v);
                        })))
                // Dev est policier le temps de l'étape sans compter de temps payé : la relance du passage complet
                // relit les salaires dus, relevés avant cette étape.
                .then(Commands.literal("sans-paie").executes(ctx -> {
                    if (tauxPolice < 0) {
                        tauxPolice = SalaryRates.rateFor("policier");
                    }
                    SalaryRates.set("policier", 0);
                    return dire(ctx, "POLICE_PAIE taux=0 avant=" + tauxPolice);
                }))
                .then(Commands.literal("avec-paie").executes(ctx -> {
                    if (tauxPolice >= 0) {
                        SalaryRates.set("policier", tauxPolice);
                        tauxPolice = -1;
                    }
                    return dire(ctx, "POLICE_PAIE taux=" + SalaryRates.rateFor("policier"));
                }))
                .then(Commands.literal("libre").executes(ctx -> {
                    RestraintService.useRoll(null);
                    BatonItem.useRoll(null);
                    return dire(ctx, "POLICE_LIBRE ok=true");
                })));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> parNom(String nom,
            com.mojang.brigadier.Command<CommandSourceStack> action) {
        return Commands.literal(nom).then(Commands.argument("nom", StringArgumentType.word()).executes(action));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList()
                .getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    private static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    private static String liste(List<String> l) {
        return "[" + String.join(";", l) + "]";
    }

    private static int poches(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        Inventory inv = p.getInventory();
        List<ItemStack> copie = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            copie.add(inv.getItem(i).copy());
        }
        POCHES.put(p.getUUID(), copie);
        inv.clearContent();
        return dire(ctx, "POLICE_POCHES ok=true");
    }

    /** Rend les poches mises de côté (ce que le joueur tient alors est effacé) ; sans mise de côté, rien. */
    private static int rendre(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        List<ItemStack> copie = POCHES.remove(p.getUUID());
        if (copie != null) {
            for (int i = 0; i < copie.size(); i++) {
                p.getInventory().setItem(i, copie.get(i));
            }
        }
        return dire(ctx, "POLICE_POCHES rendues=" + (copie != null));
    }

    /** « case:objet*nombre » de chaque case remplie (0 à 40), dans l'ordre. */
    static String cases(Inventory inv) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) {
                out.add(i + ":" + id(s) + "*" + s.getCount());
            }
        }
        return liste(out);
    }

    /** Une tache de sang fraîche sur ce bloc du sol (le sol, pas la case au-dessus). */
    private static int tache(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        MinecraftServer serveur = ctx.getSource().getServer();
        BloodStains.get(serveur).add(net.minecraft.world.level.Level.OVERWORLD.location(), pos,
                serveur.overworld().getGameTime(), System.currentTimeMillis(), serveur.overworld().getGameTime());
        return dire(ctx, "POLICE_TACHE ok=true taches=" + BloodStains.get(serveur).size());
    }

    /**
     * Les preuves d'une agression vues d'un joueur : les taches du registre, celles qu'il a près de lui (rayon 50) et
     * lesquelles sont déjà prélevées, ses écouvillons, ses échantillons (avec le texte de leurs données : nom ou groupe
     * sanguin cherchés), la charge de sa lampe UV.
     */
    private static int preuves(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_PREUVES absent=true");
        }
        long maintenant = p.server.overworld().getGameTime();
        var proches = BloodStains.get(p.server).near(net.minecraft.world.level.Level.OVERWORLD.location(), p.getX(),
                p.getY(), p.getZ(), 50, maintenant);
        int ecouvillons = 0;
        int echantillons = 0;
        int lampe = -1;
        boolean nomOuGroupe = false;
        // La lampe UV se tient dans la main gauche : la liste « offhand » n'est pas dans « items » (banc duo-enquete, 16/12).
        List<ItemStack> pieces = new java.util.ArrayList<>(p.getInventory().items);
        pieces.addAll(p.getInventory().offhand);
        for (ItemStack st : pieces) {
            if (st.is(PoliceRegistry.SWAB.get())) {
                ecouvillons += st.getCount();
            } else if (st.is(PoliceRegistry.BLOOD_SAMPLE.get())) {
                echantillons += st.getCount();
                String donnees = String.valueOf(st.getTag()).toLowerCase(Locale.ROOT);
                nomOuGroupe |= donnees.contains(E2eATerreServeur.AGRESSEUR.toLowerCase(Locale.ROOT))
                        || donnees.contains("group") || donnees.contains("uuid");
            } else if (st.is(PoliceRegistry.UV_LAMP.get())) {
                lampe = UvLampItem.stored(st);
            }
        }
        return dire(ctx, "POLICE_PREUVES absent=false taches=" + BloodStains.get(p.server).size() + " proches="
                + proches.size() + " prelevees=" + proches.stream().filter(BloodStains.Stain::sampled).count()
                + " ecouvillons=" + ecouvillons + " echantillons=" + echantillons + " lampe=" + lampe
                + " nomOuGroupe=" + nomOuGroupe);
    }

    /**
     * Les constats d'agression dans l'inventaire d'un joueur : nombre, lignes, phases, et surtout si le nom de
     * l'agresseur d'essai (ou son identifiant) paraît dans un texte, une donnée de l'objet ou le dossier du patient.
     */
    private static int constat(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_CONSTAT absent=true");
        }
        int constats = 0;
        int lignes = 0;
        boolean achevee = false;
        boolean fuite = false;
        String agresseur = E2eATerreServeur.AGRESSEUR.toLowerCase(Locale.ROOT);
        for (ItemStack st : p.getInventory().items) {
            if (!st.is(dev.oneforallsurvival.medical.MedicalRegistry.ASSAULT_REPORT.get())) {
                continue;
            }
            constats++;
            fuite |= String.valueOf(st.getTag()).toLowerCase(Locale.ROOT).contains(agresseur);
            var lu = dev.oneforallsurvival.medical.record.AssaultReportItem.read(st);
            if (lu.isPresent()) {
                for (var l : lu.get().lines()) {
                    lignes++;
                    achevee |= l.textKey().endsWith("assault.finished");
                    fuite |= (l.textKey() + l.args() + l.authorName()
                            + dev.oneforallsurvival.medical.record.RecordText.text(l).getString())
                            .toLowerCase(Locale.ROOT).contains(agresseur);
                }
            }
        }
        return dire(ctx, "POLICE_CONSTAT absent=false constats=" + constats + " lignes=" + lignes + " achevee="
                + achevee + " fuite=" + fuite);
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_ETAT absent=true");
        }
        String escorte = EscortService.escortOfCuffed(p.getUUID())
                .map(u -> nomDe(p.server, u)).orElse("-");
        return dire(ctx, String.format(Locale.ROOT,
                "POLICE_ETAT absent=false menotte=%s compte=%d lutte=%s etourdi=%s escorte=%s x=%.2f y=%.2f z=%.2f "
                        + "vie=%.2f faim=%d tel=%s ecran=%s", Restraint.isCuffed(p),
                Restraint.read(p).map(Restraint::connectedMillis).orElse(-1L), RestraintService.isStruggling(p),
                StunEffect.isStunned(p), escorte, p.getX(), p.getY(), p.getZ(), p.getHealth(),
                p.getFoodData().getFoodLevel(),
                PhoneService.session(p.getUUID()).map(s -> Integer.toString(s.id())).orElse("-"),
                p.containerMenu == p.inventoryMenu ? "-" : p.containerMenu.getClass().getSimpleName()));
    }

    private static String nomDe(MinecraftServer server, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        return p == null ? "?" : p.getGameProfile().getName();
    }

    private static int inventaire(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        return dire(ctx, p == null ? "POLICE_INV absent=true" : "POLICE_INV cases=" + cases(p.getInventory()));
    }

    private static int casier(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        String nom = StringArgumentType.getString(ctx, "nom");
        ServerPlayer p = joueur(ctx);
        CriminalRecords records = CriminalRecords.get(server);
        UUID who = p != null ? p.getUUID()
                : records.find(nom).map(com.mojang.authlib.GameProfile::getId).orElse(null);
        List<String> lignes = who == null ? List.of()
                : records.lines(who).stream().map(l -> l.action().name()).collect(Collectors.toList());
        return dire(ctx, "POLICE_CASIER n=" + lignes.size() + " lignes=" + liste(lignes));
    }

    private static int journal(CommandContext<CommandSourceStack> ctx) {
        String nom = StringArgumentType.getString(ctx, "nom");
        List<String> lignes = PoliceJournal.get(ctx.getSource().getServer()).all().stream()
                .filter(e -> e.authorName().equals(nom) || e.targetName().equals(nom))
                .map(e -> e.action().name()).collect(Collectors.toList());
        return dire(ctx, "POLICE_JOURNAL n=" + lignes.size() + " lignes=" + liste(lignes));
    }

    /** Chaque sac de preuves scellé du joueur : « affaire/nombre*objet/porteur>porteur ». */
    private static int sacs(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_SACS absent=true");
        }
        List<String> out = new ArrayList<>();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(PoliceRegistry.EVIDENCE_BAG.get()) && EvidenceBag.isSealed(s)) {
                out.add(EvidenceBag.caseNumber(s) + "/" + EvidenceBag.contentCount(s) + "*" + EvidenceBag.contentName(s).getString().replace(' ', '_')
                        + "/" + EvidenceBag.custody(s).stream().map(EvidenceBag.Custody::name)
                        .collect(Collectors.joining(">")));
            }
        }
        return dire(ctx, "POLICE_SACS n=" + out.size() + " sacs=" + liste(out));
    }

    /** Rend au client son inventaire tel que le serveur le tient (entre deux gestes jugés à part). */
    private static int resync(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p != null) {
            p.containerMenu.sendAllDataToRemote();
        }
        return dire(ctx, "POLICE_RESYNC ok=" + (p != null));
    }

    private static int sol(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_SOL absent=true");
        }
        AABB box = p.getBoundingBox().inflate(6);
        List<String> out = p.serverLevel().getEntitiesOfClass(ItemEntity.class, box).stream()
                .map(e -> id(e.getItem()) + "*" + e.getItem().getCount()).sorted().collect(Collectors.toList());
        return dire(ctx, "POLICE_SOL n=" + out.size() + " objets=" + liste(out));
    }

    private static int detention(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_DETENTION absent=true");
        }
        Detention d = Detention.read(p).orElse(null);
        if (d == null) {
            return dire(ctx, "POLICE_DETENTION detenu=false");
        }
        var etat = p.server.overworld().getBlockState(d.door());
        boolean porte = etat.getBlock() instanceof CellDoorBlock;
        return dire(ctx, "POLICE_DETENTION detenu=true duree=" + d.durationMillis() + " servi=" + d.servedMillis()
                + " reste=" + d.remainingMillis() + " porte=" + d.door().getX() + "," + d.door().getY() + ","
                + d.door().getZ() + " verrou=" + (porte && etat.getValue(CellDoorBlock.LOCKED)) + " ouverte="
                + (porte && etat.getValue(DoorBlock.OPEN)));
    }

    private static int peine(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        Detention d = p == null ? null : Detention.read(p).orElse(null);
        if (d == null) {
            return dire(ctx, "POLICE_PEINE ok=false");
        }
        long reste = (long) (DoubleArgumentType.getDouble(ctx, "secondes") * 1000);
        Detention.write(p, d.withServed(Math.max(d.servedMillis(), d.durationMillis() - reste)));
        return dire(ctx, "POLICE_PEINE ok=true");
    }

    private static int amende(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "POLICE_AMENDE absent=true");
        }
        var factures = InvoiceRegistry.get(p.server).owedBy(p.getUUID()).stream()
                .filter(f -> FinePayee.KIND.equals(f.payeeKind())).toList();
        return dire(ctx, "POLICE_AMENDE n=" + factures.size() + " statuts="
                + liste(factures.stream().map(f -> f.status().name()).toList()) + " montants="
                + liste(factures.stream().map(f -> Long.toString(f.amount())).toList()) + " ids="
                + liste(factures.stream().map(f -> f.shortId()).toList()));
    }

    private static int pieces(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        return dire(ctx, p == null ? "POLICE_PIECES absent=true"
                : "POLICE_PIECES total=" + CoinMath.valueOf(PlayerCoins.held(p)));
    }

    private static int bloc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        return dire(ctx, "POLICE_BLOC b="
                + BlockStateParser.serialize(ctx.getSource().getLevel().getBlockState(pos)));
    }
}
