package dev.oneforallsurvival.townhall.desk;

/** Les onglets du bureau du maire (lot M2). L'ordre voyage sur le réseau : tout ajout se fait <b>à la fin</b>. */
public enum DeskTab {
    TREASURY, TAXES, NETWORKS, ANNOUNCEMENTS, RECORD, WARRANTS;

    /** Les mandats ne se délivrent qu'au bureau (police, lot P3) : l'appli Mairie du téléphone n'a pas cet onglet. */
    public boolean onPhone() {
        return this != WARRANTS;
    }
}
