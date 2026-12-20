package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BleedingService;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'hémorragie (lot M4, tâche 2) : ce qui fait saigner, ce que le saignement retire et à quelle partie, et qu'il ne tue
 * jamais. Les coups précis passent par les coupures d'essai {@code test_cut_<partie>}, causes listées à une seule partie.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SaignementGameTests {

    private static final String LOT = "medecin_saignement";
    private static final String SUITE = "medecin_saignement_suite";
    private static final float EPS = 1e-3f;

    private SaignementGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = SUITE)
    public static void apresSuite(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    static DamageSource coupure(ServerPlayer p, EnumPlayerPart part) {
        return BlesseGameTests.type(p, ResourceKey.create(Registries.DAMAGE_TYPE,
                new ResourceLocation("oneforallsurvival", "test_cut_" + part.name().toLowerCase(Locale.ROOT))));
    }

    static void couper(GameTestHelper helper, ServerPlayer p, EnumPlayerPart part, float points) {
        helper.assertTrue(BlesseGameTests.frapper(p, coupure(p, part), points), "la coupure doit porter : " + part);
    }

    static List<Wound> saignements(ServerPlayer p) {
        return BodyWounds.get(p).stream().filter(w -> w.kind().family() == WoundKind.Family.BLEEDING).toList();
    }

    private static String resume(ServerPlayer p) {
        return saignements(p).stream().map(w -> w.part() + ":" + w.kind()).toList().toString();
    }

    static void saigne(ServerPlayer p, EnumPlayerPart part, WoundKind kind) {
        BodyWounds.add(p, Wound.of(part, kind, p.serverLevel().getGameTime()));
    }

    static void tics(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) {
            BleedingService.tick(p);
        }
    }

    private static float[] vies(ServerPlayer p) {
        float[] out = new float[EnumPlayerPart.VALUES.length];
        List<PartState> parts = FirstAidBody.parts(p);
        for (int i = 0; i < out.length; i++) {
            out[i] = parts.get(i).current();
        }
        return out;
    }

    private static boolean memes(float[] a, float[] b) {
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > EPS) {
                return false;
            }
        }
        return true;
    }

    private static void remettre(ServerPlayer p) {
        BodyWounds.clear(p);
        BlesseGameTests.soigner(p);
    }

    /** Après un coup, chaque partie touchée assez fort saigne, du genre que donnent les seuils, et aucune autre. */
    private static void verifier(GameTestHelper helper, ServerPlayer p, float[] avant, String cas) {
        float[] apres = vies(p);
        EnumPlayerPart[] parts = EnumPlayerPart.VALUES;
        var seuils = new BleedingRules.Thresholds(3f, 4f, 4f);
        int attendus = 0;
        for (int i = 0; i < parts.length; i++) {
            var attendu = BleedingRules.classify(parts[i], avant[i] - apres[i], true, seuils);
            var vu = BodyWounds.of(p, parts[i]).stream().findFirst().map(Wound::kind);
            helper.assertTrue(attendu.equals(vu), cas + " " + parts[i] + " a perdu " + (avant[i] - apres[i])
                    + " : attendu " + attendu + ", vu " + vu);
            attendus += attendu.isPresent() ? 1 : 0;
        }
        helper.assertTrue(attendus > 0, cas + " : aucune partie assez touchée, l'essai ne prouve rien "
                + BlesseGameTests.corps(p));
    }

    // --- Ce qui fait saigner ---------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupFortFaitSaigner(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "sg_fort", 3.5, 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            couper(helper, p, EnumPlayerPart.LEFT_ARM, 4f);
            helper.assertTrue(resume(p).equals("[LEFT_ARM:BLEED_SEVERE]"), "bras vidé : " + resume(p));
            helper.assertTrue(j.clesRecues().stream()
                    .filter("message.oneforallsurvival.bleed_severe.begin"::equals).count() == 1, "dit une fois");
            couper(helper, p, EnumPlayerPart.HEAD, 3f);
            couper(helper, p, EnumPlayerPart.RIGHT_LEG, 3f);
            helper.assertTrue(resume(p).equals("[LEFT_ARM:BLEED_SEVERE, HEAD:BLEED_LIGHT, RIGHT_LEG:BLEED_LIGHT]"),
                    "tête et jambe légères : " + resume(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesArmesLesMobsEtLesFlechesFontSaigner(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_armes", 3.5, 3.5).joueur();
            ServerPlayer autre = BlesseGameTests.joueur(s, "sg_agr", 5.5, 3.5).joueur();
            Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
            zombie.moveTo(helper.absoluteVec(new Vec3(4.5, 1, 3.5)));
            zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(12.0);
            float[] avant = vies(p);
            p.invulnerableTime = 0;
            // Un mob met à terre quand le coup vide la tête ou le torse (partie tirée au hasard) et un joueur à terre ne
            // saigne pas : le réglage mobKnockout est coupé le temps du coup (ce test mesure le saignement).
            helper.assertTrue(MobATerreGameTests.sansKoDeMob(() -> zombie.doHurtTarget(p)), "le zombie frappe");
            verifier(helper, p, avant, "zombie");

            remettre(p);
            avant = vies(p);
            // 3,9 et pas plus : un coup d'un joueur mortel (la tête a 4 points) met à terre, et un joueur à terre ne
            // saigne pas ; First Aid choisit la partie au hasard.
            helper.assertTrue(BlesseGameTests.avecJcJ(helper,
                    () -> BlesseGameTests.frapper(p, p.damageSources().playerAttack(autre), 3.9f)), "l'épée porte");
            verifier(helper, p, avant, "épée d'un joueur");

            remettre(p);
            avant = vies(p);
            Arrow fleche = new Arrow(helper.getLevel(), p.getX(), p.getY() + 1, p.getZ());
            helper.assertTrue(BlesseGameTests.frapper(p, p.damageSources().arrow(fleche, null), 8f), "la flèche porte");
            verifier(helper, p, avant, "flèche");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Une explosion répartit sur les huit parties : une seule saigne, la plus touchée, et rejouée elle n'ajoute rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneExplosionNeFaitSaignerQuUnePartie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_tnt", 3.5, 3.5).joueur();
            float[] avant = vies(p);
            // 46 points, réduits par la difficulté facile du serveur d'essai : environ 3 par partie.
            helper.assertTrue(BlesseGameTests.frapper(p, p.damageSources().explosion(null, null), 46f), "l'explosion");
            float[] apres = vies(p);
            int touchees = 0;
            float plus = 0f;
            for (int i = 0; i < avant.length; i++) {
                touchees += avant[i] - apres[i] >= 3f - EPS ? 1 : 0;
                plus = Math.max(plus, avant[i] - apres[i]);
            }
            helper.assertTrue(touchees > 1, "plusieurs parties au-dessus du seuil : " + BlesseGameTests.corps(p));
            helper.assertTrue(saignements(p).size() == 1, "une seule saigne : " + resume(p));
            int i = FirstAidBody.index(saignements(p).get(0).part());
            helper.assertTrue(avant[i] - apres[i] >= plus - EPS, "la plus touchée : " + resume(p));
            List<Wound> une = saignements(p);
            for (int k = 0; k < 3; k++) {
                BlesseGameTests.soigner(p);
                BlesseGameTests.frapper(p, p.damageSources().explosion(null, null), 46f);
            }
            helper.assertTrue(saignements(p).equals(une), "rejouée dans le même tic : rien de plus " + resume(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupFaibleOuUneChuteNeFaitPasSaigner(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_faible", 3.5, 3.5).joueur();
            couper(helper, p, EnumPlayerPart.LEFT_ARM, 2.5f);
            helper.assertTrue(saignements(p).isEmpty(), "coup faible : " + resume(p));
            BlesseGameTests.soigner(p);
            float avant = BlesseGameTests.somme(p);
            p.causeFallDamage(12f, 1f, p.damageSources().fall());
            helper.assertTrue(BlesseGameTests.somme(p) <= avant - 4f, "la chute a porté " + BlesseGameTests.corps(p));
            helper.assertTrue(saignements(p).isEmpty(), "une chute n'est pas une cause : " + resume(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPlusFortRemplaceUnPlusFaible(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_rempl", 3.5, 3.5).joueur();
            couper(helper, p, EnumPlayerPart.LEFT_ARM, 3f);
            helper.assertTrue(resume(p).equals("[LEFT_ARM:BLEED_LIGHT]"), resume(p));
            tics(p, 10);
            BlesseGameTests.soigner(p);
            couper(helper, p, EnumPlayerPart.LEFT_ARM, 4f);
            helper.assertTrue(resume(p).equals("[LEFT_ARM:BLEED_SEVERE]") && saignements(p).get(0).a() == 0,
                    "aggravé, compteur repris : " + saignements(p));
            tics(p, 10);
            BlesseGameTests.soigner(p);
            couper(helper, p, EnumPlayerPart.LEFT_ARM, 3f);
            helper.assertTrue(resume(p).equals("[LEFT_ARM:BLEED_SEVERE]") && saignements(p).get(0).a() == 10,
                    "jamais l'inverse : " + saignements(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Ce que le saignement retire -------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSaignementPerdDeLaVie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "sg_perte", 3.5, 3.5);
            ServerPlayer p = j.joueur();
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            float[] attendu = vies(p);
            tics(p, 159);
            helper.assertTrue(memes(vies(p), attendu), "rien avant l'intervalle " + BlesseGameTests.corps(p));
            tics(p, 1);
            attendu[FirstAidBody.index(EnumPlayerPart.LEFT_ARM)] -= 0.5f;
            helper.assertTrue(memes(vies(p), attendu), "le bras gauche seul perd 0,5 " + BlesseGameTests.corps(p));
            helper.assertTrue(p.invulnerableTime == 0, "la goutte ne protège pas du coup suivant");

            remettre(p);
            saigne(p, EnumPlayerPart.RIGHT_LEG, WoundKind.BLEED_SEVERE);
            j.sonsNommesRecus();
            attendu = vies(p);
            tics(p, 80);
            attendu[FirstAidBody.index(EnumPlayerPart.RIGHT_LEG)] -= 0.5f;
            helper.assertTrue(memes(vies(p), attendu), "grave : 4 s, la jambe droite " + BlesseGameTests.corps(p));
            tics(p, 160);
            helper.assertTrue(j.sonsNommesRecus().contains("minecraft:block.pointed_dripstone.drip_water"),
                    "une goutte entendue à la troisième perte");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Killian, 20/12/2026 : une goutte de sang retire de la vie à la partie sans coup. Ni événement de dégât (vanilla ni
     * First Aid), ni {@code hurtTime}, ni invincibilité touchée, ni bruit de dégât ; la goutte entendue reste. Même
     * chose pour l'infection grave au torse ({@code seep}) et pour un soin qui remonte une partie.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneGoutteDeSangPerdDeLaVieSansDegatNiBruit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        int[] evenements = new int[1];
        java.util.function.Consumer<LivingHurtEvent> hurt = e -> evenements[0] += e.getEntity() instanceof ServerPlayer ? 1 : 0;
        java.util.function.Consumer<LivingAttackEvent> attaque = e -> evenements[0] += e.getEntity() instanceof ServerPlayer ? 1 : 0;
        java.util.function.Consumer<LivingDamageEvent> degat = e -> evenements[0] += e.getEntity() instanceof ServerPlayer ? 1 : 0;
        java.util.function.Consumer<FirstAidLivingDamageEvent> degatFirstAid = e -> evenements[0]++;
        MinecraftForge.EVENT_BUS.addListener(hurt);
        MinecraftForge.EVENT_BUS.addListener(attaque);
        MinecraftForge.EVENT_BUS.addListener(degat);
        MinecraftForge.EVENT_BUS.addListener(degatFirstAid);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "sg_silence", 3.5, 3.5);
            ServerPlayer p = j.joueur();
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            p.invulnerableTime = 7;
            p.hurtTime = 0;
            float[] attendu = vies(p);
            j.sonsNommesRecus();
            evenements[0] = 0;
            tics(p, 160);
            attendu[FirstAidBody.index(EnumPlayerPart.LEFT_ARM)] -= 0.5f;
            helper.assertTrue(memes(vies(p), attendu), "la goutte retire 0,5 au bras gauche " + BlesseGameTests.corps(p));
            helper.assertTrue(evenements[0] == 0, "aucun événement de dégât : " + evenements[0]);
            helper.assertTrue(p.hurtTime == 0, "pas d'animation de dégât : hurtTime " + p.hurtTime);
            helper.assertTrue(p.invulnerableTime == 7, "l'invincibilité n'est pas touchée : " + p.invulnerableTime);
            helper.assertTrue(j.sonsNommesRecus().stream().noneMatch(n -> n.contains("hurt")), "aucun bruit de dégât");

            // L'infection grave au torse perd de la vie de la même façon.
            float avantTorse = BlesseGameTests.vie(p, EnumPlayerPart.BODY);
            float retire = BleedingService.seep(p, EnumPlayerPart.BODY, 0.5f);
            helper.assertTrue(retire > 0f && Math.abs(BlesseGameTests.vie(p, EnumPlayerPart.BODY) - (avantTorse - retire)) < EPS,
                    "le torse perd " + retire + " : " + BlesseGameTests.corps(p));

            // Un soin qui remonte une partie : rien non plus.
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 1f);
            FirstAidBody.healTo(p, EnumPlayerPart.RIGHT_ARM, 2f);
            helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.RIGHT_ARM) >= 2f - EPS, "le bras droit est remonté");
            helper.assertTrue(evenements[0] == 0 && p.hurtTime == 0 && p.invulnerableTime == 7,
                    "ni événement, ni animation, ni invincibilité après perte et soin : " + evenements[0] + " / "
                            + p.hurtTime + " / " + p.invulnerableTime);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(hurt);
            MinecraftForge.EVENT_BUS.unregister(attaque);
            MinecraftForge.EVENT_BUS.unregister(degat);
            MinecraftForge.EVENT_BUS.unregister(degatFirstAid);
            s.ranger();
        }
        helper.succeed();
    }

    /** Cahier §2 : un saignement partout, dix minutes accélérées, puis faim et chute : ni mort ni à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSaignementNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_vie", 3.5, 3.5).joueur();
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                saigne(p, part, part == EnumPlayerPart.BODY ? WoundKind.BLEED_INTERNAL
                        : part == EnumPlayerPart.HEAD ? WoundKind.BLEED_LIGHT : WoundKind.BLEED_SEVERE);
            }
            helper.assertTrue(saignements(p).size() == 8, "huit saignements : " + resume(p));
            tics(p, 12000);
            tenu(helper, p, "dix minutes");
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.STARVE), 1000f);
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.FALL), 1000f);
            tics(p, 1200);
            tenu(helper, p, "faim et chute en plus");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    private static void tenu(GameTestHelper helper, ServerPlayer p, String cas) {
        String detail = cas + " " + BlesseGameTests.corps(p);
        helper.assertTrue(p.isAlive() && !p.isDeadOrDying() && !DownedService.isDowned(p), "debout : " + detail);
        helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.HEAD) >= 1f - EPS
                && BlesseGameTests.vie(p, EnumPlayerPart.BODY) >= 1f - EPS, "tête et torse : " + detail);
        helper.assertTrue(BlesseGameTests.somme(p) >= 6.8f - EPS, "plancher : " + detail);
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void unSaignementSArreteAuPlancher(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_planch", 3.5, 3.5).joueur();
            BlesseGameTests.poserAuPlancher(p);
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            saigne(p, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL);
            float[] avant = vies(p);
            tics(p, 2000);
            helper.assertTrue(memes(vies(p), avant), "au plancher, rien ne part " + BlesseGameTests.corps(p));
            helper.assertTrue(p.getLastDamageSource() == null, "aucun dégât, donc aucun son de coup : "
                    + p.getLastDamageSource());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void leVideTueQuandMemeUnSaigneur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_vide", 3.5, 3.5).joueur();
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            BlesseGameTests.frapper(p, p.damageSources().fellOutOfWorld(), 1000f);
            helper.assertTrue(p.isDeadOrDying(), "le vide tue " + BlesseGameTests.corps(p));
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "la mort efface : " + resume(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void unJoueurATerreNeSaignePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_terre", 3.5, 3.5).joueur();
            ServerPlayer autre = BlesseGameTests.joueur(s, "sg_agr", 5.5, 3.5).joueur();
            BlesseGameTests.avecJcJ(helper,
                    () -> BlesseGameTests.frapper(p, p.damageSources().playerAttack(autre), 200f));
            helper.assertTrue(DownedService.isDowned(p), "à terre " + BlesseGameTests.corps(p));
            helper.assertTrue(saignements(p).isEmpty(), "le coup qui met à terre ne fait pas saigner : " + resume(p));
            BlesseGameTests.soigner(p);
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            float[] avant = vies(p);
            tics(p, 2000);
            helper.assertTrue(memes(vies(p), avant) && saignements(p).get(0).a() == 0,
                    "à terre, rien n'avance " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void uneHemorragieInterneSeDeclareAuTorse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_int", 3.5, 3.5).joueur();
            couper(helper, p, EnumPlayerPart.BODY, 5f);
            helper.assertTrue(resume(p).equals("[BODY:BLEED_INTERNAL]"), resume(p));
            BlesseGameTests.soigner(p);
            float[] attendu = vies(p);
            tics(p, 120);
            attendu[FirstAidBody.index(EnumPlayerPart.BODY)] -= 0.5f;
            helper.assertTrue(memes(vies(p), attendu), "6 s, le torse seul " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void lesGouttesSeVoient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "sg_gout", 3.5, 3.5).joueur();
            JoueurDeTest temoin = BlesseGameTests.joueur(s, "sg_temoin", 5.5, 3.5);
            saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            temoin.particulesRecues();
            tics(p, 40);
            var vues = temoin.particulesRecues().stream()
                    .filter(q -> q.getParticle() instanceof DustParticleOptions)
                    .filter(q -> p.position().distanceToSqr(q.getX(), q.getY(), q.getZ()) < 4).toList();
            helper.assertTrue(vues.size() >= 2, "le témoin voit les gouttes : " + vues.size());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La perte de sang n'est pas un coup : le soin d'un blessé qui saigne va à son terme. */
    @GameTest(template = "test/plancher", batch = SUITE)
    public static void unSaignementNInterromptPasUnSoin(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = s.joueur("sg_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
            JoueurDeTest patient = s.joueur("sg_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
            ServerPlayer p = patient.joueur();
            BlesseGameTests.sansProtectionDEntree(p);
            BlesseGameTests.soigner(p);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            saigne(p, EnumPlayerPart.RIGHT_LEG, WoundKind.BLEED_LIGHT);
            SoinsGameTests.ouvrir(helper, soignant, patient, 3);
            helper.assertTrue(SoinsGameTests.choisir(soignant, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
            tics(p, 160);
            helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.RIGHT_LEG) < 4f - EPS, "le sang a coulé");
            helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(), "le soin continue");
        } finally {
            TreatmentService.clear();
            s.ranger();
        }
        helper.succeed();
    }

    /** Hors connexion rien ne bouge : ni la vie, ni le compteur. */
    @GameTest(template = "test/plancher", batch = SUITE, timeoutTicks = 400)
    public static void unSaignementNAvancePasHorsConnexion(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "sg_deco", 3.5, 3.5);
        String nom = j.joueur().getGameProfile().getName();
        saigne(j.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
        tics(j.joueur(), 70);
        float[] avant = vies(j.joueur());
        j.quitter();
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                            helper.absoluteVec(new Vec3(3.5, 1, 3.5)), false, x -> {});
                    try {
                        ServerPlayer p = retour.joueur();
                        helper.assertTrue(memes(vies(p), avant), "aucune perte hors connexion "
                                + BlesseGameTests.corps(p));
                        helper.assertTrue(saignements(p).size() == 1 && saignements(p).get(0).a() == 70,
                                "compteur figé : " + saignements(p));
                        BodyWounds.clear(p);
                    } finally {
                        retour.quitter();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
