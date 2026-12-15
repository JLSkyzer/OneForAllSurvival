package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.AssaultTraces.Trace;
import dev.oneforallsurvival.medical.WoundNature;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Compose le constat d'une agression à partir du registre caché des mises à terre (lot P4, feature 57). Pur. Un constat
 * couvre la <b>dernière mise à terre</b> de la victime : une ligne « mis à terre » puis, s'il y en a, une ligne
 * « achevé à terre » par agresseur (le cahier veut que la police sache s'il y a eu acharnement). Chaque ligne ne porte que
 * la nature, l'objet tenu, le lieu et la date : <b>jamais l'agresseur</b>, dont l'identifiant ne sort pas de cette classe.
 */
public final class AssaultReports {

    private AssaultReports() {}

    /** Les traces de la dernière mise à terre : la ligne DOWNED d'épisode le plus récent et ses achèvements. */
    public static List<Trace> latestEpisode(List<Trace> ofVictim) {
        long episode = ofVictim.stream().filter(t -> t.kind() == AssaultTraces.Kind.DOWNED)
                .mapToLong(Trace::episode).max().orElse(Long.MIN_VALUE);
        if (episode == Long.MIN_VALUE) {
            return List.of();
        }
        List<Trace> out = new ArrayList<>(ofVictim.stream().filter(t -> t.episode() == episode)
                .sorted(Comparator.comparing((Trace t) -> t.kind() == AssaultTraces.Kind.DOWNED ? 0 : 1)
                        .thenComparingLong(Trace::gameTime))
                .toList());
        return out;
    }

    /** Les lignes du constat, dans l'ordre : mis à terre, puis achevé à terre. */
    public static List<RecordLine> lines(List<Trace> episode, Function<Trace, WoundNature> nature,
            RecordText.Stamp at, java.util.UUID author, String authorName) {
        List<RecordLine> out = new ArrayList<>();
        for (Trace t : episode) {
            out.add(RecordText.assault(at, author, authorName,
                    t.kind() == AssaultTraces.Kind.DOWNED ? "downed" : "finished", nature.apply(t).key(),
                    t.item().toString(), t.pos().getX() + " " + t.pos().getY() + " " + t.pos().getZ(), t.epochMillis(),
                    t.hits()));
        }
        return out;
    }
}
