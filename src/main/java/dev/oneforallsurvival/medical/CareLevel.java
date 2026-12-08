package dev.oneforallsurvival.medical;

/**
 * Les deux niveaux de soin (cahier du médecin, §4) : les premiers secours, ouverts à tous, et les soins médicaux,
 * réservés au médecin sur soi comme sur autrui. Le niveau d'un objet vient de son tag
 * ({@code oneforallsurvival:first_aid}, {@code oneforallsurvival:medical_care}), connu aussi du client.
 */
public enum CareLevel {
    FIRST_AID,
    MEDICAL
}
