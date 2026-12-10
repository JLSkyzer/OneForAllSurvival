package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import java.time.LocalDate;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

/**
 * La clôture de minuit de la mairie, émetteur du jour {@value #KIND} du prélèvement ({@link DailyDebit}) : la taxe sur
 * les ventes décidée la veille entre en vigueur ({@link TownTaxes#applyNext}). L'horloge est celle du prélèvement : un
 * jour n'est clos qu'une fois, le rattrapage après un arrêt est borné. L'impôt (lot M3) s'émettra ici. Fil du serveur.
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
            LOGGER.info("Mairie : cloture du {} : taxe sur les ventes a {} %", day, taxes.salesPercent());
        }
    }
}
