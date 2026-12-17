package dev.oneforallsurvival.casino.blackjack;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.function.IntUnaryOperator;

/**
 * Le sabot d'une table de blackjack (cahier du casino, feature 118) : six jeux de 52 cartes, mélangés par le serveur avec un
 * générateur aléatoire sûr, remélangés quand les trois quarts des cartes sont sorties. Il ne quitte jamais le serveur.
 * Le générateur est une fonction « un entier de 0 inclus à la borne exclue », remplaçable pour les essais (JUnit).
 */
public final class BlackjackShoe {

    public static final int DECKS = 6;
    public static final int SIZE = DECKS * BlackjackRules.CARDS;
    /** Le sabot est remélangé avant la manche quand cette part (trois quarts) des cartes est sortie. */
    public static final int RESHUFFLE_AT = SIZE * 3 / 4;

    private static final SecureRandom SECURE = new SecureRandom();
    private static final IntUnaryOperator DEFAULT = SECURE::nextInt;

    private int[] cards = new int[0];
    private int next;
    private int dealt;

    public BlackjackShoe() {
        shuffle(DEFAULT);
    }

    /** Un sabot neuf mélangé avec ce générateur (essais). */
    public static BlackjackShoe shuffled(IntUnaryOperator random) {
        BlackjackShoe shoe = new BlackjackShoe();
        shoe.shuffle(random);
        return shoe;
    }

    /** Remet les six jeux et les mélange (Fisher-Yates) ; la défausse repart de zéro. */
    public void shuffle(IntUnaryOperator random) {
        cards = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            cards[i] = i % BlackjackRules.CARDS;
        }
        for (int i = SIZE - 1; i > 0; i--) {
            int j = random.applyAsInt(i + 1);
            int swap = cards[i];
            cards[i] = cards[j];
            cards[j] = swap;
        }
        next = 0;
        dealt = 0;
    }

    public void shuffle() {
        shuffle(DEFAULT);
    }

    /** Il faut mélanger avant la prochaine manche. */
    public boolean needsShuffle() {
        return dealt >= RESHUFFLE_AT || remaining() < 78;
    }

    public int remaining() {
        return cards.length - next;
    }

    public int dealt() {
        return dealt;
    }

    /** La carte suivante. Un sabot vidé en pleine manche est remplacé par un sabot neuf (cas qui ne doit pas arriver). */
    public int draw() {
        if (next >= cards.length) {
            shuffle(DEFAULT);
        }
        dealt++;
        return cards[next++];
    }

    /** La carte à {@code offset} places du dessus, sans la tirer. */
    public int peek(int offset) {
        return cards[next + offset];
    }

    /** Tire la carte à {@code offset} places du dessus : la carte du dessus prend sa place. */
    public int draw(int offset) {
        if (offset > 0 && offset < remaining()) {
            int swap = cards[next];
            cards[next] = cards[next + offset];
            cards[next + offset] = swap;
        }
        return draw();
    }

    /** Le nombre de cartes de chaque sorte restant au sabot. */
    public int[] counts() {
        int[] counts = new int[BlackjackRules.CARDS];
        for (int i = next; i < cards.length; i++) {
            counts[cards[i]]++;
        }
        return counts;
    }

    /**
     * Pour les essais seulement : les prochaines cartes seront celles-ci, dans cet ordre, avant le reste du sabot. Aucun
     * paquet du jeu ne peut y accéder.
     */
    public void stack(int... upcoming) {
        int[] rest = Arrays.copyOfRange(cards, next, cards.length);
        int[] merged = new int[upcoming.length + rest.length];
        System.arraycopy(upcoming, 0, merged, 0, upcoming.length);
        System.arraycopy(rest, 0, merged, upcoming.length, rest.length);
        cards = merged;
        next = 0;
    }

    /** Les cartes restantes, pour la sauvegarde du serveur. */
    public int[] remainingCards() {
        return Arrays.copyOfRange(cards, next, cards.length);
    }

    /** Remet un sabot sauvegardé (les cartes invalides sont écartées ; un sabot vide est remélangé). */
    public void restore(int[] saved, int dealtCount) {
        cards = Arrays.stream(saved).filter(BlackjackRules::valid).toArray();
        next = 0;
        dealt = Math.max(0, dealtCount);
        if (cards.length == 0) {
            shuffle(DEFAULT);
        }
    }
}
