package dev.oneforallsurvival.companion.client;

/**
 * La pose d'un compagnon à un instant : une transformation (rotation 3x3 + translation, rangées 3x4) par os.
 * Les jambes et les bras pivotent autour de l'axe x passant par leur articulation ; la tête tourne et s'incline au cou.
 * Aucune classe de Minecraft : testable seule.
 */
public final class CompanionPose {

    /** Longueur d'une transformation : 9 valeurs de rotation (par rangées) puis 3 de translation. */
    public static final int SIZE = 12;

    private CompanionPose() {}

    /**
     * @param out         {@code BONES * SIZE} valeurs, remplies
     * @param legAngle    rotation de la jambe côté +x, en radians (l'autre fait l'inverse) ; les bras font le contraire des jambes
     * @param armSway     petit balancement des bras au repos, en radians
     * @param headYaw     rotation de la tête autour de la verticale, en radians (positive vers la gauche du personnage)
     * @param headPitch   inclinaison de la tête, en radians (positive : vers le bas)
     */
    public static void compute(CompanionModelData model, float legAngle, float armSway, float headYaw, float headPitch, float[] out) {
        float[] pv = model.pivots;
        identity(out, CompanionModelData.BONE_SPINE);
        float armPos = -0.8F * legAngle * model.armAmplitudePos + armSway;
        float armNeg = 0.8F * legAngle * model.armAmplitudeNeg - armSway;
        aroundX(out, CompanionModelData.BONE_ARM_POS, pv, armPos);
        aroundX(out, CompanionModelData.BONE_ARM_NEG, pv, armNeg);
        aroundX(out, CompanionModelData.BONE_LEG_POS, pv, legAngle);
        aroundX(out, CompanionModelData.BONE_LEG_NEG, pv, -legAngle);
        head(out, pv, headYaw, headPitch);
    }

    private static void identity(float[] out, int bone) {
        int o = bone * SIZE;
        for (int i = 0; i < SIZE; i++) {
            out[o + i] = 0.0F;
        }
        out[o] = 1.0F;
        out[o + 4] = 1.0F;
        out[o + 8] = 1.0F;
    }

    private static void aroundX(float[] out, int bone, float[] pivots, float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        int o = bone * SIZE;
        float px = pivots[bone * 3];
        float py = pivots[bone * 3 + 1];
        float pz = pivots[bone * 3 + 2];
        // R = [[1,0,0],[0,c,-s],[0,s,c]] ; t = pivot - R * pivot
        out[o] = 1.0F; out[o + 1] = 0.0F; out[o + 2] = 0.0F;
        out[o + 3] = 0.0F; out[o + 4] = c; out[o + 5] = -s;
        out[o + 6] = 0.0F; out[o + 7] = s; out[o + 8] = c;
        out[o + 9] = px - px;
        out[o + 10] = py - (c * py - s * pz);
        out[o + 11] = pz - (s * py + c * pz);
    }

    private static void head(float[] out, float[] pivots, float yaw, float pitch) {
        int o = CompanionModelData.BONE_HEAD * SIZE;
        float cy = (float) Math.cos(yaw);
        float sy = (float) Math.sin(yaw);
        float cp = (float) Math.cos(pitch);
        float sp = (float) Math.sin(pitch);
        // R = Ry(yaw) * Rx(pitch)
        float r00 = cy, r01 = sy * sp, r02 = sy * cp;
        float r10 = 0.0F, r11 = cp, r12 = -sp;
        float r20 = -sy, r21 = cy * sp, r22 = cy * cp;
        out[o] = r00; out[o + 1] = r01; out[o + 2] = r02;
        out[o + 3] = r10; out[o + 4] = r11; out[o + 5] = r12;
        out[o + 6] = r20; out[o + 7] = r21; out[o + 8] = r22;
        float px = pivots[CompanionModelData.BONE_HEAD * 3];
        float py = pivots[CompanionModelData.BONE_HEAD * 3 + 1];
        float pz = pivots[CompanionModelData.BONE_HEAD * 3 + 2];
        out[o + 9] = px - (r00 * px + r01 * py + r02 * pz);
        out[o + 10] = py - (r10 * px + r11 * py + r12 * pz);
        out[o + 11] = pz - (r20 * px + r21 * py + r22 * pz);
    }

    /** Habille les sommets d'une pièce : position et normale de chacun, mélange de ses deux os. */
    public static void skin(CompanionModelData.Part part, float[] bones, float[] outPos, float[] outNor) {
        int n = part.vertexCount();
        for (int v = 0; v < n; v++) {
            int a = part.boneA[v] * SIZE;
            int b = part.boneB[v] * SIZE;
            float wa = part.weightA[v];
            float wb = 1.0F - wa;
            int i = v * 3;
            float x = part.pos[i];
            float y = part.pos[i + 1];
            float z = part.pos[i + 2];
            float ax = bones[a] * x + bones[a + 1] * y + bones[a + 2] * z + bones[a + 9];
            float ay = bones[a + 3] * x + bones[a + 4] * y + bones[a + 5] * z + bones[a + 10];
            float az = bones[a + 6] * x + bones[a + 7] * y + bones[a + 8] * z + bones[a + 11];
            float bx = bones[b] * x + bones[b + 1] * y + bones[b + 2] * z + bones[b + 9];
            float by = bones[b + 3] * x + bones[b + 4] * y + bones[b + 5] * z + bones[b + 10];
            float bz = bones[b + 6] * x + bones[b + 7] * y + bones[b + 8] * z + bones[b + 11];
            outPos[i] = wa * ax + wb * bx;
            outPos[i + 1] = wa * ay + wb * by;
            outPos[i + 2] = wa * az + wb * bz;
            float nx = part.nor[i];
            float ny = part.nor[i + 1];
            float nz = part.nor[i + 2];
            int d = wa >= 0.5F ? a : b;   // la normale suit l'os dominant : assez pour l'éclairage
            outNor[i] = bones[d] * nx + bones[d + 1] * ny + bones[d + 2] * nz;
            outNor[i + 1] = bones[d + 3] * nx + bones[d + 4] * ny + bones[d + 5] * nz;
            outNor[i + 2] = bones[d + 6] * nx + bones[d + 7] * ny + bones[d + 8] * nz;
        }
    }
}
