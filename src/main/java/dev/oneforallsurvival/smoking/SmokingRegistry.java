package dev.oneforallsurvival.smoking;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce qui est commun à tout ce qui se fume : la particule de fumée. */
public final class SmokingRegistry {

    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, OneForAllSurvival.MODID);

    public static final RegistryObject<SimpleParticleType> SMOKE_PUFF =
            PARTICLES.register("smoke_puff", () -> new SimpleParticleType(false));

    private SmokingRegistry() {}

    public static void register(IEventBus bus) {
        PARTICLES.register(bus);
    }
}
