package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DamageOrigin;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * À terre au lieu de mort (lot M2, tâche 1 ; cahier, 38 B). Un coup qui viderait la tête ou le torse d'un joueur d'essai
 * sous les coups d'un autre joueur (épée, flèche tirée, TNT allumée) le met à terre : vivant, pose couchée, effet « À
 * terre », tête et torse à un point. Un mob (zombie…) met à terre aussi dans l'Overworld (voir {@code MobATerreGameTests}) ;
 * le monde sans auteur mob, soi-même, un déployeur laissent blessé, pas à terre ; le vide et
 * {@code /kill} tuent encore, à terre ou non ; un joueur à terre ne perd plus rien. Le serveur d'essai refuse le
 * combat entre joueurs : {@code pvp} est levé le temps du coup (constat du lot M1).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ATerreGameTests {

    private static final String LOT = "medecin_aterre";
    /** L'explosion abîme la boîte voisine : la TNT a son lot, seule. */
    private static final String LOT_TNT = "medecin_aterre_tnt";
    private static final float EPS = 1e-3f;

    private ATerreGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_TNT)
    public static void apresTnt(ServerLevel level) {
        level.getServer().setPvpAllowed(false);
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    /** Un coup d'épée d'un joueur de 1 000 points : rien ne résiste, la tête et le torse tomberaient à zéro. */
    static void coupMortel(GameTestHelper helper, ServerPlayer agresseur, ServerPlayer victime) {
        helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(victime,
                victime.damageSources().playerAttack(agresseur), 1000f)), "le coup doit porter");
    }

    static boolean aTerre(ServerPlayer p) {
        return DownedService.isDowned(p);
    }

    /** À terre : état, effet, pose couchée, vivant, tête et torse à un point au moins, pas « blessé » en plus. */
    static void estATerre(GameTestHelper helper, ServerPlayer p, String cas) {
        String detail = cas + " " + BlesseGameTests.corps(p);
        helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "vivant : " + detail);
        helper.assertTrue(aTerre(p), "état à terre : " + detail);
        helper.assertTrue(p.hasEffect(MedicalRegistry.DOWNED.get()), "effet À terre : " + detail);
        helper.assertTrue(p.getForcedPose() == Pose.SWIMMING, "pose couchée : " + p.getForcedPose() + " " + detail);
        helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.HEAD) >= 1f - EPS
                && BlesseGameTests.vie(p, EnumPlayerPart.BODY) >= 1f - EPS, "tête et torse à un point : " + detail);
        helper.assertTrue(!BlesseGameTests.blesse(p), "pas « blessé » en plus : " + detail);
        helper.assertTrue(DownedState.get(p).orElseThrow().ticksLeft() > 0, "temps restant : " + detail);
    }

    static void pasATerre(GameTestHelper helper, ServerPlayer p, String cas) {
        helper.assertTrue(!aTerre(p) && !p.hasEffect(MedicalRegistry.DOWNED.get()) && p.getForcedPose() == null,
                "pas à terre : " + cas + " " + BlesseGameTests.corps(p));
    }

    static List<Float> parties(ServerPlayer p) {
        List<Float> out = new ArrayList<>();
        for (PartState s : FirstAidBody.parts(p)) {
            out.add(s.current());
        }
        return out;
    }

    // --- Un joueur met à terre -------------------------------------------------------------------------------------

    /** Un coup de 1 000 points d'un joueur : à terre, vivant ; cinq coups de plus dans le même tic ne changent rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupMortelDUnJoueurMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer victime = BlesseGameTests.joueur(s, "at_vict", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "at_agr", 5.5, 3.5).joueur();
            helper.assertTrue(DamageOrigin.classify(victime.damageSources().playerAttack(agresseur), victime)
                    == DamageOrigin.PLAYER, "le coup d'un joueur est « joueur »");
            coupMortel(helper, agresseur, victime);
            estATerre(helper, victime, "épée de 1 000");
            List<Float> apres = parties(victime);
            for (int i = 0; i < 5; i++) {
                BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(victime,
                        victime.damageSources().playerAttack(agresseur), 1000f));
            }
            estATerre(helper, victime, "épée x6");
            helper.assertTrue(apres.equals(parties(victime)), "à terre, plus rien ne part : " + apres + " → "
                    + parties(victime));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le vrai chemin du jeu : un coup d'épée de fer porté par {@code Player.attack} sur un joueur aux parties à un demi-point. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unVraiCoupDEpeeMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer victime = BlesseGameTests.joueur(s, "at_epee_v", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "at_epee_a", 3.5, 3.5).joueur();
            agresseur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            for (PartState part : FirstAidBody.parts(victime)) {
                FirstAidBody.set(victime, part.part(), 0.5f);
            }
            FirstAidBody.set(victime, EnumPlayerPart.HEAD, 1f);
            FirstAidBody.set(victime, EnumPlayerPart.BODY, 1f);
            // Le serveur d'essai ne tique pas ses joueurs : on charge le coup comme le temps le ferait.
            for (int i = 0; i < 25; i++) {
                agresseur.doTick();
            }
            BlesseGameTests.avecJcJ(helper, () -> {
                victime.invulnerableTime = 0;
                agresseur.attack(victime);
                return true;
            });
            estATerre(helper, victime, "épée de fer");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Réécrit de {@code uneFlecheDUnJoueurTue} (M1) : la flèche d'un joueur met à terre, son tireur est l'auteur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneFlecheDUnJoueurMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "at_cible", 2.5, 3.5).joueur();
            ServerPlayer tireur = BlesseGameTests.joueur(s, "at_archer", 5.5, 3.5).joueur();
            Arrow fleche = new Arrow(helper.getLevel(), tireur);
            DamageSource source = p.damageSources().arrow(fleche, tireur);
            helper.assertTrue(source.getEntity() == tireur, "l'auteur est le tireur");
            helper.assertTrue(DamageOrigin.classify(source, p) == DamageOrigin.PLAYER, "la flèche d'un joueur est « joueur »");
            helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(p, source, 1000f)),
                    "la flèche doit toucher");
            estATerre(helper, p, "flèche d'un joueur");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Un zombie (un mob) met à terre dans l'Overworld de l'essai (depuis le 19/12/2026) : à terre et vivant, parties au
     * plancher ; les neuf coups suivants du même tic sont annulés (un joueur à terre ne perd plus rien).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unZombieMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "at_zomb", 3.5, 3.5).joueur();
            Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(zombie != null, "zombie non créé");
            zombie.moveTo(helper.absoluteVec(new Vec3(4.5, 1, 3.5)));
            zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1000.0);
            int touches = 0;
            for (int i = 0; i < 10; i++) {
                p.invulnerableTime = 0;
                if (zombie.doHurtTarget(p)) {
                    touches++;
                }
            }
            helper.assertTrue(touches == 1, "un seul coup porte, les neuf autres tombent sur un joueur à terre : " + touches);
            estATerre(helper, p, "zombie");
            float somme = BlesseGameTests.somme(p);
            helper.assertTrue(somme >= 6.8f - EPS && somme <= 6.8f + 2f + EPS, "parties au plancher : " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Sa propre flèche, c'est le monde : blessé, pas à terre ; un déployeur aussi. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void sePiquerSoiMemeNeMetPasATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "at_soi", 3.5, 3.5).joueur();
            Arrow fleche = new Arrow(helper.getLevel(), p);
            DamageSource source = p.damageSources().arrow(fleche, p);
            helper.assertTrue(DamageOrigin.classify(source, p) == DamageOrigin.WORLD, "sa propre flèche est le monde");
            helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(p, source, 1000f)),
                    "la flèche doit porter");
            BlesseGameTests.auPlancher(helper, p, "sa propre flèche", 6.8f);
            pasATerre(helper, p, "sa propre flèche");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le vide tue un joueur à terre, comme un autre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leVideTueUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer victime = BlesseGameTests.joueur(s, "at_vide_v", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "at_vide_a", 5.5, 3.5).joueur();
            coupMortel(helper, agresseur, victime);
            estATerre(helper, victime, "avant le vide");
            BlesseGameTests.frapper(victime, victime.damageSources().fellOutOfWorld(), 1000f);
            helper.assertTrue(victime.isDeadOrDying(), "le vide tue un joueur à terre : " + BlesseGameTests.corps(victime));
            helper.assertTrue(DownedState.get(victime).isEmpty(), "l'état s'efface à la mort");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** {@code /kill} aussi (un coup de {@code Float.MAX_VALUE}), et un {@code generic_kill} de 1 000 points. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void killTueUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "at_kill_a", 6.5, 3.5).joueur();
            ServerPlayer victime = BlesseGameTests.joueur(s, "at_kill_v", 2.5, 3.5).joueur();
            coupMortel(helper, agresseur, victime);
            estATerre(helper, victime, "avant /kill");
            victime.invulnerableTime = 0;
            victime.kill();
            helper.assertTrue(victime.isDeadOrDying(), "/kill tue un joueur à terre : " + BlesseGameTests.corps(victime));
            ServerPlayer autre = BlesseGameTests.joueur(s, "at_kill_v2", 4.5, 3.5).joueur();
            coupMortel(helper, agresseur, autre);
            estATerre(helper, autre, "avant generic_kill");
            BlesseGameTests.frapper(autre, autre.damageSources().genericKill(), 1000f);
            helper.assertTrue(autre.isDeadOrDying(), "generic_kill de 1 000 tue aussi : " + BlesseGameTests.corps(autre));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Lave, zombie, chute, joueur : un joueur à terre ne perd plus rien (parties et vie vanilla inchangées). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unJoueurATerreNePerdPlusRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer victime = BlesseGameTests.joueur(s, "at_rien_v", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "at_rien_a", 5.5, 3.5).joueur();
            coupMortel(helper, agresseur, victime);
            estATerre(helper, victime, "avant les coups");
            for (int i = 0; i < 3; i++) {
                victime.doTick();
            }
            List<Float> avant = parties(victime);
            float vieVanilla = victime.getHealth();
            Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(zombie != null, "zombie non créé");
            zombie.moveTo(helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
            zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1000.0);
            BlesseGameTests.frapper(victime, BlesseGameTests.type(victime, DamageTypes.LAVA), 1000f);
            BlesseGameTests.frapper(victime, BlesseGameTests.type(victime, DamageTypes.FALL), 1000f);
            BlesseGameTests.frapper(victime, BlesseGameTests.type(victime, DamageTypes.IN_WALL), 1000f);
            victime.invulnerableTime = 0;
            zombie.doHurtTarget(victime);
            coupMortel(helper, agresseur, victime);
            for (int i = 0; i < 3; i++) {
                victime.doTick();
            }
            estATerre(helper, victime, "après les coups");
            helper.assertTrue(avant.equals(parties(victime)), "parties inchangées : " + avant + " → " + parties(victime));
            helper.assertTrue(Math.abs(victime.getHealth() - vieVanilla) < 0.3f, "vie vanilla inchangée : " + vieVanilla
                    + " → " + victime.getHealth());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- La TNT, seule dans son lot --------------------------------------------------------------------------------

    /**
     * Une vraie TNT allumée par un joueur, mèche d'un tic, à côté d'un joueur dont la tête et le torse sont à un point :
     * l'explosion (propriétaire joueur, pvp levé pendant qu'elle part) le met à terre.
     */
    @GameTest(template = "test/plancher", batch = LOT_TNT, timeoutTicks = 200)
    public static void uneTntAllumeeParUnJoueurMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer victime = BlesseGameTests.joueur(s, "at_tnt_v", 2.5, 3.5).joueur();
        ServerPlayer artificier = BlesseGameTests.joueur(s, "at_tnt_a", 6.5, 6.5).joueur();
        FirstAidBody.set(victime, EnumPlayerPart.HEAD, 1f);
        FirstAidBody.set(victime, EnumPlayerPart.BODY, 1f);
        helper.getLevel().getServer().setPvpAllowed(true);
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 1, 3.5));
        PrimedTnt tnt = new PrimedTnt(helper.getLevel(), ici.x, ici.y, ici.z, artificier);
        tnt.setFuse(1);
        helper.getLevel().addFreshEntity(tnt);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!tnt.isAlive(), "la TNT a explosé"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DamageOrigin.classify(victime.damageSources().explosion(tnt, artificier),
                                victime) == DamageOrigin.PLAYER, "l'explosion d'une TNT de joueur est « joueur »");
                        estATerre(helper, victime, "TNT d'un joueur");
                    } finally {
                        helper.getLevel().getServer().setPvpAllowed(false);
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
