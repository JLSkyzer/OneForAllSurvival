package dev.oneforallsurvival.medical.record;

/** Le genre d'une ligne du dossier médical. M4 et M5 en ajouteront (fracture, infection, radiographie, puis opération et stérilisation) ; toujours à la fin : l'ordre est celui des paquets. */
public enum RecordKind {
    CARE, FIRST_AID, DOWNED, REVIVED, NOTE, FRACTURE, INFECTION, XRAY, OPERATION, STAY, ASSAULT, DETOX
}
