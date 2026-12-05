package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyCommands;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La ligne des abonnements du téléphone dans {@code /eco stats} (lot T6, tâche 3). Dans un lot à lui : elle compte des
 * totaux globaux (registre de l'économie). Opérateurs et factures sur des registres à part.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AbonnementStatsGameTests {

    private static final String LOT = "telephone_t6_stats";
    private static final String CLE = "command.oneforallsurvival.eco.stats.phone";
    private static final LocalDate J = LocalDate.of(2026, 6, 14);

    private AbonnementStatsGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AbonnementGameTests.apres();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void ecoStatsCompteLesAbonnements(GameTestHelper helper) {
        AbonnementGameTests.essai(helper, e -> {
            JoueurDeTest f = e.joueur("ab_sta_f", new Vec3(3.5, 0, 2.5));
            JoueurDeTest a = e.joueur("ab_sta_a", new Vec3(2.5, 0, 4.5));
            PhoneOperator op = e.operateur(f, 10L);
            e.operateurs.setNextTaxPercent(20);
            e.operateurs.applyNextTax();
            e.carte(op, a);
            e.donner(a, 10);
            EconomyLedger journal = EconomyLedger.get(e.serveur);
            long payes = journal.phoneBillsPaid();
            long total = journal.phonePaidTotal();
            long taxes = journal.totalTransferred(MoneyTransfer.PHONE_TAX);
            List<String> avant = ligne(helper, e);
            helper.assertTrue(avant.equals(attendu(payes, total, taxes, 0L)), "avant : " + avant);
            e.tourner();
            helper.assertTrue(e.clore(J) == 1, "J clos");
            List<String> apres = ligne(helper, e);
            helper.assertTrue(apres.equals(attendu(payes + 1, total + 10L, taxes + 2L, 8L)), "après : " + apres);
        });
    }

    /** Les arguments de la ligne des abonnements du tableau, tels que la commande les écrit. */
    private static List<String> ligne(GameTestHelper helper, AbonnementGameTests.Essai e) {
        Component tableau = EconomyCommands.statsReport(e.serveur, e.factures, new PowerSuppliers(), e.operateurs);
        List<Component> lignes = tableau.getSiblings().stream()
                .filter(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals(CLE)).toList();
        helper.assertTrue(lignes.size() == 1, "une ligne des abonnements : " + lignes.size());
        List<String> out = textes(lignes.get(0));
        helper.assertTrue(out.equals(textes(EconomyCommands.phoneStatsLine(EconomyLedger.get(e.serveur), e.operateurs))),
                "la même ligne que la fonction de la commande");
        return out;
    }

    private static List<String> textes(Component ligne) {
        return ligne.getContents() instanceof TranslatableContents t ? Arrays.stream(t.getArgs())
                .map(x -> x instanceof Component c ? c.getString() : String.valueOf(x)).toList() : List.of();
    }

    private static List<String> attendu(long payes, long total, long taxes, long caisses) {
        return List.of(String.valueOf(payes), CoinMath.format(total).getString(), CoinMath.format(taxes).getString(),
                CoinMath.format(caisses).getString());
    }
}
