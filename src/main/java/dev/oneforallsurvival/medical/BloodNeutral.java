package dev.oneforallsurvival.medical;

import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.OneForAllSurvival;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.resource.PathPackResources;
import org.slf4j.Logger;

/**
 * Le groupe sanguin n'existe pas (lot M3, tâche 5 ; cahier : « pas de groupe sanguin, nulle part »). Hospitals garde
 * sa mécanique : le mod donne à tous le même groupe, ramène la poche que le kit de perfusion va prendre à ce groupe,
 * ferme le testeur et la commande {@code /blood}, et couvre côté client les noms, infobulles et images qui montrent un
 * groupe par un paquet de ressources placé au-dessus de celui des mods.
 */
public final class BloodNeutral {

    static final String NONE_KEY = "message.oneforallsurvival.blood.none";
    /** Le paquet intégré : dossier {@code resourcepacks/sang_neutre} du mod. */
    static final String PACK_FOLDER = "sang_neutre";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String IV_KIT = "hospitals:iv_kit";
    private static final String EMPTY_SYRINGE = "hospitals:empty_syringe";
    private static final String TESTER = "hospitals:blood_type_tester";

    private BloodNeutral() {}

    private static boolean hospitals() {
        return ModList.get().isLoaded("hospitals");
    }

    // --- Le même groupe pour tous ----------------------------------------------------------------------------------

    private static void neutralise(Object player) {
        if (hospitals() && player instanceof ServerPlayer sp) {
            HospitalsBlood.setType(sp, MedicalConfig.canonicalBloodType());
        }
    }

    /** Priorité la plus basse : Hospitals tire un groupe au hasard à la première connexion, avant nous. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        neutralise(event.getEntity());
    }

    /** Priorité la plus basse : Hospitals recopie les variables de l'ancien joueur, avant nous. */
    public static void onClone(PlayerEvent.Clone event) {
        neutralise(event.getEntity());
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        neutralise(event.getEntity());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        neutralise(event.getEntity());
    }

    // --- Les gestes ------------------------------------------------------------------------------------------------

    private static String id(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }

    /**
     * Avant le geste d'Hospitals, et après la réserve du médecin ({@link CareGate}) : un geste refusé n'arrive pas
     * jusqu'ici.
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !hospitals()) {
            return;
        }
        String item = id(event.getItemStack());
        if (item.equals(TESTER)) {
            event.setCanceled(true);
            tell(player);
        } else if (item.equals(IV_KIT)) {
            neutralise(player);
            unifyBag(player);
        } else if (item.equals(EMPTY_SYRINGE)) {
            neutralise(player);
        }
    }

    /** La seringue prend le groupe de celui qu'elle pique ; le testeur frappait pour le lire. */
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !hospitals()) {
            return;
        }
        String item = id(player.getMainHandItem());
        if (item.equals(TESTER)) {
            event.setCanceled(true);
            tell(player);
        } else if (item.equals(EMPTY_SYRINGE)) {
            neutralise(event.getTarget());
        }
    }

    /** {@code /blood type get} et {@code set} d'Hospitals, y compris derrière {@code /execute}. */
    public static void onCommand(CommandEvent event) {
        if (!hospitals()) {
            return;
        }
        for (CommandContextBuilder<CommandSourceStack> context = event.getParseResults().getContext(); context != null;
                context = context.getChild()) {
            if (!context.getNodes().isEmpty() && context.getNodes().get(0).getNode().getName().equals("blood")) {
                event.setCanceled(true);
                event.getParseResults().getContext().getSource().sendFailure(Component.translatable(NONE_KEY));
                return;
            }
        }
    }

    /**
     * La case dont le kit prendra une poche : n'importe quelle poche pleine, une poche commune d'abord, sinon la plus
     * grosse pile.
     */
    public static OptionalInt pickBag(List<ItemStack> stacks) {
        return BloodNeutralRules.pickBag(stacks.stream()
                .map(s -> new BloodNeutralRules.Slot(id(s), s.getCount(), s.hasTag())).toList(),
                BloodNeutralRules.bagId(MedicalConfig.canonicalBloodType()));
    }

    /** Le kit ne cherche que la poche exacte de la table : une poche de l'inventaire devient celle du groupe commun. */
    private static void unifyBag(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        List<ItemStack> stacks = new ArrayList<>(inventory.getContainerSize());
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            stacks.add(inventory.getItem(i));
        }
        Item bag = ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(BloodNeutralRules.bagId(MedicalConfig.canonicalBloodType())));
        pickBag(stacks).ifPresent(slot -> {
            ItemStack found = stacks.get(slot);
            if (!found.is(bag) || found.hasTag()) {
                inventory.setItem(slot, new ItemStack(bag, found.getCount()));
            }
        });
    }

    private static void tell(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable(NONE_KEY));
    }

    // --- Le client -------------------------------------------------------------------------------------------------

    /**
     * Un {@code assets/hospitals} du mod passe sous celui d'Hospitals sur le client (fait F1 du lot) : les noms,
     * infobulles et images neutres viennent d'un paquet obligatoire placé au-dessus.
     */
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES || !hospitals()) {
            return;
        }
        Path root = ModList.get().getModFileById(OneForAllSurvival.MODID).getFile()
                .findResource("resourcepacks", PACK_FOLDER);
        String name = OneForAllSurvival.MODID + "_" + PACK_FOLDER;
        Pack pack = Pack.readMetaAndCreate(name, Component.literal("Lost Island : le sang sans groupe"), true,
                packId -> new PathPackResources(packId, true, root), PackType.CLIENT_RESOURCES, Pack.Position.TOP,
                PackSource.BUILT_IN);
        if (pack == null) {
            LOGGER.error("Paquet {} illisible : les noms d'Hospitals montreront un groupe sanguin", root);
            return;
        }
        event.addRepositorySource(consumer -> consumer.accept(pack));
    }
}
