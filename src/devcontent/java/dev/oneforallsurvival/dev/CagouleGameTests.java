package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.identity.CagouleItem;
import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.identity.MaskedNames;
import dev.oneforallsurvival.identity.NameVisibility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La cagoule : le tag qui cache le nom, la recette libre sur la table ordinaire, l'objet porté à la tête, et ce que le
 * serveur envoie aux autres joueurs (l'objet de tête, d'où leur client décide de ne pas dessiner la plaque). Le
 * masquage lui-même est un dessin du client : il se prouve par le banc à deux clients (docs/verifications/cagoule.md).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CagouleGameTests {

    private static final String LOT = "cagoule";
    private static final ResourceLocation RECETTE = new ResourceLocation("oneforallsurvival", "cagoule");
    private static final List<JoueurDeTest> OUVERTS = new ArrayList<>();

    private CagouleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apresLeLot(ServerLevel level) {
        for (JoueurDeTest j : OUVERTS) {
            if (j.connecte()) {
                j.quitter();
            }
        }
        OUVERTS.clear();
        // Le témoin de l'équipe ne doit pas rester opérateur d'un lot à l'autre.
        level.getServer().getPlayerList().getOps().remove(new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes("OfflinePlayer:cg_equipe".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "cg_equipe"));
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, double x) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(x, 1, 2.5)));
        OUVERTS.add(j);
        return j;
    }

    private static ItemStack cagoule() {
        return new ItemStack(IdentityRegistry.CAGOULE.get());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTagEtLObjet(GameTestHelper helper) {
        helper.assertTrue(NameVisibility.hides(cagoule()), "la cagoule doit être dans hides_identity");
        helper.assertTrue(!NameVisibility.hides(new ItemStack(Items.LEATHER_HELMET)), "un casque de cuir ne cache rien");
        helper.assertTrue(!NameVisibility.hides(new ItemStack(Items.CARVED_PUMPKIN)),
                "la citrouille n'est pas dans le tag (vide par défaut hors cagoule)");
        helper.assertTrue(!NameVisibility.hides(ItemStack.EMPTY), "rien ne cache rien");
        helper.assertTrue(!NameVisibility.hidesName(null), "un joueur absent ne cache rien");
        helper.assertTrue(cagoule().is(BenchCatalog.TABLE_ONLY), "la cagoule doit être dans table_only");
        Item item = IdentityRegistry.CAGOULE.get();
        helper.assertTrue(item instanceof ArmorItem armure && armure.getEquipmentSlot() == EquipmentSlot.HEAD,
                "la cagoule se porte à l'emplacement du casque");
        ArmorItem armure = (ArmorItem) item;
        helper.assertTrue(armure.getDefense() == 0 && armure.getToughness() == 0F,
                "aucune protection : défense " + armure.getDefense() + ", robustesse " + armure.getToughness());
        helper.assertTrue(armure.getEnchantmentValue() == 0, "pas d'enchantement : " + armure.getEnchantmentValue());
        helper.assertTrue(cagoule().getMaxDamage() == CagouleItem.Material.DURABILITY,
                "durabilité " + cagoule().getMaxDamage());
        helper.assertTrue(cagoule().getMaxStackSize() == 1, "une cagoule par case");
        helper.assertTrue(armure.isValidRepairItem(cagoule(), new ItemStack(Items.BLACK_WOOL)),
                "se répare à la laine noire");
        helper.succeed();
    }

    private static CraftingContainer grille(Item... cases) {
        CraftingContainer table = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player joueur, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player joueur) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < cases.length; i++) {
            table.setItem(i, cases[i] == null ? ItemStack.EMPTY : new ItemStack(cases[i]));
        }
        return table;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laRecetteResteSurLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getRecipeManager();
        helper.assertTrue(manager.byKey(RECETTE).isPresent(), "la recette doit rester sur la table (pas à l'établi)");
        helper.assertTrue(BenchCatalog.current().byId(RECETTE).isEmpty(), "la recette ne doit pas être à l'établi");
        Item w = Items.BLACK_WOOL;
        Item s = Items.STRING;
        // Rangées du haut, puis la même forme descendue d'un rang : une recette en forme se fait partout dans la grille.
        for (CraftingContainer table : List.of(grille(w, w, w, w, s, w), grille(null, null, null, w, w, w, w, s, w))) {
            List<CraftingRecipe> trouvees = manager.getRecipesFor(RecipeType.CRAFTING, table, level);
            helper.assertTrue(trouvees.size() == 1, "une seule recette doit répondre à la grille, vu " + trouvees.stream()
                    .map(r -> r.getId().toString()).toList());
            ItemStack fait = trouvees.get(0).assemble(table, level.registryAccess());
            helper.assertTrue(fait.is(IdentityRegistry.CAGOULE.get()) && fait.getCount() == 1, "résultat : " + fait);
        }
        // Témoins : sans ficelle (la forme d'un casque de cuir) ou en laine d'une autre couleur, pas de cagoule.
        for (CraftingContainer table : List.of(grille(w, w, w, w, null, w),
                grille(Items.WHITE_WOOL, Items.WHITE_WOOL, Items.WHITE_WOOL, Items.WHITE_WOOL, s, Items.WHITE_WOOL))) {
            boolean cagoule = manager.getRecipesFor(RecipeType.CRAFTING, table, level).stream()
                    .anyMatch(r -> r.getResultItem(level.registryAccess()).is(IdentityRegistry.CAGOULE.get()));
            helper.assertTrue(!cagoule, "cette grille ne doit pas donner de cagoule");
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void porteeALaTeteElleCacheLeNom(GameTestHelper helper) {
        JoueurDeTest a = joueur(helper, "cg_porteur", 2.5);
        Player p = a.joueur();
        p.setItemInHand(InteractionHand.MAIN_HAND, cagoule());
        helper.assertTrue(!NameVisibility.hidesName(p), "tenue en main, la cagoule ne cache rien");
        // Le geste du joueur : clic droit, la cagoule passe à la tête (comme tout casque).
        var resultat = p.getMainHandItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        helper.assertTrue(resultat.getResult().consumesAction(), "le clic droit doit équiper : " + resultat.getResult());
        p.setItemInHand(InteractionHand.MAIN_HAND, resultat.getObject());
        helper.assertTrue(p.getItemBySlot(EquipmentSlot.HEAD).is(IdentityRegistry.CAGOULE.get()),
                "la cagoule doit être à la tête : " + p.getItemBySlot(EquipmentSlot.HEAD));
        helper.assertTrue(p.getMainHandItem().isEmpty(), "la main doit être vide : " + p.getMainHandItem());
        helper.assertTrue(NameVisibility.hidesName(p), "portée, la cagoule cache le nom");
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        helper.assertTrue(!NameVisibility.hidesName(p), "un autre casque ne cache rien");
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        helper.assertTrue(!NameVisibility.hidesName(p), "retirée, le nom revient");
        a.quitter();
        helper.succeed();
    }

    private static boolean tete(List<ClientboundSetEquipmentPacket> paquets, int entite, boolean cagoule) {
        return paquets.stream().filter(p -> p.getEntity() == entite).anyMatch(p -> p.getSlots().stream()
                .anyMatch(s -> s.getFirst() == EquipmentSlot.HEAD
                        && (cagoule ? s.getSecond().is(IdentityRegistry.CAGOULE.get()) : s.getSecond().isEmpty())));
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesAutresClientsRecoiventLaCagoule(GameTestHelper helper) {
        JoueurDeTest a = joueur(helper, "cg_masque", 1.5);
        JoueurDeTest o = joueur(helper, "cg_temoin", 5.5);
        List<ClientboundSetEquipmentPacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    a.joueur().setItemSlot(EquipmentSlot.HEAD, cagoule());
                    // Le joueur simulé n'a pas de tic de vivant joué par le serveur : c'est lui qui relève l'équipement.
                    a.joueur().doTick();
                })
                .thenWaitUntil(() -> {
                    recus.addAll(o.equipementsRecus());
                    helper.assertTrue(tete(recus, a.joueur().getId(), true),
                            "le témoin doit recevoir la cagoule à la tête du porteur (le client en déduit le masquage)");
                })
                .thenExecute(() -> {
                    a.joueur().setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    a.joueur().doTick();
                })
                .thenWaitUntil(() -> {
                    recus.addAll(o.equipementsRecus());
                    helper.assertTrue(tete(recus, a.joueur().getId(), false),
                            "le témoin doit recevoir la tête vide quand la cagoule est retirée");
                })
                .thenExecute(() -> {
                    a.quitter();
                    o.quitter();
                })
                .thenSucceed();
    }

    /** Vrai si le texte contient « Inconnu masqué » (sa clé), dans ses arguments ou ses enfants. */
    private static boolean masque(Component c) {
        if (c == null) {
            return false;
        }
        if (c.getContents() instanceof TranslatableContents t) {
            if (t.getKey().equals(NameVisibility.MASKED_KEY)) {
                return true;
            }
            for (Object arg : t.getArgs()) {
                if (arg instanceof Component inner && masque(inner)) {
                    return true;
                }
            }
        }
        return c.getSiblings().stream().anyMatch(CagouleGameTests::masque);
    }

    /** Vrai si le texte porte le vrai nom {@code nom}, en texte ou en argument (survol du nom compris). */
    private static boolean nomme(Component c, String nom) {
        return c != null && c.getString().contains(nom);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMasqueRemplaceLeNomEtRienDAutre(GameTestHelper helper) {
        java.util.UUID robin = java.util.UUID.randomUUID();
        java.util.UUID maelle = java.util.UUID.randomUUID();
        Component nomRobin = Component.literal("[Citoyen] Robin").withStyle(st -> st.withHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_ENTITY, new HoverEvent.EntityTooltipInfo(EntityType.PLAYER, robin,
                        Component.literal("Robin")))).withInsertion("Robin"));
        Component nomMaelle = Component.literal("Maelle").withStyle(st -> st.withHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_ENTITY, new HoverEvent.EntityTooltipInfo(EntityType.PLAYER, maelle,
                        Component.literal("Maelle")))));
        // La forme d'un message de mort : « %1$s a été tué par %2$s », suivi d'un enfant.
        Component mort = Component.translatable("death.attack.player", nomMaelle, nomRobin)
                .append(Component.literal(" (").append(nomRobin).append(")"));
        Component vu = NameVisibility.mask(mort, id -> id.equals(robin));
        helper.assertTrue(vu != mort, "le message doit changer");
        helper.assertTrue(!vu.getString().contains("Robin"), "le vrai nom ne doit plus paraître : " + vu.getString());
        helper.assertTrue(vu.getString().contains("Maelle"), "le nom d'un joueur non masqué reste : " + vu.getString());
        helper.assertTrue(masque(vu), "« Inconnu masqué » doit le remplacer");
        helper.assertTrue(vu.getContents() instanceof TranslatableContents t && t.getKey().equals("death.attack.player"),
                "la clé du message reste");
        helper.assertTrue(NameVisibility.mask(mort, id -> false) == mort, "rien à cacher : le même objet");
        helper.assertTrue(NameVisibility.mask(null, id -> true) == null, "rien reste rien");
        helper.succeed();
    }

    /** Le nom du Tab que ce témoin a reçu en dernier pour {@code joueur}, ou vide s'il n'en a reçu aucun. */
    private static java.util.Optional<java.util.Optional<Component>> tab(List<Packet<?>> paquets, java.util.UUID joueur) {
        java.util.Optional<java.util.Optional<Component>> dernier = java.util.Optional.empty();
        for (Packet<?> p : paquets) {
            if (p instanceof ClientboundPlayerInfoUpdatePacket info
                    && info.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME)) {
                for (ClientboundPlayerInfoUpdatePacket.Entry e : info.entries()) {
                    if (e.profileId().equals(joueur)) {
                        dernier = java.util.Optional.of(java.util.Optional.ofNullable(e.displayName()));
                    }
                }
            }
        }
        return dernier;
    }

    /** Le nom de l'auteur des messages de joueur reçus. */
    private static List<Component> auteurs(List<Packet<?>> paquets) {
        List<Component> out = new ArrayList<>();
        for (Packet<?> p : paquets) {
            if (p instanceof ClientboundPlayerChatPacket chat) {
                out.add(chat.chatType().name());
            } else if (p instanceof ClientboundDisguisedChatPacket chat) {
                out.add(chat.chatType().name());
            }
        }
        return out;
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void tabChatEtMortCachentLeNomSaufPourLEquipe(GameTestHelper helper) {
        JoueurDeTest a = joueur(helper, "cg_cagoule", 1.5);
        JoueurDeTest t = joueur(helper, "cg_temoin2", 4.5);
        JoueurDeTest e = joueur(helper, "cg_equipe", 6.5);
        var liste = helper.getLevel().getServer().getPlayerList();
        // Le niveau d'opérateur par défaut du serveur de GameTest n'est pas 2 : l'entrée le dit elle-même.
        liste.getOps().add(new net.minecraft.server.players.ServerOpListEntry(e.joueur().getGameProfile(),
                NameVisibility.STAFF_LEVEL, false));
        liste.sendPlayerPermissionLevel(e.joueur());
        String vrai = a.joueur().getGameProfile().getName();
        List<Packet<?>> vusT = new ArrayList<>();
        List<Packet<?>> vusE = new ArrayList<>();
        List<Component> mortsT = new ArrayList<>();
        List<Component> mortsE = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(NameVisibility.seesRealNames(e.joueur()), "le témoin de l'équipe doit être niveau 2");
                    helper.assertTrue(!NameVisibility.seesRealNames(t.joueur()), "le témoin ordinaire n'est pas de l'équipe");
                    t.paquetsNomsRecus();
                    e.paquetsNomsRecus();
                    a.joueur().setItemSlot(EquipmentSlot.HEAD, cagoule());
                    a.joueur().doTick();
                })
                .thenWaitUntil(() -> {
                    vusT.addAll(t.paquetsNomsRecus());
                    vusE.addAll(e.paquetsNomsRecus());
                    var nomT = tab(vusT, a.uuid());
                    var nomE = tab(vusE, a.uuid());
                    helper.assertTrue(nomT.isPresent() && nomT.get().isPresent() && masque(nomT.get().get()),
                            "le Tab du témoin doit lire « Inconnu masqué » : " + nomT);
                    helper.assertTrue(nomE.isPresent() && (nomE.get().isEmpty() || !masque(nomE.get().get())),
                            "le Tab de l'équipe doit garder le vrai nom : " + nomE);
                })
                .thenExecute(() -> {
                    vusT.clear();
                    vusE.clear();
                    liste.broadcastChatMessage(PlayerChatMessage.unsigned(a.uuid(), "bonjour"), a.joueur(),
                            ChatType.bind(ChatType.CHAT, a.joueur()));
                })
                .thenWaitUntil(() -> {
                    vusT.addAll(t.paquetsNomsRecus());
                    vusE.addAll(e.paquetsNomsRecus());
                    List<Component> deT = auteurs(vusT);
                    List<Component> deE = auteurs(vusE);
                    helper.assertTrue(!deT.isEmpty() && !deE.isEmpty(), "les deux témoins doivent recevoir le message");
                    helper.assertTrue(masque(deT.get(0)) && !nomme(deT.get(0), vrai),
                            "le chat du témoin doit nommer « Inconnu masqué » : " + deT.get(0).getString());
                    helper.assertTrue(nomme(deE.get(0), vrai) && !masque(deE.get(0)),
                            "le chat de l'équipe doit garder le vrai nom : " + deE.get(0).getString());
                    helper.assertTrue(nomme(a.joueur().getDisplayName(), vrai),
                            "le serveur (journal) garde le vrai nom : " + a.joueur().getDisplayName().getString());
                })
                .thenExecute(() -> {
                    t.composantsRecus();
                    e.composantsRecus();
                    a.joueur().kill();
                })
                .thenWaitUntil(() -> {
                    mortsT.addAll(t.composantsRecus());
                    mortsE.addAll(e.composantsRecus());
                    helper.assertTrue(mortsT.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents k
                                    && k.getKey().startsWith("death.") && masque(c) && !nomme(c, vrai)),
                            "le message de mort du témoin doit nommer « Inconnu masqué » : "
                                    + mortsT.stream().map(Component::getString).toList());
                    helper.assertTrue(mortsE.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents k
                                    && k.getKey().startsWith("death.") && nomme(c, vrai) && !masque(c)),
                            "le message de mort de l'équipe doit garder le vrai nom : "
                                    + mortsE.stream().map(Component::getString).toList());
                })
                .thenExecute(() -> {
                    liste.getOps().remove(e.joueur().getGameProfile());
                    a.quitter();
                    t.quitter();
                    e.quitter();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPaquetSansJoueurMasqueResteLeMeme(GameTestHelper helper) {
        JoueurDeTest t = joueur(helper, "cg_temoin3", 3.5);
        var paquet = new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("x"), false);
        helper.assertTrue(MaskedNames.forViewer(t.joueur(), paquet) == paquet, "aucun masqué : le paquet passe tel quel");
        t.quitter();
        helper.succeed();
    }
}
