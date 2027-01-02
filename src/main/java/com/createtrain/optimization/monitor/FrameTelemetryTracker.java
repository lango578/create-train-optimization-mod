package com.createtrain.optimization.monitor;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Thread-safe frame time ring buffer (300 frames) computing average FPS,
 * 1% low, 0.1% low, p95/p99 frame times, and integrated server MSPT.
 * All ring/scratch access is guarded by {@code RING_LOCK} so Render Thread and
 * Server Thread (/ctopt bench) never race, and periodic JSON exports run off-thread
 * with zero Render Thread disk I/O.
 */
public final class FrameTelemetryTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("CreateTrainOptimization-Telemetry");
    private static final int WINDOW_SIZE = 300;
    private static final Object RING_LOCK = new Object();
    private static final Object EXPORT_LOCK = new Object();
    private static final double[] FRAME_MS_RING = new double[WINDOW_SIZE];
    private static final double[] SORT_SCRATCH = new double[WINDOW_SIZE];

    private static int writeIdx = 0;
    private static int sampleCount = 0;
    private static long lastFrameNanos = 0L;
    private static long lastSummaryUpdateMs = 0L;
    private static long lastBenchExportMs = 0L;
    private static boolean shutdownHookRegistered = false;
    private static final AtomicBoolean asyncExportInFlight = new AtomicBoolean(false);
    private static final ExecutorService EXPORT_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CreateTrain-Bench-IO");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    public static volatile Snapshot latestSnapshot = Snapshot.EMPTY;

    public record Snapshot(
            int sampleCount,
            double avgFps,
            double onePercentLowFps,
            double pointOnePercentLowFps,
            double avgFrameMs,
            double p95FrameMs,
            double p99FrameMs,
            double serverMspt
    ) {
        public static final Snapshot EMPTY = new Snapshot(0, 0, 0, 0, 0, 0, 0, -1);
    }

    private FrameTelemetryTracker() {}

    public static synchronized void init() {
        if (!shutdownHookRegistered) {
            shutdownHookRegistered = true;
            String outProp = System.getProperty("createtrain.bench.out");
            if (outProp != null && !outProp.isBlank()) {
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        exportBenchmarkJson(Path.of(outProp));
                    } catch (Throwable ignored) {
                    }
                }, "CreateTrain-Bench-Export"));
            }
        }
    }

    public static void onRenderFramePre(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        long nowNanos = System.nanoTime();
        if (mc.level == null || mc.isPaused()) {
            lastFrameNanos = nowNanos;
            return;
        }
        if (lastFrameNanos != 0L) {
            double dtMs = (nowNanos - lastFrameNanos) / 1_000_000.0;
            // Ignore extreme load/pause pauses > 1500ms so world-join hitch doesn't poison ring buffer
            if (dtMs > 0.05 && dtMs < 1500.0) {
                synchronized (RING_LOCK) {
                    FRAME_MS_RING[writeIdx] = dtMs;
                    writeIdx = (writeIdx + 1) % WINDOW_SIZE;
                    if (sampleCount < WINDOW_SIZE) {
                        sampleCount++;
                    }
                }
            }
        }
        lastFrameNanos = nowNanos;

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastSummaryUpdateMs >= 500L) {
            lastSummaryUpdateMs = nowMs;
            Snapshot snap = computeSnapshot(mc);
            latestSnapshot = snap;

            String outProp = System.getProperty("createtrain.bench.out");
            if (outProp != null && !outProp.isBlank() && snap.sampleCount() >= 20 && (nowMs - lastBenchExportMs >= 5000L)) {
                lastBenchExportMs = nowMs;
                scheduleAsyncExport(Path.of(outProp));
            }
        }
    }

    private static void scheduleAsyncExport(Path targetPath) {
        if (!asyncExportInFlight.compareAndSet(false, true)) {
            return;
        }
        EXPORT_EXECUTOR.execute(() -> {
            try {
                exportBenchmarkJson(targetPath);
            } finally {
                asyncExportInFlight.set(false);
            }
        });
    }

    public static Snapshot forceRefreshSnapshot() {
        Snapshot snap = computeSnapshot(Minecraft.getInstance());
        latestSnapshot = snap;
        return snap;
    }

    private static Snapshot computeSnapshot(Minecraft mc) {
        double serverMspt = readServerMspt(mc);
        int n;
        double sum = 0.0;
        double avgMs;
        double avgFps;
        double onePctLowFps;
        double pointOnePctLowFps;
        double p95Ms;
        double p99Ms;

        synchronized (RING_LOCK) {
            n = sampleCount;
            if (n <= 0) {
                return new Snapshot(0, mc != null ? mc.getFps() : 0, 0, 0, 0, 0, 0, serverMspt);
            }
            for (int i = 0; i < n; i++) {
                double v = FRAME_MS_RING[i];
                SORT_SCRATCH[i] = v;
                sum += v;
            }
            Arrays.sort(SORT_SCRATCH, 0, n);

            avgMs = sum / n;
            avgFps = avgMs > 0.0 ? 1000.0 / avgMs : 0.0;

            int onePctCount = Math.max(1, n / 100);
            double worstOneSum = 0.0;
            for (int i = n - onePctCount; i < n; i++) {
                worstOneSum += SORT_SCRATCH[i];
            }
            onePctLowFps = (worstOneSum > 0.0) ? 1000.0 / (worstOneSum / onePctCount) : 0.0;

            double worstMaxMs = SORT_SCRATCH[n - 1];
            pointOnePctLowFps = worstMaxMs > 0.0 ? 1000.0 / worstMaxMs : 0.0;

            p95Ms = SORT_SCRATCH[Math.min(n - 1, (int) (n * 0.95))];
            p99Ms = SORT_SCRATCH[Math.min(n - 1, (int) (n * 0.99))];
        }

        return new Snapshot(n, avgFps, onePctLowFps, pointOnePctLowFps, avgMs, p95Ms, p99Ms, serverMspt);
    }

    private static double readServerMspt(Minecraft mc) {
        if (mc == null) return -1.0;
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return -1.0;
        try {
            double smoothed = server.getCurrentSmoothedTickTime();
            if (smoothed > 0.0) return smoothed;
            return server.getAverageTickTimeNanos() / 1_000_000.0;
        } catch (Throwable t) {
            return -1.0;
        }
    }

    public static Path exportBenchmarkJson(Path targetPath) {
        synchronized (EXPORT_LOCK) {
            try {
                Snapshot snap = latestSnapshot;
                AsyncHardwareMonitor.Snapshot hw = AsyncHardwareMonitor.latestSnapshot;
                if (targetPath.getParent() != null) {
                    Files.createDirectories(targetPath.getParent());
                }
                String json = String.format(Locale.ROOT,
                        "{\n"
                                + "  \"version\": \"2.5.0-1.21.1\",\n"
                                + "  \"timestamp_ms\": %d,\n"
                                + "  \"frame_samples\": %d,\n"
                                + "  \"avg_fps\": %.2f,\n"
                                + "  \"one_percent_low_fps\": %.2f,\n"
                                + "  \"point_one_percent_low_fps\": %.2f,\n"
                                + "  \"avg_frame_ms\": %.2f,\n"
                                + "  \"p95_frame_ms\": %.2f,\n"
                                + "  \"p99_frame_ms\": %.2f,\n"
                                + "  \"server_mspt\": %.2f,\n"
                                + "  \"heap_used_mb\": %d,\n"
                                + "  \"heap_committed_mb\": %d,\n"
                                + "  \"heap_max_mb\": %d,\n"
                                + "  \"sys_ram_used_mb\": %d,\n"
                                + "  \"sys_ram_total_mb\": %d,\n"
                                + "  \"gc_count\": %d,\n"
                                + "  \"gc_time_ms\": %d,\n"
                                + "  \"system_cpu_percent\": %.1f,\n"
                                + "  \"process_cpu_percent\": %.1f,\n"
                                + "  \"active_particles\": %d,\n"
                                + "  \"particles_guarded\": %d,\n"
                                + "  \"shadows_culled\": %d,\n"
                                + "  \"strut_ticks_protected\": %d,\n"
                                + "  \"ticks_throttled\": %d,\n"
                                + "  \"fluid_updates_throttled\": %d,\n"
                                + "  \"goal_steps_skipped\": %d,\n"
                                + "  \"push_steps_skipped\": %d,\n"
                                + "  \"be_ticks_skipped\": %d,\n"
                                + "  \"frozen_entities_skipped\": %d,\n"
                                + "  \"frozen_be_skipped\": %d,\n"
                                + "  \"mixins_loaded\": {\n"
                                + "    \"strut_cme_fix\": %s,\n"
                                + "    \"particle_burst_guard\": %s,\n"
                                + "    \"far_shadow_cull\": %s,\n"
                                + "    \"fluid_throttle\": %s,\n"
                                + "    \"goal_throttle\": %s,\n"
                                + "    \"push_throttle\": %s,\n"
                                + "    \"be_throttle\": %s\n"
                                + "  }\n"
                                + "}\n",
                        System.currentTimeMillis(),
                        snap.sampleCount(),
                        snap.avgFps(),
                        snap.onePercentLowFps(),
                        snap.pointOnePercentLowFps(),
                        snap.avgFrameMs(),
                        snap.p95FrameMs(),
                        snap.p99FrameMs(),
                        snap.serverMspt(),
                        hw.heapUsedMb(),
                        hw.heapCommittedMb(),
                        hw.heapMaxMb(),
                        hw.sysRamUsedMb(),
                        hw.sysRamTotalMb(),
                        hw.gcCount(),
                        hw.gcTimeMs(),
                        hw.systemCpuPercent(),
                        hw.processCpuPercent(),
                        OptimizationStats.getLastActiveParticleCount(),
                        OptimizationStats.getParticlesGuarded(),
                        OptimizationStats.getShadowsCulled(),
                        OptimizationStats.getStrutTicksProtected(),
                        OptimizationStats.getTicksThrottled(),
                        OptimizationStats.getFluidUpdatesThrottled(),
                        OptimizationStats.getGoalStepsSkipped(),
                        OptimizationStats.getPushStepsSkipped(),
                        OptimizationStats.getBlockEntitiesSkipped(),
                        OptimizationStats.getFrozenEntitiesSkipped(),
                        OptimizationStats.getFrozenBeSkipped(),
                        OptimizationStats.isStrutMixinLoaded(),
                        OptimizationStats.isParticleMixinLoaded(),
                        OptimizationStats.isShadowMixinLoaded(),
                        OptimizationStats.isFluidMixinLoaded(),
                        OptimizationStats.isGoalMixinLoaded(),
                        OptimizationStats.isPushMixinLoaded(),
                        BlockEntityThrottleHandler.isFullyActive()
                );
                Path tmp = targetPath.resolveSibling(targetPath.getFileName() + ".tmp");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, targetPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (Exception e) {
                    Files.move(tmp, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }
                return targetPath;
            } catch (Throwable t) {
                LOGGER.debug("Failed to export benchmark JSON to {}", targetPath, t);
                return null;
            }
        }
    }
}
