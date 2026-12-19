package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DamageOrigin;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FleeDownedPlayerGoal;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Un mob met à terre (19/12/2026) : un coup de zombie, de flèche de squelette, d'explosion de creeper, de loup, de golem
 * ou de piglin qui viderait le joueur jusqu'au plancher le met à terre dans l'Overworld de l'essai ; le monde sans
 * auteur mob laisse blessé ; le réglage {@code mobKnockout} coupe la règle. Les autres dimensions (End, mod) se jugent sur
 * la fonction pure, en JUnit ({@code DamageOriginTest}). Le lot « aggro » : un joueur à terre est oublié des mobs (cible,
 * colère, mémoire d'un piglin), un monstre proche s'en éloigne, le temps à terre est de 90 s par défaut.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MobATerreGameTests {

    private static final String LOT = "medecin_mob_ko";
    private static final String LOT_AGGRO = "medecin_mob_aggro";
    private static final float PLANCHER = 6.8f;

    private MobATerreGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_AGGRO)
    public static void apresAggro(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    /** Un coup de ce type d'entité, sans l'ajouter au monde (le coup passe par {@code hurt}, comme les autres essais). */
    @SuppressWarnings("unchecked")
    private static <T extends Mob> T creer(GameTestHelper helper, EntityType<T> type, double x, double z) {
        T mob = type.create(helper.getLevel());
        helper.assertTrue(mob != null, type + " non créé");
        mob.moveTo(helper.absoluteVec(new Vec3(x, 1, z)));
        mob.setPersistenceRequired();
        return mob;
    }

    private static <T extends Mob> T apparu(GameTestHelper helper, EntityType<T> type, double x, double z) {
        T mob = creer(helper, type, x, z);
        helper.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static boolean frapper(ServerPlayer p, DamageSource source, float montant) {
        return BlesseGameTests.frapper(p, source, montant);
    }

    private static ForgeConfigSpec.ConfigValue<Boolean> reglage(String chemin) {
        return BlesseGameTests.<Boolean>reglage(MedicalConfig.SPEC, "medical." + chemin);
    }

    /**
     * Joue {@code coup} avec le KO par les mobs coupé, puis le rend (même tic : aucun autre essai ne s'y glisse). Pour
     * les essais qui mesurent autre chose qu'une mise à terre avec un coup de mob (saignement, par exemple).
     */
    static boolean sansKoDeMob(BooleanSupplier coup) {
        ForgeConfigSpec.ConfigValue<Boolean> r = reglage("mobKnockout");
        boolean avant = r.get();
        r.set(false);
        try {
            return coup.getAsBoolean();
        } finally {
            r.set(avant);
        }
    }

    // --- Un mob met à terre ----------------------------------------------------------------------------------------

    /** Un zombie : à terre, vivant ; le message et le dossier disent par qui ; aucun nom de joueur ; 90 s au compteur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unZombieMetATerreEtLeDossierDitPar(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "mk_zomb", 2.5, 3.5);
            ServerPlayer p = victime.joueur();
            Zombie zombie = creer(helper, EntityType.ZOMBIE, 3.5, 3.5);
            DamageSource coup = p.damageSources().mobAttack(zombie);
            helper.assertTrue(DamageOrigin.classify(coup, p) == DamageOrigin.MOB, "le coup d'un zombie est « mob »");
            victime.messagesRecus();
            helper.assertTrue(frapper(p, coup, 1000f), "le coup doit porter");
            ATerreGameTests.estATerre(helper, p, "zombie");
            helper.assertTrue(DownedState.get(p).orElseThrow().ticksLeft() <= 90 * 20
                    && DownedState.get(p).orElseThrow().ticksLeft() > 90 * 20 - 5, "temps à terre : 90 s");
            helper.assertTrue(victime.messagesRecus().contains("message.oneforallsurvival.downed.down_by_mob"),
                    "le joueur lit « mis à terre par … »");
            List<RecordLine> lignes = MedicalRecords.get(helper.getLevel().getServer()).lines(victime.uuid());
            helper.assertTrue(lignes.size() == 1 && lignes.get(0).kind() == RecordKind.DOWNED
                    && lignes.get(0).textKey().equals("record.oneforallsurvival.downed_by_mob")
                    && lignes.get(0).args().equals(List.of("minecraft:zombie"))
                    && lignes.get(0).author().equals(RecordLine.NOBODY), "dossier : mis à terre par le zombie : " + lignes);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La flèche d'un squelette : le tireur est le mob, la flèche le transporte. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneFlecheDeSqueletteMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_fleche", 2.5, 3.5).joueur();
            Skeleton squelette = creer(helper, EntityType.SKELETON, 6.5, 3.5);
            Arrow fleche = new Arrow(helper.getLevel(), squelette);
            DamageSource source = p.damageSources().arrow(fleche, squelette);
            helper.assertTrue(DamageOrigin.classify(source, p) == DamageOrigin.MOB, "la flèche d'un squelette est « mob »");
            helper.assertTrue(frapper(p, source, 1000f), "la flèche doit toucher");
            ATerreGameTests.estATerre(helper, p, "flèche de squelette");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** L'explosion d'un creeper (le creeper est l'auteur direct et indirect). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneExplosionDeCreeperMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_creeper", 2.5, 3.5).joueur();
            Creeper creeper = creer(helper, EntityType.CREEPER, 3.5, 3.5);
            DamageSource source = p.damageSources().explosion(creeper, creeper);
            helper.assertTrue(DamageOrigin.classify(source, p) == DamageOrigin.MOB, "l'explosion d'un creeper est « mob »");
            helper.assertTrue(frapper(p, source, 1000f), "l'explosion doit porter");
            ATerreGameTests.estATerre(helper, p, "creeper");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Araignée, loup, golem, piglin, zombie cochon, blaze, ghast : tous « mob » (le coup direct ou le projectile). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void tousLesMobsSontDesMobs(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_tous", 2.5, 3.5).joueur();
            List<EntityType<? extends Mob>> directs = List.of(EntityType.SPIDER, EntityType.WOLF, EntityType.IRON_GOLEM,
                    EntityType.PIGLIN, EntityType.ZOMBIFIED_PIGLIN, EntityType.BLAZE, EntityType.CAVE_SPIDER);
            for (EntityType<? extends Mob> type : directs) {
                Mob mob = creer(helper, type, 5.5, 3.5);
                helper.assertTrue(DamageOrigin.classify(p.damageSources().mobAttack(mob), p) == DamageOrigin.MOB,
                        type + " : coup direct « mob »");
            }
            Mob ghast = creer(helper, EntityType.GHAST, 5.5, 3.5);
            Arrow projectile = new Arrow(helper.getLevel(), p);
            helper.assertTrue(DamageOrigin.classify(p.damageSources().mobProjectile(projectile, ghast), p)
                    == DamageOrigin.MOB, "projectile d'un ghast : « mob »");
            // Une entité qui n'est pas un mob (support d'armure) n'est pas un mob.
            net.minecraft.world.entity.decoration.ArmorStand support =
                    new net.minecraft.world.entity.decoration.ArmorStand(helper.getLevel(), 0, 0, 0);
            helper.assertTrue(DamageOrigin.classify(p.damageSources().thorns(support), p) == DamageOrigin.WORLD,
                    "un support d'armure n'est pas un mob");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Sans auteur mob : chute, noyade, faim, mur, feu, lave courte, TNT sans propriétaire laissent blessé, jamais à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMondeSansAuteurMobLaisseBlesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_monde", 2.5, 3.5).joueur();
            List<ResourceKey<DamageType>> types = List.of(DamageTypes.FALL, DamageTypes.DROWN, DamageTypes.STARVE,
                    DamageTypes.IN_WALL, DamageTypes.IN_FIRE, DamageTypes.LAVA, DamageTypes.CACTUS);
            for (ResourceKey<DamageType> type : types) {
                BlesseGameTests.soigner(p);
                helper.assertTrue(DamageOrigin.classify(BlesseGameTests.type(p, type), p) == DamageOrigin.WORLD,
                        type.location() + " : le monde");
                frapper(p, BlesseGameTests.type(p, type), 1000f);
                BlesseGameTests.auPlancher(helper, p, type.location().toString(), PLANCHER);
                ATerreGameTests.pasATerre(helper, p, type.location().toString());
            }
            BlesseGameTests.soigner(p);
            DamageSource tnt = p.damageSources().explosion(null, null);
            helper.assertTrue(DamageOrigin.classify(tnt, p) == DamageOrigin.WORLD, "TNT sans propriétaire : le monde");
            frapper(p, tnt, 1000f);
            BlesseGameTests.auPlancher(helper, p, "explosion sans auteur", PLANCHER);
            ATerreGameTests.pasATerre(helper, p, "explosion sans auteur");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un blessé exactement au plancher que frappe un mob (même un coup d'un point) tombe à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMobSurUnBlesseAuPlancherLeMetATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_blesse", 2.5, 3.5).joueur();
            // Exactement au plancher (6,8 points) : le moindre coup de mob, sur n'importe quelle partie, le fait tomber.
            BlesseGameTests.poserAuPlancher(p);
            Zombie zombie = creer(helper, EntityType.ZOMBIE, 3.5, 3.5);
            helper.assertTrue(frapper(p, p.damageSources().mobAttack(zombie), 1f), "le coup doit porter");
            ATerreGameTests.estATerre(helper, p, "zombie sur un blessé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un coup de mob qui laisse le joueur au-dessus du plancher ne met pas à terre : trois points sur un corps plein. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupDeMobAuDessusDuPlancherNeMetPasATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_leger", 2.5, 3.5).joueur();
            Zombie zombie = creer(helper, EntityType.ZOMBIE, 3.5, 3.5);
            helper.assertTrue(frapper(p, p.damageSources().mobAttack(zombie), 3f), "le coup doit porter");
            ATerreGameTests.pasATerre(helper, p, "zombie, trois points");
            helper.assertTrue(p.isAlive() && BlesseGameTests.somme(p) < 34f - 1f && BlesseGameTests.somme(p) > PLANCHER + 5f,
                    "il a perdu de la vie sans tomber : " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le réglage {@code mobKnockout} coupé : un mob laisse seulement blessé ; rétabli, il met à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leReglageMobKnockoutCoupeLaRegle(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "mk_regl", 2.5, 3.5).joueur();
            Zombie zombie = creer(helper, EntityType.ZOMBIE, 3.5, 3.5);
            DamageSource coup = p.damageSources().mobAttack(zombie);
            helper.assertTrue(sansKoDeMob(() -> {
                helper.assertTrue(DamageOrigin.classify(coup, p) == DamageOrigin.WORLD, "réglage coupé : le monde");
                return frapper(p, coup, 1000f);
            }), "le coup doit porter");
            BlesseGameTests.auPlancher(helper, p, "zombie, KO coupé", PLANCHER);
            ATerreGameTests.pasATerre(helper, p, "zombie, KO coupé");
            helper.assertTrue(DamageOrigin.classify(coup, p) == DamageOrigin.MOB, "réglage rendu : « mob »");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Les mobs oublient, les monstres fuient ---------------------------------------------------------------------

    /** Le temps à terre par défaut est de 90 s ; l'ancienne clé {@code downedSeconds} n'existe plus. */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO)
    public static void leTempsATerreParDefautEstDe90Secondes(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            helper.assertTrue(MedicalConfig.SPEC.getSpec().get("medical.downedTimeSeconds")
                    instanceof ForgeConfigSpec.ValueSpec v && v.getDefault().equals(90), "défaut du réglage : 90");
            helper.assertTrue(MedicalConfig.SPEC.getValues().get("medical.downedSeconds") == null,
                    "l'ancienne clé downedSeconds est supprimée");
            helper.assertTrue(MedicalConfig.downedTimeSeconds() == 90, "valeur lue : " + MedicalConfig.downedTimeSeconds());
            ServerPlayer victime = BlesseGameTests.joueur(s, "ma_90", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "ma_90_agr", 6.5, 6.5).joueur();
            ATerreGameTests.coupMortel(helper, agresseur, victime);
            int reste = DownedState.get(victime).orElseThrow().ticksLeft();
            helper.assertTrue(reste <= 1800 && reste > 1795, "1 800 tics au départ : " + reste);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le zombie qui visait le joueur et celui qui l'a mis à terre perdent leur cible, et ne la reprennent pas. */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO, timeoutTicks = 300)
    public static void lAuteurDuKoPerdSaCibleEtNeLaReprendPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "ma_auteur", 2.5, 3.5).joueur();
        Zombie auteur = apparu(helper, EntityType.ZOMBIE, 3.5, 4.5);
        Zombie autre = apparu(helper, EntityType.ZOMBIE, 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    auteur.setTarget(p);
                    autre.setTarget(p);
                    helper.assertTrue(auteur.getTarget() == p && autre.getTarget() == p, "témoin : ils visent le joueur debout");
                    helper.assertTrue(frapper(p, p.damageSources().mobAttack(auteur), 1000f), "le coup doit porter");
                    ATerreGameTests.estATerre(helper, p, "zombie auteur");
                    helper.assertTrue(auteur.getTarget() == null && autre.getTarget() == null,
                            "ils perdent la cible à la chute : " + auteur.getTarget() + " " + autre.getTarget());
                    auteur.setTarget(p);
                    helper.assertTrue(auteur.getTarget() == null, "il ne la reprend pas à la demande");
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(auteur.getTarget() != p && autre.getTarget() != p, "trois secondes plus tard : aucun ne vise le joueur");
                        helper.assertTrue(DownedService.isDowned(p), "toujours à terre");
                    } finally {
                        auteur.discard();
                        autre.discard();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un loup en colère (mob neutre) contre un joueur qui tombe oublie sa colère. */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO, timeoutTicks = 200)
    public static void unLoupEnColereOublieUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "ma_loup", 2.5, 3.5).joueur();
        net.minecraft.world.entity.animal.Wolf loup = apparu(helper, EntityType.WOLF, 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    loup.setPersistentAngerTarget(p.getUUID());
                    loup.setRemainingPersistentAngerTime(600);
                    loup.setTarget(p);
                    helper.assertTrue(p.getUUID().equals(loup.getPersistentAngerTarget()), "témoin : le loup est en colère");
                    helper.assertTrue(frapper(p, p.damageSources().mobAttack(loup), 1000f), "le coup doit porter");
                    ATerreGameTests.estATerre(helper, p, "loup");
                    helper.assertTrue(loup.getPersistentAngerTarget() == null && loup.getTarget() == null,
                            "le loup n'est plus en colère : " + loup.getPersistentAngerTarget() + " " + loup.getTarget());
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(loup.getPersistentAngerTarget() == null && loup.getTarget() != p,
                                "il ne s'est pas remis en colère");
                    } finally {
                        loup.discard();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un piglin dont le cerveau garde le joueur comme cible l'oublie (relevé toutes les demi-secondes, pas d'événement). */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO, timeoutTicks = 200)
    public static void unPiglinOublieUnJoueurATerreMemeParLaMemoire(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "ma_piglin", 2.5, 3.5).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "ma_piglin_agr", 6.5, 6.5).joueur();
        net.minecraft.world.entity.monster.piglin.Piglin piglin = apparu(helper, EntityType.PIGLIN, 5.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    ATerreGameTests.coupMortel(helper, agresseur, p);
                    ATerreGameTests.estATerre(helper, p, "piglin");
                    // Le cerveau reprend la cible sans passer par l'événement : le relevé périodique la retire.
                    piglin.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET, p);
                })
                .thenWaitUntil(() -> helper.assertTrue(!piglin.getBrain()
                        .hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET),
                        "le piglin oublie sa cible"))
                .thenExecute(() -> {
                    piglin.discard();
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Un zombie à un bloc d'un joueur à terre s'en éloigne (objectif de fuite) sans l'attaquer. */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO, timeoutTicks = 300)
    public static void unMonstreProcheFuitUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "ma_fuite", 1.5, 3.5).joueur();
        Zombie zombie = apparu(helper, EntityType.ZOMBIE, 2.5, 3.5);
        // Seul l'objectif de fuite le guide : un autre joueur d'un essai voisin ne doit pas l'attirer.
        zombie.targetSelector.removeAllGoals(g -> true);
        zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1000.0);
        double[] depart = new double[1];
        helper.startSequence()
                .thenExecute(() -> {
                    DownedService.knockDown(p, null, p.damageSources().generic());
                    ATerreGameTests.estATerre(helper, p, "zombie qui fuit");
                    depart[0] = zombie.distanceTo(p);
                    helper.assertTrue(depart[0] < 2.0 && FleeDownedPlayerGoal.hasGoal(zombie)
                            && FleeDownedPlayerGoal.threat(zombie).isPresent(),
                            "départ : le zombie est tout près, il a le joueur à terre pour menace : " + depart[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie.distanceTo(p) > depart[0] + 2.5,
                        "le zombie s'éloigne : " + zombie.distanceTo(p) + " depuis " + depart[0]))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DownedService.isDowned(p) && BlesseGameTests.vie(p,
                                ichttt.mods.firstaid.api.enums.EnumPlayerPart.HEAD) >= 0.99f, "le joueur n'a rien perdu");
                    } finally {
                        zombie.discard();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** La menace n'existe que pour un joueur à terre, réglage {@code downedMobsFlee} actif (la portée est jugée en JUnit). */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO)
    public static void laMenaceNeVientQueDUnJoueurATerreEtDuReglage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        Zombie zombie = apparu(helper, EntityType.ZOMBIE, 4.5, 3.5);
        ForgeConfigSpec.ConfigValue<Boolean> fuite = reglage("downedMobsFlee");
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "ma_menace", 2.5, 3.5).joueur();
            helper.assertTrue(FleeDownedPlayerGoal.threat(zombie).isEmpty(), "joueur debout : aucune menace");
            DownedService.knockDown(p, null, p.damageSources().generic());
            helper.assertTrue(FleeDownedPlayerGoal.threat(zombie).orElse(null) == p, "joueur à terre à deux blocs : menace");
            fuite.set(false);
            helper.assertTrue(FleeDownedPlayerGoal.threat(zombie).isEmpty(), "réglage coupé : aucune menace");
        } finally {
            fuite.set(true);
            zombie.discard();
            s.ranger();
        }
        helper.succeed();
    }

    /** Un monstre reçoit l'objectif une seule fois ; une vache et un fantôme (pas des monstres à jambes) n'en reçoivent pas. */
    @GameTest(template = "test/plancher", batch = LOT_AGGRO)
    public static void seulsLesMonstresRecoiventLObjectifUneSeuleFois(GameTestHelper helper) {
        Zombie zombie = apparu(helper, EntityType.ZOMBIE, 3.5, 3.5);
        Skeleton squelette = apparu(helper, EntityType.SKELETON, 5.5, 3.5);
        Mob vache = apparu(helper, EntityType.COW, 3.5, 5.5);
        Mob phantome = creer(helper, EntityType.PHANTOM, 5.5, 5.5);
        helper.getLevel().addFreshEntity(phantome);
        try {
            helper.assertTrue(FleeDownedPlayerGoal.hasGoal(zombie) && FleeDownedPlayerGoal.hasGoal(squelette),
                    "zombie et squelette ont l'objectif");
            FleeDownedPlayerGoal.onEntityJoin(new net.minecraftforge.event.entity.EntityJoinLevelEvent(zombie, helper.getLevel()));
            long n = zombie.goalSelector.getAvailableGoals().stream()
                    .filter(w -> w.getGoal() instanceof FleeDownedPlayerGoal).count();
            helper.assertTrue(n == 1, "un seul objectif après une seconde arrivée : " + n);
            helper.assertTrue(!FleeDownedPlayerGoal.hasGoal(vache) && !FleeDownedPlayerGoal.hasGoal(phantome),
                    "ni la vache ni le fantôme");
        } finally {
            zombie.discard();
            squelette.discard();
            vache.discard();
            phantome.discard();
        }
        helper.succeed();
    }
}
