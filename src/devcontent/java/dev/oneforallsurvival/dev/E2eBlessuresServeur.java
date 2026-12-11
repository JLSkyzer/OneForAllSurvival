package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'étape « blessures » du bout en bout (lot M4, tâche 9 ; développement seulement) : trois blessures
 * posées sur un vrai joueur, leur relevé, et les recettes qui ne doivent pas exister à la table.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eBlessuresServeur {

    private E2eBlessuresServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2eblessures").requires(s -> s.hasPermission(4))
                .then(Commands.literal("blesser").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eBlessuresServeur::blesser)))
                .then(Commands.literal("etat").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> dire(ctx, etat(joueur(ctx))))))
                .then(Commands.literal("soigner").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eBlessuresServeur::soigner)))
                .then(Commands.literal("table").executes(E2eBlessuresServeur::table)));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    /** Une hémorragie au bras gauche, une fracture fermée à la jambe gauche, une infection au bras droit. */
    private static int blesser(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        long now = p.server.overworld().getGameTime();
        BodyWounds.clear(p);
        BodyWounds.add(p, new Wound(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, now, 0, 0));
        BodyWounds.add(p, new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, now, 0, 0));
        InfectionService.infect(p, EnumPlayerPart.RIGHT_ARM);
        rafraichir(p);
        return dire(ctx, etat(p));
    }

    /** Les blessures, sans les compteurs qui courent : « n=3 liste=BLEED_SEVERE@LEFT_ARM,… ». */
    private static String etat(ServerPlayer p) {
        if (p == null) {
            return "BLESSURES ABSENT";
        }
        String liste = BodyWounds.get(p).stream()
                .map(w -> w.kind() + "@" + w.part() + (w.kind() == WoundKind.FRACTURE ? ":" + w.a() : "")).sorted()
                .collect(Collectors.joining(","));
        return "BLESSURES n=" + BodyWounds.get(p).size() + " liste=" + (liste.isEmpty() ? "-" : liste) + " vivant="
                + p.isAlive() + " aterre=" + DownedService.isDowned(p);
    }

    private static int soigner(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        BodyWounds.clear(p);
        MedicalEffects.remove(p, MedicalRegistry.PAINKILLER.get());
        p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                .remove("oneforallsurvival_pills");
        rafraichir(p);
        return dire(ctx, etat(p));
    }

    private static void rafraichir(ServerPlayer p) {
        dev.oneforallsurvival.medical.WoundsService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(p,
                p.level().dimension(), p.level().dimension()));
    }

    /** Les recettes de la table d'artisanat qui sortent un plâtre ou une pilule utile : il ne doit y en avoir aucune. */
    private static int table(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        long n = serveur.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .map((CraftingRecipe r) -> BuiltInRegistries.ITEM.getKey(r.getResultItem(serveur.registryAccess())
                        .getItem()))
                .filter(id -> id.toString().equals("oneforallsurvival:medical_cast")
                        || dev.oneforallsurvival.medical.PillFamilies.familyOf(id).isPresent())
                .count();
        return dire(ctx, "BLESSURES_TABLE n=" + n);
    }
}
