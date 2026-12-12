package dev.campfire.director.mixin;

import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** clearParticles() is private on 1.21.1; used to wipe the path preview when a shot starts. */
@Mixin(ParticleEngine.class)
public interface ParticleEngineAccess {
    @Invoker("clearParticles")
    void director$clearParticles();
}
