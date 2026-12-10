package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le sac de preuves (lot P1, tâche 7). Les gestes passent par le vrai chemin du serveur ({@code gameMode.useItem}, donc
 * l'événement de clic) ; les joueurs d'essai n'étant pas tiqués, la chaîne de garde est avancée par
 * {@code Inventory.tick}, le seul chemin du jeu vers {@code inventoryTick}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SacGameTests {

    private static final String LOT = "police_sac";

    private SacGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static ServerPlayer policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        return s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(x, 1, z)).joueur();
    }

    private static ServerPlayer citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return BlesseGameTests.joueur(s, nom, x, z).joueur();
    }

    private static ItemStack sacs(int n) {
        return new ItemStack(PoliceRegistry.EVIDENCE_BAG.get(), n);
    }

    private static void mains(ServerPlayer p, ItemStack principale, ItemStack seconde) {
        p.setItemInHand(InteractionHand.MAIN_HAND, principale);
        p.setItemInHand(InteractionHand.OFF_HAND, seconde);
    }

    /** Le clic droit du paquet, main principale. */
    private static void clic(ServerPlayer p, boolean accroupi) {
        p.setShiftKeyDown(accroupi);
        SoinsReservesGameTests.utiliser(p);
        p.setShiftKeyDown(false);
    }

    /** Scelle {@code contenu} par le geste et rend le sac scellé, qui reste en main principale. */
    private static ItemStack sceller(GameTestHelper helper, ServerPlayer police, ItemStack contenu) {
        mains(police, sacs(1), contenu);
        clic(police, false);
        ItemStack sac = police.getMainHandItem();
        helper.assertTrue(EvidenceBag.isSealed(sac) && police.getOffhandItem().isEmpty(), "scellé : " + sac.getTag());
        return sac;
    }

    private static int compte(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getInventory().countItem(item);
    }

    private static boolean journal(GameTestHelper helper, ServerPlayer auteur, PoliceAction action, String affaire) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream().anyMatch(e -> e.action() == action
                && auteur.getUUID().equals(e.author()) && e.detail().contains(affaire));
    }

    private static List<Component> infobulle(ItemStack sac) {
        List<Component> lignes = new ArrayList<>();
        sac.getItem().appendHoverText(sac, null, lignes, TooltipFlag.Default.NORMAL);
        return lignes;
    }

    private static boolean rouge(List<Component> lignes) {
        return lignes.stream().anyMatch(l -> TextColor.fromLegacyFormat(ChatFormatting.RED)
                .equals(l.getStyle().getColor()));
    }

    /** §7 du cahier : desceller, remettre un objet en main, tenter de sceller : refusé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSacDescelleLeReste(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "sa_desc", 2.5, 2.5);
            ItemStack sac = sceller(helper, p, new ItemStack(Items.DIAMOND, 5));
            String affaire = EvidenceBag.caseNumber(sac);
            helper.assertTrue(affaire.matches("\\d{4}-\\d{4,}"), "numéro AAAA-NNNN : " + affaire);
            helper.assertTrue(sac.getMaxStackSize() == 1, "un sac scellé ne s'empile pas");
            helper.assertTrue(journal(helper, p, PoliceAction.SEAL, affaire), "ligne SEAL au journal");

            clic(p, false);
            helper.assertTrue(EvidenceBag.isSealed(p.getMainHandItem()), "debout, un clic ne descelle pas");
            clic(p, true);
            helper.assertTrue(EvidenceBag.isUnsealed(sac) && p.getMainHandItem() == sac, "descellé, toujours en main");
            helper.assertTrue(compte(p, Items.DIAMOND) == 5, "les 5 diamants rendus : " + compte(p, Items.DIAMOND));
            helper.assertTrue(journal(helper, p, PoliceAction.UNSEAL, affaire), "ligne UNSEAL au journal");

            p.getInventory().clearContent();
            mains(p, sac, new ItemStack(Items.EMERALD, 3));
            clic(p, false);
            clic(p, true);
            helper.assertTrue(EvidenceBag.isUnsealed(p.getMainHandItem()) && p.getOffhandItem().getCount() == 3,
                    "un sac descellé ne se rescelle pas et ne rend plus rien : " + p.getOffhandItem());
            helper.assertTrue(compte(p, Items.DIAMOND) == 0 && compte(p, PoliceRegistry.EVIDENCE_BAG.get()) == 1,
                    "rien de créé");
            helper.assertTrue(EvidenceBag.seal(sac, new ItemStack(Items.EMERALD), p, "x", 0L).isEmpty(),
                    "seal refuse un sac descellé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un citoyen descelle : la ligne est rouge ; par un policier, elle ne l'est pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void descelleParUnCitoyenSeVoitEnRouge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "sa_rouge_p", 2.5, 2.5);
            ServerPlayer c = citoyen(s, "sa_rouge_c", 3.5, 2.5);
            ItemStack sac = sceller(helper, p, new ItemStack(Items.DIAMOND));
            helper.assertTrue(!rouge(infobulle(sac)), "scellé : rien en rouge");
            mains(p, ItemStack.EMPTY, ItemStack.EMPTY);
            mains(c, sac, ItemStack.EMPTY);
            clic(c, true);
            helper.assertTrue(EvidenceBag.isUnsealed(sac) && EvidenceBag.unsealedByOutsider(sac),
                    "descellé par un citoyen");
            helper.assertTrue(rouge(infobulle(sac)), "en rouge : " + infobulle(sac));
            helper.assertTrue(c.getName().getString().equals(EvidenceBag.unsealer(sac).name()), "son nom");
            helper.assertTrue(compte(c, Items.DIAMOND) == 1, "l'objet est à lui");

            ItemStack second = sceller(helper, p, new ItemStack(Items.EMERALD));
            clic(p, true);
            helper.assertTrue(EvidenceBag.isUnsealed(second) && !EvidenceBag.unsealedByOutsider(second)
                    && !rouge(infobulle(second)), "descellé par un policier : pas en rouge");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Policier, coffre, citoyen : deux entrées (le coffre n'en fait pas) ; un porteur masqué n'est pas nommé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laChaineNoteChaquePorteur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "sa_ch_p", 2.5, 2.5);
            ServerPlayer c = citoyen(s, "sa_ch_c", 3.5, 2.5);
            ServerPlayer m = citoyen(s, "sa_ch_m", 4.5, 2.5);
            ItemStack sac = sceller(helper, p, new ItemStack(Items.DIAMOND, 2));
            for (int i = 0; i < 5; i++) {
                p.getInventory().tick();
            }
            helper.assertTrue(EvidenceBag.custody(sac).size() == 1, "le scelleur : " + EvidenceBag.custody(sac));

            BlockPos place = new BlockPos(3, 1, 4);
            helper.setBlock(place, Blocks.CHEST);
            ChestBlockEntity coffre = (ChestBlockEntity) helper.getBlockEntity(place);
            coffre.setItem(0, sac);
            p.getInventory().clearContent();
            p.getInventory().tick();
            helper.assertTrue(EvidenceBag.custody(coffre.getItem(0)).size() == 1, "au coffre : rien de plus");

            ItemStack repris = coffre.removeItemNoUpdate(0);
            c.getInventory().setItem(20, repris);
            for (int i = 0; i < 5; i++) {
                c.getInventory().tick();
            }
            List<EvidenceBag.Custody> chaine = EvidenceBag.custody(repris);
            helper.assertTrue(chaine.size() == 2 && chaine.get(0).holder().equals(p.getUUID())
                    && chaine.get(1).holder().equals(c.getUUID()), "policier puis citoyen : " + chaine.size());

            m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new net.minecraft.resources.ResourceLocation(OneForAllSurvival.MODID, "cagoule"))));
            c.getInventory().clearContent();
            m.getInventory().setItem(20, repris);
            m.getInventory().tick();
            chaine = EvidenceBag.custody(repris);
            EvidenceBag.Custody masque = chaine.get(chaine.size() - 1);
            helper.assertTrue(chaine.size() == 3 && masque.masked() && masque.holder().equals(new UUID(0L, 0L)),
                    "masqué : ni nom ni identifiant");
            helper.assertTrue(!repris.getTag().toString().contains(m.getName().getString()), "son nom nulle part");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un citoyen et un faux joueur ne scellent pas ; en créatif, rien ne se recopie. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void scellerALaMainEstReserve(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer c = citoyen(s, "sa_res_c", 2.5, 2.5);
            JoueurDeTest recu = s.joueur("sa_res_d", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 4.5));
            ServerPlayer d = recu.joueur();
            for (ServerPlayer citoyen : List.of(c, d)) {
                mains(citoyen, sacs(2), new ItemStack(Items.DIAMOND, 4));
                recu.clesRecues();
                clic(citoyen, false);
                helper.assertTrue(citoyen.getMainHandItem().getCount() == 2 && !EvidenceBag.isSealed(
                        citoyen.getMainHandItem()) && citoyen.getOffhandItem().getCount() == 4, "rien ne bouge");
            }
            helper.assertTrue(recu.clesRecues().contains("message.oneforallsurvival.police_only"), "refus annoncé");

            ServerPlayer p = policier(s, "sa_res_p", 3.5, 2.5);
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(p.getUUID(), "[Automate]"));
            helper.assertTrue(EvidenceBag.seal(sacs(1), new ItemStack(Items.DIAMOND), faux, "x", 0L).isEmpty(),
                    "un faux joueur ne scelle pas");

            p.setGameMode(GameType.CREATIVE);
            mains(p, sacs(3), new ItemStack(Items.DIAMOND, 4));
            clic(p, false);
            helper.assertTrue(p.getMainHandItem().getCount() == 2 && !EvidenceBag.isSealed(p.getMainHandItem()),
                    "deux sacs vides restent : " + p.getMainHandItem());
            ItemStack scelle = p.getOffhandItem();
            helper.assertTrue(EvidenceBag.isSealed(scelle) && scelle.getCount() == 1
                    && EvidenceBag.contentCount(scelle) == 4, "un seul sac scellé, en seconde main : " + scelle);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ni argent ni sac dans un sac, même au fond d'une boîte : rien n'est pris et aucun numéro n'est consommé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void pasDArgentNiDeSacDansUnSac(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest recu = s.joueur("sa_arg", RoleBook.POLICE_ROLE_ID, new Vec3(2.5, 1, 2.5));
            ServerPlayer p = recu.joueur();
            ItemStack piece = new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new net.minecraft.resources.ResourceLocation(OneForAllSurvival.MODID, "gold_coin")), 3);
            ItemStack scelle = sceller(helper, p, new ItemStack(Items.DIAMOND));
            p.getInventory().clearContent();
            ItemStack boite = new ItemStack(Items.SHULKER_BOX);
            ListTag cases = new ListTag();
            CompoundTag une = scelle.save(new CompoundTag());
            une.putByte("Slot", (byte) 0);
            cases.add(une);
            CompoundTag bloc = new CompoundTag();
            bloc.put("Items", cases);
            boite.addTagElement("BlockEntityTag", bloc);

            int annee = Integer.parseInt(EvidenceBag.caseNumber(scelle).substring(0, 4));
            int avant = affairesPrises(helper, annee);
            for (ItemStack interdit : List.of(piece, sacs(1), scelle, boite)) {
                ItemStack copie = interdit.copy();
                mains(p, sacs(1), copie);
                clic(p, false);
                helper.assertTrue(!EvidenceBag.isSealed(p.getMainHandItem())
                        && ItemStack.matches(p.getOffhandItem(), interdit), "refusé : " + interdit);
            }
            helper.assertTrue(recu.clesRecues().containsAll(List.of("message.oneforallsurvival.police.bag.money",
                    "message.oneforallsurvival.police.bag.bag")), "les deux refus sont dits");
            helper.assertTrue(affairesPrises(helper, annee) == avant + 1, "aucun numéro d'affaire consommé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Prend un numéro d'affaire et rend son rang (le seul moyen de lire le compteur). */
    private static int affairesPrises(GameTestHelper helper, int annee) {
        String numero = CriminalRecords.get(helper.getLevel().getServer()).nextCaseNumber(annee);
        return Integer.parseInt(numero.substring(5));
    }

    /** L'objet revient tel quel (nom compris) ; inventaire plein, il tombe aux pieds, en créatif aussi. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void descellerRendLObjetOuLeLaisseAuxPieds(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "sa_rend", 2.5, 2.5);
            ItemStack objet = new ItemStack(Items.IRON_SWORD).setHoverName(Component.literal("Lame de Zoé"));
            objet.setDamageValue(17);
            sceller(helper, p, objet.copy());
            clic(p, true);
            helper.assertTrue(p.getInventory().items.stream().anyMatch(i -> ItemStack.matches(i, objet)),
                    "l'épée telle quelle dans l'inventaire");

            for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
                p.setGameMode(mode);
                p.getInventory().clearContent();
                ItemStack sac = sceller(helper, p, objet.copy());
                for (int i = 0; i < p.getInventory().items.size(); i++) {
                    if (p.getInventory().items.get(i) != sac) {
                        p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
                    }
                }
                p.getInventory().offhand.set(0, new ItemStack(Items.DIRT, 64));
                AABB autour = p.getBoundingBox().inflate(2);
                helper.getLevel().getEntitiesOfClass(ItemEntity.class, autour).forEach(ItemEntity::discard);
                clic(p, true);
                long tombees = helper.getLevel().getEntitiesOfClass(ItemEntity.class, autour).stream()
                        .filter(e -> ItemStack.matches(e.getItem(), objet)).count();
                helper.assertTrue(EvidenceBag.isUnsealed(sac) && tombees == 1,
                        mode + " : l'épée aux pieds, une fois : " + tombees);
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
