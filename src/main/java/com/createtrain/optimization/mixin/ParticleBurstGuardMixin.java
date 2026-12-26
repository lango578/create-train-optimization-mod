package com.createtrain.optimization.mixin;

import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Queue;

/**
 * Distance-aware adaptive particle burst limiter.
 * Below {@code particleSoftCap}, zero particles are touched.
 * Above {@code particleSoftCap}, only distant particles beyond {@code particleCullDistance}
 * are dropped so close-range combat, magic, and Create machinery particles stay intact.
 * Above {@code particleHardCap}, distant particles beyond 14 blocks and excess burst density
 * are throttled to protect 1% low frame times.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleBurstGuardMixin {

    @Shadow
    @Final
    private Map<ParticleRenderType, Queue<Particle>> particles;

    @Shadow
    @Final
    private Queue<Particle> particlesToAdd;

    @Unique
    private int createtrain$cachedActiveCount = 0;

    @Unique
    private int createtrain$burstCounter = 0;

    @Inject(method = "tick", at = @At("TAIL"))
    private void createtrain$updateActiveParticleCount(CallbackInfo ci) {
        int total = 0;
        for (Queue<Particle> queue : this.particles.values()) {
            total += queue.size();
        }
        this.createtrain$cachedActiveCount = total;
        OptimizationStats.setLastActiveParticleCount(total);
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void createtrain$guardParticleBurst(Particle particle, CallbackInfo ci) {
        if (!ModConfig.enableParticleBurstGuard || particle == null) {
            return;
        }
        int estimated = this.createtrain$cachedActiveCount + this.particlesToAdd.size();
        if (estimated < ModConfig.particleSoftCap) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera() : null;
        if (camera == null) {
            return;
        }

        Vec3 camPos = camera.getPosition();
        Vec3 pPos = particle.getPos();
        double dx = pPos.x - camPos.x;
        double dy = pPos.y - camPos.y;
        double dz = pPos.z - camPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (estimated >= ModConfig.particleHardCap) {
            if (distSq > 196.0 || ((++this.createtrain$burstCounter) & 3) != 0) {
                OptimizationStats.recordParticleGuarded();
                ci.cancel();
            }
            return;
        }

        double maxDist = ModConfig.particleCullDistance;
        if (distSq > maxDist * maxDist) {
            OptimizationStats.recordParticleGuarded();
            ci.cancel();
        }
    }
}
