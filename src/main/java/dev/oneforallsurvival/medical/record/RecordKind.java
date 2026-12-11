package dev.oneforallsurvival.medical.record;

/** Le genre d'une ligne du dossier médical. M4 et M5 en ajouteront (fracture, saignement, opération, cliché…). */
public enum RecordKind {
    CARE, FIRST_AID, DOWNED, REVIVED, NOTE, FRACTURE, INFECTION
}
