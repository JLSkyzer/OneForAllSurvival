package dev.oneforallsurvival.phone.shadow;

import java.util.UUID;

/**
 * Un message d'Ombre tel que le lit un membre du canal : l'identifiant du message, le pseudo écrit au moment de
 * l'envoi, le texte, l'heure à la minute, et si c'est le sien. Ni UUID, ni nom Minecraft, ni {@code phone_id}, ni nombre
 * de membres : ce que le serveur n'envoie pas, un client modifié ne le lit pas.
 */
public record ShadowView(UUID id, String pseudo, String text, long atMinute, boolean mine) {

    /** Ni le pseudo ni le texte dans un texte de journal. */
    @Override
    public String toString() {
        return "ShadowView[" + text.length() + " caracteres]";
    }
}
