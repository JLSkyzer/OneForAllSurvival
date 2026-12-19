package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.ConsolidationRules;
import dev.oneforallsurvival.medical.ConsolidationService;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.NaturalHealing;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La guérison naturelle (demande de Killian du 19/12/2026 : se soigner quasiment seul) : le saignement léger, les
 * infections, les fractures, la régénération lente, une nuit dormie, et les recettes de premiers secours sans ficelle.
 * Les délais sont ceux des réglages par défaut ({@code oneforallsurvival-medical.toml}).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class GuerisonNaturelleGameTests {

    private static final String SAIGNEMENT = "medecin_guerison_a";
    private static final String OS = "medecin_guerison_b";
    private static final String REGEN = "medecin_guerison_c";
    private static final String RECETTES = "medecin_guerison_d";
    private static final float EPS = 1e-3f;
    private static final long MINUTE = 1200L;
    private static final long TEMPS_DU_MONDE = 10_000_000L;

    private GuerisonNaturelleGameTests() {}

    /**
     * Le temps du monde d'essai est neuf (quelques minutes) : une fracture « vieille de deux heures » aurait un départ
     * négatif, ramené à zéro. Avant les lots A et B, avant que leurs essais ne démarrent (le délai d'un essai se compte
     * sur l'horloge du monde : la déplacer en plein lot ferait expirer les voisins), on avance l'horloge ; après le
     * lot, on la remet (sinon les vivres du monde d'essai rancissent, les jours se clôturent).
     */
    private static long horlogeAvant = -1L;

    private static void avancerLHorloge(ServerLevel level) {
        var donnees = level.getServer().getWorldData().overworldData();
        horlogeAvant = donnees.getGameTime();
        donnees.setGameTime(TEMPS_DU_MONDE);
    }

    private static void remettreLHorloge(ServerLevel level) {
        if (horlogeAvant >= 0L) {
            level.getServer().getWorldData().overworldData().setGameTime(horlogeAvant);
            horlogeAvant = -1L;
        }
    }

    @BeforeBatch(batch = SAIGNEMENT)
    public static void avantA(ServerLevel level) {
        avancerLHorloge(level);
    }

    @BeforeBatch(batch = OS)
    public static void avantB(ServerLevel level) {
        avancerLHorloge(level);
    }

    @AfterBatch(batch = SAIGNEMENT)
    public static void apresA(ServerLevel level) {
        InfectionDEssai.jamais();
        remettreLHorloge(level);
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = OS)
    public static void apresB(ServerLevel level) {
        FractureService.useRolls(null);
        remettreLHorloge(level);
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = REGEN)
    public static void apresC(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x) {
        InfectionDEssai.jamais();
        return SaignementGestesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x);
    }

    private static JoueurDeTest os(SoinsGameTests.Scene s, String nom, double x) {
        return FractureGameTests.joueur(s, nom, x);
    }

    private static long maintenant(ServerPlayer p) {
        return p.server.overworld().getGameTime();
    }

    private static Wound saignement(ServerPlayer p, EnumPlayerPart part) {
        return SaignementGameTests.saignements(p).stream().filter(w -> w.part() == part).findFirst().orElse(null);
    }

    private static void poserFracture(ServerPlayer p, EnumPlayerPart part, int drapeaux, long minutesDeja) {
        BodyWounds.add(p, new Wound(part, WoundKind.FRACTURE, maintenant(p) - minutesDeja * MINUTE, drapeaux, 0));
        FractureGameTests.rafraichir(p);
    }

    private static List<String> dossier(ServerPlayer p, String famille) {
        return MedicalRecords.get(p.server).lines(p.getUUID()).stream().map(l -> l.textKey())
                .filter(k -> k.contains("." + famille + ".")).toList();
    }

    private static void nuit(ServerPlayer p) {
        NaturalHealing.sleep(p);
    }

    // --- Saignements -----------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = SAIGNEMENT)
    public static void unSaignementLegerSArreteSeul(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_leger", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            int delai = MedicalConfig.bleedTimes().lightSeconds() * 20;
            helper.assertTrue(delai == 3000, "2 min 30 par défaut : " + delai);
            SaignementGameTests.tics(p, delai - 2);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_ARM) != null, "il coule encore à deux tics de la fin");
            SaignementGameTests.tics(p, 4);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_ARM) == null, "arrêté seul : " + BodyWounds.get(p));
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.bleeding.natural"), "le joueur le sait");
            helper.assertTrue(!p.hasEffect(MedicalRegistry.BLEEDING.get()), "l'icône Saignement part");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SAIGNEMENT, timeoutTicks = 200)
    public static void lesSaignementsImportantsDemandentUnSoin(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_grave", 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE);
            SaignementGameTests.saigne(p, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL);
            SaignementGameTests.tics(p, 3000 + 600);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_LEG) != null && saignement(p, EnumPlayerPart.BODY) != null,
                    "le grave de membre et l'interne ne s'arrêtent pas seuls : " + BodyWounds.get(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un premier secours ralentit l'hémorragie interne, le temps l'arrête ; sous garrot, le grave cesse après 15 min. */
    @GameTest(template = "test/plancher", batch = SAIGNEMENT, timeoutTicks = 200)
    public static void unPremierSecoursPuisLeTempsArretentLesGraves(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_interne", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            long maintenant = maintenant(p);
            int dix = 10 * (int) MINUTE;
            BodyWounds.add(p, new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, maintenant, dix - 2,
                    dev.oneforallsurvival.medical.BleedingRules.SLOWED));
            BodyWounds.add(p, new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE, maintenant - 15 * MINUTE - 3, 0,
                    dev.oneforallsurvival.medical.BleedingRules.TOURNIQUET));
            BodyWounds.add(p, new Wound(EnumPlayerPart.RIGHT_LEG, WoundKind.BLEED_SEVERE, maintenant - 10 * MINUTE, 0,
                    dev.oneforallsurvival.medical.BleedingRules.TOURNIQUET));
            BodyWounds.remove(p, w -> w.part() == EnumPlayerPart.LEFT_LEG);
            SaignementGameTests.tics(p, 1);
            helper.assertTrue(saignement(p, EnumPlayerPart.BODY) != null && saignement(p, EnumPlayerPart.RIGHT_LEG) != null,
                    "pas tout à fait à l'heure : " + BodyWounds.get(p));
            SaignementGameTests.tics(p, 5);
            helper.assertTrue(saignement(p, EnumPlayerPart.BODY) == null, "interne ralentie : arrêtée après 10 min");
            helper.assertTrue(saignement(p, EnumPlayerPart.RIGHT_LEG) != null, "garrot posé depuis 10 min : tient encore");
            BodyWounds.add(p, new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE, maintenant - 15 * MINUTE - 3, 0,
                    dev.oneforallsurvival.medical.BleedingRules.TOURNIQUET));
            SaignementGameTests.tics(p, 1);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_LEG) == null, "grave sous garrot : cessée après 15 min");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.bleeding.natural"), "dit");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Infections ------------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = SAIGNEMENT)
    public static void uneNuitChasseLInfectionLocale(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_nuit", 3.5);
            ServerPlayer p = j.joueur();
            InfectionGameTests.poserStade(p, EnumPlayerPart.LEFT_ARM, InfectionRules.Stage.LOCAL, 100);
            j.clesRecues();
            nuit(p);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "chassée par la nuit");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.natural"), "le joueur le sait");
            helper.assertTrue(dossier(p, "infection").stream().anyMatch(k -> k.endsWith(".healed")),
                    "au dossier : " + dossier(p, "infection"));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La fièvre et l'infection grave reculent d'un stade par nuit : trois nuits guérissent tout, sans médecin. */
    @GameTest(template = "test/plancher", batch = SAIGNEMENT)
    public static void uneNuitFaitReculerLaFievreEtLInfectionGrave(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_recul", 3.5);
            ServerPlayer p = j.joueur();
            InfectionGameTests.poserStade(p, EnumPlayerPart.RIGHT_LEG, InfectionRules.Stage.SEVERE, 5000);
            j.clesRecues();
            nuit(p);
            helper.assertTrue(InfectionGameTests.etat(p, EnumPlayerPart.RIGHT_LEG) != null
                    && InfectionGameTests.etat(p, EnumPlayerPart.RIGHT_LEG).stage() == InfectionRules.Stage.FEVER
                    && InfectionGameTests.etat(p, EnumPlayerPart.RIGHT_LEG).ticks() == 0,
                    "grave → fièvre : " + InfectionGameTests.etat(p, EnumPlayerPart.RIGHT_LEG));
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.eased"), "dit");
            nuit(p);
            helper.assertTrue(InfectionGameTests.etat(p, EnumPlayerPart.RIGHT_LEG).stage() == InfectionRules.Stage.LOCAL,
                    "fièvre → locale");
            nuit(p);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.RIGHT_LEG), "troisième nuit : guérie");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Par l'événement du jeu : seul celui qui dort assez longtemps guérit. */
    @GameTest(template = "test/plancher", batch = SAIGNEMENT, timeoutTicks = 200)
    public static void lEvenementDeFinDeNuitSoigneCeluiQuiDort(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest dort = citoyen(s, "gn_dort", 2.5);
            JoueurDeTest veille = citoyen(s, "gn_veille", 4.5);
            ServerPlayer p = dort.joueur();
            ServerPlayer q = veille.joueur();
            InfectionGameTests.poserStade(p, EnumPlayerPart.LEFT_ARM, InfectionRules.Stage.LOCAL, 10);
            InfectionGameTests.poserStade(q, EnumPlayerPart.LEFT_ARM, InfectionRules.Stage.LOCAL, 10);
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 10);
            long avant = FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow().sinceGameTime();
            p.startSleeping(helper.absolutePos(new BlockPos(2, 1, 2)));
            ObfuscationReflectionHelper.setPrivateValue(Player.class, p, 100, "f_36110_");
            helper.assertTrue(p.isSleepingLongEnough(), "endormi depuis assez longtemps");
            MinecraftForge.EVENT_BUS.post(new SleepFinishedTimeEvent(helper.getLevel(), 1000L, 1000L));
            p.stopSleeping();
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "celui qui dort est guéri");
            helper.assertTrue(InfectionService.infected(q, EnumPlayerPart.LEFT_ARM), "celui qui veille ne l'est pas");
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow().sinceGameTime()
                    == avant - 30 * MINUTE, "sa fracture avance de 30 minutes");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SAIGNEMENT)
    public static void uneInfectionLocaleSEffaceAvecLeTempsSiLaPlaieEstFermee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_propre", 3.5);
            ServerPlayer p = j.joueur();
            int dix = 10 * (int) MINUTE;
            InfectionGameTests.poserStade(p, EnumPlayerPart.LEFT_ARM, InfectionRules.Stage.LOCAL, dix - 3);
            InfectionGameTests.poserStade(p, EnumPlayerPart.RIGHT_ARM, InfectionRules.Stage.LOCAL, dix - 3);
            SaignementGameTests.saigne(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_LIGHT);
            j.clesRecues();
            InfectionGameTests.tics(p, 1);
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "pas encore");
            InfectionGameTests.tics(p, 5);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "plaie propre : effacée seule");
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.RIGHT_ARM), "plaie qui saigne : elle reste");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.natural"), "dit");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SAIGNEMENT)
    public static void uneInfectionGravePasseSeuleTresLentement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_lent", 3.5);
            ServerPlayer p = j.joueur();
            int trente = 30 * (int) MINUTE;
            InfectionGameTests.poserStade(p, EnumPlayerPart.BODY, InfectionRules.Stage.SEVERE, trente - 3);
            InfectionGameTests.tics(p, 1);
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.BODY), "30 minutes pas tout à fait écoulées");
            InfectionGameTests.tics(p, 5);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.BODY),
                    "après 30 minutes : passée, sans opération");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Fractures -------------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = OS)
    public static void uneFractureSeConsolideSeuleAuBoutDeDeuxHeures(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_os", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 120 - 1);
            ConsolidationService.tick(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_LEG).isPresent(), "119 minutes : toujours cassée");
            helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get()), "icône");
            BodyWounds.clear(p);
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 120);
            ConsolidationService.tick(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_LEG).isEmpty(), "120 minutes : consolidée seule");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.fracture.natural"), "le joueur le sait");
            helper.assertTrue(dossier(p, "fracture").stream().anyMatch(k -> k.endsWith(".healed")),
                    "au dossier : " + dossier(p, "fracture"));
            helper.assertTrue(!p.hasEffect(MedicalRegistry.FRACTURE.get()), "l'icône part");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = OS)
    public static void uneFractureCacheeGuerisSeuleSansDireFracture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_cachee", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            poserFracture(p, EnumPlayerPart.RIGHT_ARM, FractureRules.HIDDEN, 121);
            ConsolidationService.tick(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.RIGHT_ARM).isEmpty(), "guérie seule aussi");
            var cles = j.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.fracture.natural_hidden")
                    && !cles.contains("message.oneforallsurvival.fracture.natural"), "une douleur qui passe : " + cles);
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    /** L'opération n'est plus un passage obligé : une fracture ouverte se ressoude seule, quatre heures. */
    @GameTest(template = "test/plancher", batch = OS)
    public static void uneFractureOuverteGuerisSeuleTresLentement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_ouverte", 3.5);
            ServerPlayer p = j.joueur();
            poserFracture(p, EnumPlayerPart.LEFT_ARM, FractureRules.OPEN, 130);
            ConsolidationService.tick(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_ARM).isPresent(),
                    "ouverte, 130 minutes : toujours là (le fermée serait guérie)");
            BodyWounds.clear(p);
            poserFracture(p, EnumPlayerPart.LEFT_ARM, FractureRules.OPEN, 240);
            ConsolidationService.tick(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_ARM).isEmpty(), "240 minutes : guérie seule");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = OS)
    public static void uneNuitRaccourcitLaConsolidation(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_dodo", 3.5);
            ServerPlayer p = j.joueur();
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 10);
            poserFracture(p, EnumPlayerPart.RIGHT_LEG, 0, 100);
            long avant = FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow().sinceGameTime();
            nuit(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow().sinceGameTime()
                    == avant - 30 * MINUTE, "une nuit : 30 minutes de moins à attendre");
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.RIGHT_LEG).isEmpty(),
                    "100 minutes + une nuit : consolidée");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    /** Le plâtre ne fait qu'accélérer : 60 minutes au plus, jamais plus que la guérison naturelle qui restait. */
    @GameTest(template = "test/plancher", batch = OS)
    public static void lePlatreAccelereSansJamaisRalentir(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_platre", 3.5);
            ServerPlayer p = j.joueur();
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 5);
            poserFracture(p, EnumPlayerPart.RIGHT_LEG, 0, 100);
            FractureService.cast(p, EnumPlayerPart.LEFT_LEG, p);
            FractureService.cast(p, EnumPlayerPart.RIGHT_LEG, p);
            long now = maintenant(p);
            int platre = MedicalConfig.consolidationMinutes();
            long neuve = ConsolidationRules.remaining(FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow()
                    .sinceGameTime(), now, platre, 0, 0);
            long vieille = ConsolidationRules.remaining(FractureService.find(p, EnumPlayerPart.RIGHT_LEG).orElseThrow()
                    .sinceGameTime(), now, platre, 0, 0);
            helper.assertTrue(neuve == platre * MINUTE, "fracture récente : le plâtre prend 60 min, au lieu de 115 : " + neuve);
            helper.assertTrue(vieille <= 20 * MINUTE && vieille > 20 * MINUTE - 10, "fracture de 100 min : il reste les 20 min de la nature : " + vieille);
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = OS)
    public static void lePlatreEtLeSommeilSeCumulent(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = FractureGameTests.joueur(s, "gn_cumul", 3.5);
            ServerPlayer p = j.joueur();
            poserFracture(p, EnumPlayerPart.LEFT_LEG, 0, 0);
            FractureService.cast(p, EnumPlayerPart.LEFT_LEG, p);
            nuit(p);
            long reste = ConsolidationRules.remaining(FractureService.find(p, EnumPlayerPart.LEFT_LEG).orElseThrow()
                    .sinceGameTime(), maintenant(p), MedicalConfig.consolidationMinutes(), 0, 0);
            helper.assertTrue(Math.abs(reste - 30 * MINUTE) < 10, "plâtre et une nuit : 30 minutes restent : " + reste);
            nuit(p);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.LEFT_LEG).isEmpty(), "deux nuits : consolidée");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    // --- Régénération lente ----------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = REGEN)
    public static void laRegenerationRendDuSangAuxPartiesSainesSeulement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_regen", 3.5);
            ServerPlayer p = j.joueur();
            NaturalHealing.forget(p);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 1f);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_LEG, 1f);
            SaignementGameTests.saigne(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_LIGHT);
            InfectionGameTests.poserStade(p, EnumPlayerPart.LEFT_LEG, InfectionRules.Stage.LOCAL, 10);
            helper.assertTrue(NaturalHealing.step(p) == 1, "une seule partie monte");
            helper.assertTrue(Math.abs(SoinsGameTests.vie(j, EnumPlayerPart.LEFT_ARM) - 1.5f) < EPS, "le bras sain : +0,5");
            helper.assertTrue(Math.abs(SoinsGameTests.vie(j, EnumPlayerPart.RIGHT_ARM) - 1f) < EPS, "le bras qui saigne : non");
            helper.assertTrue(Math.abs(SoinsGameTests.vie(j, EnumPlayerPart.LEFT_LEG) - 1f) < EPS, "la jambe infectée : non");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = REGEN)
    public static void laRegenerationEstLenteEveilleeEtPlusViveAuLit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest eveille = citoyen(s, "gn_eveil", 2.5);
            JoueurDeTest couche = citoyen(s, "gn_lit", 4.5);
            ServerPlayer p = eveille.joueur();
            ServerPlayer q = couche.joueur();
            NaturalHealing.forget(p);
            NaturalHealing.forget(q);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(q, EnumPlayerPart.LEFT_ARM, 1f);
            q.startSleeping(helper.absolutePos(new BlockPos(4, 1, 2)));
            int attente = MedicalConfig.regenSeconds() * 20;
            for (int i = 0; i < attente / MedicalConfig.regenRestFactor() - 1; i++) {
                NaturalHealing.tick(p);
                NaturalHealing.tick(q);
            }
            helper.assertTrue(Math.abs(SoinsGameTests.vie(couche, EnumPlayerPart.LEFT_ARM) - 1f) < EPS, "pas encore");
            NaturalHealing.tick(q);
            helper.assertTrue(Math.abs(SoinsGameTests.vie(couche, EnumPlayerPart.LEFT_ARM) - 1.5f) < EPS,
                    "au lit : un pas au tiers du temps : " + SoinsGameTests.vie(couche, EnumPlayerPart.LEFT_ARM));
            helper.assertTrue(Math.abs(SoinsGameTests.vie(eveille, EnumPlayerPart.LEFT_ARM) - 1f) < EPS,
                    "éveillé : toujours rien au tiers du temps");
            for (int i = 0; i < attente - attente / MedicalConfig.regenRestFactor(); i++) {
                NaturalHealing.tick(p);
            }
            helper.assertTrue(Math.abs(SoinsGameTests.vie(eveille, EnumPlayerPart.LEFT_ARM) - 1f) < EPS, "éveillé : pas encore");
            NaturalHealing.tick(p);
            helper.assertTrue(Math.abs(SoinsGameTests.vie(eveille, EnumPlayerPart.LEFT_ARM) - 1.5f) < EPS,
                    "éveillé : un pas au bout de regenSeconds");
            q.stopSleeping();
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** « Blessé » n'est pas un cul-de-sac : la régénération ramène le joueur au-dessus du plancher. */
    @GameTest(template = "test/plancher", batch = REGEN)
    public static void unBlesseSeReleveParLaRegeneration(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_blesse", 3.5);
            ServerPlayer p = j.joueur();
            BlesseGameTests.poserAuPlancher(p);
            NaturalHealing.forget(p);
            helper.assertTrue(WoundEvents.isWounded(p), "au plancher : blessé");
            int pas = 0;
            while (WoundEvents.isWounded(p) && pas < 40) {
                NaturalHealing.step(p);
                pas++;
            }
            helper.assertTrue(!WoundEvents.isWounded(p), "relevé par la régénération en " + pas + " pas : "
                    + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = REGEN)
    public static void unCoupRecentOuLeVentreVideSuspendentLaRegeneration(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "gn_pause", 3.5);
            ServerPlayer p = j.joueur();
            NaturalHealing.forget(p);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            p.getFoodData().setFoodLevel(3);
            helper.assertTrue(NaturalHealing.step(p) == 0, "ventre vide : rien");
            p.getFoodData().setFoodLevel(20);
            helper.assertTrue(NaturalHealing.step(p) == 1, "rassasié : la partie monte");
            p.invulnerableTime = 0;
            BlesseGameTests.frapper(p, p.damageSources().generic(), 1f);
            float apres = SoinsGameTests.vie(j, EnumPlayerPart.LEFT_ARM);
            helper.assertTrue(NaturalHealing.step(p) == 0, "juste après un coup : rien");
            helper.assertTrue(Math.abs(SoinsGameTests.vie(j, EnumPlayerPart.LEFT_ARM) - apres) < EPS, "inchangée");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Recettes --------------------------------------------------------------------------------------------------

    private record Recette(String mod, String id, int quantite) {
    }

    private static final List<Recette> OUVERTES_A_TOUS = List.of(
            new Recette("oneforallsurvival", "oneforallsurvival:makeshift_bandage", 3),
            new Recette("firstaid", "firstaid:bandage", 2),
            new Recette("firstaid", "firstaid:plaster", 2),
            new Recette("marbledsfirstaid", "marbledsfirstaid:cloth", 2),
            new Recette("marbledsfirstaid", "marbledsfirstaid:bandaid", 3),
            new Recette("marbledsfirstaid", "marbledsfirstaid:bandages", 2),
            new Recette("marbledsfirstaid", "marbledsfirstaid:splint", 2),
            new Recette("hospitals", "hospitals:tqr", 4));

    /**
     * Les recettes de premiers secours rendent la quantité voulue, sans forme, sans ficelle : celles des autres mods
     * sont bien remplacées par les nôtres (même identifiant), et restent à la table, pas à la paillasse.
     */
    @GameTest(template = "test/plancher", batch = RECETTES)
    public static void lesRecettesDePremiersSecoursSontSansFicelleEtGenereuses(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        int vues = 0;
        for (Recette r : OUVERTES_A_TOUS) {
            if (!ModList.get().isLoaded(r.mod())) {
                continue;
            }
            vues++;
            ResourceLocation cle = new ResourceLocation(r.id());
            Recipe<?> recette = manager.byKey(cle).orElse(null);
            helper.assertTrue(recette != null, "recette absente : " + r.id());
            helper.assertTrue(recette instanceof ShapelessRecipe, r.id() + " : sans forme (la recette du mod d'origine "
                    + "a-t-elle été remplacée ?) " + recette.getClass().getSimpleName());
            ItemStack fait = recette.getResultItem(helper.getLevel().registryAccess());
            helper.assertTrue(fait.getCount() == r.quantite(), r.id() + " rend " + fait.getCount() + " au lieu de "
                    + r.quantite());
            for (var ing : recette.getIngredients()) {
                helper.assertTrue(!ing.test(new ItemStack(Items.STRING)), r.id() + " : plus de ficelle");
                helper.assertTrue(!ing.test(new ItemStack(Items.COBWEB)), r.id() + " : plus de toile d'araignée");
            }
            helper.assertTrue(BenchCatalog.current().byId(cle).isEmpty(),
                    r.id() + " doit rester à la table, pas à la paillasse");
        }
        helper.assertTrue(vues >= 3, "au moins la recette du mod et celles de First Aid : " + vues);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = RECETTES)
    public static void leBandageDeFirstAidSoigneJusquAuMaximum(GameTestHelper helper) {
        var bandage = BuiltInRegistries.ITEM.get(new ResourceLocation("firstaid", "bandage"));
        helper.assertTrue(bandage != Items.AIR, "First Aid présent");
        var soin = CareItems.get(new ItemStack(bandage));
        helper.assertTrue(soin.isPresent() && Math.abs(soin.get().capFraction() - 1f) < EPS,
                "plafond du bandage de First Aid : 100 % : " + soin);
        helper.succeed();
    }
}
