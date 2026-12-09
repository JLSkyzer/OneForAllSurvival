package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le côté serveur des essais réels du médecin (lot M1, tâche 8 ; développement seulement, jamais empaqueté) : le banc à
 * deux clients {@code duo-soins} ({@link TelephoneShots}) et l'étape de bout en bout {@link E2eSoins}. Commandes
 * réservées à la console (niveau 4, donc au RCON : les joueurs de ces essais ne sont pas opérateurs). Les réponses
 * finissent au journal des clients : des parties, des comptes, des oui ou non, jamais un UUID.
 *
 * <ul>
 *   <li>{@code e2esoins parties <nom>} : les huit parties, leur somme, blessé ou non (règle et effet), rôle, droits ;
 *   <li>{@code e2esoins plancher <nom>} : une chute de 1 000 points par le vrai chemin des dégâts (le monde), puis seul
 *       l'effet « Blessé » gardé (la cécité de First Aid au coup à la tête fausserait les gestes) ;
 *   <li>{@code e2esoins poser <nom> <partie> <valeur>} : une partie posée à la main ;
 *   <li>{@code e2esoins soigner <nom>} : toutes les parties pleines, l'effet recalculé aussitôt ;
 *   <li>{@code e2esoins compte <nom> <objet>} : combien de cet objet le joueur porte ;
 *   <li>{@code e2esoins medecin <patient> <objet> <partie>} : un médecin simulé ({@link JoueurDeTest}) entre à côté du
 *       patient, l'objet en main, accroupi et tourné vers lui, fait le vrai clic droit (chemin du paquet d'usage) puis
 *       choisit la partie comme le ferait son écran ;
 *   <li>{@code e2esoins medecin_fin} : le soin du médecin simulé fini ou non ; fini, il part et rend son rôle.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eSoinsServeur {

    static final String MEDECIN = "Docteur";
    @Nullable private static JoueurDeTest medecin;

    private E2eSoinsServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2esoins").requires(s -> s.hasPermission(4))
                .then(Commands.literal("parties").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> dire(ctx, parties(joueur(ctx))))))
                .then(Commands.literal("plancher").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eSoinsServeur::plancher)))
                .then(Commands.literal("poser").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("partie", StringArgumentType.word())
                                .then(Commands.argument("valeur", FloatArgumentType.floatArg(0f, 20f))
                                        .executes(E2eSoinsServeur::poser)))))
                .then(Commands.literal("soigner").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eSoinsServeur::soigner)))
                .then(Commands.literal("compte").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("objet", StringArgumentType.greedyString())
                                .executes(E2eSoinsServeur::compte))))
                .then(Commands.literal("medecin").then(Commands.argument("patient", StringArgumentType.word())
                        // « mod:objet » : un mot ne prend pas les deux-points, une chaîne entre guillemets si.
                        .then(Commands.argument("objet", StringArgumentType.string())
                                .then(Commands.argument("partie", StringArgumentType.word())
                                        .executes(E2eSoinsServeur::medecin)))))
                .then(Commands.literal("medecin_fin").executes(E2eSoinsServeur::medecinFin)));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    @Nullable
    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    /** Les parties du joueur, leur somme, blessé (règle) et l'effet, son rôle et ses droits ; {@code ABSENT} sinon. */
    static String parties(@Nullable ServerPlayer p) {
        if (p == null) {
            return "SOINS_PARTIES ABSENT";
        }
        StringBuilder b = new StringBuilder("SOINS_PARTIES");
        float somme = 0f;
        for (PartState s : FirstAidBody.parts(p)) {
            b.append(' ').append(s.part().name()).append('=').append(f(s.current()));
            somme += s.current();
        }
        String role = RoleSavedData.get(p.server).book().roleOf(p.getUUID()).id();
        return b.append(" somme=").append(f(somme)).append(" blesse=").append(WoundEvents.isWounded(p))
                .append(" effet=").append(p.hasEffect(MedicalRegistry.WOUNDED.get())).append(" vivant=").append(p.isAlive())
                .append(" role=").append(role).append(" op=").append(p.hasPermissions(2)).toString();
    }

    static String f(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static int plancher(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "SOINS_PARTIES ABSENT");
        }
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().fall(), 1000f);
        MobEffect blesse = MedicalRegistry.WOUNDED.get();
        for (MobEffectInstance e : List.copyOf(p.getActiveEffects())) {
            if (e.getEffect() != blesse) {
                p.removeEffect(e.getEffect());
            }
        }
        WoundEvents.update(p);
        return dire(ctx, parties(p));
    }

    private static int poser(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "SOINS_PARTIES ABSENT");
        }
        EnumPlayerPart partie = EnumPlayerPart.valueOf(StringArgumentType.getString(ctx, "partie").toUpperCase(Locale.ROOT));
        FirstAidBody.set(p, partie, FloatArgumentType.getFloat(ctx, "valeur"));
        WoundEvents.update(p);
        return dire(ctx, parties(p));
    }

    private static int soigner(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        if (p == null) {
            return dire(ctx, "SOINS_PARTIES ABSENT");
        }
        for (PartState s : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, s.part(), s.max());
        }
        WoundEvents.update(p);
        return dire(ctx, parties(p));
    }

    private static int compte(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        Item objet = ForgeRegistries.ITEMS.getValue(new ResourceLocation(StringArgumentType.getString(ctx, "objet")));
        if (p == null || objet == null) {
            return dire(ctx, "SOINS_COMPTE ABSENT");
        }
        return dire(ctx, "SOINS_COMPTE n=" + p.getInventory().countItem(objet));
    }

    /** Le médecin simulé entre, l'objet en main, et soigne la partie du patient par le vrai chemin du geste. */
    private static int medecin(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerPlayer patient = serveur.getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "patient"));
        ResourceLocation id = new ResourceLocation(StringArgumentType.getString(ctx, "objet"));
        Item objet = ForgeRegistries.ITEMS.getValue(id);
        if (patient == null || objet == null) {
            return dire(ctx, "SOINS_MEDECIN ABSENT");
        }
        EnumPlayerPart partie = EnumPlayerPart.valueOf(StringArgumentType.getString(ctx, "partie").toUpperCase(Locale.ROOT));
        renvoyerMedecin(serveur);
        // Le médecin simulé est un joueur neuf pour l'économie : sans cette note, son entrée créerait une somme de départ
        // (5 golds) que les stats de l'essai de bout en bout, comparées avant et après la relance, ne connaissent pas.
        dev.oneforallsurvival.economy.EconomyLedger.get(serveur).markStartingGiven(
                java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + MEDECIN).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Vec3 place = patient.position().add(1.5, 0, 0);
        JoueurDeTest m = JoueurDeTest.rejoindre(patient.serverLevel(), MEDECIN, place);
        medecin = m;
        ServerPlayer p = m.joueur();
        // Un joueur simulé qui a déjà un fichier de joueur revient où il était parti : replacé après l'entrée.
        p.teleportTo(patient.serverLevel(), place.x, place.y, place.z, 90f, 0f);
        RoleSavedData.get(serveur).book().assign(p.getUUID(), RoleBook.DOCTOR_ROLE_ID);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(objet, 2));
        p.setShiftKeyDown(true);
        SoinsReservesGameTests.regarder(p, patient);
        m.soinsOuvertsRecus();
        SoinsReservesGameTests.utiliser(p);
        List<CarePackets.Open> ouverts = m.soinsOuvertsRecus();
        boolean ouvert = ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.getUUID());
        boolean choisi = ouvert && TreatmentService.choose(p, patient.getUUID(), partie, InteractionHand.MAIN_HAND, id);
        return dire(ctx, "SOINS_MEDECIN ouvert=" + ouvert + " choisi=" + choisi + " role="
                + RoleSavedData.get(serveur).book().roleOf(p.getUUID()).id() + " pile=" + p.getMainHandItem().getCount());
    }

    private static int medecinFin(CommandContext<CommandSourceStack> ctx) {
        JoueurDeTest m = medecin;
        if (m == null) {
            return dire(ctx, "SOINS_MEDECIN_FIN ABSENT");
        }
        boolean enCours = TreatmentService.running(m.uuid()).isPresent();
        boolean fini = m.soinsAvancesRecus().stream().anyMatch(x -> x.status() == CarePackets.Status.DONE);
        int pile = m.joueur().getMainHandItem().getCount();
        if (!enCours) {
            renvoyerMedecin(ctx.getSource().getServer());
        }
        return dire(ctx, "SOINS_MEDECIN_FIN fini=" + fini + " enCours=" + enCours + " pile=" + pile);
    }

    private static void renvoyerMedecin(MinecraftServer serveur) {
        JoueurDeTest m = medecin;
        medecin = null;
        if (m != null) {
            RoleSavedData.get(serveur).book().assign(m.uuid(), RoleBook.DEFAULT_ROLE_ID);
            if (m.connecte()) {
                m.quitter();
            }
        }
    }
}
