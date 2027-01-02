package com.createtrain.optimization.runtime;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Lock-free runtime counters tracking real optimization activity.
 */
public final class OptimizationStats {
    private static volatile boolean strutMixinLoaded = false;
    private static volatile boolean particleMixinLoaded = false;
    private static volatile boolean shadowMixinLoaded = false;
    private static volatile boolean fluidMixinLoaded = false;
    private static volatile boolean goalMixinLoaded = false;
    private static volatile boolean pushMixinLoaded = false;

    private static final AtomicLong strutTicksProtected = new AtomicLong();
    private static final AtomicLong duplicateExtensionsGuarded = new AtomicLong();
    private static final AtomicLong particlesGuarded = new AtomicLong();
    private static final AtomicLong shadowsCulled = new AtomicLong();
    private static final AtomicLong ticksThrottled = new AtomicLong();
    private static final AtomicLong fluidUpdatesThrottled = new AtomicLong();
    private static final AtomicLong beTicksSkipped = new AtomicLong();
    private static final AtomicLong goalStepsSkipped = new AtomicLong();
    private static final AtomicLong pushStepsSkipped = new AtomicLong();
    private static final AtomicLong frozenEntitiesSkipped = new AtomicLong();
    private static final AtomicLong frozenBeSkipped = new AtomicLong();
    private static volatile int lastActiveParticleCount = 0;

    private OptimizationStats() {}

    public static void markStrutMixinLoaded() {
        strutMixinLoaded = true;
    }

    public static void markParticleMixinLoaded() {
        particleMixinLoaded = true;
    }

    public static void markShadowMixinLoaded() {
        shadowMixinLoaded = true;
    }

    public static void markFluidMixinLoaded() {
        fluidMixinLoaded = true;
    }

    public static void markGoalMixinLoaded() {
        goalMixinLoaded = true;
    }

    public static void markPushMixinLoaded() {
        pushMixinLoaded = true;
    }

    public static boolean isStrutMixinLoaded() {
        return strutMixinLoaded;
    }

    public static boolean isParticleMixinLoaded() {
        return particleMixinLoaded;
    }

    public static boolean isShadowMixinLoaded() {
        return shadowMixinLoaded;
    }

    public static boolean isFluidMixinLoaded() {
        return fluidMixinLoaded;
    }

    public static boolean isGoalMixinLoaded() {
        return goalMixinLoaded;
    }

    public static boolean isPushMixinLoaded() {
        return pushMixinLoaded;
    }

    public static void recordThrottledTick() {
        ticksThrottled.incrementAndGet();
    }

    public static long getTicksThrottled() {
        return ticksThrottled.get();
    }

    public static void recordFluidUpdateThrottled() {
        fluidUpdatesThrottled.incrementAndGet();
    }

    public static long getFluidUpdatesThrottled() {
        return fluidUpdatesThrottled.get();
    }

    public static void recordBlockEntityTickSkipped() {
        beTicksSkipped.incrementAndGet();
    }

    public static long getBlockEntitiesSkipped() {
        return beTicksSkipped.get();
    }

    public static void recordGoalStepSkipped() {
        goalStepsSkipped.incrementAndGet();
    }

    public static long getGoalStepsSkipped() {
        return goalStepsSkipped.get();
    }

    public static void recordPushStepSkipped() {
        pushStepsSkipped.incrementAndGet();
    }

    public static long getPushStepsSkipped() {
        return pushStepsSkipped.get();
    }

    public static void recordFrozenEntity() {
        frozenEntitiesSkipped.incrementAndGet();
    }

    public static long getFrozenEntitiesSkipped() {
        return frozenEntitiesSkipped.get();
    }

    public static void recordFrozenBeSkipped() {
        frozenBeSkipped.incrementAndGet();
    }

    public static long getFrozenBeSkipped() {
        return frozenBeSkipped.get();
    }

    public static void recordStrutTickProtected() {
        strutMixinLoaded = true;
        strutTicksProtected.incrementAndGet();
    }

    public static void recordDuplicateExtensionGuarded() {
        duplicateExtensionsGuarded.incrementAndGet();
    }

    public static long getDuplicateExtensionsGuarded() {
        return duplicateExtensionsGuarded.get();
    }

    public static void recordParticleGuarded() {
        particlesGuarded.incrementAndGet();
    }

    public static void recordShadowCulled() {
        shadowsCulled.incrementAndGet();
    }

    public static void setLastActiveParticleCount(int count) {
        particleMixinLoaded = true;
        lastActiveParticleCount = Math.max(0, count);
    }

    public static long getStrutTicksProtected() {
        return strutTicksProtected.get();
    }

    public static long getParticlesGuarded() {
        return particlesGuarded.get();
    }

    public static long getShadowsCulled() {
        return shadowsCulled.get();
    }

    public static int getLastActiveParticleCount() {
        return lastActiveParticleCount;
    }
}
