package dev.oneforallsurvival.phone.photo;

import java.io.ByteArrayOutputStream;

/** Des JPEG minuscules pour les essais : seuls les marqueurs et l'en-tête de taille comptent pour le serveur. */
final class TestJpegs {

    private TestJpegs() {}

    /** SOI, un cadre de taille SOF0 (largeur x hauteur), un segment de commentaire de {@code padding} octets, EOI. */
    static byte[] jpeg(int width, int height, int padding) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        // Commentaire (COM) : permet de fixer la taille totale.
        int comment = Math.max(0, padding);
        while (comment > 0) {
            // Un segment porte au plus 65 533 octets de données : au-delà, plusieurs segments.
            int data = Math.min(comment, 65_533);
            int len = data + 2;
            out.write(0xFF);
            out.write(0xFE);
            out.write(len >> 8);
            out.write(len & 0xFF);
            for (int i = 0; i < data; i++) {
                out.write(0x20);
            }
            comment -= data + 4; // les 4 octets d'en-tête du segment comptent dans la taille voulue
        }
        // SOF0 : longueur 11, précision 8, hauteur, largeur, 1 composante (3 octets).
        out.write(0xFF);
        out.write(0xC0);
        out.write(0);
        out.write(11);
        out.write(8);
        out.write(height >> 8);
        out.write(height & 0xFF);
        out.write(width >> 8);
        out.write(width & 0xFF);
        out.write(1);
        out.write(1);
        out.write(0x11);
        out.write(0);
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }

    static byte[] jpeg() {
        return jpeg(640, 360, 0);
    }

    /** Un JPEG de cette taille exacte en octets (640 x 360), complété par un commentaire. */
    static byte[] jpegOfSize(int size) {
        byte[] base = jpeg(640, 360, 0);
        if (size <= base.length) {
            throw new IllegalArgumentException("trop petit");
        }
        // Un segment de commentaire ajoute 4 octets d'en-tête à ses données.
        byte[] out = jpeg(640, 360, size - base.length - 4);
        if (out.length != size) {
            throw new IllegalStateException(out.length + " != " + size);
        }
        return out;
    }
}
