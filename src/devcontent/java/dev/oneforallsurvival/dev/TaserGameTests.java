package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.StunEffect;
import dev.oneforallsurvival.police.TaserItem;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le taser bricolé (lot P2, tâche 3) : dans les mains d'un policier, un tir au regard, à 8 blocs au plus et jamais à
 * travers un bloc plein, consomme une charge, étourdit la cible et lui fait à peine mal, sans jamais la mettre à
 * terre. Un citoyen ne tire pas, une cible à terre est épargnée. Les tirs passent par le vrai chemin du serveur
 * ({@code gameMode.useItem}) ou par {@link TaserItem#fire}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class TaserGameTests {

    private static final String LOT = "police_taser";
    private static final String LOT_2 = "police_taser_2";
    private static final float EPS = 1e-4f;

    private TaserGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_2)
    public static void apres2(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static ItemStack taser(int fe) {
        ItemStack pile = new ItemStack(PoliceRegistry.TASER.get());
        ItemBattery.store(pile, fe, PoliceConfig.taserCapacity());
        return pile;
    }

    private static int charge(ItemStack pile) {
        return ItemBattery.stored(pile, PoliceConfig.taserCapacity());
    }

    private static ServerPlayer policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        return s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(x, 1, z)).joueur();
    }

    private static ServerPlayer citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return BlesseGameTests.joueur(s, nom, x, z).joueur();
    }

    private static Zombie zombie(GameTestHelper helper, double x, double y, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        zombie.moveTo(helper.absoluteVec(new Vec3(x, y, z)));
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setPersistenceRequired();
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    /** Tourne le joueur vers le milieu du corps de la cible. */
    private static void viser(ServerPlayer p, Vec3 point) {
        Vec3 d = point.subtract(p.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.setYHeadRot(yaw);
    }

    private static Vec3 milieu(net.minecraft.world.entity.Entity e) {
        return e.getBoundingBox().getCenter();
    }

    /** Un tir sur le délai remis à zéro, combat entre joueurs permis le temps du tir. */
    private static TaserItem.Shot tirer(GameTestHelper helper, ServerPlayer p, ItemStack pile) {
        p.getCooldowns().removeCooldown(PoliceRegistry.TASER.get());
        return sansRemise(helper, p, pile);
    }

    private static TaserItem.Shot sansRemise(GameTestHelper helper, ServerPlayer p, ItemStack pile) {
        TaserItem.Shot[] tir = new TaserItem.Shot[1];
        BlesseGameTests.avecJcJ(helper, () -> {
            tir[0] = TaserItem.fire(p, pile);
            return true;
        });
        return tir[0];
    }

    private static List<PoliceJournal.Entry> lignes(GameTestHelper helper, ServerPlayer auteur) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .filter(e -> e.action() == PoliceAction.TASE && auteur.getUUID().equals(e.author()))
                .toList();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unTaserDechargeNeFaitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "ta_vide", 1.5, 2.5);
            Zombie cible = zombie(helper, 4.5, 1, 2.5);
            viser(p, milieu(cible));
            ItemStack pile = taser(PoliceConfig.taserShotCost() - 1);
            TaserItem.Shot tir = sansRemise(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.EMPTY, "tir à vide : " + tir);
            helper.assertTrue(charge(pile) == PoliceConfig.taserShotCost() - 1, "la charge reste : " + charge(pile));
            helper.assertTrue(cible.getHealth() == cible.getMaxHealth()
                    && !cible.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "rien sur la cible : " + cible.getHealth());
            helper.assertTrue(!p.getCooldowns().isOnCooldown(PoliceRegistry.TASER.get()), "aucun délai");
            helper.assertTrue(lignes(helper, p).isEmpty(), "rien au journal");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unTirEtourditEtConsommeUneCharge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            helper.assertTrue(PoliceConfig.taserCapacity() == 6000 && PoliceConfig.taserShotCost() == 1000
                    && PoliceConfig.taserRange() == 8 && PoliceConfig.taserCooldownSeconds() == 5
                    && PoliceConfig.taserStunSeconds() == 5 && PoliceConfig.taserDamage() == 1.0f, "réglages de départ");
            ServerPlayer p = policier(s, "ta_tir", 3.5, 3.5);
            Zombie cible = zombie(helper, 5.5, 1, 3.5);
            ItemStack pile = taser(6000);
            // Par le vrai chemin du clic droit.
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            viser(p, milieu(cible));
            InteractionResult geste = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(geste.consumesAction(), "le clic tire : " + geste);
            helper.assertTrue(charge(pile) == 5000, "une charge : " + charge(pile));
            helper.assertTrue(cible.getHealth() < cible.getMaxHealth() && cible.getHealth() >= cible.getMaxHealth() - 1.01f,
                    "dégât minime : " + cible.getHealth());
            var lent = cible.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(lent != null && lent.getAmplifier() == 3 && lent.getDuration() == 100,
                    "mob étourdi 5 s : " + lent);
            helper.assertTrue(p.getCooldowns().isOnCooldown(PoliceRegistry.TASER.get()), "délai entre deux tirs");
            Vec3 elan = cible.getDeltaMovement();
            helper.assertTrue(Math.abs(elan.x) < EPS && Math.abs(elan.z) < EPS, "aucun recul : " + elan);

            // La portée, tirée droit en l'air : 7 blocs oui, 9 non.
            helper.setBlock(new BlockPos(3, 4, 3), Blocks.AIR);
            cible.discard();
            double oeil = 1 + p.getEyeHeight();
            Zombie pres = zombie(helper, 3.5, oeil + 7, 3.5);
            viser(p, milieu(pres));
            TaserItem.Shot tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.HIT, "à 7 blocs : " + tir);
            pres.discard();
            Zombie loin = zombie(helper, 3.5, oeil + 9, 3.5);
            viser(p, milieu(loin));
            tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.MISS && loin.getHealth() == loin.getMaxHealth(),
                    "à 9 blocs : " + tir);
            helper.assertTrue(charge(pile) == 3000, "tout tir parti est payé : " + charge(pile));
            for (int i = 0; i < 3; i++) {
                tir = tirer(helper, p, pile);
                helper.assertTrue(tir != TaserItem.Shot.EMPTY, "six tirs par charge pleine : " + tir);
            }
            tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.EMPTY && charge(pile) == 0, "le septième est à vide : " + tir);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void niAuTraversNiEnRafale(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "ta_mur", 1.5, 2.5);
            Zombie cible = zombie(helper, 5.5, 1, 2.5);
            ItemStack pile = taser(6000);
            viser(p, milieu(cible));
            for (var bloc : List.of(Blocks.STONE, Blocks.IRON_BARS)) {
                for (int y = 1; y <= 3; y++) {
                    for (int z = 1; z <= 6; z++) {
                        var etat = bloc.defaultBlockState();
                        if (bloc == Blocks.IRON_BARS) {
                            etat = etat.setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, true)
                                    .setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, true);
                        }
                        helper.setBlock(new BlockPos(3, y, z), etat);
                    }
                }
                int avant = charge(pile);
                TaserItem.Shot tir = tirer(helper, p, pile);
                helper.assertTrue(tir == TaserItem.Shot.MISS, "à travers " + bloc + " : " + tir);
                helper.assertTrue(cible.getHealth() == cible.getMaxHealth()
                        && !cible.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "la cible n'a rien, à travers " + bloc);
                helper.assertTrue(charge(pile) == avant - 1000, "le tir parti est payé : " + charge(pile));
            }
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z <= 6; z++) {
                    helper.setBlock(new BlockPos(3, y, z), Blocks.AIR);
                }
            }
            TaserItem.Shot tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.HIT, "mur ôté : " + tir);
            // En rafale, et avec un second taser dans l'autre main : le délai est celui du joueur.
            int avant = charge(pile);
            tir = sansRemise(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.COOLING && charge(pile) == avant, "en rafale : " + tir);
            ItemStack second = taser(6000);
            p.setItemInHand(InteractionHand.OFF_HAND, second);
            tir = sansRemise(helper, p, second);
            helper.assertTrue(tir == TaserItem.Shot.COOLING && charge(second) == 6000, "second taser : " + tir);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Torse et tête presque vides : cinq tirs, rien ne passe sous le plancher, personne ne tombe à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void ilNeMetPasATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "ta_sol", 1.5, 2.5);
            ServerPlayer cible = citoyen(s, "ta_sol_c", 4.5, 2.5);
            ItemStack pile = taser(6000);
            viser(p, milieu(cible));
            boolean corps = ModList.get().isLoaded("firstaid");
            if (corps) {
                // En pleine santé : le torse seul est touché.
                float tete = BlesseGameTests.vie(cible, EnumPlayerPart.HEAD);
                float torse = BlesseGameTests.vie(cible, EnumPlayerPart.BODY);
                float somme = BlesseGameTests.somme(cible);
                cible.invulnerableTime = 0;
                helper.assertTrue(tirer(helper, p, pile) == TaserItem.Shot.HIT, "touché");
                String detail = BlesseGameTests.corps(cible);
                helper.assertTrue(BlesseGameTests.vie(cible, EnumPlayerPart.BODY) < torse - EPS
                        && BlesseGameTests.vie(cible, EnumPlayerPart.HEAD) == tete
                        && Math.abs((somme - BlesseGameTests.somme(cible))
                                - (torse - BlesseGameTests.vie(cible, EnumPlayerPart.BODY))) < EPS,
                        "le torse seul : " + detail);
                FirstAidBody.set(cible, EnumPlayerPart.HEAD, 1.5f);
                FirstAidBody.set(cible, EnumPlayerPart.BODY, 1.5f);
            } else {
                cible.setHealth(2.5f);
            }
            cible.doTick();
            for (int i = 0; i < 5; i++) {
                cible.invulnerableTime = 0;
                helper.assertTrue(tirer(helper, p, pile) == TaserItem.Shot.HIT, "touché au tir " + i);
                cible.doTick();
            }
            helper.assertTrue(cible.isAlive() && !cible.isDeadOrDying(), "le joueur vit");
            helper.assertTrue(!cible.hasEffect(MedicalRegistry.DOWNED.get()), "jamais à terre");
            helper.assertTrue(StunEffect.isStunned(cible), "au plancher, il étourdit encore");
            if (corps) {
                helper.assertTrue(BlesseGameTests.vie(cible, EnumPlayerPart.HEAD) >= 1f - EPS
                        && BlesseGameTests.vie(cible, EnumPlayerPart.BODY) >= 1f - EPS,
                        "tête et torse gardent 1 point : " + BlesseGameTests.corps(cible));
            } else {
                helper.assertTrue(cible.getHealth() >= PoliceConfig.batonSafeHealth() - EPS,
                        "sous le plancher : " + cible.getHealth());
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNeTirePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            var j = s.joueur("ta_cit", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 2.5));
            ServerPlayer p = j.joueur();
            Zombie cible = zombie(helper, 4.5, 1, 2.5);
            ItemStack pile = taser(6000);
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            viser(p, milieu(cible));
            j.clesRecues();
            InteractionResult geste = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(geste == InteractionResult.FAIL, "geste refusé : " + geste);
            helper.assertTrue(charge(pile) == 6000 && cible.getHealth() == cible.getMaxHealth()
                    && !cible.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "rien ne part, rien n'est perdu : " + charge(pile));
            long refus = j.clesRecues().stream().filter("message.oneforallsurvival.police_only"::equals).count();
            helper.assertTrue(refus == 1, "un refus, dit une fois : " + refus);
            helper.assertTrue(!p.getCooldowns().isOnCooldown(PoliceRegistry.TASER.get()), "aucun délai");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ni sur un joueur à terre, ni par un policier à terre : rien ne part. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneCibleATerreEstEpargnee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = null;
        ServerPlayer cible = null;
        try {
            p = policier(s, "ta_at", 1.5, 2.5);
            cible = citoyen(s, "ta_at_c", 4.5, 2.5);
            ItemStack pile = taser(6000);
            DownedState.put(cible, new DownedState(6000, helper.getLevel().getGameTime()));
            viser(p, milieu(cible));
            float avant = cible.getHealth();
            TaserItem.Shot tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.NOT_ALLOWED && charge(pile) == 6000, "cible à terre : " + tir);
            helper.assertTrue(cible.getHealth() == avant && !StunEffect.isStunned(cible), "épargnée");
            helper.assertTrue(lignes(helper, p).isEmpty(), "rien au journal");
            DownedState.clear(cible);
            DownedState.put(p, new DownedState(6000, helper.getLevel().getGameTime()));
            viser(p, milieu(cible));
            tir = tirer(helper, p, pile);
            helper.assertTrue(tir == TaserItem.Shot.NOT_ALLOWED && charge(pile) == 6000, "tireur à terre : " + tir);
            helper.assertTrue(!StunEffect.isStunned(cible), "rien sur la cible");
        } finally {
            for (ServerPlayer j : new ServerPlayer[] {p, cible}) {
                if (j != null) {
                    DownedState.clear(j);
                    MedicalEffects.remove(j, MedicalRegistry.DOWNED.get());
                    j.setForcedPose(null);
                }
            }
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void sEstRechargeAccroupiSurUneSource(GameTestHelper helper) {
        // La scène d'abord : elle referme l'espace et effacerait la source posée avant elle.
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos sourcePos = new BlockPos(3, 1, 1);
        helper.setBlock(sourcePos, DevBlocks.testSource());
        TestSourceBlockEntity source = (TestSourceBlockEntity) helper.getBlockEntity(sourcePos);
        try {
            helper.assertTrue(source != null && source.stocke() == 3000, "la source devait avoir 3000 FE");
            ServerPlayer p = policier(s, "ta_src", 2.5, 3.5);
            ItemStack pile = taser(500);
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            BlockPos abs = helper.absolutePos(sourcePos);
            UseOnContext ctx = new UseOnContext(helper.getLevel(), p, InteractionHand.MAIN_HAND, pile,
                    new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
            p.setShiftKeyDown(false);
            helper.assertTrue(pile.getItem().onItemUseFirst(pile, ctx) == InteractionResult.PASS, "debout : le clic passe");
            helper.assertTrue(charge(pile) == 500, "debout rien ne bouge");
            p.setShiftKeyDown(true);
            InteractionResult r = pile.getItem().onItemUseFirst(pile, ctx);
            helper.assertTrue(r.consumesAction(), "accroupi sur une source : " + r);
            helper.assertTrue(charge(pile) == 3500 && source.stocke() == 0, "tout le courant de la source : "
                    + charge(pile));
            var batterie = pile.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY)
                    .orElseThrow(() -> new IllegalStateException("pas de capability d'énergie"));
            helper.assertTrue(batterie.receiveEnergy(100_000, false) == 2500 && charge(pile) == 6000, "borné à 6000");
            helper.assertTrue(batterie.extractEnergy(1000, false) == 0, "ne se vide pas de l'extérieur");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void leTirEstNoteAuJournal(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = policier(s, "ta_jl", 1.5, 2.5);
            ServerPlayer cible = citoyen(s, "ta_jl_c", 4.5, 2.5);
            ItemStack pile = taser(6000);
            viser(p, milieu(cible));
            cible.invulnerableTime = 0;
            helper.assertTrue(tirer(helper, p, pile) == TaserItem.Shot.HIT, "touché");
            helper.assertTrue(StunEffect.isStunned(cible)
                    && cible.getEffect(PoliceRegistry.STUNNED.get()).getDuration() == 100, "étourdi 5 s");
            var ecrites = lignes(helper, p);
            helper.assertTrue(ecrites.size() == 1 && cible.getUUID().equals(ecrites.get(0).target()),
                    "une ligne avec la cible : " + ecrites);
            helper.assertTrue(CriminalRecords.get(helper.getLevel().getServer()).lines(cible.getUUID()).stream()
                    .anyMatch(l -> l.action() == PoliceAction.TASE && p.getUUID().equals(l.author())), "au casier");
            // Un tir manqué est noté aussi, sans cible.
            viser(p, p.getEyePosition().add(0, 3, 0.1));
            helper.assertTrue(tirer(helper, p, pile) == TaserItem.Shot.MISS, "manqué");
            ecrites = lignes(helper, p);
            helper.assertTrue(ecrites.size() == 2 && ecrites.stream().anyMatch(e -> e.target() == null),
                    "le tir manqué au journal : " + ecrites);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Électronique et fer : la recette part à l'établi d'ingénieur, jamais sur la table ni au bureau de police. */
    @GameTest(template = "test/plancher", batch = LOT_2)
    public static void laRecetteEstALEtabliDIngenieur(GameTestHelper helper) {
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "taser");
        var table = helper.getLevel().getRecipeManager();
        helper.assertTrue(table.byKey(id).isEmpty(), "jamais sur la table");
        if (ModList.get().isLoaded("create") && ModList.get().isLoaded("createaddition")) {
            helper.assertTrue(BenchCatalog.current().kindOf(id).orElse(null) == BenchKind.ENGINEER,
                    "à l'établi d'ingénieur : " + BenchCatalog.current().kindOf(id));
        } else {
            // Sans le pack, la cellule de batterie n'existe pas : la recette non plus.
            helper.assertTrue(BenchCatalog.current().kindOf(id).orElse(BenchKind.ENGINEER) == BenchKind.ENGINEER,
                    "jamais à un autre établi : " + BenchCatalog.current().kindOf(id));
        }
        helper.assertTrue(PoliceRegistry.tabItems().stream().anyMatch(o -> o.get() == PoliceRegistry.TASER.get()),
                "à l'onglet créatif");
        helper.succeed();
    }
}
