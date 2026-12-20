package dev.oneforallsurvival.mixin;

import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les niveaux du serveur et son dossier de monde : la mine y ajoute et retire ses dimensions à chaud ({@code mine.MineLevels}). */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {

    @Accessor("levels")
    Map<ResourceKey<Level>, ServerLevel> oneforall$levels();

    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess oneforall$storageSource();
}
