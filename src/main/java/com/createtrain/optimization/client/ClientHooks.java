package com.createtrain.optimization.client;

import com.createtrain.optimization.hud.PerformanceHudOverlay;
import com.createtrain.optimization.monitor.AsyncHardwareMonitor;
import com.createtrain.optimization.monitor.FrameTelemetryTracker;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Isolated client-only bridge so common/server classes never directly import
 * {@code net.minecraft.client.*} types on dedicated servers.
 */
public final class ClientHooks {
    private ClientHooks() {}

    public static void registerClient(IEventBus modEventBus, Logger logger) {
        FrameTelemetryTracker.init();
        AsyncHardwareMonitor.start();
        NeoForge.EVENT_BUS.addListener(FrameTelemetryTracker::onRenderFramePre);
        NeoForge.EVENT_BUS.addListener(PerformanceHudOverlay::onRenderGuiPost);
        NeoForge.EVENT_BUS.addListener(KeyInputHandler::onClientTick);
        modEventBus.addListener(KeyInputHandler::onRegisterKeyMappings);
        logger.info("[CreateTrainOptimization v2.5.0] Registered client telemetry, async HW monitor, HUD & keybind (O).");
    }

    public static void sendClientStatus(Consumer<String> sender) {
        FrameTelemetryTracker.Snapshot snap = FrameTelemetryTracker.latestSnapshot;
        AsyncHardwareMonitor.Snapshot hw = AsyncHardwareMonitor.latestSnapshot;
        sender.accept(String.format(Locale.ROOT,
                "[CreateTrain v2.5.0] FPS avg=%.1f | 1%%low=%.1f | 0.1%%low=%.1f | p95=%.1fms | MSPT=%.1fms | GC=%d(%dms)",
                snap.avgFps(), snap.onePercentLowFps(), snap.pointOnePercentLowFps(),
                snap.p95FrameMs(), snap.serverMspt(), hw.gcCount(), hw.gcTimeMs()));
    }

    public static int runClientBench(Consumer<String> sender) {
        FrameTelemetryTracker.Snapshot snap = FrameTelemetryTracker.forceRefreshSnapshot();
        String outProp = System.getProperty("createtrain.bench.out");
        Path outPath = (outProp != null && !outProp.isBlank())
                ? Path.of(outProp)
                : FMLPaths.GAMEDIR.get().resolve("logs").resolve("createtrain_bench.json");
        Path written = FrameTelemetryTracker.exportBenchmarkJson(outPath);
        sender.accept(String.format(Locale.ROOT,
                "[CreateTrain Bench] samples=%d avg=%.1fFPS 1%%low=%.1fFPS 0.1%%low=%.1fFPS p95=%.1fms p99=%.1fms MSPT=%.1fms | saved=%s",
                snap.sampleCount(), snap.avgFps(), snap.onePercentLowFps(), snap.pointOnePercentLowFps(),
                snap.p95FrameMs(), snap.p99FrameMs(), snap.serverMspt(),
                written != null ? written.getFileName().toString() : "failed"));
        return 1;
    }
}
