package dev.oneforallsurvival.companion.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Un personnage prêt à dessiner : des pièces (maillage simplifié + texture) dont chaque sommet suit deux os au plus.
 * Lu depuis {@code compagnons/<id>.bin}, écrit par {@code tools/compagnons/construire.py}. Aucune classe de Minecraft ici.
 */
public final class CompanionModelData {

    public static final int BONE_SPINE = 0;
    public static final int BONE_HEAD = 1;
    public static final int BONE_ARM_POS = 2;
    public static final int BONE_ARM_NEG = 3;
    public static final int BONE_LEG_POS = 4;
    public static final int BONE_LEG_NEG = 5;
    public static final int BONES = 6;
    private static final int MAGIC = 0x4F464143; // « OFAC »
    private static final int VERSION = 1;

    /** Une pièce : sommets (position, normale, UV), os et poids, triangles. */
    public static final class Part {
        public final String name;
        public final String texture;
        public final float[] pos;
        public final float[] nor;
        public final float[] uv;
        public final byte[] boneA;
        public final byte[] boneB;
        /** Poids de l'os A ; celui de l'os B est le complément à un. */
        public final float[] weightA;
        public final int[] indices;

        Part(String name, String texture, float[] pos, float[] nor, float[] uv, byte[] boneA, byte[] boneB, float[] weightA,
                int[] indices) {
            this.name = name;
            this.texture = texture;
            this.pos = pos;
            this.nor = nor;
            this.uv = uv;
            this.boneA = boneA;
            this.boneB = boneB;
            this.weightA = weightA;
            this.indices = indices;
        }

        public int vertexCount() {
            return weightA.length;
        }

        public int triangleCount() {
            return indices.length / 3;
        }
    }

    public final float height;
    /** Pivot de chaque os (x, y, z), personnage au repos, pieds à y = 0. */
    public final float[] pivots;
    /** Amplitude relative des deux bras (côtés +x et -x) : un bras figé dans la pose d'origine bouge moins. */
    public final float armAmplitudePos;
    public final float armAmplitudeNeg;
    public final Part[] parts;

    private CompanionModelData(float height, float[] pivots, float armAmplitudePos, float armAmplitudeNeg, Part[] parts) {
        this.height = height;
        this.pivots = pivots;
        this.armAmplitudePos = armAmplitudePos;
        this.armAmplitudeNeg = armAmplitudeNeg;
        this.parts = parts;
    }

    public int triangleCount() {
        int total = 0;
        for (Part part : parts) {
            total += part.triangleCount();
        }
        return total;
    }

    public static CompanionModelData read(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw, 1 << 16));
        if (in.readInt() != MAGIC) {
            throw new IOException("pas un modèle de compagnon");
        }
        int version = in.readInt();
        if (version != VERSION) {
            throw new IOException("version de modèle inconnue : " + version);
        }
        float height = in.readFloat();
        float[] pivots = new float[BONES * 3];
        for (int i = 0; i < pivots.length; i++) {
            pivots[i] = in.readFloat();
        }
        float ampPos = in.readFloat();
        float ampNeg = in.readFloat();
        int partCount = in.readInt();
        if (partCount < 1 || partCount > 64) {
            throw new IOException("nombre de pièces invalide : " + partCount);
        }
        Part[] parts = new Part[partCount];
        for (int p = 0; p < partCount; p++) {
            String name = in.readUTF();
            String texture = in.readUTF();
            int vertexCount = in.readInt();
            int triangleCount = in.readInt();
            in.readInt(); // réservé
            if (vertexCount < 3 || vertexCount > 200_000 || triangleCount < 1 || triangleCount > 400_000) {
                throw new IOException("pièce " + name + " : tailles invalides");
            }
            float[] pos = new float[vertexCount * 3];
            float[] nor = new float[vertexCount * 3];
            float[] uv = new float[vertexCount * 2];
            for (int v = 0; v < vertexCount; v++) {
                pos[v * 3] = in.readFloat();
                pos[v * 3 + 1] = in.readFloat();
                pos[v * 3 + 2] = in.readFloat();
                nor[v * 3] = in.readFloat();
                nor[v * 3 + 1] = in.readFloat();
                nor[v * 3 + 2] = in.readFloat();
                uv[v * 2] = in.readFloat();
                uv[v * 2 + 1] = in.readFloat();
            }
            byte[] boneA = new byte[vertexCount];
            byte[] boneB = new byte[vertexCount];
            for (int v = 0; v < vertexCount; v++) {
                boneA[v] = in.readByte();
                boneB[v] = in.readByte();
                if (boneA[v] < 0 || boneA[v] >= BONES || boneB[v] < 0 || boneB[v] >= BONES) {
                    throw new IOException("pièce " + name + " : os inconnu");
                }
            }
            float[] weight = new float[vertexCount];
            for (int v = 0; v < vertexCount; v++) {
                weight[v] = in.readFloat();
            }
            int[] indices = new int[triangleCount * 3];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = in.readInt();
                if (indices[i] < 0 || indices[i] >= vertexCount) {
                    throw new IOException("pièce " + name + " : indice hors limites");
                }
            }
            parts[p] = new Part(name, texture, pos, nor, uv, boneA, boneB, weight, indices);
        }
        return new CompanionModelData(height, pivots, ampPos, ampNeg, parts);
    }
}
