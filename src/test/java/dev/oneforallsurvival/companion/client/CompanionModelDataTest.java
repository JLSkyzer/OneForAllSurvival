package dev.oneforallsurvival.companion.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.companion.CompanionKind;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

/** Les quatre modèles livrés se lisent, tiennent leur taille et se laissent plier sans casser. */
class CompanionModelDataTest {

    private static CompanionModelData load(CompanionKind kind) throws IOException {
        try (InputStream in = CompanionModelDataTest.class
                .getResourceAsStream("/assets/oneforallsurvival/compagnons/" + kind.id() + ".bin")) {
            assertNotNull(in, "modèle manquant : " + kind.id());
            return CompanionModelData.read(in);
        }
    }

    @Test
    void chaqueModeleSeLitEtResteLeger() throws IOException {
        for (CompanionKind kind : CompanionKind.values()) {
            CompanionModelData model = load(kind);
            int triangles = model.triangleCount();
            assertTrue(triangles >= 3000 && triangles <= 30000, kind.id() + " : " + triangles + " triangles");
        }
    }

    @Test
    void laTailleDuModeleEstCelleDeLaBoiteDeCollision() throws IOException {
        for (CompanionKind kind : CompanionKind.values()) {
            CompanionModelData model = load(kind);
            assertEquals(kind.height(), model.height, 0.001F, kind.id());
            float top = 0.0F;
            float bottom = Float.MAX_VALUE;
            for (CompanionModelData.Part part : model.parts) {
                for (int v = 0; v < part.vertexCount(); v++) {
                    top = Math.max(top, part.pos[v * 3 + 1]);
                    bottom = Math.min(bottom, part.pos[v * 3 + 1]);
                }
            }
            assertEquals(kind.height(), top - bottom, kind.height() * 0.02F, kind.id() + " : hauteur réelle du maillage");
            assertEquals(0.0F, bottom, 0.02F, kind.id() + " : les pieds sont à y = 0");
        }
    }

    @Test
    void chaquePieceATextureEtPoidsValides() throws IOException {
        for (CompanionKind kind : CompanionKind.values()) {
            for (CompanionModelData.Part part : load(kind).parts) {
                assertNotNull(CompanionModelDataTest.class.getResource(
                        "/assets/oneforallsurvival/textures/entity/compagnon/" + part.texture + ".png"),
                        kind.id() + " : texture manquante " + part.texture);
                for (int v = 0; v < part.vertexCount(); v++) {
                    assertTrue(part.weightA[v] >= 0.0F && part.weightA[v] <= 1.0F, "poids hors de [0, 1]");
                    assertTrue(Float.isFinite(part.uv[v * 2]) && Float.isFinite(part.uv[v * 2 + 1]), "UV non finie");
                }
            }
        }
    }

    @Test
    void auReposlaPoseNeBougeRien() throws IOException {
        CompanionModelData model = load(CompanionKind.ANYA);
        float[] bones = new float[CompanionModelData.BONES * CompanionPose.SIZE];
        CompanionPose.compute(model, 0.0F, 0.0F, 0.0F, 0.0F, bones);
        for (CompanionModelData.Part part : model.parts) {
            float[] pos = new float[part.vertexCount() * 3];
            float[] nor = new float[part.vertexCount() * 3];
            CompanionPose.skin(part, bones, pos, nor);
            for (int i = 0; i < pos.length; i++) {
                assertEquals(part.pos[i], pos[i], 1.0e-4F, "sommet déplacé au repos");
            }
        }
    }

    @Test
    void laMarcheBalanceLesJambesEnSensInverse() throws IOException {
        for (CompanionKind kind : CompanionKind.values()) {
            CompanionModelData model = load(kind);
            float[] bones = new float[CompanionModelData.BONES * CompanionPose.SIZE];
            CompanionPose.compute(model, 0.6F, 0.0F, 0.0F, 0.0F, bones);
            // le pied le plus bas de chaque jambe (os dominant) part en avant ou en arrière, les deux côtés à l'opposé
            float posShift = 0.0F;
            float negShift = 0.0F;
            for (CompanionModelData.Part part : model.parts) {
                float[] pos = new float[part.vertexCount() * 3];
                float[] nor = new float[part.vertexCount() * 3];
                CompanionPose.skin(part, bones, pos, nor);
                for (int v = 0; v < part.vertexCount(); v++) {
                    if (part.pos[v * 3 + 1] > 0.12F || part.weightA[v] < 0.99F) {
                        continue;
                    }
                    float dz = pos[v * 3 + 2] - part.pos[v * 3 + 2];
                    if (part.boneA[v] == CompanionModelData.BONE_LEG_POS && Math.abs(dz) > Math.abs(posShift)) {
                        posShift = dz;
                    } else if (part.boneA[v] == CompanionModelData.BONE_LEG_NEG && Math.abs(dz) > Math.abs(negShift)) {
                        negShift = dz;
                    }
                }
            }
            assertTrue(Math.abs(posShift) > 0.05F && Math.abs(negShift) > 0.05F, kind.id() + " : les pieds ne bougent pas");
            assertTrue(posShift * negShift < 0, kind.id() + " : les deux jambes partent du même côté");
        }
    }

    @Test
    void laTeteTourneAutourDeSonCouSansLeQuitter() throws IOException {
        CompanionModelData model = load(CompanionKind.ROXY);
        float[] bones = new float[CompanionModelData.BONES * CompanionPose.SIZE];
        CompanionPose.compute(model, 0.0F, 0.0F, 0.8F, 0.3F, bones);
        int o = CompanionModelData.BONE_HEAD * CompanionPose.SIZE;
        float px = model.pivots[CompanionModelData.BONE_HEAD * 3];
        float py = model.pivots[CompanionModelData.BONE_HEAD * 3 + 1];
        float pz = model.pivots[CompanionModelData.BONE_HEAD * 3 + 2];
        float x = bones[o] * px + bones[o + 1] * py + bones[o + 2] * pz + bones[o + 9];
        float y = bones[o + 3] * px + bones[o + 4] * py + bones[o + 5] * pz + bones[o + 10];
        float z = bones[o + 6] * px + bones[o + 7] * py + bones[o + 8] * pz + bones[o + 11];
        assertEquals(px, x, 1.0e-5F);
        assertEquals(py, y, 1.0e-5F);
        assertEquals(pz, z, 1.0e-5F);
    }
}
