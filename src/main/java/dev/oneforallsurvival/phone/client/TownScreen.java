package dev.oneforallsurvival.phone.client;

import java.util.List;
import javax.annotation.Nullable;

/**
 * Ce que l'appli Mairie montre (lot Maire M4), textes déjà écrits : la page et le repli le dessinent tel quel, sans règle
 * à eux. Il est bâti par {@link TownController}.
 *
 * @param message à la place de la liste : un refus, l'attente ou « rien ici » ; vide sinon
 * @param status l'issue du dernier geste, vide s'il n'y en a pas
 * @param form le formulaire ouvert, sinon nul ; il remplace la liste
 * @param confirm la confirmation demandée, sinon nul ; elle remplace tout le reste
 */
public record TownScreen(List<Tab> tabs, List<String> head, String status, boolean statusBad, String message,
        List<Item> items, List<Act> foot, @Nullable Form form, @Nullable Confirm confirm) {

    /** Un onglet ; {@code id} est le nom d'un {@code DeskTab}. */
    public record Tab(String id, String label, boolean on) {}

    /** Un geste, désigné par son rang dans cet écran : ni identifiant ni nom ne repart de la page. */
    public record Act(int k, String label, boolean danger, boolean active) {}

    public record Item(String title, String detail, List<Act> acts) {}

    /** @param kind {@code number}, {@code line} ou {@code area} */
    public record Field(String id, String label, String kind, int max) {}

    /** @param serial change à chaque formulaire ouvert : la page sait quand vider ses champs */
    public record Form(int serial, String title, List<Field> fields, String submit, String error) {}

    public record Confirm(String title, List<String> lines, String ok, String cancel, boolean danger) {}
}
