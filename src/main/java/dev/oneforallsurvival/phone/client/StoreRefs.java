package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Ce que l'écran garde pour l'App Store et ses applis (lot T5, tâche 12), règle pure : les numéros que la page voit à la
 * place des identifiants (à partir de 1, stables tant que l'écran est ouvert). Aucun UUID n'entre dans la page. Fil
 * principal du client seulement.
 */
public final class StoreRefs {

    /** Une table de numéros pour une sorte d'objets. */
    public static final class Numbers {
        private final Map<UUID, Integer> numbers = new HashMap<>();
        private final List<UUID> ids = new ArrayList<>();

        /** Le numéro de cet objet, attribué à la première fois ; 0 pour nul. */
        public int of(@Nullable UUID id) {
            return id == null ? 0 : numbers.computeIfAbsent(id, key -> {
                ids.add(key);
                return ids.size();
            });
        }

        public Optional<UUID> id(int number) {
            return number >= 1 && number <= ids.size() ? Optional.of(ids.get(number - 1)) : Optional.empty();
        }
    }

    /** Les antennes d'une carte montrées à la page au plus (les plus proches). */
    public static final int MAP_SHOWN = 256;

    /** Les morceaux d'une note que la page envoie, au plus (de quoi porter le plus haut réglage de la longueur). */
    public static final int NOTE_PARTS = 14;

    /** Le recollage d'une note que la page envoie en morceaux : un envoi à la fois, dans l'ordre, sinon jeté. */
    public static final class Draft {
        private final StringBuilder text = new StringBuilder();
        private int note;
        private int parts;
        private int next;

        /** Le texte entier au dernier morceau ; vide tant qu'il en manque ou si l'envoi est jeté. */
        public Optional<String> add(int note, int part, int parts, String chunk, int max) {
            if (part == 0) {
                clear();
                this.note = note;
                this.parts = parts;
            }
            if (parts < 1 || parts > NOTE_PARTS || this.parts != parts || this.note != note || next != part
                    || text.length() + chunk.length() > max) {
                clear();
                return Optional.empty();
            }
            text.append(chunk);
            next++;
            if (next < parts) {
                return Optional.empty();
            }
            String all = text.toString();
            clear();
            return Optional.of(all);
        }

        public void clear() {
            text.setLength(0);
            note = 0;
            parts = 0;
            next = 0;
        }
    }

    /** La note que la page envoie. */
    public final Draft draft = new Draft();
    /** Le brouillon que la page envoie à garder, en morceaux lui aussi. */
    final Draft keeping = new Draft();
    /** Les notes entières reçues, telles que le serveur les garde : l'original d'un brouillon. */
    final Map<UUID, String> noteTexts = new HashMap<>();
    /** Les antennes des parties de carte déjà reçues. */
    final List<PhoneStoreStatePacket.Antenna> mapParts = new ArrayList<>();
    /** Le rang de la partie de carte attendue. */
    int mapNext;

    /** Les annonces vues. */
    public final Numbers ads = new Numbers();
    /** Les notes de ce téléphone. */
    public final Numbers notes = new Numbers();
}
