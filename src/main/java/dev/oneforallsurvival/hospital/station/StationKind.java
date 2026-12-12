package dev.oneforallsurvival.hospital.station;

import java.util.Locale;
import java.util.Optional;

/**
 * Les genres de stations : un bloc d'Hospitals que le coffret électrique sert d'une fonction à nous. Le genre dit ce
 * que le bloc exige de qui s'en sert (rôle de médecin, courant), si Hospitals lui donne déjà un geste que nous devons
 * écarter, et la taille de l'inventaire que le coffret garde pour lui. Extensible : le lot M6 y ajoute ses blocs.
 */
public enum StationKind {
    /** Machine de radiographie : le médecin la lance, elle consomme pendant la pose. */
    XRAY_MACHINE(true, true, false, 0),
    /** Support de radiographie (Bucky Stand) : le patient s'y tient debout ; passif. */
    XRAY_STAND(false, false, false, 0),
    /** Négatoscope vide : reçoit un cliché ; le regarder est libre. */
    LIGHT_BOX(false, false, false, 0),
    /** Table d'opération : le patient s'y allonge ; libre, comme se coucher. */
    OPERATING_TABLE(false, false, false, 0),
    /** Machine d'anesthésie : alimentée, à côté de la table, pour opérer. */
    ANAESTHETIC(true, true, false, 0),
    /** Centrifugeuse (et sa version réfrigérée) : traitement du sang, réservé au médecin. */
    CENTRIFUGE(true, true, true, 4),
    /** Purificateur : traitement du sang mêlé, réservé au médecin. */
    PURIFIER(true, true, true, 4);

    private final boolean doctorOnly;
    private final boolean needsPower;
    private final boolean replacesHospitalsUse;
    private final int slots;

    StationKind(boolean doctorOnly, boolean needsPower, boolean replacesHospitalsUse, int slots) {
        this.doctorOnly = doctorOnly;
        this.needsPower = needsPower;
        this.replacesHospitalsUse = replacesHospitalsUse;
        this.slots = slots;
    }

    /** Réservé au médecin (ou à l'équipe, niveau 2) : un citoyen est refusé avec un message. */
    public boolean doctorOnly() {
        return doctorOnly;
    }

    /** Refuse sa fonction, par un message, quand aucun coffret en marche ne l'alimente. */
    public boolean needsPower() {
        return needsPower;
    }

    /** Hospitals lui donne déjà un clic droit (un menu) que le mod écarte au profit du sien. */
    public boolean replacesHospitalsUse() {
        return replacesHospitalsUse;
    }

    /** Nombre de cases de l'inventaire que le coffret garde pour cette station (0 : aucun contenu). */
    public int slots() {
        return slots;
    }

    /** Le genre de ce nom (majuscules ou minuscules), vide s'il n'existe pas. */
    public static Optional<StationKind> named(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String wanted = name.trim().toUpperCase(Locale.ROOT);
        for (StationKind kind : values()) {
            if (kind.name().equals(wanted)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
