package dev.oneforallsurvival.police;

/**
 * Les gestes réservés du policier, tels que le journal et le casier les notent. Seul le <b>nom</b> est sauvegardé :
 * l'ordre peut rester, mais les ajouts se font <b>à la fin</b>, et un nom retiré d'ici est ignoré (avec un avertissement)
 * à la lecture d'un ancien fichier.
 */
public enum PoliceAction {
    /** Un coup de matraque qui a étourdi. */
    STUN,
    /** Menottes posées sur un étourdi ou sur quelqu'un qui s'est rendu. */
    CUFF,
    /** Une demande de reddition envoyée. */
    SURRENDER_ASKED,
    /** Une reddition acceptée. */
    SURRENDERED,
    /** Menottes ouvertes à la clé. */
    UNCUFF_KEY,
    /** Menottes ouvertes en se débattant. */
    UNCUFF_STRUGGLE,
    /** Menottes ouvertes au délai (temps connecté). */
    UNCUFF_TIMEOUT,
    /** Menottes ouvertes par la mort du menotté. */
    UNCUFF_DEATH,
    /** Menottes ouvertes par l'équipe du serveur. */
    UNCUFF_STAFF,
    ESCORT_START,
    ESCORT_END,
    /** Une fouille ouverte. */
    SEARCH,
    /** Un objet confisqué. */
    CONFISCATE,
    /** Un sac de preuves scellé. */
    SEAL,
    /** Un sac de preuves descellé. */
    UNSEAL,
    RECORD_READ,
    RECORD_NOTE,
    RECORD_EXTRACT,
    RECORD_ERASE,
    /** Menottes ouvertes parce que le menotté est mis à terre (le médecin doit pouvoir le soigner). */
    UNCUFF_DOWNED,
    /** Un tir de taser parti, touché ou manqué. */
    TASE,
    /** Une contravention dressée (« impayée » au casier). */
    FINE,
    /** Une contravention prélevée ou payée avec son avis. */
    FINE_PAID,
    /** Une contravention notée payée à la main. */
    FINE_SETTLED,
    /** Un menotté incarcéré. */
    JAIL,
    /** Une peine finie : purgée, levée, ou la cellule disparue. */
    JAIL_END,
    /** Un détenu sorti de sa cellule fermée à clé. */
    JAIL_ESCAPE,
    /** Une serrure crochetée par un policier. */
    LOCKPICK,
    /** Un coffre-fort, un étal ou le trésor forcé par un policier. */
    BREAK_IN,
    WARRANT_ISSUE,
    WARRANT_REVOKE,
    /** Un mandat exécuté chez une personne. */
    WARRANT_EXECUTE,
    TAPE_PLACE,
    TAPE_REMOVE,
    /** Un avis de recherche affiché. */
    POSTER_POST,
    POSTER_CLOSE,
    /** Un coup de sifflet (alerte avec repère aux policiers). */
    WHISTLE,
    /** Un transmetteur d'alarme qui a sonné. */
    ALARM,
    /** Un policier qui répond à une alerte, ou qui arrive sur place. */
    ALERT_RESPOND,
    /** Un enregistreur de passage lu par un policier qui n'en est pas le propriétaire. */
    RECORDER_READ,
    /** Une tache de sang prélevée à l'écouvillon (lot P4). */
    SAMPLE,
    /** Un jeu du casino contrôlé au contrôleur d'équité (lot C8). */
    FAIRNESS_CHECK,
    /** Un procès-verbal d'équité dressé. */
    FAIRNESS_REPORT,
    /** Un procès-verbal d'équité joint au casier d'une personne. */
    FAIRNESS_NOTE,
    /** Un dépistage demandé (feature 137). */
    DRUG_TEST_ASKED,
    /** Un dépistage fait. */
    DRUG_TEST,
    /** Un dépistage refusé, ou resté sans réponse. */
    DRUG_TEST_REFUSED;

    /** L'action de ce nom, ou {@code null} si le nom n'existe plus. */
    public static PoliceAction byName(String name) {
        for (PoliceAction action : values()) {
            if (action.name().equals(name)) {
                return action;
            }
        }
        return null;
    }
}
