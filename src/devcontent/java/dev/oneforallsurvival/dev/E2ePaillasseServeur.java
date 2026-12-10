package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'étape de bout en bout de la paillasse (lot M3, tâche 8 ; développement seulement, jamais
 * empaqueté), commandes de console (niveau 4). Les réponses finissent au journal des clients : des comptes et des oui
 * ou non, jamais un UUID.
 *
 * <ul>
 *   <li>{@code e2epaillasse provisions <nom> <fois> <résultat>} : les ingrédients de la recette d'établi de ce résultat ;
 *   <li>{@code e2epaillasse atelier <nom> <résultat>} : file et stock de ce résultat chez chaque métier ;
 *   <li>{@code e2epaillasse dossier <nom>} : le nombre de lignes et de notes du dossier ;
 *   <li>{@code e2epaillasse table} : recettes de table des mods du médecin encore là, et le sol d'Hospitals assemblé ;
 *   <li>{@code e2epaillasse sac_garder|sac_rendre <nom>} : le sac mis de côté puis rendu tel quel.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2ePaillasseServeur {

    private static final Map<UUID, List<ItemStack>> SACS = new HashMap<>();

    private E2ePaillasseServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2epaillasse").requires(s -> s.hasPermission(4))
                .then(Commands.literal("provisions").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("fois", IntegerArgumentType.integer(1, 64))
                                .then(Commands.argument("resultat", StringArgumentType.greedyString())
                                        .executes(E2ePaillasseServeur::provisions)))))
                .then(Commands.literal("atelier").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("resultat", StringArgumentType.greedyString())
                                .executes(E2ePaillasseServeur::atelier))))
                .then(Commands.literal("dossier").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2ePaillasseServeur::dossier)))
                .then(Commands.literal("table").executes(E2ePaillasseServeur::table))
                .then(Commands.literal("sac_garder").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer p = joueur(ctx);
                            List<ItemStack> copie = new ArrayList<>();
                            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                                copie.add(p.getInventory().getItem(i).copy());
                            }
                            SACS.put(p.getUUID(), copie);
                            p.getInventory().clearContent();
                            return dire(ctx, "SAC_GARDE cases=" + copie.size());
                        })))
                .then(Commands.literal("sac_rendre").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer p = joueur(ctx);
                            List<ItemStack> copie = SACS.remove(p.getUUID());
                            if (copie != null) {
                                for (int i = 0; i < copie.size(); i++) {
                                    p.getInventory().setItem(i, copie.get(i));
                                }
                                p.inventoryMenu.broadcastChanges();
                            }
                            return dire(ctx, "SAC_RENDU ok=" + (copie != null));
                        }))));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    private static int provisions(CommandContext<CommandSourceStack> ctx) {
        ResourceLocation resultat = new ResourceLocation(StringArgumentType.getString(ctx, "resultat"));
        int fois = IntegerArgumentType.getInteger(ctx, "fois");
        ServerPlayer p = joueur(ctx);
        BenchRecipe recette = BenchCatalog.current().recipes().stream()
                .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).equals(resultat)).findFirst().orElse(null);
        if (p == null || recette == null) {
            return dire(ctx, "PROVISIONS ok=false");
        }
        for (Ingredient i : recette.ingredients()) {
            p.getInventory().add(i.getItems()[0].copyWithCount(fois));
        }
        p.inventoryMenu.broadcastChanges();
        return dire(ctx, "PROVISIONS ok=true recette=" + recette.id() + " parFois=" + recette.result().getCount());
    }

    private static int atelier(CommandContext<CommandSourceStack> ctx) {
        ResourceLocation resultat = new ResourceLocation(StringArgumentType.getString(ctx, "resultat"));
        ServerPlayer p = joueur(ctx);
        StringBuilder out = new StringBuilder("ATELIER");
        WorkshopSavedData data = WorkshopSavedData.get(ctx.getSource().getServer());
        for (BenchKind kind : BenchKind.values()) {
            PlayerWorkshop w = data.of(p.getUUID(), kind);
            int file = 0;
            for (WorkshopEntry e : w.queue()) {
                if (BuiltInRegistries.ITEM.getKey(e.result().getItem()).equals(resultat)) {
                    file += e.result().getCount();
                }
            }
            int stock = w.stock().stream().filter(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).equals(resultat))
                    .mapToInt(ItemStack::getCount).sum();
            out.append(' ').append(kind.id()).append("_file=").append(file).append(' ').append(kind.id()).append("_stock=")
                    .append(stock).append(' ').append(kind.id()).append("_total=").append(file + stock);
        }
        return dire(ctx, out.toString());
    }

    private static int dossier(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = joueur(ctx);
        List<RecordLine> lignes = MedicalRecords.get(ctx.getSource().getServer()).lines(p.getUUID());
        long notes = lignes.stream().filter(l -> l.kind() == RecordKind.NOTE).count();
        return dire(ctx, "DOSSIER lignes=" + lignes.size() + " notes=" + notes);
    }

    private static int table(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        var registre = serveur.registryAccess();
        int restantes = 0;
        int decor = 0;
        ShapedRecipe sol = null;
        for (CraftingRecipe r : serveur.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack out = r.getResultItem(registre);
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(out.getItem());
            if (!List.of("hospitals", "marbledsfirstaid", "firstaid").contains(id.getNamespace())) {
                continue;
            }
            if (BenchCatalog.isTableOnly(id) || out.is(BenchCatalog.TABLE_DECOR)) {
                decor++;
                if (id.toString().equals("hospitals:vinyl_floor_white_type_1") && r instanceof ShapedRecipe s) {
                    sol = s;
                }
            } else {
                restantes++;
            }
        }
        // L'assemblage que fait la table : la grille remplie, la recette retrouvée par le gestionnaire du serveur.
        String assemble = "aucun";
        if (sol != null) {
            AbstractContainerMenu menu = new AbstractContainerMenu((MenuType<?>) null, 0) {
                @Override
                public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int slot) {
                    return ItemStack.EMPTY;
                }

                @Override
                public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                    return false;
                }
            };
            TransientCraftingContainer grille = new TransientCraftingContainer(menu, 3, 3);
            for (int y = 0; y < sol.getHeight(); y++) {
                for (int x = 0; x < sol.getWidth(); x++) {
                    Ingredient i = sol.getIngredients().get(y * sol.getWidth() + x);
                    if (!i.isEmpty()) {
                        grille.setItem(y * 3 + x, i.getItems()[0].copyWithCount(1));
                    }
                }
            }
            assemble = serveur.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grille, serveur.overworld())
                    .map(r -> BuiltInRegistries.ITEM.getKey(r.assemble(grille, registre).getItem()).toString())
                    .orElse("aucun");
        }
        return dire(ctx, "TABLE medecin=" + restantes + " decor=" + decor + " assemble=" + assemble);
    }
}
