package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.evidence.BloodSampleItem;
import dev.oneforallsurvival.police.evidence.BloodStains;
import dev.oneforallsurvival.police.evidence.SwabService;
import dev.oneforallsurvival.police.evidence.UvLampItem;
import dev.oneforallsurvival.police.evidence.UvLampService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les preuves de sang (lot P4, feature 55) : un blessé qui saigne laisse des taches, la lampe UV les montre à son seul
 * porteur, l'écouvillon les prélève une fois pour un policier, et l'échantillon ne porte ni nom ni groupe.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PreuvesSangGameTests {

    private static final String LOT = "police_sang";
    private static final ResourceLocation MONDE = new ResourceLocation("minecraft", "overworld");

    private PreuvesSangGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        BloodStains.get(level.getServer()).clear();
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static BloodStains registre(GameTestHelper helper) {
        return BloodStains.get(helper.getLevel().getServer());
    }

    private static ItemStack lampe(int fe) {
        ItemStack lamp = new ItemStack(PoliceRegistry.UV_LAMP.get());
        ItemBattery.store(lamp, fe, PoliceConfig.uvLampCapacity());
        return lamp;
    }

    private static JoueurDeTest policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = MenottesGameTests.joueur(s, nom, RoleBook.POLICE_ROLE_ID, x, z);
        j.joueur().setGameMode(GameType.SURVIVAL);
        return j;
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = MenottesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x, z);
        j.joueur().setGameMode(GameType.SURVIVAL);
        return j;
    }

    /** Une tache fraîche sur ce bloc du sol. */
    private static BlockPos tache(GameTestHelper helper, BlockPos relatif) {
        BlockPos sol = helper.absolutePos(relatif);
        long now = helper.getLevel().getGameTime();
        registre(helper).add(MONDE, sol, now, System.currentTimeMillis(), now);
        return sol;
    }

    private static List<ClientboundLevelParticlesPacket> poussieres(JoueurDeTest j) {
        return j.particulesRecues().stream().filter(p -> p.getParticle() instanceof DustParticleOptions).toList();
    }

    private static boolean pres(ClientboundLevelParticlesPacket p, BlockPos sol) {
        return Math.abs(p.getX() - (sol.getX() + 0.5)) < 0.5 && Math.abs(p.getZ() - (sol.getZ() + 0.5)) < 0.5
                && Math.abs(p.getY() - (sol.getY() + 1.02)) < 0.05;
    }

    private static boolean journal(ServerPlayer auteur, PoliceAction action) {
        return PoliceJournal.get(auteur.server).all().stream()
                .anyMatch(e -> e.action() == action && auteur.getUUID().equals(e.author()));
    }

    // --- Les taches ------------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSaignementLaisseDesTaches(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer blesse = BlesseGameTests.joueur(s, "ps_b1", 3.5, 3.5).joueur();
            SaignementGameTests.saigne(blesse, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            SaignementGameTests.tics(blesse, 45);
            var vues = registre(helper).near(MONDE, blesse.getX(), blesse.getY(), blesse.getZ(), 3,
                    helper.getLevel().getGameTime());
            helper.assertTrue(!vues.isEmpty(), "une tache sous le blessé : " + registre(helper).size());
            helper.assertTrue(vues.stream().noneMatch(v -> v.sampled()), "pas encore prélevée");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sousGarrotOuATerreAucuneTache(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer garrot = BlesseGameTests.joueur(s, "ps_b2", 3.5, 3.5).joueur();
            BodyWounds.add(garrot, new Wound(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE,
                    garrot.serverLevel().getGameTime(), 0, BleedingRules.TOURNIQUET));
            int avant = registre(helper).size();
            SaignementGameTests.tics(garrot, 60);
            helper.assertTrue(registre(helper).size() == avant, "garrot : aucune tache");
            BodyWounds.clear(garrot);
            SaignementGameTests.saigne(garrot, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "ps_a2", 6.5, 6.5).joueur();
            ATerreGameTests.coupMortel(helper, agresseur, garrot);
            int apresChute = registre(helper).size();
            SaignementGameTests.tics(garrot, 60);
            helper.assertTrue(registre(helper).size() == apresChute, "à terre : aucune tache de plus");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneTachePerimeeNEstPlusLue(GameTestHelper helper) {
        BlockPos sol = tache(helper, new BlockPos(3, 0, 3));
        long now = helper.getLevel().getGameTime();
        int fin = PoliceConfig.bloodStainMinutes() * 60 * 20;
        helper.assertTrue(registre(helper).at(MONDE, sol, now + fin).isPresent(), "encore là au dernier tic");
        helper.assertTrue(registre(helper).at(MONDE, sol, now + fin + 1).isEmpty(), "effacée après le délai");
        helper.succeed();
    }

    // --- La lampe --------------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laLampeMontreLesTachesAuSeulPorteur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos sol = tache(helper, new BlockPos(3, 0, 5));
            JoueurDeTest porteur = citoyen(s, "ps_p3", 3.5, 3.5);
            JoueurDeTest voisin = citoyen(s, "ps_v3", 4.5, 3.5);
            porteur.joueur().setItemInHand(InteractionHand.MAIN_HAND, lampe(500));
            porteur.particulesRecues();
            voisin.particulesRecues();
            int n = UvLampService.reveal(porteur.joueur());
            helper.assertTrue(n >= 1, "la tache est dans le rayon");
            helper.assertTrue(poussieres(porteur).stream().anyMatch(p -> pres(p, sol)),
                    "le porteur voit la tache sur son bloc");
            helper.assertTrue(poussieres(voisin).isEmpty(), "le voisin ne voit rien");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void horsDuRayonOuLampeVideRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos loin = tache(helper, new BlockPos(3, 0, 5 + PoliceConfig.uvLampRadius() + 2));
            JoueurDeTest porteur = citoyen(s, "ps_p4", 3.5, 3.5);
            porteur.joueur().setItemInHand(InteractionHand.MAIN_HAND, lampe(500));
            porteur.particulesRecues();
            UvLampService.reveal(porteur.joueur());
            helper.assertTrue(poussieres(porteur).stream().noneMatch(p -> pres(p, loin)),
                    "une tache hors du rayon n'est pas montrée");
            porteur.joueur().setItemInHand(InteractionHand.MAIN_HAND, lampe(0));
            helper.assertTrue(UvLampService.held(porteur.joueur()).isEmpty(), "une lampe vide n'éclaire pas");
            porteur.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PoliceRegistry.SWAB.get()));
            helper.assertTrue(UvLampService.held(porteur.joueur()).isEmpty(), "ce n'est pas une lampe");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laLampeConsommeALaSeconde(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = citoyen(s, "ps_p5", 3.5, 3.5).joueur();
            ItemStack lamp = lampe(100);
            p.setItemInHand(InteractionHand.OFF_HAND, lamp);
            p.tickCount = 20;
            UvLampService.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
            helper.assertTrue(UvLampItem.stored(p.getOffhandItem()) == 100 - PoliceConfig.uvLampDrainPerSecond(),
                    "5 FE de moins : " + UvLampItem.stored(p.getOffhandItem()));
            p.tickCount = 30;
            UvLampService.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
            helper.assertTrue(UvLampItem.stored(p.getOffhandItem()) == 100 - PoliceConfig.uvLampDrainPerSecond(),
                    "rien entre deux secondes");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- Le prélèvement --------------------------------------------------------------------------------------------

    private static ItemStack echantillon(ServerPlayer p) {
        for (ItemStack st : p.getInventory().items) {
            if (st.is(PoliceRegistry.BLOOD_SAMPLE.get())) {
                return st;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void equiper(ServerPlayer p, boolean avecLampe) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PoliceRegistry.SWAB.get(), 3));
        p.setItemInHand(InteractionHand.OFF_HAND, avecLampe ? lampe(500) : ItemStack.EMPTY);
        p.getCooldowns().removeCooldown(PoliceRegistry.SWAB.get());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePolicierPreleveUneFoisSansNom(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos sol = tache(helper, new BlockPos(3, 0, 5));
            JoueurDeTest flic = policier(s, "ps_Policier6", 3.5, 3.5);
            ServerPlayer p = flic.joueur();
            equiper(p, true);
            helper.assertTrue(SwabService.take(p, p.getMainHandItem(), sol), "le prélèvement réussit");
            ItemStack e = echantillon(p);
            helper.assertTrue(!e.isEmpty() && BloodSampleItem.when(e) != null, "un échantillon daté");
            helper.assertTrue(BloodSampleItem.place(e).equals(sol), "au lieu prélevé");
            helper.assertTrue(p.getMainHandItem().getCount() == 2, "un écouvillon consommé");
            long approx = BloodSampleItem.when(e);
            helper.assertTrue(approx % (PoliceConfig.bloodSampleRoundMinutes() * 60_000L) == 0, "heure arrondie");
            String texte = e.getTag().toString();
            helper.assertTrue(!texte.contains("Policier6") && !texte.toLowerCase().contains("uuid")
                    && !texte.toLowerCase().contains("group"), "ni nom ni groupe : " + texte);
            helper.assertTrue(journal(p, PoliceAction.SAMPLE), "au journal");
            p.getCooldowns().removeCooldown(PoliceRegistry.SWAB.get());
            helper.assertTrue(!SwabService.take(p, p.getMainHandItem(), sol), "une seule fois par tache");
            helper.assertTrue(p.getMainHandItem().getCount() == 2, "et rien n'est consommé au refus");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCivilSansLampeOuAterreNePreleveRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos sol = tache(helper, new BlockPos(3, 0, 5));
            JoueurDeTest civil = citoyen(s, "ps_c7", 3.5, 3.5);
            equiper(civil.joueur(), true);
            helper.assertTrue(!SwabService.take(civil.joueur(), civil.joueur().getMainHandItem(), sol),
                    "un civil ne prélève pas");
            helper.assertTrue(echantillon(civil.joueur()).isEmpty(), "aucun échantillon");
            JoueurDeTest flic = policier(s, "ps_f7", 4.5, 3.5);
            equiper(flic.joueur(), false);
            flic.messagesRecus();
            helper.assertTrue(!SwabService.take(flic.joueur(), flic.joueur().getMainHandItem(), sol),
                    "sans lampe, rien à voir");
            helper.assertTrue(echantillon(flic.joueur()).isEmpty() && flic.joueur().getMainHandItem().getCount() == 3,
                    "ni échantillon ni écouvillon perdu");
            JoueurDeTest atterre = policier(s, "ps_t7", 2.5, 3.5);
            equiper(atterre.joueur(), true);
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "ps_a7", 6.5, 6.5).joueur();
            BlesseGameTests.sansProtectionDEntree(atterre.joueur());
            ATerreGameTests.coupMortel(helper, agresseur, atterre.joueur());
            helper.assertTrue(!SwabService.take(atterre.joueur(), atterre.joueur().getMainHandItem(), sol),
                    "à terre, rien");
            helper.assertTrue(registre(helper).at(MONDE, sol, helper.getLevel().getGameTime()).orElseThrow().sampled()
                    == false, "la tache n'a pas été marquée prélevée");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEchantillonSeScelleEnSacDePreuves(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos sol = tache(helper, new BlockPos(3, 0, 5));
            ServerPlayer p = policier(s, "ps_f8", 3.5, 3.5).joueur();
            equiper(p, true);
            SwabService.take(p, p.getMainHandItem(), sol);
            ItemStack sac = EvidenceBag.seal(new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()), echantillon(p).copy(), p,
                    "2026-9100", 1L);
            helper.assertTrue(EvidenceBag.isSealed(sac) && EvidenceBag.contentCount(sac) == 1
                    && EvidenceBag.caseNumber(sac).equals("2026-9100"), "scellé avec son numéro d'affaire : " + sac);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
