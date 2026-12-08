package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.CarePackets;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import javax.annotation.Nullable;

/**
 * L'état de l'écran de soin (lot M1, tâche 4), pur : on choisit une partie, on attend la réponse du serveur, le soin
 * avance, puis il finit, s'interrompt ou est refusé (l'écran se ferme). Un seul choix envoyé ; une partie grisée ou un
 * objet sans partie à choisir n'envoie rien. Fermé avant la fin, l'écran renonce, une seule fois (leçon du 2026-11-25 :
 * la fermeture d'une session part de {@code removed()}, décidée ici).
 */
public final class CareScreenState {

    enum Phase {
        CHOOSING, WAITING, RUNNING, ENDED
    }

    private final boolean choosePart;
    private final int blocked;
    private Phase phase = Phase.CHOOSING;
    @Nullable
    private EnumPlayerPart part;
    private boolean closed;

    /**
     * @param choosePart le soignant choisit-il une partie ? (faux : le serveur lance le soin seul)
     * @param blocked    un bit par partie grisée ({@link EnumPlayerPart#ordinal()})
     */
    public CareScreenState(boolean choosePart, int blocked) {
        this.choosePart = choosePart;
        this.blocked = blocked;
        if (!choosePart) {
            phase = Phase.WAITING;
        }
    }

    /** La partie est-elle grisée (le soin ne lui apporterait rien) ? */
    public boolean blocked(EnumPlayerPart p) {
        return (blocked & (1 << p.ordinal())) != 0;
    }

    /** Le soignant clique une partie : vrai s'il faut envoyer ce choix au serveur (une fois). */
    public boolean request(EnumPlayerPart p) {
        if (!choosePart || phase != Phase.CHOOSING || blocked(p)) {
            return false;
        }
        phase = Phase.WAITING;
        part = p;
        return true;
    }

    /** Le serveur dit où en est le soin. */
    public void progress(CarePackets.Status status, EnumPlayerPart p) {
        if (phase == Phase.ENDED) {
            return;
        }
        if (status == CarePackets.Status.RUNNING) {
            phase = Phase.RUNNING;
            part = p;
        } else {
            phase = Phase.ENDED;
        }
    }

    /**
     * L'écran se ferme : faut-il dire au serveur que le soignant renonce ? Oui tant que le soin n'est pas fini, une
     * seule fois.
     */
    public boolean closeSendsGiveUp() {
        if (closed) {
            return false;
        }
        closed = true;
        return phase != Phase.ENDED;
    }

    public boolean choosePart() {
        return choosePart;
    }

    public boolean choosing() {
        return phase == Phase.CHOOSING;
    }

    public boolean waiting() {
        return phase == Phase.WAITING;
    }

    public boolean running() {
        return phase == Phase.RUNNING;
    }

    public boolean ended() {
        return phase == Phase.ENDED;
    }

    /** La partie choisie ou soignée, ou nulle. */
    @Nullable
    public EnumPlayerPart part() {
        return part;
    }
}
