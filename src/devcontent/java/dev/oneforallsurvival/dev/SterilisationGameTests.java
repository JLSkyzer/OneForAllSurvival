package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;

import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.sterile.Sterility.DirtyLevel;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Instruments sales ou stériles (lot M5, tâche 6) : un instrument neuf est stérile, l'infobulle dit « Sale » ou
 * « Stérile », une pile sale ne s'empile pas avec une stérile, le marqueur chirurgical est un soin médical, la marque
 * ne change ni la recette ni le geste (F5), et un instrument sale multiplie le risque d'infection d'une plaie ouverte.
 * Les instruments sont ceux d'Hospitals quand le pack est là, l'objet d'essai {@code test_instrument} sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SterilisationGameTests {

    static final String LOT = "hopital_sterile";
    private static final ResourceLocation ESSAI = new ResourceLocation("oneforallsurvival", "test_instrument");
    private static final ResourceLocation MARQUEUR = new ResourceLocation("hospitals", "surgicalmarker");
    private static final String[] REELS = {"scalpel", "forceps", "retractor", "surgicalscissors", "surgicalmarker",
            "percussionhammer"};

    private SterilisationGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        InfectionDEssai.jamais();
        SoinsReservesGameTests.ranger();
        SoinsGameTests.apres(level);
    }

    /** L'objet d'essai, puis chaque instrument réel d'Hospitals s'il est là. */
    static List<ItemStack> instruments() {
        List<ItemStack> piles = new ArrayList<>();
        piles.add(new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI)));
        if (ModList.get().isLoaded("hospitals")) {
            for (String nom : REELS) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", nom));
                if (item != null && ForgeRegistries.ITEMS.containsKey(new ResourceLocation("hospitals", nom))) {
                    piles.add(new ItemStack(item));
                }
            }
        }
        return piles;
    }

    private static List<String> infobulle(ItemStack pile) {
        List<Component> lignes = new ArrayList<>();
        ForgeEventFactory.onItemTooltip(pile, null, lignes, TooltipFlag.NORMAL);
        List<String> cles = new ArrayList<>();
        for (Component c : lignes) {
            if (c.getContents() instanceof TranslatableContents t) {
                cles.add(t.getKey());
            }
        }
        return cles;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unInstrumentNeufEstSterile(GameTestHelper helper) {
        for (ItemStack pile : instruments()) {
            String nom = String.valueOf(ForgeRegistries.ITEMS.getKey(pile.getItem()));
            helper.assertTrue(Sterility.isInstrument(pile), nom + " est un instrument (tag surgical_instruments)");
            helper.assertTrue(!Sterility.isDirty(pile), nom + " neuf : stérile");
            helper.assertTrue(!Sterility.dirtyIn(pile.getTag()), nom + " neuf : aucune marque (NBT " + pile.getTag() + ")");
            helper.assertTrue(Sterility.infectionFactor(List.of(pile)) == DirtyLevel.CLEAN, nom + " : facteur propre");
        }
        helper.assertTrue(!Sterility.isInstrument(new ItemStack(net.minecraft.world.item.Items.STICK)),
                "un bâton n'est pas un instrument");
        ItemStack baton = new ItemStack(net.minecraft.world.item.Items.STICK);
        Sterility.markDirty(baton);
        helper.assertTrue(baton.getTag() == null && !Sterility.isDirty(baton), "on ne salit pas ce qui n'est pas un instrument");
        helper.succeed();
    }

    /** L'infobulle dit « Sale » ou « Stérile » (jamais les deux), et rien sur un objet ordinaire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unInstrumentSaleLeDit(GameTestHelper helper) {
        String sale = "tooltip.oneforallsurvival.sterility.dirty";
        String sterile = "tooltip.oneforallsurvival.sterility.clean";
        for (ItemStack pile : instruments()) {
            String nom = String.valueOf(ForgeRegistries.ITEMS.getKey(pile.getItem()));
            List<String> neuf = infobulle(pile);
            helper.assertTrue(neuf.contains(sterile) && !neuf.contains(sale), nom + " neuf : « Stérile » : " + neuf);
            ItemStack sali = pile.copy();
            Sterility.markDirty(sali);
            List<String> dit = infobulle(sali);
            helper.assertTrue(dit.contains(sale) && !dit.contains(sterile), nom + " sali : « Sale » : " + dit);
            Sterility.sterilise(sali);
            List<String> relave = infobulle(sali);
            helper.assertTrue(relave.contains(sterile) && !relave.contains(sale), nom + " stérilisé : « Stérile » : " + relave);
        }
        List<String> baton = infobulle(new ItemStack(net.minecraft.world.item.Items.STICK));
        helper.assertTrue(!baton.contains(sale) && !baton.contains(sterile), "un bâton ne dit rien : " + baton);
        helper.succeed();
    }

    /** Sale et stérile ne s'empilent pas ; deux sales, si ; stérilisé, il s'empile de nouveau comme un neuf. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void salesEtSterilesNeSEmpilentPas(GameTestHelper helper) {
        for (ItemStack neuf : instruments()) {
            String nom = String.valueOf(ForgeRegistries.ITEMS.getKey(neuf.getItem()));
            ItemStack sale = neuf.copy();
            Sterility.markDirty(sale);
            helper.assertTrue(!ItemStack.isSameItemSameTags(sale, neuf), nom + " : sale et stérile ne se fondent pas");
            ItemStack autreSale = neuf.copy();
            Sterility.markDirty(autreSale);
            helper.assertTrue(ItemStack.isSameItemSameTags(sale, autreSale), nom + " : deux sales sont identiques");
            Sterility.sterilise(sale);
            helper.assertTrue(!Sterility.dirtyIn(sale.getTag()) && ItemStack.isSameItemSameTags(sale, neuf),
                    nom + " : stérilisé, redevenu identique à un neuf (NBT " + sale.getTag() + " contre " + neuf.getTag() + ")");
        }
        // Dans un vrai inventaire : l'objet d'essai (qui s'empile) donne deux cases, pas une pile mêlée.
        ItemStack neuf = new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI), 3);
        ItemStack sale = new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI), 2);
        Sterility.markDirty(sale);
        helper.assertTrue(neuf.getMaxStackSize() > 2, "l'objet d'essai s'empile");
        JoueurDeTest j = joueur(new SoinsGameTests.Scene(helper), "st_inv", RoleBook.DEFAULT_ROLE_ID, 2.5);
        Inventory inv = j.joueur().getInventory();
        inv.clearContent();
        inv.add(neuf);
        inv.add(sale);
        int sterilesTotal = 0;
        int salesTotal = 0;
        int cases = 0;
        for (ItemStack c : inv.items) {
            if (c.is(ForgeRegistries.ITEMS.getValue(ESSAI))) {
                cases++;
                if (Sterility.isDirty(c)) {
                    salesTotal += c.getCount();
                } else {
                    sterilesTotal += c.getCount();
                }
            }
        }
        helper.assertTrue(cases == 2 && sterilesTotal == 3 && salesTotal == 2,
                "deux cases (3 stériles, 2 sales) : cases " + cases + ", stériles " + sterilesTotal + ", sales " + salesTotal);
        inv.clearContent();
        helper.succeed();
    }

    /**
     * Le marqueur chirurgical d'Hospitals est un soin médical : dans les deux données (tag {@code medical_care},
     * {@code medical_items/hospitals.json}), et, avec le pack, refusé à un citoyen comme les autres instruments.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMarqueurChirurgicalEstUnSoinMedical(GameTestHelper helper) {
        try {
            var ressources = helper.getLevel().getServer().getResourceManager();
            String tag = lire(ressources, new ResourceLocation("oneforallsurvival", "tags/items/medical_care.json"));
            String donnees = lire(ressources, new ResourceLocation("oneforallsurvival", "medical_items/hospitals.json"));
            helper.assertTrue(tag.contains("hospitals:surgicalmarker"), "le tag medical_care cite le marqueur");
            helper.assertTrue(donnees.contains("hospitals:surgicalmarker"), "medical_items le décrit");
            String instruments = lire(ressources, new ResourceLocation("oneforallsurvival", "tags/items/surgical_instruments.json"));
            helper.assertTrue(instruments.contains("hospitals:surgicalmarker"), "le tag surgical_instruments le cite");
            if (ModList.get().isLoaded("hospitals")) {
                ItemStack marqueur = new ItemStack(ForgeRegistries.ITEMS.getValue(MARQUEUR));
                helper.assertTrue(CareItems.get(marqueur).map(c -> c.level() == CareLevel.MEDICAL).orElse(false),
                        "le marqueur est un soin de niveau médical : " + CareItems.get(marqueur));
                JoueurDeTest citoyen = SoinsReservesGameTests.joueur(helper, "st_c", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 1.5));
                ServerPlayer p = citoyen.joueur();
                SoinsReservesGameTests.enMain(p, new ItemStack(ForgeRegistries.ITEMS.getValue(MARQUEUR), 2));
                citoyen.clesRecues();
                InteractionResult r = SoinsReservesGameTests.utiliser(p);
                helper.assertTrue(r == InteractionResult.FAIL, "un citoyen ne se sert pas du marqueur : " + r);
                helper.assertTrue(citoyen.clesRecues().stream().anyMatch(RoleGate.DOCTOR_ONLY_KEY::equals),
                        "il en est averti : réservé au médecin");
                JoueurDeTest medecin = SoinsReservesGameTests.joueur(helper, "st_m", RoleBook.DOCTOR_ROLE_ID, new Vec3(3.5, 1, 1.5));
                SoinsReservesGameTests.enMain(medecin.joueur(), new ItemStack(ForgeRegistries.ITEMS.getValue(MARQUEUR), 2));
                medecin.clesRecues();
                SoinsReservesGameTests.utiliser(medecin.joueur());
                helper.assertTrue(medecin.clesRecues().stream().noneMatch(RoleGate.DOCTOR_ONLY_KEY::equals),
                        "le médecin n'est pas refusé");
            }
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    private static String lire(net.minecraft.server.packs.resources.ResourceManager ressources, ResourceLocation id) {
        try (var in = ressources.getResourceOrThrow(new ResourceLocation(id.getNamespace(), id.getPath())).open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /**
     * F5 : la marque ne change ni l'objet, ni la recette (un ingrédient d'objet), ni le geste (attaque, animation,
     * taille de pile maximale).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unNBTNeCasseNiLaRecetteNiLeGeste(GameTestHelper helper) {
        for (ItemStack neuf : instruments()) {
            String nom = String.valueOf(ForgeRegistries.ITEMS.getKey(neuf.getItem()));
            ItemStack sale = neuf.copy();
            Sterility.markDirty(sale);
            helper.assertTrue(sale.getItem() == neuf.getItem() && ItemStack.isSameItem(sale, neuf), nom + " : même objet");
            helper.assertTrue(Ingredient.of(neuf.getItem()).test(sale) && Ingredient.of(neuf.getItem()).test(neuf),
                    nom + " : la recette accepte l'instrument sale");
            helper.assertTrue(sale.getAttributeModifiers(EquipmentSlot.MAINHAND).equals(neuf.getAttributeModifiers(EquipmentSlot.MAINHAND))
                    && sale.getUseAnimation() == neuf.getUseAnimation()
                    && sale.getMaxStackSize() == neuf.getMaxStackSize(), nom + " : même geste");
            helper.assertTrue(CareItems.get(sale).equals(CareItems.get(neuf)), nom + " : même soin chiffré");
            ItemStack relue = ItemStack.of(sale.save(new net.minecraft.nbt.CompoundTag()));
            helper.assertTrue(Sterility.isDirty(relue), nom + " : toujours sale après sauvegarde et relecture");
        }
        helper.succeed();
    }

    /** Le facteur lit le pire des instruments : un sale parmi des stériles, des piles vides, aucune pile. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leFacteurVientDeLaPileDInstruments(GameTestHelper helper) {
        ItemStack propre = new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI));
        ItemStack sale = propre.copy();
        Sterility.markDirty(sale);
        helper.assertTrue(Sterility.infectionFactor(List.of()) == DirtyLevel.CLEAN, "aucun instrument : propre");
        helper.assertTrue(Sterility.infectionFactor(List.of(propre, ItemStack.EMPTY)) == DirtyLevel.CLEAN, "stérile : propre");
        helper.assertTrue(Sterility.infectionFactor(List.of(propre, sale)) == DirtyLevel.DIRTY, "un sale suffit");
        helper.assertTrue(Sterility.infectionFactor(List.of(sale)).isDirty(), "isDirty");
        helper.succeed();
    }

    /**
     * Jet de 0,05, mains propres : au-dessus de la chance de base (0,02), sous celle d'un instrument sale (0,10). Sans
     * plaie ouverte, l'instrument ne compte pas.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unInstrumentSaleAugmenteLeRisque(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = joueur(s, "st_soi", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "st_pat", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            soignant.joueur().addEffect(new MobEffectInstance(MedicalRegistry.CLEAN_HANDS.get(), 6000));
            InfectionService.useRolls(() -> 0.05);

            plaie(p, EnumPlayerPart.LEFT_ARM);
            InfectionService.onTreatedOpenWound(soignant.joueur(), p, EnumPlayerPart.LEFT_ARM, false);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "instrument stérile : pas d'infection");
            InfectionService.onTreatedOpenWound(soignant.joueur(), p, EnumPlayerPart.LEFT_ARM);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "sans précision : le geste d'avant");

            InfectionService.onTreatedOpenWound(soignant.joueur(), p, EnumPlayerPart.LEFT_ARM,
                    Sterility.infectionFactor(List.of(salie())).isDirty());
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "instrument sale : infecté");
        } finally {
            InfectionDEssai.jamais();
            s.ranger();
        }
        helper.succeed();
    }

    private static ItemStack salie() {
        ItemStack pile = new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI));
        Sterility.markDirty(pile);
        return pile;
    }

    private static void plaie(ServerPlayer p, EnumPlayerPart part) {
        dev.oneforallsurvival.medical.FirstAidBody.set(p, part, 1f);
        BodyWounds.add(p, Wound.of(part, WoundKind.BLEED_LIGHT, p.server.overworld().getGameTime()));
    }
}
