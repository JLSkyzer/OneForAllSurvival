package dev.oneforallsurvival.phone.client.facetime;

/**
 * Ce que l'autre bout montre de son monde, côté réception (règle pure, le temps est donné) : une image reçue vaut tant
 * qu'une plus récente n'est pas arrivée, et se périme au bout de {@value #FRESH_MILLIS} ms sans image (caméra du monde
 * coupée, réseau lent) ; l'avatar reprend alors la place. Une image d'un autre appel que celui qu'on suit est ignorée.
 */
public final class CallFrameView {

    /** Au-delà, l'image est jugée périmée : la caméra d'appel envoie 4 images par seconde par défaut. */
    public static final long FRESH_MILLIS = 2_500L;

    private int callId;
    private long receivedAt = Long.MIN_VALUE;

    /** Une image arrive pour cet appel ; vrai si elle est gardée (l'appel est celui qu'on suit). */
    public boolean accept(int followedCall, int frameCall, long nowMillis) {
        if (followedCall <= 0 || frameCall != followedCall) {
            return false;
        }
        callId = frameCall;
        receivedAt = nowMillis;
        return true;
    }

    /** Une image récente de cet appel est-elle là ? */
    public boolean fresh(int followedCall, long nowMillis) {
        return followedCall > 0 && callId == followedCall && receivedAt != Long.MIN_VALUE
                && nowMillis >= receivedAt && nowMillis - receivedAt <= FRESH_MILLIS;
    }

    public void clear() {
        callId = 0;
        receivedAt = Long.MIN_VALUE;
    }
}
