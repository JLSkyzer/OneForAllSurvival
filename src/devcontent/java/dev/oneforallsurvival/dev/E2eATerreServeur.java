package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.DefibrillatorItem;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur des essais réels du joueur à terre (lot M2, tâche 8 ; développement seulement, jamais empaqueté) : le
 * banc à deux clients {@code duo-aterre} ({@link TelephoneShots}) et l'étape de bout en bout {@link E2eATerre}.
 * Commandes de la console seulement (niveau 4, donc au RCON). Les réponses finissent au journal des clients : des
 * comptes, des oui ou non, des durées, jamais un UUID. Les « figurants » sont des joueurs d'essai ({@link JoueurDeTest})
 * dont la protection d'entrée est levée et dont le délai de blessure est remis à zéro à chaque tic (un joueur d'essai ne
 * tique pas : sans cela, un second coup réel serait avalé par l'invulnérabilité du premier).
 *
 * <ul>
 *   <li>{@code figurant <nom> <x> <y> <z> <bas>} : un joueur d'essai entre ; {@code bas} met ses parties à un point ;
 *   <li>{@code frapper <victime> <points> <fois>} : l'agresseur d'essai, à côté de la victime, la frappe (coup de joueur
 *       par le vrai chemin des dégâts, {@code pvp} levé le temps du coup) ;
 *   <li>{@code etat <nom>} : à terre, temps restant, pose, effets, blessé, vivant, parties, rôle ;
 *   <li>{@code reste <nom> <tics>} : le temps restant à terre ramené à cette valeur (garde-fou à délai court) ;
 *   <li>{@code traces <nom>} : les lignes du registre caché dont ce joueur est la victime ;
 *   <li>{@code defib <nom>} : les défibrillateurs du joueur et la charge du premier ;
 *   <li>{@code faim <nom> <niveau>} : niveau de faim ;
 *   <li>{@code ranger} : tous les figurants et l'agresseur partent, la scène de l'araignée est retirée ;
 *   <li>{@code araignee <x> <y> <z>} puis {@code araignee_aterre} et {@code araignee_etat} : le fait F5 de l'araignée.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eATerreServeur {

    static final String AGRESSEUR = "Agresseur";

    private static final Map<String, JoueurDeTest> FIGURANTS = new LinkedHashMap<>();
    @Nullable private static JoueurDeTest agresseur;
    @Nullable private static Spider araignee;
    @Nullable private static String proie;
    private static boolean proieATerre;
    private static int araigneeTics;
    private static int ciblePrise;
    private static int cibleApres;
    private static float partiesDebut;
    private static float partiesMini = Float.MAX_VALUE;
    private static float partiesAvantChute;
    private static int pertesApres;
    private static final List<BlockPos> BOITE = new ArrayList<>();

    private E2eATerreServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2eaterre").requires(s -> s.hasPermission(4))
                .then(Commands.literal("figurant").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("bas", BoolArgumentType.bool())
                                                        .executes(E2eATerreServeur::figurant)))))))
                .then(Commands.literal("frapper").then(Commands.argument("victime", StringArgumentType.word())
                        .then(Commands.argument("points", FloatArgumentType.floatArg(0f, Float.MAX_VALUE))
                                .then(Commands.argument("fois", IntegerArgumentType.integer(1, 50))
                                        .executes(E2eATerreServeur::frapper)))))
                .then(Commands.literal("etat").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> dire(ctx, etat(joueur(ctx))))))
                .then(Commands.literal("reste").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("tics", IntegerArgumentType.integer(1))
                                .executes(E2eATerreServeur::reste))))
                .then(Commands.literal("traces").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eATerreServeur::traces)))
                .then(Commands.literal("defib").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eATerreServeur::defib)))
                .then(Commands.literal("faim").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("niveau", IntegerArgumentType.integer(0, 20))
                                .executes(E2eATerreServeur::faim))))
                .then(Commands.literal("apaiser").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer p = joueur(ctx);
                            // Nos trois effets d'état ne partent pas par /effect clear (garde E5) : retrait par la porte du mod.
                            dev.oneforallsurvival.medical.MedicalEffects.remove(p, MedicalRegistry.CONVALESCENT.get());
                            dev.oneforallsurvival.medical.MedicalEffects.remove(p, MedicalRegistry.WOUNDED.get());
                            dev.oneforallsurvival.medical.MedicalEffects.remove(p, MedicalRegistry.DOWNED.get());
                            return dire(ctx, "ATERRE_APAISE ok=true");
                        })))
                .then(Commands.literal("ranger").executes(ctx -> {
                    ranger(ctx.getSource().getServer());
                    return dire(ctx, "ATERRE_RANGE ok=true");
                }))
                .then(Commands.literal("araignee")
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(E2eATerreServeur::araignee)))))
                .then(Commands.literal("araignee_aterre").executes(E2eATerreServeur::araigneeATerre))
                .then(Commands.literal("araignee_etat").executes(ctx -> dire(ctx, araigneeEtat()))));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    @Nullable
    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    static String f(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // --- Figurants et agresseur -------------------------------------------------------------------------------------

    /** Un joueur d'essai qui entre : neuf pour l'économie (somme de départ notée), sans protection d'entrée. */
    private static JoueurDeTest entrer(MinecraftServer serveur, String nom, Vec3 place) {
        dev.oneforallsurvival.economy.EconomyLedger.get(serveur).markStartingGiven(
                UUID.nameUUIDFromBytes(("OfflinePlayer:" + nom).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        JoueurDeTest j = JoueurDeTest.rejoindre(serveur.overworld(), nom, place);
        ServerPlayer p = j.joueur();
        // Un joueur d'essai qui a déjà un fichier de joueur revient où il était parti : replacé après l'entrée.
        p.teleportTo(serveur.overworld(), place.x, place.y, place.z, 0f, 0f);
        RoleSavedData.get(serveur).book().assign(p.getUUID(), RoleBook.DEFAULT_ROLE_ID);
        DownedService.revive(p, DownedService.Revival.STAFF);
        p.removeAllEffects();
        BlesseGameTests.sansProtectionDEntree(p);
        for (PartState s : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, s.part(), s.max());
        }
        WoundEvents.update(p);
        return j;
    }

    private static int figurant(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = StringArgumentType.getString(ctx, "nom");
        JoueurDeTest ancien = FIGURANTS.remove(nom);
        if (ancien != null && ancien.connecte()) {
            ancien.quitter();
        }
        Vec3 place = new Vec3(DoubleArgumentType.getDouble(ctx, "x"), DoubleArgumentType.getDouble(ctx, "y"),
                DoubleArgumentType.getDouble(ctx, "z"));
        JoueurDeTest j = entrer(serveur, nom, place);
        if (BoolArgumentType.getBool(ctx, "bas")) {
            for (PartState s : FirstAidBody.parts(j.joueur())) {
                FirstAidBody.set(j.joueur(), s.part(), 1f);
            }
            WoundEvents.update(j.joueur());
            j.joueur().removeEffect(MedicalRegistry.WOUNDED.get());
        }
        FIGURANTS.put(nom, j);
        return dire(ctx, etat(j.joueur()));
    }

    /** L'agresseur d'essai se tient à côté de la victime et la frappe {@code fois} fois, {@code points} chacune. */
    private static int frapper(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerPlayer victime = serveur.getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "victime"));
        if (victime == null) {
            return dire(ctx, "ATERRE_ETAT ABSENT");
        }
        float points = FloatArgumentType.getFloat(ctx, "points");
        int fois = IntegerArgumentType.getInteger(ctx, "fois");
        JoueurDeTest a = agresseur;
        Vec3 place = victime.position().add(1.5, 0, 0);
        if (a == null || !a.connecte()) {
            a = entrer(serveur, AGRESSEUR, place);
            agresseur = a;
        } else {
            a.joueur().teleportTo(victime.serverLevel(), place.x, place.y, place.z, 90f, 0f);
        }
        boolean avant = serveur.isPvpAllowed();
        serveur.setPvpAllowed(true);
        try {
            for (int i = 0; i < fois; i++) {
                victime.invulnerableTime = 0;
                victime.hurt(victime.damageSources().playerAttack(a.joueur()), points);
            }
        } finally {
            serveur.setPvpAllowed(avant);
        }
        return dire(ctx, etat(victime));
    }

    private static void ranger(MinecraftServer serveur) {
        for (JoueurDeTest j : FIGURANTS.values()) {
            if (j.connecte()) {
                j.quitter();
            }
        }
        FIGURANTS.clear();
        if (agresseur != null && agresseur.connecte()) {
            agresseur.quitter();
        }
        agresseur = null;
        retirerAraignee(serveur);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (JoueurDeTest j : FIGURANTS.values()) {
            if (j.connecte()) {
                j.joueur().invulnerableTime = 0;
            }
        }
        if (araignee != null && proie != null) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayerByName(proie);
            if (p != null) {
                suivreAraignee(p);
            }
        }
    }

    // --- Lire -------------------------------------------------------------------------------------------------------

    /** Ce que le serveur sait d'un joueur à terre ; {@code ABSENT} s'il n'est pas connecté. */
    static String etat(@Nullable ServerPlayer p) {
        if (p == null) {
            return "ATERRE_ETAT ABSENT";
        }
        float somme = 0f;
        StringBuilder parties = new StringBuilder();
        for (PartState s : FirstAidBody.parts(p)) {
            somme += s.current();
            parties.append(parties.length() == 0 ? "" : ";").append(s.part().name()).append(':').append(f(s.current()));
        }
        MobEffectInstance conv = p.getEffect(MedicalRegistry.CONVALESCENT.get());
        MobEffectInstance aTerre = p.getEffect(MedicalRegistry.DOWNED.get());
        String role = RoleSavedData.get(p.server).book().roleOf(p.getUUID()).id();
        return "ATERRE_ETAT aterre=" + DownedService.isDowned(p)
                + " restant=" + DownedState.get(p).map(DownedState::ticksLeft).orElse(-1)
                + " pose=" + (p.getForcedPose() == null ? "aucune" : p.getForcedPose().name())
                + " effet=" + (aTerre != null)
                + " convalescent=" + (conv != null)
                + " convalescence=" + (conv == null ? 0 : conv.getDuration())
                + " blesse=" + WoundEvents.isWounded(p)
                + " vivant=" + p.isAlive()
                + " somme=" + f(somme)
                + " role=" + role
                + " op=" + p.hasPermissions(2)
                + " dort=" + p.isSleeping()
                + " plane=" + p.isFallFlying()
                + " sol=" + p.onGround()
                + " posture=" + p.getPose().name()
                + " haut=" + f((float) p.getY())
                + " parties=" + parties;
    }

    private static int reste(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null || !DownedService.isDowned(p)) {
            return dire(ctx, etat(p));
        }
        long depuis = DownedState.get(p).orElseThrow().sinceGameTime();
        DownedState.put(p, new DownedState(IntegerArgumentType.getInteger(ctx, "tics"), depuis));
        return dire(ctx, etat(p));
    }

    private static int traces(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "ATERRE_TRACES ABSENT");
        }
        List<AssaultTraces.Trace> lignes = AssaultTraces.get(p.server).of(p.getUUID());
        long mises = lignes.stream().filter(t -> t.kind() == AssaultTraces.Kind.DOWNED).count();
        List<AssaultTraces.Trace> achevees = lignes.stream().filter(t -> t.kind() == AssaultTraces.Kind.FINISHED).toList();
        int coups = achevees.stream().mapToInt(AssaultTraces.Trace::hits).sum();
        boolean agresseurConnu = lignes.stream().allMatch(t -> {
            ServerPlayer a = p.server.getPlayerList().getPlayer(t.aggressor());
            return a != null;
        });
        return dire(ctx, "ATERRE_TRACES total=" + lignes.size() + " mises=" + mises + " achevees=" + achevees.size()
                + " coups=" + coups + " agresseurEnLigne=" + agresseurConnu);
    }

    private static int defib(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "ATERRE_DEFIB ABSENT");
        }
        int n = 0;
        int charge = -1;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(MedicalRegistry.DEFIBRILLATOR.get())) {
                n += s.getCount();
                if (charge < 0) {
                    charge = DefibrillatorItem.stored(s);
                }
            }
        }
        return dire(ctx, "ATERRE_DEFIB n=" + n + " charge=" + charge);
    }

    private static int faim(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "ATERRE_ETAT ABSENT");
        }
        p.getFoodData().setFoodLevel(IntegerArgumentType.getInteger(ctx, "niveau"));
        return dire(ctx, "ATERRE_FAIM niveau=" + p.getFoodData().getFoodLevel());
    }

    // --- L'araignée (fait F5, la seule jamais jouée) ------------------------------------------------------------------

    /**
     * Une boîte de pierre close de 7 x 4 x 7 (lumière nulle : l'araignée n'attaque que dans le noir, constat de la tâche
     * 0), une araignée à un bout, le figurant « Proie » à trois blocs : on compte les tics où elle le prend pour cible
     * et ce qu'il perd. Puis il tombe à terre ({@code araignee_aterre}) et on recompte.
     */
    private static int araignee(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        retirerAraignee(serveur);
        ServerLevel monde = serveur.overworld();
        int x = IntegerArgumentType.getInteger(ctx, "x");
        int y = IntegerArgumentType.getInteger(ctx, "y");
        int z = IntegerArgumentType.getInteger(ctx, "z");
        for (int dx = 0; dx < 7; dx++) {
            for (int dy = 0; dy < 5; dy++) {
                for (int dz = 0; dz < 7; dz++) {
                    boolean paroi = dx == 0 || dx == 6 || dy == 0 || dy == 4 || dz == 0 || dz == 6;
                    BlockPos p = new BlockPos(x + dx, y + dy, z + dz);
                    monde.setBlock(p, paroi ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
                    BOITE.add(p);
                }
            }
        }
        JoueurDeTest j = entrer(serveur, "Proie", new Vec3(x + 3.5, y + 1, z + 5.5));
        FIGURANTS.put("Proie", j);
        // Une pierre sous les pieds, comme le plancher de la boîte ; le figurant ne bouge pas (aucun tic de joueur).
        Spider a = EntityType.SPIDER.create(monde);
        a.moveTo(x + 3.5, y + 1, z + 1.5, 0f, 0f);
        a.setPersistenceRequired();
        a.finalizeSpawn(monde, monde.getCurrentDifficultyAt(a.blockPosition()), MobSpawnType.COMMAND, null, null);
        monde.addFreshEntity(a);
        araignee = a;
        proie = "Proie";
        proieATerre = false;
        araigneeTics = 0;
        ciblePrise = 0;
        cibleApres = 0;
        pertesApres = 0;
        partiesDebut = somme(j.joueur());
        partiesMini = partiesDebut;
        return dire(ctx, araigneeEtat());
    }

    private static float somme(ServerPlayer p) {
        float s = 0f;
        for (PartState part : FirstAidBody.parts(p)) {
            s += part.current();
        }
        return s;
    }

    private static void suivreAraignee(ServerPlayer p) {
        araigneeTics++;
        boolean cible = araignee != null && araignee.getTarget() == p;
        float somme = somme(p);
        if (!proieATerre) {
            if (cible) {
                ciblePrise++;
            }
            partiesMini = Math.min(partiesMini, somme);
        } else {
            if (cible) {
                cibleApres++;
            }
            if (somme < partiesAvantChute - 0.001f) {
                pertesApres++;
            }
        }
    }

    private static int araigneeATerre(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerPlayer p = proie == null ? null : serveur.getPlayerList().getPlayerByName(proie);
        if (p == null || araignee == null) {
            return dire(ctx, "ATERRE_ARAIGNEE ABSENTE");
        }
        JoueurDeTest a = agresseur;
        if (a == null || !a.connecte()) {
            a = entrer(serveur, AGRESSEUR, p.position().add(0, 0, -1));
            agresseur = a;
        }
        boolean avant = serveur.isPvpAllowed();
        serveur.setPvpAllowed(true);
        try {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().playerAttack(a.joueur()), 1000f);
        } finally {
            serveur.setPvpAllowed(avant);
        }
        // L'agresseur s'écarte : il ne doit pas être la proie de l'araignée à la place.
        a.joueur().teleportTo(p.serverLevel(), p.getX(), p.getY() + 40, p.getZ(), 0f, 0f);
        proieATerre = DownedService.isDowned(p);
        partiesAvantChute = somme(p);
        return dire(ctx, araigneeEtat());
    }

    private static String araigneeEtat() {
        return "ATERRE_ARAIGNEE tics=" + araigneeTics + " vivante=" + (araignee != null && araignee.isAlive())
                + " cibleAvant=" + ciblePrise + " pertesAvant=" + f(partiesDebut - partiesMini)
                + " aTerre=" + proieATerre + " cibleApres=" + cibleApres + " pertesApres=" + pertesApres;
    }

    private static void retirerAraignee(MinecraftServer serveur) {
        if (araignee != null) {
            araignee.discard();
        }
        araignee = null;
        proie = null;
        ServerLevel monde = serveur.overworld();
        for (BlockPos p : BOITE) {
            monde.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
        BOITE.clear();
    }

    /** Relevé de diagnostic : chaque clic droit d'un joueur sur un autre, tel que le serveur le reçoit (avant les autres). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST, receiveCanceled = true)
    public static void onInteraction(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof ServerPlayer cible) {
            org.apache.logging.log4j.LogManager.getLogger("oneforallsurvival-e2e").info(
                    "[e2e] clic droit de {} sur {} : main {}, objet {}, medecin {}, accroupi {}, soignant a terre {}, patient a terre {}, annule {}",
                    sp.getGameProfile().getName(), cible.getGameProfile().getName(), event.getHand(), event.getItemStack(),
                    dev.oneforallsurvival.role.RoleGate.canDoDoctorWork(sp), sp.isShiftKeyDown(), DownedService.isDowned(sp),
                    DownedService.isDowned(cible), event.isCanceled());
        }
    }
}
