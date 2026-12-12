package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneActionPacket.Action;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.Lock;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.net.OperatorViews;
import dev.oneforallsurvival.phone.net.PhoneBillingRules.Regime;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.SimCard;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Ce que le panneau de l'opérateur et les Réglages du téléphone montrent de l'abonnement (lot T6, tâche 4), et le
 * protocole « 18 » (lot M1). Aides et rangement : ceux d'{@link AbonnementGameTests}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AbonnementVuesGameTests {

    private static final String LOT = "telephone_t6_vues";
    private static final String CODE = "4821";

    private static final Vec3 POS_A = new Vec3(2.5, 0, 4.5);
    private static final Vec3 POS_B = new Vec3(5.5, 0, 4.5);
    private static final Vec3 POS_C = new Vec3(6.5, 0, 2.5);
    private static final Vec3 POS_F = new Vec3(3.5, 0, 2.5);

    private AbonnementVuesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AbonnementGameTests.apres();
    }

    private static OperatorView.CardLine ligne(GameTestHelper helper, OperatorView vue, SimCard carte) {
        Optional<OperatorView.CardLine> l = vue.cards().stream().filter(c -> c.simId().equals(carte.simId()))
                .findFirst();
        helper.assertTrue(l.isPresent(), "ligne de la carte " + vue.cards());
        return l.orElse(null);
    }

    private static void attendre(GameTestHelper helper, OperatorView vue, SimCard carte, Regime regime, long impaye) {
        OperatorView.CardLine l = ligne(helper, vue, carte);
        helper.assertTrue(l.regime() == regime && l.unpaid() == impaye,
                "attendu " + regime + " / " + impaye + ", vu " + l.regime() + " / " + l.unpaid());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePanneauMontreLesImpayesParCarte(GameTestHelper helper) {
        AbonnementGameTests.essai(helper, e -> {
            JoueurDeTest f = e.joueur("av_pan_f", POS_F);
            JoueurDeTest a = e.joueur("av_pan_a", POS_A);
            JoueurDeTest b = e.joueur("av_pan_b", POS_B);
            PhoneOperator op = e.operateur(f, 10L);
            e.operateurs.setNextTaxPercent(20);
            e.operateurs.applyNextTax();
            SimCard deA = e.carte(op, a);
            SimCard deB = e.carte(op, b);
            SimCard duFondateur = e.carte(op, f);
            SimCard sansNom = e.carte(op, null);
            e.donner(b, 20);
            e.tourner();
            helper.assertTrue(e.clore(AbonnementGameTests.jour(0)) == 1, "J clos");
            e.tourner();
            helper.assertTrue(e.clore(AbonnementGameTests.jour(1)) == 1, "J + 1 clos");
            OperatorView vue = OperatorViews.build(f.joueur(), e.operateurs, e.op(op), OperatorView.Source.PHONE,
                    BlockPos.ZERO, 1, 0);
            attendre(helper, vue, deA, Regime.BILLED, 20L);
            attendre(helper, vue, deB, Regime.BILLED, 0L);
            attendre(helper, vue, duFondateur, Regime.FOUNDER, 0L);
            attendre(helper, vue, sansNom, Regime.PREPAID, 0L);
            helper.assertTrue(vue.unpaidTotal() == 20L && vue.taxPercent() == 20,
                    "total " + vue.unpaidTotal() + ", taxe " + vue.taxPercent());
        });
    }

    private static void oublierFrein(GameTestHelper helper, UUID joueur) {
        try {
            Method m = PhoneService.class.getDeclaredMethod("clearThrottle", UUID.class);
            m.setAccessible(true);
            m.invoke(null, joueur);
        } catch (ReflectiveOperationException e) {
            helper.fail("frein du téléphone introuvable : " + e);
        }
    }

    private static PhoneStatePacket dernier(GameTestHelper helper, JoueurDeTest j, String quoi) {
        List<PhoneStatePacket> recus = j.etatsTelephoneRecus();
        helper.assertTrue(!recus.isEmpty(), quoi + " : aucun état reçu");
        return recus.get(recus.size() - 1);
    }

    private static PhoneStatePacket ouvrir(GameTestHelper helper, JoueurDeTest j) {
        j.etatsTelephoneRecus();
        PhoneService.Outcome r = PhoneService.open(j.joueur(), InteractionHand.MAIN_HAND);
        helper.assertTrue(r == PhoneService.Outcome.OPENED, "ouverture : " + r);
        return dernier(helper, j, "ouverture");
    }

    private static PhoneStatePacket geste(GameTestHelper helper, JoueurDeTest j, Action action, String premier) {
        Optional<PhoneSession> s = PhoneService.session(j.uuid());
        helper.assertTrue(s.isPresent(), "session ouverte attendue");
        j.etatsTelephoneRecus();
        oublierFrein(helper, j.uuid());
        PhoneService.act(j.joueur(), new PhoneActionPacket(s.map(PhoneSession::id).orElse(-1), action, premier, "",
                false));
        return dernier(helper, j, action.name());
    }

    private static PhoneNetView.Plan relire(GameTestHelper helper, JoueurDeTest j) {
        j.etatsTelephoneRecus();
        PhoneService.refresh(j.joueur());
        return dernier(helper, j, "relecture").net().plan();
    }

    private static void plan(GameTestHelper helper, PhoneNetView.Plan vu, PhoneNetView.Plan attendu, String quoi) {
        helper.assertTrue(attendu.equals(vu), quoi + " : attendu " + attendu + ", vu " + vu);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void reglagesSansPlanVerrouilleOuTelephoneDUnAutre(GameTestHelper helper) {
        try (AbonnementGameTests.Essai e = new AbonnementGameTests.Essai(helper, true, false)) {
            JoueurDeTest f = e.joueur("av_reg_f", POS_F);
            JoueurDeTest a = e.joueur("av_reg_a", POS_A);
            JoueurDeTest b = e.joueur("av_reg_b", POS_B);
            JoueurDeTest c = e.joueur("av_reg_c", POS_C);
            PhoneOperator op = e.operateur(f, 10L);
            SimCard deA = e.carte(op, a);
            e.glisser(op, deA, a);
            PhoneStatePacket neuf = ouvrir(helper, a);
            helper.assertTrue(neuf.lock() == Lock.SETUP && neuf.net().plan() == null, "sans code : " + neuf.net());
            PhoneStatePacket ouvert = geste(helper, a, Action.SETUP, CODE);
            helper.assertTrue(ouvert.lock() == Lock.UNLOCKED, "déverrouillé : " + ouvert.lock());
            plan(helper, ouvert.net().plan(), new PhoneNetView.Plan(Regime.BILLED, 10L, null, 0L, false), "propriétaire");
            helper.assertTrue(e.operateurs.setNextTariff(op.id(), 12L), "tarif 12 demain");
            plan(helper, relire(helper, a), new PhoneNetView.Plan(Regime.BILLED, 10L, 12L, 0L, false), "tarif de demain");
            e.tourner();
            helper.assertTrue(e.clore(AbonnementGameTests.jour(0)) == 1, "J clos");
            plan(helper, relire(helper, a), new PhoneNetView.Plan(Regime.BILLED, 12L, null, 10L, false), "impayé");
            helper.assertTrue(e.operateurs.setState(deA.simId(), SimCard.State.SUSPENDED), "suspendue");
            plan(helper, relire(helper, a), new PhoneNetView.Plan(Regime.BILLED, 12L, null, 10L, true), "suspendue");
            PhoneStatePacket verrou = geste(helper, a, Action.LOCK, "");
            helper.assertTrue(verrou.lock() == Lock.LOCKED && verrou.net().plan() == null, "verrouillé : " + verrou.net());
            helper.assertTrue(geste(helper, a, Action.UNLOCK, CODE).net().plan() != null, "rouvert");
            // Un autre téléphone du même type en main : rien de la ligne de la session.
            ItemStack sien = a.joueur().getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack autre = new ItemStack(PhoneRegistry.PHONE.get());
            PhoneItem.store(autre, PhoneConfig.capacity());
            PhoneItem.ensurePhoneId(autre);
            a.joueur().setItemInHand(InteractionHand.MAIN_HAND, autre);
            PhoneNetView.Plan etranger = relire(helper, a);
            helper.assertTrue(etranger == null, "autre téléphone en main : " + etranger);
            // Le téléphone de A, déverrouillé par B qui connaît le code : pas le propriétaire.
            PhoneService.close(a.joueur(), PhoneStatePacket.CloseReason.CLOSED);
            a.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            b.joueur().setItemInHand(InteractionHand.MAIN_HAND, sien);
            helper.assertTrue(ouvrir(helper, b).net().plan() == null, "verrouillé chez B");
            PhoneStatePacket chezB = geste(helper, b, Action.UNLOCK, CODE);
            helper.assertTrue(chezB.lock() == Lock.UNLOCKED && chezB.net().plan() == null,
                    "déverrouillé par un autre : " + chezB.net());
            PhoneService.close(b.joueur(), PhoneStatePacket.CloseReason.CLOSED);
            b.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            // SIM sans nom : prépayée.
            e.glisser(op, e.carte(op, null), c);
            ouvrir(helper, c);
            plan(helper, geste(helper, c, Action.SETUP, CODE).net().plan(),
                    new PhoneNetView.Plan(Regime.PREPAID, 12L, null, 0L, false), "SIM sans nom");
            // Carte du fondateur : gratuite, puis facturée dès que la mairie confie l'opérateur à un autre.
            e.glisser(op, e.carte(op, f), f);
            ouvrir(helper, f);
            plan(helper, geste(helper, f, Action.SETUP, CODE).net().plan(),
                    new PhoneNetView.Plan(Regime.FOUNDER, 12L, null, 0L, false), "fondateur");
            helper.assertTrue(OperatorCommands.setOwner(e.serveur.createCommandSourceStack(), e.operateurs, op.name(),
                    AbonnementGameTests.Essai.nom(b)) == OperatorCommands.Result.DONE, "confié à B");
            plan(helper, relire(helper, f), new PhoneNetView.Plan(Regime.BILLED, 12L, null, 0L, false),
                    "ancien fondateur");
            for (JoueurDeTest j : List.of(c, f)) {
                PhoneService.close(j.joueur(), PhoneStatePacket.CloseReason.CLOSED);
            }
        }
        helper.succeed();
    }

    /**
     * Une seule montée pour le lot : un client ou un serveur resté au « 16 » est refusé à la connexion (le « 17 » aussi,
     * depuis le lot M1 ; le « 18 » aussi, depuis le lot M2 ; le « 19 » aussi, depuis le lot P1 ; « 20 » et « 21 » depuis le lot M3 ; le « 22 » depuis le lot du maire ; « 23 » depuis le dossier à l'écran ; le « 24 » depuis le bureau du maire, protocole « 26 » ; « 28 » depuis les blessures à l'écran, lot M4).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClientEn16EstRefuse(GameTestHelper helper) {
        try {
            Field champ = SimpleChannel.class.getDeclaredField("instance");
            champ.setAccessible(true);
            Object instance = champ.get(BenchNetwork.CHANNEL);
            Method client = instance.getClass().getDeclaredMethod("tryClientVersionOnServer", String.class);
            Method serveur = instance.getClass().getDeclaredMethod("tryServerVersionOnClient", String.class);
            client.setAccessible(true);
            serveur.setAccessible(true);
            helper.assertTrue(!(Boolean) client.invoke(instance, "16") && !(Boolean) serveur.invoke(instance, "16")
                    && !(Boolean) client.invoke(instance, "17") && !(Boolean) serveur.invoke(instance, "17")
                    && !(Boolean) client.invoke(instance, "18") && !(Boolean) serveur.invoke(instance, "18")
                    && !(Boolean) client.invoke(instance, "19") && !(Boolean) serveur.invoke(instance, "19")
                    && !(Boolean) client.invoke(instance, "20") && !(Boolean) serveur.invoke(instance, "20")
                    && !(Boolean) client.invoke(instance, "21") && !(Boolean) serveur.invoke(instance, "21")
                    && !(Boolean) client.invoke(instance, "22") && !(Boolean) serveur.invoke(instance, "22")
                    && !(Boolean) client.invoke(instance, "23") && !(Boolean) serveur.invoke(instance, "23")
                    && !(Boolean) client.invoke(instance, "24") && !(Boolean) serveur.invoke(instance, "24")
                    && !(Boolean) client.invoke(instance, "25") && !(Boolean) serveur.invoke(instance, "25")
                    && !(Boolean) client.invoke(instance, "26") && !(Boolean) serveur.invoke(instance, "26")
                    && !(Boolean) client.invoke(instance, "27") && !(Boolean) serveur.invoke(instance, "27")
                    && !(Boolean) client.invoke(instance, "28") && !(Boolean) serveur.invoke(instance, "28"),
                    "les protocoles « 16 » à « 28 » doivent être refusés");
            helper.assertTrue((Boolean) client.invoke(instance, "29") && (Boolean) serveur.invoke(instance, "29"),
                    "le protocole « 29 » est accepté");
        } catch (ReflectiveOperationException ex) {
            helper.fail("canal du mod illisible : " + ex);
        }
        helper.succeed();
    }
}
