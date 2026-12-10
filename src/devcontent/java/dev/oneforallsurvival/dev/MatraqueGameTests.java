package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.police.BatonItem;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.StunEffect;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La matraque (lot P1, tâche 3) : dans les mains d'un policier, un coup retire 2 points sans jamais descendre sous le
 * plancher, ne touche que la tête et les bras sous First Aid, et peut étourdir avec une chance qui monte avec les coups
 * récents ; dans d'autres mains, ce n'est qu'un bâton. Le tirage est injecté ({@link BatonItem#useRoll}). Les coups
 * passent par le vrai chemin du serveur ({@code Player.attack}, donc {@code AttackEntityEvent}).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MatraqueGameTests {

    private static final String LOT = "police_matraque";
    private static final float EPS = 1e-4f;

    private MatraqueGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        BatonItem.useRoll(null);
        BatonItem.forgetHits();
        SoinsGameTests.apres(level);
    }

    private static ServerPlayer policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        ServerPlayer p = s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(x, 1, z)).joueur();
        SoinsReservesGameTests.enMain(p, new ItemStack(PoliceRegistry.POLICE_BATON.get()));
        return p;
    }

    private static ServerPlayer citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return BlesseGameTests.joueur(s, nom, x, z).joueur();
    }

    private static Zombie zombie(GameTestHelper helper, double x, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        zombie.moveTo(helper.absoluteVec(new Vec3(x, 1, z)));
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    /** Un coup par le vrai chemin du serveur, hors protection de coups rapprochés ; combat entre joueurs permis le temps du coup. */
    private static void coup(GameTestHelper helper, ServerPlayer p, LivingEntity cible) {
        BlesseGameTests.avecJcJ(helper, () -> {
            cible.invulnerableTime = 0;
            p.attack(cible);
            return true;
        });
    }

    private static boolean etourdi(LivingEntity e) {
        return StunEffect.isStunned(e);
    }

    /** Dix coups sur un zombie à 3 points : il en garde au moins 2 (le plancher) ; le premier coup en retire bien un. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMatraqueNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.useRoll(() -> 99);
            ServerPlayer p = policier(s, "mt_pol", 2.5, 2.5);
            Zombie cible = zombie(helper, 3.5, 2.5);
            cible.setHealth(3f);
            coup(helper, p, cible);
            // Le zombie a de l'armure : le coup (1 point permis) est un peu réduit, il reste dans (2 ; 3).
            helper.assertTrue(cible.getHealth() < 3f - EPS && cible.getHealth() >= 2f - EPS,
                    "un premier coup retire moins d'un point (3 -> entre 2 et 3) : " + cible.getHealth());
            for (int i = 0; i < 9; i++) {
                coup(helper, p, cible);
            }
            helper.assertTrue(cible.isAlive() && cible.getHealth() >= 2f - EPS,
                    "dix coups : la cible garde 2 points au moins : " + cible.getHealth());
            Zombie robuste = zombie(helper, 4.5, 2.5);
            coup(helper, p, robuste);
            helper.assertTrue(robuste.getHealth() < 18.5f && robuste.getHealth() > 17.5f,
                    "un coup de matraque : environ 2 points (armure du zombie comprise) : " + robuste.getHealth());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Sous First Aid : tête et torse faibles, dix coups, aucun ne descend sous 1 point, le joueur vit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMatraqueNeTuePasUnJoueur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.useRoll(() -> 99);
            ServerPlayer p = policier(s, "mt_pol_j", 2.5, 2.5);
            ServerPlayer cible = citoyen(s, "mt_cible_j", 3.5, 2.5);
            FirstAidBody.set(cible, EnumPlayerPart.HEAD, 2.5f);
            FirstAidBody.set(cible, EnumPlayerPart.BODY, 2.5f);
            for (EnumPlayerPart bras : new EnumPlayerPart[] {EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM}) {
                FirstAidBody.set(cible, bras, 0f);
            }
            cible.doTick();
            for (int i = 0; i < 10; i++) {
                coup(helper, p, cible);
                cible.doTick();
            }
            String detail = BlesseGameTests.corps(cible);
            helper.assertTrue(cible.isAlive() && !cible.isDeadOrDying(), "le joueur vit : " + detail);
            helper.assertTrue(BlesseGameTests.vie(cible, EnumPlayerPart.HEAD) >= 1f - EPS
                    && BlesseGameTests.vie(cible, EnumPlayerPart.BODY) >= 1f - EPS,
                    "tête et torse gardent 1 point : " + detail);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Au plancher (tête à 1 point : plus aucun dégât possible), le coup étourdit quand même : le plancher protège la vie,
     * pas l'arrestation. Un second coup dans la demi-seconde ne retire rien et ne retente pas l'étourdissement.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void auPlancherLaMatraqueEtourditEncore(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 0);
            ServerPlayer p = policier(s, "mt_sol", 2.5, 2.5);
            ServerPlayer cible = citoyen(s, "mt_sol_c", 3.5, 2.5);
            FirstAidBody.set(cible, EnumPlayerPart.HEAD, 1f);
            cible.doTick();
            float avant = BlesseGameTests.somme(cible);
            coup(helper, p, cible);
            String detail = BlesseGameTests.corps(cible);
            helper.assertTrue(Math.abs(BlesseGameTests.somme(cible) - avant) < EPS, "au plancher, aucun dégât : " + detail);
            helper.assertTrue(etourdi(cible), "au plancher, le coup étourdit : " + detail);
            helper.assertTrue(lignesStun(helper, p, cible).size() == 1, "une ligne STUN");
            StunEffect.remove(cible);
            BlesseGameTests.avecJcJ(helper, () -> {
                p.attack(cible);
                return true;
            });
            helper.assertTrue(!etourdi(cible), "dans la demi-seconde, pas de second tirage");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un citoyen avec une matraque : un bâton. Cent coups (tirage gagnant partout) : aucun étourdissement, aucune lenteur. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMatraqueDUnCitoyenNEtourditPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.useRoll(() -> 0);
            ServerPlayer p = citoyen(s, "mt_cit", 2.5, 2.5);
            SoinsReservesGameTests.enMain(p, new ItemStack(PoliceRegistry.POLICE_BATON.get()));
            ServerPlayer cible = citoyen(s, "mt_cit_cible", 3.5, 2.5);
            Zombie zombie = zombie(helper, 4.5, 2.5);
            int etourdissements = 0;
            for (int i = 0; i < 100; i++) {
                BlesseGameTests.soigner(cible);
                zombie.setHealth(20f);
                coup(helper, p, cible);
                coup(helper, p, zombie);
                if (etourdi(cible) || etourdi(zombie) || zombie.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                    etourdissements++;
                }
            }
            helper.assertTrue(etourdissements == 0, "cent coups d'un citoyen : aucun effet, vu " + etourdissements);
            zombie.setHealth(20f);
            coup(helper, p, zombie);
            helper.assertTrue(20f - zombie.getHealth() < 1.5f, "un bâton : moins de 2 points : " + zombie.getHealth());
            helper.assertTrue(!journalAContenu(helper, p, PoliceAction.STUN), "rien au journal");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    private static boolean journalAContenu(GameTestHelper helper, ServerPlayer auteur, PoliceAction action) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .anyMatch(e -> e.action() == action && auteur.getUUID().equals(e.author()));
    }

    /**
     * Tirage fixé à 40 : le premier coup (25 %) n'étourdit pas, le second (50 %, un coup récent) étourdit ; une autre
     * cible repart de 25 %.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laChanceMonteAvecLesCoupsRecents(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 40);
            ServerPlayer p = policier(s, "mt_chance", 2.5, 2.5);
            ServerPlayer a = citoyen(s, "mt_chance_a", 3.5, 2.5);
            ServerPlayer b = citoyen(s, "mt_chance_b", 4.5, 2.5);
            coup(helper, p, a);
            helper.assertTrue(!etourdi(a), "premier coup, tirage 40 contre 25 % : pas étourdi");
            coup(helper, p, b);
            helper.assertTrue(!etourdi(b), "une autre cible repart de 25 % : pas étourdie");
            coup(helper, p, a);
            helper.assertTrue(etourdi(a), "second coup sur la même cible, tirage 40 contre 50 % : étourdie");
            helper.assertTrue(!etourdi(b), "l'autre cible n'a rien reçu");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Avec 40 coups, la vie perdue vient de la tête et des bras seulement (le torse, les jambes, les pieds ne bougent
     * pas), et le total perdu est celui des coups. Le joueur est soigné entre deux coups.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void avecLePackSeulesLaTeteEtLesBrasSontTouchees(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.useRoll(() -> 99);
            ServerPlayer p = policier(s, "mt_membres", 2.5, 2.5);
            ServerPlayer cible = citoyen(s, "mt_membres_c", 3.5, 2.5);
            Map<EnumPlayerPart, Float> perte = new EnumMap<>(EnumPlayerPart.class);
            for (int i = 0; i < 40; i++) {
                BlesseGameTests.soigner(cible);
                cible.doTick();
                Map<EnumPlayerPart, Float> avant = new EnumMap<>(EnumPlayerPart.class);
                for (PartState part : FirstAidBody.parts(cible)) {
                    avant.put(part.part(), part.current());
                }
                coup(helper, p, cible);
                for (PartState part : FirstAidBody.parts(cible)) {
                    perte.merge(part.part(), avant.get(part.part()) - part.current(), Float::sum);
                }
            }
            float total = 0f;
            for (Map.Entry<EnumPlayerPart, Float> e : perte.entrySet()) {
                total += e.getValue();
                boolean permis = e.getKey() == EnumPlayerPart.HEAD || e.getKey() == EnumPlayerPart.LEFT_ARM
                        || e.getKey() == EnumPlayerPart.RIGHT_ARM;
                helper.assertTrue(permis || Math.abs(e.getValue()) < EPS,
                        e.getKey() + " ne devait rien perdre : " + perte);
            }
            helper.assertTrue(Math.abs(total - 80f) < 0.01f, "40 coups de 2 points : 80 points perdus : " + perte);
            helper.assertTrue(perte.getOrDefault(EnumPlayerPart.HEAD, 0f) > 0f
                    && perte.getOrDefault(EnumPlayerPart.LEFT_ARM, 0f) + perte.getOrDefault(EnumPlayerPart.RIGHT_ARM, 0f) > 0f,
                    "la tête et les bras encaissent : " + perte);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un coup qui étourdit laisse une ligne STUN (auteur, cible) ; un coup qui n'étourdit pas n'en laisse pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupEstNoteAuJournal(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.forgetHits();
            ServerPlayer p = policier(s, "mt_journal", 2.5, 2.5);
            ServerPlayer cible = citoyen(s, "mt_journal_c", 3.5, 2.5);
            BatonItem.useRoll(() -> 99);
            coup(helper, p, cible);
            helper.assertTrue(lignesStun(helper, p, cible).isEmpty() && !etourdi(cible),
                    "un coup qui n'étourdit pas ne laisse pas de ligne STUN");
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 0);
            coup(helper, p, cible);
            List<PoliceJournal.Entry> lignes = lignesStun(helper, p, cible);
            helper.assertTrue(etourdi(cible) && lignes.size() == 1, "étourdi : une ligne STUN : " + lignes);
            helper.assertTrue(lignes.get(0).detail().contains("25"), "la chance est notée : " + lignes.get(0).detail());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    private static List<PoliceJournal.Entry> lignesStun(GameTestHelper helper, ServerPlayer p, ServerPlayer cible) {
        return PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                .filter(e -> e.action() == PoliceAction.STUN && p.getUUID().equals(e.author())
                        && cible.getUUID().equals(e.target()))
                .toList();
    }

    /** Un joueur à terre ne reçoit rien : ni dégât, ni étourdissement, ni ligne ; le policier est prévenu. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMatraqueEstSansEffetSurUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 0);
            JoueurDeTest police = s.joueur("mt_terre", RoleBook.POLICE_ROLE_ID, new Vec3(2.5, 1, 2.5));
            SoinsReservesGameTests.enMain(police.joueur(), new ItemStack(PoliceRegistry.POLICE_BATON.get()));
            ServerPlayer cible = citoyen(s, "mt_terre_c", 3.5, 2.5);
            float avant = BlesseGameTests.somme(cible);
            DownedState.put(cible, new DownedState(6000, helper.getLevel().getGameTime()));
            try {
                police.clesRecues();
                coup(helper, police.joueur(), cible);
                helper.assertTrue(Math.abs(BlesseGameTests.somme(cible) - avant) < EPS && !etourdi(cible),
                        "à terre : aucun dégât, pas d'étourdissement : " + BlesseGameTests.corps(cible));
                helper.assertTrue(lignesStun(helper, police.joueur(), cible).isEmpty(), "aucune ligne");
                helper.assertTrue(police.clesRecues().contains("message.oneforallsurvival.police.target_downed"),
                        "le policier est prévenu");
            } finally {
                DownedState.clear(cible);
            }
            coup(helper, police.joueur(), cible);
            helper.assertTrue(BlesseGameTests.somme(cible) < avant - EPS && etourdi(cible),
                    "relevé : le coup porte de nouveau : " + BlesseGameTests.corps(cible));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Sur un mob : de la lenteur et jamais l'étourdissement ; un policier étourdi ne frappe pas avec sa matraque. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void surUnMobLaMatraquePoseDeLaLenteurSeule(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BatonItem.forgetHits();
            BatonItem.useRoll(() -> 0);
            ServerPlayer p = policier(s, "mt_mob", 2.5, 2.5);
            Zombie cible = zombie(helper, 3.5, 2.5);
            coup(helper, p, cible);
            helper.assertTrue(cible.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !etourdi(cible),
                    "le mob est ralenti, pas étourdi : " + cible.getActiveEffects());
            Zombie autre = zombie(helper, 4.5, 2.5);
            StunEffect.apply(p, 200);
            coup(helper, p, autre);
            helper.assertTrue(autre.getHealth() >= 20f - EPS && !autre.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "un policier étourdi ne frappe pas : " + autre.getHealth());
            StunEffect.remove(p);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
