package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import java.time.LocalDate;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

/**
 * La clôture de minuit de la mairie, émetteur du jour {@value #KIND} du prélèvement ({@link DailyDebit}) : les taux
 * et le barème des amendes décidés la veille entrent en vigueur ({@link TownTaxes#applyNext},
 * {@link TownFines#applyNext}), puis l'impôt est prélevé ({@link TownLevy}).
 * L'horloge est celle du prélèvement : un jour n'est clos qu'une fois, le rattrapage après un arrêt est borné. Fil du
 * serveur.
 */
public final class TownDay {

    public static final String KIND = "town";

    private static final Logger LOGGER = LogUtils.getLogger();

    private TownDay() {}

    /** Inscrit l'émetteur ; après ceux de l'électricité et du téléphone. */
    public static void install() {
        DailyDebit.registerIssuer(KIND, TownDay::issue);
    }

    private static void issue(MinecraftServer server, LocalDate day, long now) {
        TownTaxes taxes = TownTaxes.get(server);
        if (taxes.applyNext()) {
            LOGGER.info("Mairie : cloture du {} : taxe sur les ventes a {} %, impot a {} %", day, taxes.salesPercent(),
                    taxes.wealthPercent());
        }
        if (TownFines.get(server).applyNext()) {
            LOGGER.info("Mairie : cloture du {} : bareme des amendes mis a jour", day);
        }
        TownLevy.midnight(server, day, now);
    }
}
