package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.fence.ElectrifierBlockEntity;
import dev.oneforallsurvival.fence.FenceConfig;
import dev.oneforallsurvival.fence.FenceRegistry;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.DamageOrigin;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.WoundedEffect;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Blessé au lieu de mort (lot M1, tâche 6 ; cahier, 38 A). Un dégât du monde qui viderait un joueur d'essai (chute de
 * 60 blocs, zombie, lave, noyade, asphyxie, faim, déployeur, clôture létale) le laisse vivant au plancher (2 cœurs =
 * 6,8 points de partie ; tête et torse à 1 point au moins), avec l'effet « Blessé ». Le vide et {@code /kill} tuent encore ;
 * un vrai joueur met à terre (voir {@code ATerreGameTests}). Un blessé coincé dans l'eau ou un mur ne meurt jamais (Q4) ; dans la lave, il meurt après {@code lavaDeathSeconds} d'affilée. Effets :
 * marche et minage ralentis, retirés au recalcul qui suit un soin, gardés après une déconnexion. Les joueurs d'essai ne
 * sont pas tiqués par le serveur (fait F11) : un essai qui attend un dégât de l'environnement appelle {@code doTick()}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BlesseGameTests {

    private static final String MONDE = "medecin_plancher_monde";
    private static final String EXCEPTIONS = "medecin_plancher_exceptions";
    private static final String EFFETS = "medecin_blesse_effets";
    private static final String REGLAGES = "medecin_plancher_reglages";
    /** Plancher de 2 cœurs sur un corps de 34 points (× 34 / 20, fait F2). */
    private static final float PLANCHER = 6.8f;
    private static final float TETE_TORSE = 1f;
    private static final float EPS = 1e-3f;
    /** Le serveur recalcule l'état « blessé » toutes les 20 tics. */
    private static final int RECALCUL = 20;

    private static Object letaleAvant;
    private static Object degatAvant;
    private static Object coeursAvant;

    private BlesseGameTests() {}

    @AfterBatch(batch = MONDE)
    public static void apresMonde(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = EXCEPTIONS)
    public static void apresExceptions(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = EFFETS)
    public static void apresEffets(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @SuppressWarnings("unchecked")
    static <T> ForgeConfigSpec.ConfigValue<T> reglage(ForgeConfigSpec spec, String chemin) {
        Object valeur = spec.getValues().get(chemin);
        if (!(valeur instanceof ForgeConfigSpec.ConfigValue<?>)) {
            throw new IllegalStateException("réglage " + chemin + " introuvable : " + valeur);
        }
        return (ForgeConfigSpec.ConfigValue<T>) valeur;
    }

    /** Clôture létale pour les joueurs, choc de 50 points, plancher de 3 cœurs (10,2 points). */
    @BeforeBatch(batch = REGLAGES)
    public static void avantReglages(ServerLevel level) {
        letaleAvant = BlesseGameTests.<Boolean>reglage(FenceConfig.SPEC, "lethalForPlayers").get();
        degatAvant = BlesseGameTests.<Double>reglage(FenceConfig.SPEC, "playerDamage").get();
        coeursAvant = BlesseGameTests.<Double>reglage(MedicalConfig.SPEC, "medical.floorHearts").get();
        BlesseGameTests.<Boolean>reglage(FenceConfig.SPEC, "lethalForPlayers").set(true);
        BlesseGameTests.<Double>reglage(FenceConfig.SPEC, "playerDamage").set(50.0);
        BlesseGameTests.<Double>reglage(MedicalConfig.SPEC, "medical.floorHearts").set(3.0);
    }

    @AfterBatch(batch = REGLAGES)
    public static void apresReglages(ServerLevel level) {
        SoinsGameTests.apres(level);
        if (letaleAvant != null) {
            BlesseGameTests.<Boolean>reglage(FenceConfig.SPEC, "lethalForPlayers").set((Boolean) letaleAvant);
        }
        if (degatAvant != null) {
            BlesseGameTests.<Double>reglage(FenceConfig.SPEC, "playerDamage").set((Double) degatAvant);
        }
        if (coeursAvant != null) {
            BlesseGameTests.<Double>reglage(MedicalConfig.SPEC, "medical.floorHearts").set((Double) coeursAvant);
        }
        letaleAvant = null;
        degatAvant = null;
        coeursAvant = null;
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    static DamageSource type(ServerPlayer p, ResourceKey<DamageType> cle) {
        return new DamageSource(p.level().registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(cle));
    }

    /** Un coup, sans la protection des coups rapprochés (plusieurs coups dans le même tic). */
    static boolean frapper(ServerPlayer p, DamageSource source, float montant) {
        p.invulnerableTime = 0;
        return p.hurt(source, montant);
    }

    static float somme(ServerPlayer p) {
        float s = 0f;
        for (PartState part : FirstAidBody.parts(p)) {
            s += part.current();
        }
        return s;
    }

    static String corps(ServerPlayer p) {
        StringBuilder b = new StringBuilder("{");
        for (PartState part : FirstAidBody.parts(p)) {
            b.append(part.part()).append('=').append(part.current()).append(' ');
        }
        return b.append("somme=").append(somme(p)).append('}').toString();
    }

    static float vie(ServerPlayer p, EnumPlayerPart part) {
        return FirstAidBody.part(p, part).orElseThrow().current();
    }

    static boolean blesse(ServerPlayer p) {
        return p.hasEffect(MedicalRegistry.WOUNDED.get());
    }

    /**
     * Vivant, relevé à 40 % de sa vie (reviveHealthPercent) : au-dessus du plancher des blessés, donc plus « Blessé »
     * (plus de sprint ralenti) ; tête et torse à 1 point au moins.
     */
    static void releve(GameTestHelper helper, ServerPlayer p, String cas, float cible) {
        helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "vivant : " + cas + " " + corps(p));
        float s = somme(p);
        helper.assertTrue(s >= cible - EPS && s <= cible + 2 * TETE_TORSE + EPS, "relevé à " + cible + " : " + cas + " " + corps(p));
        helper.assertTrue(vie(p, EnumPlayerPart.HEAD) >= TETE_TORSE - EPS
                && vie(p, EnumPlayerPart.BODY) >= TETE_TORSE - EPS, "tête et torse à 1 au moins : " + cas + " " + corps(p));
        helper.assertFalse(blesse(p), "au-dessus du plancher : plus « Blessé » : " + cas + " " + corps(p));
    }

    /** Vivant, au plancher (tête et torse relevés compris), effet « Blessé » posé. */
    static void auPlancher(GameTestHelper helper, ServerPlayer p, String cas, float plancher) {
        var derniere = p.getLastDamageSource();
        String detail = cas + " " + corps(p) + ", dernier dégât " + (derniere == null ? "aucun" : derniere.getMsgId());
        helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "vivant : " + detail);
        float s = somme(p);
        helper.assertTrue(s >= plancher - EPS && s <= plancher + 2 * TETE_TORSE + EPS, "somme au plancher : " + detail);
        helper.assertTrue(vie(p, EnumPlayerPart.HEAD) >= TETE_TORSE - EPS
                && vie(p, EnumPlayerPart.BODY) >= TETE_TORSE - EPS, "tête et torse à 1 au moins : " + detail);
        helper.assertTrue(blesse(p), "effet Blessé : " + detail);
    }

    /**
     * Un joueur qui entre est intouchable 60 tics (hors vide), décomptés par son {@code doTick} que le serveur d'essai
     * n'appelle pas : on les retire.
     */
    static void sansProtectionDEntree(ServerPlayer p) {
        net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "f_8921_");
    }

    /**
     * Le serveur de GameTest refuse le combat entre joueurs (champ {@code pvp} jamais posé) : un coup d'un joueur, vrai
     * ou faux, n'y porte pas. Permis le temps du coup seulement, puis rendu.
     */
    static boolean avecJcJ(GameTestHelper helper, java.util.function.BooleanSupplier coup) {
        var serveur = helper.getLevel().getServer();
        boolean avant = serveur.isPvpAllowed();
        serveur.setPvpAllowed(true);
        try {
            return coup.getAsBoolean();
        } finally {
            serveur.setPvpAllowed(avant);
        }
    }

    /** Tous les membres pleins. */
    static void soigner(ServerPlayer p) {
        for (PartState part : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, part.part(), part.max());
        }
    }

    /**
     * Une chute assez forte pour mettre au plancher casse aussi les jambes (lot M4), et la gêne d'une fracture se
     * multiplie avec celle du blessé : retirée par les essais qui mesurent la seconde seule.
     */
    static void sansFractures(ServerPlayer p) {
        dev.oneforallsurvival.medical.BodyWounds.clear(p);
        FractureGameTests.rafraichir(p);
    }

    /** Exactement au plancher (6,8), tête et torse à 2 : blessé par la somme seule. */
    static void poserAuPlancher(ServerPlayer p) {
        FirstAidBody.set(p, EnumPlayerPart.HEAD, 2f);
        FirstAidBody.set(p, EnumPlayerPart.BODY, 2f);
        FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 0.7f);
        FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 0.7f);
        for (EnumPlayerPart part : new EnumPlayerPart[] {EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG,
                EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT}) {
            FirstAidBody.set(p, part, 0.35f);
        }
    }

    static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DEFAULT_ROLE_ID, new Vec3(x, 1, z));
        sansProtectionDEntree(j.joueur());
        soigner(j.joueur());
        j.joueur().removeEffect(MedicalRegistry.WOUNDED.get());
        return j;
    }

    // --- Le monde ne tue plus --------------------------------------------------------------------------------------

    /** Chute de 60 blocs par le vrai chemin du jeu (57 points) : vivant, au plancher ; la vie vanilla suit, non nulle. */
    @GameTest(template = "test/plancher", batch = MONDE)
    public static void uneChuteDeSoixanteBlocsLaisseBlesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_chute", 3.5, 3.5).joueur();
            p.causeFallDamage(60f, 1f, p.damageSources().fall());
            auPlancher(helper, p, "chute", PLANCHER);
            for (int i = 0; i < 3; i++) {
                p.doTick();
            }
            helper.assertTrue(p.getHealth() > 3.9f && p.getHealth() < 5.2f && !p.isDeadOrDying(),
                    "vie vanilla d'environ 2 cœurs : " + p.getHealth());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Dix coups d'un zombie à 1 000 d'attaque, dans le même tic : vivant, à terre (un mob met à terre depuis le 19/12/2026). */
    @GameTest(template = "test/plancher", batch = MONDE)
    public static void unZombieNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_zomb", 3.5, 3.5).joueur();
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
            helper.assertTrue(touches == 1, "un coup porte, les neuf autres tombent sur un joueur à terre : " + touches);
            ATerreGameTests.estATerre(helper, p, "zombie");
            helper.assertTrue(somme(p) >= PLANCHER - EPS && somme(p) <= PLANCHER + 2 * TETE_TORSE + EPS,
                    "parties au plancher : " + corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = MONDE)
    public static void laLaveNeTuePas(GameTestHelper helper) {
        unCoupDuMonde(helper, "bl_lave", DamageTypes.LAVA);
    }

    @GameTest(template = "test/plancher", batch = MONDE)
    public static void laNoyadeNeTuePas(GameTestHelper helper) {
        unCoupDuMonde(helper, "bl_noye", DamageTypes.DROWN);
    }

    @GameTest(template = "test/plancher", batch = MONDE)
    public static void lAsphyxieNeTuePas(GameTestHelper helper) {
        unCoupDuMonde(helper, "bl_mur", DamageTypes.IN_WALL);
    }

    @GameTest(template = "test/plancher", batch = MONDE)
    public static void laFaimNeTuePas(GameTestHelper helper) {
        unCoupDuMonde(helper, "bl_faim", DamageTypes.STARVE);
    }

    /** Un coup de 1 000 points de ce type, puis cinq autres dans le même tic : vivant, au plancher, sans rien perdre. */
    private static void unCoupDuMonde(GameTestHelper helper, String nom, ResourceKey<DamageType> cle) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, nom, 3.5, 3.5).joueur();
            helper.assertTrue(frapper(p, type(p, cle), 1000f), cle.location() + " : le coup doit porter");
            auPlancher(helper, p, cle.location().toString(), PLANCHER);
            // Le relevage de la tête laisse un peu au-dessus du plancher : le coup suivant y ramène, puis plus rien.
            frapper(p, type(p, cle), 1000f);
            helper.assertTrue(Math.abs(somme(p) - PLANCHER) < EPS, "second coup : exactement le plancher " + corps(p));
            float apres = somme(p);
            for (int i = 0; i < 4; i++) {
                frapper(p, type(p, cle), 1000f);
            }
            auPlancher(helper, p, cle.location() + " x6", PLANCHER);
            helper.assertTrue(Math.abs(somme(p) - apres) < EPS, "au plancher, plus rien ne part : " + corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un déployeur de Create frappe par un {@link FakePlayer} : c'est le monde, pas un joueur. */
    @GameTest(template = "test/plancher", batch = MONDE)
    public static void unDeployeurNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_depl", 3.5, 3.5).joueur();
            FakePlayer deployeur = FakePlayerFactory.getMinecraft(helper.getLevel());
            boolean porte = avecJcJ(helper, () -> frapper(p, p.damageSources().playerAttack(deployeur), 1000f));
            helper.assertTrue(porte, "le coup doit porter");
            helper.assertTrue(DamageOrigin.classify(p.damageSources().playerAttack(deployeur), p) == DamageOrigin.WORLD,
                    "un faux joueur compte comme le monde");
            auPlancher(helper, p, "déployeur", PLANCHER);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un dégât qui ne franchit pas le plancher passe entier : 3 points de chute, rien de rendu, pas blessé. */
    @GameTest(template = "test/plancher", batch = MONDE)
    public static void unDegatAuDessusDuPlancherPasseEntier(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_leger", 3.5, 3.5).joueur();
            float tete = vie(p, EnumPlayerPart.HEAD);
            float torse = vie(p, EnumPlayerPart.BODY);
            helper.assertTrue(frapper(p, type(p, DamageTypes.FALL), 3f), "le coup doit porter");
            helper.assertTrue(Math.abs(somme(p) - 31f) < EPS, "34 - 3 = 31 : " + corps(p));
            helper.assertTrue(vie(p, EnumPlayerPart.HEAD) == tete && vie(p, EnumPlayerPart.BODY) == torse,
                    "tête et torse intacts : " + corps(p));
            helper.assertTrue(!blesse(p), "pas blessé : " + corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Ce qui tue encore -----------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = EXCEPTIONS)
    public static void leVideTue(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_vide", 3.5, 3.5).joueur();
            helper.assertTrue(DamageOrigin.classify(p.damageSources().fellOutOfWorld(), p) == DamageOrigin.ALWAYS_LETHAL,
                    "le vide est létal");
            frapper(p, p.damageSources().fellOutOfWorld(), 1000f);
            helper.assertTrue(p.isDeadOrDying(), "le vide tue : " + corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = EXCEPTIONS)
    public static void killTue(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_kill", 2.5, 3.5).joueur();
            p.invulnerableTime = 0;
            p.kill();
            helper.assertTrue(p.isDeadOrDying(), "/kill tue : " + corps(p));
            // /kill frappe de Float.MAX_VALUE, que First Aid tue sans répartir (javap de EventHandler.onLivingHurt) :
            // le tag ne se voit qu'avec un montant ordinaire du même type.
            ServerPlayer q = joueur(s, "bl_kill2", 5.5, 3.5).joueur();
            frapper(q, q.damageSources().genericKill(), 1000f);
            helper.assertTrue(q.isDeadOrDying(), "generic_kill de 1 000 tue aussi : " + corps(q));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Q4 : rien de plus qu'un plancher, sauf la lave. Trois blessés coincés 10 s, chacun dans sa case fermée : dans la
     * lave, sous l'eau (sans air), la tête dans la pierre. Ils prennent des dégâts tout du long (le dernier dégât est
     * bien celui de leur piège). Celui de l'eau et celui du mur ne meurent pas ; celui de la lave meurt, car il y reste
     * plus que {@code lavaDeathSeconds} (5 s par défaut) d'affilée.
     */
    @GameTest(template = "test/plancher", batch = EXCEPTIONS, timeoutTicks = 400)
    public static void unBlesseCoinceNeMeurtPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        // Lave : colonne en (1, z 1) ; eau : colonne en (6, z 6) ; mur : pierre à hauteur de tête en (1, z 6).
        for (BlockPos p : List.of(new BlockPos(2, 1, 1), new BlockPos(2, 2, 1), new BlockPos(1, 1, 2),
                new BlockPos(1, 2, 2), new BlockPos(5, 1, 6), new BlockPos(5, 2, 6), new BlockPos(6, 1, 5),
                new BlockPos(6, 2, 5), new BlockPos(2, 1, 6), new BlockPos(2, 2, 6), new BlockPos(1, 1, 5),
                new BlockPos(1, 2, 5), new BlockPos(1, 2, 6))) {
            helper.setBlock(p, Blocks.STONE);
        }
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.LAVA);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.LAVA);
        helper.setBlock(new BlockPos(6, 1, 6), Blocks.WATER);
        helper.setBlock(new BlockPos(6, 2, 6), Blocks.WATER);
        // La lave met aussi le feu : son dernier dégât peut être la brûlure.
        Map<String, List<String>> attendus = Map.of("lava", List.of("lava", "onFire", "inFire"), "drown",
                List.of("drown"), "inWall", List.of("inWall"));
        Map<String, ServerPlayer> pieges = new java.util.LinkedHashMap<>();
        pieges.put("lava", joueur(s, "bl_lave", 1.5, 1.5).joueur());
        pieges.put("drown", joueur(s, "bl_eau", 6.5, 6.5).joueur());
        pieges.put("inWall", joueur(s, "bl_mur", 1.5, 6.5).joueur());
        for (ServerPlayer p : pieges.values()) {
            // Près du plancher dès le départ (9 points), pour l'atteindre en quelques secondes.
            for (PartState part : FirstAidBody.parts(p)) {
                FirstAidBody.set(p, part.part(), part.part() == EnumPlayerPart.BODY ? 2f : 1f);
            }
        }
        pieges.get("drown").setAirSupply(0);
        helper.assertTrue(pieges.get("inWall").isInWall(), "la tête du joueur du mur doit être dans la pierre");
        List<String> morts = new ArrayList<>();
        // Le dernier dégât s'oublie après 40 tics sans coup : on garde le dernier vu.
        Map<String, String> vus = new java.util.HashMap<>();
        helper.onEachTick(() -> {
            for (Map.Entry<String, ServerPlayer> e : pieges.entrySet()) {
                ServerPlayer p = e.getValue();
                if (p.isAlive()) {
                    p.doTick();
                    if (p.getLastDamageSource() != null) {
                        vus.put(e.getKey(), p.getLastDamageSource().getMsgId());
                    }
                } else if (morts.stream().noneMatch(m -> m.startsWith(e.getKey()))) {
                    morts.add(e.getKey() + " " + corps(p));
                }
            }
        });
        helper.runAfterDelay(200, () -> {
            try {
                helper.assertTrue(morts.size() == 1 && morts.get(0).startsWith("lava"),
                        "seule la lave tue, après son délai : " + morts);
                for (Map.Entry<String, ServerPlayer> e : pieges.entrySet()) {
                    ServerPlayer p = e.getValue();
                    String vu = vus.get(e.getKey());
                    helper.assertTrue(vu != null && attendus.get(e.getKey()).contains(vu),
                            e.getKey() + " : dernier dégât " + vu + " " + corps(p));
                    if (!e.getKey().equals("lava")) {
                        auPlancher(helper, p, e.getKey(), PLANCHER);
                    }
                }
            } finally {
                s.ranger();
            }
            helper.succeed();
        });
    }

    // --- Les effets du blessé --------------------------------------------------------------------------------------

    /**
     * Au plancher : l'effet Blessé est posé (icône, avertissement) mais ne gêne plus (décision du 19/12) : marche et
     * minage comme un joueur sain, aucun modificateur de vitesse sur l'attribut.
     */
    @GameTest(template = "test/plancher", batch = EFFETS)
    public static void leBlesseEstAvertiSansEtreGene(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "bl_eff", 2.5, 3.5).joueur();
            ServerPlayer sain = joueur(s, "bl_sain", 5.5, 3.5).joueur();
            double marcheAvant = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            frapper(p, type(p, DamageTypes.FALL), 1000f);
            auPlancher(helper, p, "chute", PLANCHER);
            sansFractures(p);
            double marche = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(blesse(p), "l'effet Blessé est posé");
            helper.assertTrue(Math.abs(marche - marcheAvant) < 1e-6, "marche inchangée : " + marcheAvant + " → " + marche);
            var mod = p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(WoundedEffect.speedModifierId());
            helper.assertTrue(mod == null, "aucun modificateur de vitesse du blessé");
            var pierre = Blocks.STONE.defaultBlockState();
            float lent = p.getDestroySpeed(pierre);
            float normal = sain.getDestroySpeed(pierre);
            helper.assertTrue(normal > 0 && Math.abs(lent / normal - 1f) < 1e-4, "minage inchangé : " + normal + " → "
                    + lent);
            helper.assertTrue(!blesse(sain), "le joueur sain n'est pas blessé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Au-dessus du plancher, rien : un blessé remonté (somme 6,9, tête et torse à 2) perd l'effet au recalcul suivant
     * (20 tics au plus), sa marche revient ; un joueur posé un dixième au-dessus du plancher ne le reçoit jamais.
     */
    @GameTest(template = "test/plancher", batch = EFFETS, timeoutTicks = 200)
    public static void aucunEffetAuDessusDuPlancher(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = joueur(s, "bl_haut", 2.5, 3.5).joueur();
        ServerPlayer juste = joueur(s, "bl_juste", 5.5, 3.5).joueur();
        double marcheAvant = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.startSequence()
                .thenExecute(() -> {
                    frapper(p, type(p, DamageTypes.FALL), 1000f);
                    auPlancher(helper, p, "chute", PLANCHER);
                    sansFractures(p);
                    poserAuPlancher(p);
                    FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 0.8f); // 6,9
                    poserAuPlancher(juste);
                    FirstAidBody.set(juste, EnumPlayerPart.LEFT_ARM, 0.8f);
                })
                .thenWaitUntil(() -> helper.assertTrue(!blesse(p), "effet retiré au-dessus du plancher : " + corps(p)))
                .thenIdle(RECALCUL + 5)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!blesse(p), "toujours pas blessé : " + corps(p));
                        helper.assertTrue(!blesse(juste), "un dixième au-dessus : jamais blessé " + corps(juste));
                        helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - marcheAvant) < 1e-6,
                                "marche rendue : " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Reporté de la tâche 5 : au plancher (6,8 points, blessé), le vrai bandage de fortune sur le bras gauche (0,7 →
     * 2, plafond de la moitié) le fait remonter ; l'effet part au recalcul suivant.
     */
    @GameTest(template = "test/plancher", batch = EFFETS, timeoutTicks = 300)
    public static void leBandageFaitSortirDuPlancher(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = joueur(s, "bl_band", 3.5, 3.5);
        ServerPlayer p = j.joueur();
        helper.startSequence()
                .thenExecute(() -> poserAuPlancher(p))
                .thenWaitUntil(() -> helper.assertTrue(blesse(p), "effet posé au plancher : " + corps(p)))
                .thenExecute(() -> {
                    SoinsReservesGameTests.enMain(p, new ItemStack(BandageGameTests.bandage(), 2));
                    p.setShiftKeyDown(false);
                    j.soinsOuvertsRecus();
                    SoinsReservesGameTests.utiliser(p);
                    List<CarePackets.Open> ouverts = j.soinsOuvertsRecus();
                    helper.assertTrue(ouverts.size() == 1, "soin ouvert sur soi : " + ouverts);
                    j.envoyer(new CarePackets.Choose(j.uuid(), EnumPlayerPart.LEFT_ARM, InteractionHand.MAIN_HAND,
                            BandageGameTests.BANDAGE));
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isPresent(), "le soin part"))
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> helper.assertTrue(Math.abs(vie(p, EnumPlayerPart.LEFT_ARM) - 2f) < EPS,
                        "bras gauche 0,7 → 2 : " + corps(p)))
                .thenWaitUntil(() -> helper.assertTrue(!blesse(p), "effet retiré après le bandage : " + corps(p)))
                .thenExecute(s::ranger)
                .thenSucceed();
    }

    /** Leçon du 2026-11-24 : un blessé qui part et revient est toujours blessé (effet et parties gardés). */
    @GameTest(template = "test/plancher", batch = EFFETS, timeoutTicks = 200)
    public static void leBlesseLeResteApresDeconnexion(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = joueur(s, "bl_part", 3.5, 3.5);
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        AtomicReference<Float> sommeAvant = new AtomicReference<>();
        helper.startSequence()
                .thenExecute(() -> {
                    ServerPlayer p = j.joueur();
                    frapper(p, type(p, DamageTypes.FALL), 1000f);
                    auPlancher(helper, p, "avant de partir", PLANCHER);
                    sommeAvant.set(somme(p));
                    String nom = p.getGameProfile().getName();
                    j.quitter();
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(3.5, 1,
                            3.5))));
                    sansProtectionDEntree(retour.get().joueur());
                })
                .thenIdle(RECALCUL + 5)
                .thenExecute(() -> {
                    JoueurDeTest r = retour.get();
                    try {
                        ServerPlayer p = r.joueur();
                        helper.assertTrue(p != j.joueur(), "nouveau joueur après le retour");
                        helper.assertTrue(Math.abs(somme(p) - sommeAvant.get()) < EPS,
                                "parties gardées : " + sommeAvant.get() + " → " + corps(p));
                        auPlancher(helper, p, "après le retour", PLANCHER);
                        helper.assertTrue(p.getEffect(MedicalRegistry.WOUNDED.get()).isInfiniteDuration(),
                                "effet sans durée");
                    } finally {
                        r.quitter();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    // --- Réglages --------------------------------------------------------------------------------------------------

    /**
     * La clôture réglée létale pour les joueurs (choc de 50 points, tête et torse non épargnés) ne tue plus : comme tout
     * dégât du monde, elle laisse au plancher (ici 3 cœurs, 10,2 points).
     */
    @GameTest(template = "test/plancher", batch = REGLAGES)
    public static void laClotureLetaleNeTuePlus(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            helper.assertTrue(FenceConfig.lethalForPlayers() && FenceConfig.playerDamage() == 50.0,
                    "réglages du lot : clôture létale, 50 points");
            ServerPlayer p = joueur(s, "bl_clot", 3.5, 3.5).joueur();
            helper.setBlock(new BlockPos(3, 1, 5), FenceRegistry.ELECTRIFIER.get());
            ElectrifierBlockEntity be = (ElectrifierBlockEntity) helper.getBlockEntity(new BlockPos(3, 1, 5));
            helper.assertTrue(be != null, "électrificateur absent");
            p.invulnerableTime = 0;
            be.shock(p, helper.absoluteVec(new Vec3(3.5, 1.5, 5.5)));
            var derniere = p.getLastDamageSource();
            helper.assertTrue(derniere != null && derniere.is(FenceRegistry.DAMAGE_TYPE), "choc de la clôture reçu : "
                    + (derniere == null ? "aucun" : derniere.getMsgId()));
            auPlancher(helper, p, "clôture létale", 10.2f);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le plancher se règle : 3 cœurs = 10,2 points ; une chute de 1 000 s'y arrête exactement. */
    @GameTest(template = "test/plancher", batch = REGLAGES)
    public static void lePlancherSeRegle(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            helper.assertTrue(MedicalConfig.floorHearts() == 3f, "réglage du lot : 3 cœurs");
            ServerPlayer p = joueur(s, "bl_regl", 3.5, 3.5).joueur();
            frapper(p, type(p, DamageTypes.FALL), 1000f);
            auPlancher(helper, p, "plancher de 3 cœurs", 10.2f);
            helper.assertTrue(Math.abs(somme(p) - 10.2f) < EPS, "exactement 10,2 : " + corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
