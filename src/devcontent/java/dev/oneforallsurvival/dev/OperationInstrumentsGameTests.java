package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.WoundKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les instruments de l'opération (lot M5, tâche 9) : ils sortent sales, un instrument sale augmente le risque
 * d'infection, l'infection grave s'opère, une opération abandonnée se reprend au début, et les trois opérations des
 * données sont chargées (jouées avec les vrais instruments quand le pack est là).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class OperationInstrumentsGameTests {

    static final String LOT_SALE = "hopital_operation_sale";
    static final String LOT_RISQUE = "hopital_operation_risque";
    static final String LOT_INFECTION = "hopital_operation_infection";
    static final String LOT_REPRISE = "hopital_operation_reprise";
    static final String LOT_VRAIES = "hopital_operation_vraies";

    private OperationInstrumentsGameTests() {}

    @AfterBatch(batch = LOT_SALE)
    public static void apresSale(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_RISQUE)
    public static void apresRisque(ServerLevel level) {
        InfectionService.useRolls(null);
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_INFECTION)
    public static void apresInfection(ServerLevel level) {
        InfectionService.useRolls(null);
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_REPRISE)
    public static void apresReprise(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_VRAIES)
    public static void apresVraies(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    private static int compter(JoueurDeTest j, Item objet, boolean sale) {
        Inventory sac = j.joueur().getInventory();
        int total = 0;
        for (int i = 0; i < sac.getContainerSize(); i++) {
            ItemStack pile = sac.getItem(i);
            if (pile.is(objet) && Sterility.isDirty(pile) == sale) {
                total += pile.getCount();
            }
        }
        return total;
    }

    @GameTest(template = "test/plancher", batch = LOT_SALE)
    public static void lesInstrumentsDeviennentSales(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            // Un objet qui n'est ni instrument ni étape : ignoré, ni geste ni erreur.
            OperationGameTests.manier(helper, med, new ItemStack(Items.DIRT));
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 0 && med.gestesOperationRecus().isEmpty(),
                    "la terre est ignorée");
            ItemStack propre = OperationGameTests.instrument();
            OperationGameTests.manier(helper, med, propre);
            helper.assertTrue(Sterility.isDirty(med.joueur().getMainHandItem()), "l'instrument sort sale");
        }).thenExecuteAfter(12, () -> {
            // Le même, au mauvais moment (assez tard pour ne pas passer pour un doublon du même clic) : il compte comme une erreur et reste sale.
            med.joueur().getInventory().clearContent();
            ItemStack pile = OperationGameTests.instrument();
            pile.setCount(3);
            OperationGameTests.manier(helper, med, pile);
            Item objet = OperationGameTests.instrument().getItem();
            helper.assertTrue(compter(med, objet, true) == 1 && compter(med, objet, false) == 2,
                    "d'une pile de trois, un seul passe sale : " + compter(med, objet, true) + " / "
                            + compter(med, objet, false));
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_RISQUE, timeoutTicks = 200)
    public static void unInstrumentSaleAugmenteLeRisqueDInfection(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            med.joueur().addEffect(new MobEffectInstance(MedicalRegistry.CLEAN_HANDS.get(), 6000));
            // Entre le risque d'une opération propre (2 %) et celui d'un instrument sale (10 %).
            InfectionService.useRolls(() -> 0.05);
            operer(helper, med, pat, OperationGameTests.instrument());
            helper.assertTrue(!InfectionService.infected(pat.joueur(), EnumPlayerPart.BODY), "propre : pas d'infection");
            ItemStack sale = OperationGameTests.instrument();
            Sterility.markDirty(sale);
            operer(helper, med, pat, sale);
            helper.assertTrue(InfectionService.infected(pat.joueur(), EnumPlayerPart.BODY), "sale : infecté");
        }).thenSucceed();
    }

    private static void operer(GameTestHelper helper, JoueurDeTest med, JoueurDeTest pat, ItemStack premier) {
        OperationGameTests.hemorragie(pat.joueur());
        OperationGameTests.commencer(helper, med, pat);
        OperationGameTests.manier(helper, med, premier);
        OperationGameTests.manier(helper, med, new ItemStack(Items.STICK));
        OperationGameTests.manier(helper, med, new ItemStack(Items.FLINT));
        helper.assertTrue(!OperationService.isPatient(pat.uuid()), "opération finie");
    }

    @GameTest(template = "test/plancher", batch = LOT_INFECTION)
    public static void lInfectionGraveSOpere(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            InfectionService.useRolls(() -> 0.999);
            InfectionRules.State fraiche = InfectionRules.State.fresh();
            OperationGameTests.blesser(pat.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.INFECTION, fraiche.a(),
                    fraiche.b());
            OperationGameTests.allonger(helper, pat);
            med.clesRecues();
            OperationGameTests.cliquerMachine(helper, med);
            helper.assertTrue(med.clesRecues().contains(OperationGameTests.KEY + "not_needed"),
                    "une infection locale ne s'opère pas");
            InfectionRules.State grave = new InfectionRules.State(InfectionRules.Stage.SEVERE, 0, 0, 0);
            dev.oneforallsurvival.medical.BodyWounds.remove(pat.joueur(), w -> w.kind() == WoundKind.INFECTION);
            OperationGameTests.blesser(pat.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.INFECTION, grave.a(), grave.b());
            OperationGameTests.cliquerMachine(helper, med);
            pat.envoyer(new dev.oneforallsurvival.hospital.surgery.OperationPackets.Consent(true));
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
            helper.assertTrue(!OperationService.isPatient(pat.uuid())
                    && !InfectionService.infected(pat.joueur(), EnumPlayerPart.LEFT_ARM), "l'infection grave est soignée");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_REPRISE, timeoutTicks = 300)
    public static void uneOperationAbandonneeSeReprendAuDebut(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationService.useTimeouts(20, null);
            OperationGameTests.commencer(helper, med, pat);
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
            net.minecraft.world.phys.Vec3 loin = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 1, 40.5));
            med.joueur().teleportTo(loin.x, loin.y, loin.z);
        }).thenExecuteAfter(40, () -> {
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "abandonnée");
            net.minecraft.world.phys.Vec3 pres = helper.absoluteVec(OperationGameTests.MEDECIN);
            med.joueur().teleportTo(pres.x, pres.y, pres.z);
        }).thenExecuteAfter(5, () -> {
            OperationService.useTimeouts(null, null);
            OperationGameTests.commencer(helper, med, pat);
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 0, "on recommence à la première étape");
        }).thenSucceed();
    }

    /** Les données : les trois opérations sont chargées ; avec le pack, la première se joue avec les vrais instruments. */
    @GameTest(template = "test/plancher", batch = LOT_VRAIES)
    public static void lesTroisOperationsDesDonnees(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        List<OperationType> types = OperationTypes.all();
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            helper.assertTrue(types.size() == 3 && types.get(0).treats() == OperationType.Treats.INTERNAL_BLEEDING,
                    "trois opérations, l'hémorragie d'abord : " + types);
            List<ResourceLocation> etapes = types.get(0).steps();
            if (etapes.stream().anyMatch(id -> !ForgeRegistries.ITEMS.containsKey(id))) {
                return;
            }
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            for (ResourceLocation id : etapes) {
                ItemStack outil = new ItemStack(ForgeRegistries.ITEMS.getValue(id));
                helper.assertTrue(Sterility.isInstrument(outil), id + " est un instrument");
                med.joueur().getInventory().clearContent();
                OperationGameTests.manier(helper, med, outil);
            }
            helper.assertTrue(!OperationService.isPatient(pat.uuid())
                    && !OperationGameTests.aBlessure(pat.joueur(), WoundKind.BLEED_INTERNAL), "opération réelle réussie");
        }).thenSucceed();
    }
}
