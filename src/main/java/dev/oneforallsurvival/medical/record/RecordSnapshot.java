package dev.oneforallsurvival.medical.record;

import java.util.List;

/**
 * Ce que porte la copie d'un dossier : le patient et le médecin tels qu'ils se lisaient au moment de la remise (vides
 * pour un visage caché), le jour et la date de la remise, les dernières lignes (la plus ancienne d'abord). Aucun
 * identifiant de joueur.
 */
public record RecordSnapshot(String patient, String doctor, long dayTime, long epochMillis, List<RecordLine> lines) {

    public RecordSnapshot {
        lines = List.copyOf(lines);
    }

    @Override
    public String toString() {
        return "RecordSnapshot[" + lines.size() + " lignes]";
    }
}
