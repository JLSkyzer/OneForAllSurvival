package dev.oneforallsurvival.bench;

import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Les métiers qui ont un établi. L'ordre de l'énumération départage deux métiers qui revendiquent le même objet ;
 * l'ingénieur est le métier par défaut : tout ce qui date d'avant les métiers (files, stocks) est à lui.
 */
public enum BenchKind {

    ENGINEER("engineer", RoleBook.ENGINEER_ROLE_ID, RoleGate.ENGINEER_ONLY_KEY, "engineer_bench", null),
    // Au médecin, le refus de la commande : « ce soin » (celui des soins) ne dit rien devant un établi.
    DOCTOR("doctor", RoleBook.DOCTOR_ROLE_ID, "message.oneforallsurvival.bench.refused.wrong_role.doctor", "doctor_bench",
            "bench/doctor"),
    // Aucun mod à lui par défaut : ses recettes lui viennent de son tag.
    POLICE("police", RoleBook.POLICE_ROLE_ID, RoleGate.POLICE_ONLY_KEY, "police_bench", "bench/police"),
    // Farmer's Delight par défaut, et le matériel du mod tagué ; ce qui se mange reste à la table (tag table_food).
    FARMER("farmer", RoleBook.FARMER_ROLE_ID, RoleGate.FARMER_ONLY_KEY, "farmer_bench", "bench/farmer");

    private final String id;
    private final String roleId;
    private final String roleOnlyKey;
    private final ResourceLocation blockId;
    private final String tagPath;

    BenchKind(String id, String roleId, String roleOnlyKey, String block, @Nullable String tag) {
        this.id = id;
        this.roleId = roleId;
        this.roleOnlyKey = roleOnlyKey;
        this.blockId = new ResourceLocation("oneforallsurvival", block);
        this.tagPath = tag;
    }

    /** Identifiant sauvegardé et envoyé. */
    public String id() {
        return id;
    }

    /** Le rôle qui peut utiliser cet établi. */
    public String roleId() {
        return roleId;
    }

    /**
     * Le joueur peut-il se servir de cet établi ? Le métier ou l'équipe ; les établis d'agriculteur et d'ingénieur sont
     * ouverts à tous (réglages {@code farmerBenchOpenToAll} et {@code engineerBenchOpenToAll}). Jamais un faux joueur.
     */
    public boolean canUse(ServerPlayer player) {
        boolean openToAll = this == FARMER && BenchConfig.farmerBenchOpenToAll()
                || this == ENGINEER && BenchConfig.engineerBenchOpenToAll();
        if (openToAll && !(player instanceof FakePlayer)) {
            return true;
        }
        return RoleGate.canDoWork(player, roleId);
    }

    /** Le message dit à qui n'a pas le rôle et touche l'établi. */
    public String roleOnlyKey() {
        return roleOnlyKey;
    }

    /** Le bloc de cet établi. */
    public ResourceLocation blockId() {
        return blockId;
    }

    /** Les objets envoyés à cet établi quel que soit leur mod ; {@code null} pour l'ingénieur, métier par défaut. */
    @Nullable
    public TagKey<Item> jobTag() {
        // Créée à la demande : les registres du jeu n'existent pas dans un essai JUnit.
        return tagPath == null ? null
                : TagKey.create(Registries.ITEM, new ResourceLocation("oneforallsurvival", tagPath));
    }

    /** Le métier de cet identifiant ; inconnu ou absent : l'ingénieur. */
    public static BenchKind byId(String id) {
        for (BenchKind kind : values()) {
            if (kind.id.equals(id)) {
                return kind;
            }
        }
        return ENGINEER;
    }

    /** Le métier dont c'est le bloc ; un autre bloc : l'ingénieur. */
    public static BenchKind byBlock(ResourceLocation block) {
        for (BenchKind kind : values()) {
            if (kind.blockId.equals(block)) {
                return kind;
            }
        }
        return ENGINEER;
    }
}
