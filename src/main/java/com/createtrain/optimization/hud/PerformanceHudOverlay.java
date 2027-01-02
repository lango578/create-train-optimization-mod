package com.createtrain.optimization.hud;

import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.monitor.AsyncHardwareMonitor;
import com.createtrain.optimization.monitor.FrameTelemetryTracker;
import com.createtrain.optimization.runtime.OptimizationStats;
import com.mojang.blaze3d.platform.GlUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight HUD overlay. Performs ZERO disk I/O, ZERO JNA/PDH calls, and ZERO
 * MXBean queries on the Render Thread — all values come from lock-free snapshots.
 */
public final class PerformanceHudOverlay {

    private static boolean gpuNameCaptured = false;

    private record HudLine(String text, double barPercent, int barColor) {
        HudLine(String text) {
            this(text, -1.0, 0);
        }
    }

    private PerformanceHudOverlay() {}

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (!ModConfig.enableHud) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }

        if (!gpuNameCaptured) {
            gpuNameCaptured = true;
            try {
                AsyncHardwareMonitor.setActiveGpuRenderer(GlUtil.getRenderer());
            } catch (Throwable ignored) {
            }
        }

        FrameTelemetryTracker.Snapshot frame = FrameTelemetryTracker.latestSnapshot;
        AsyncHardwareMonitor.Snapshot hw = AsyncHardwareMonitor.latestSnapshot;

        List<HudLine> lines = new ArrayList<>(12);
        lines.add(new HudLine("§6§l[ Create Train 优化引擎 v2.5.0 ]"));

        if (ModConfig.showFps) {
            int liveFps = mc.getFps();
            String fpsColor = liveFps >= 60 ? "§a" : (liveFps >= 40 ? "§e" : "§c");
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT, "§7帧率: %s%d FPS", fpsColor, liveFps));
            if (frame.sampleCount() >= 10) {
                sb.append(String.format(Locale.ROOT, " §7(均 §f%.0f §7/ 1%%低 §b%.0f§7)",
                        frame.avgFps(), frame.onePercentLowFps()));
            }
            if (frame.serverMspt() >= 0.0) {
                String msptColor = frame.serverMspt() <= 35.0 ? "§a" : (frame.serverMspt() <= 50.0 ? "§e" : "§c");
                sb.append(String.format(Locale.ROOT, " §7MSPT: %s%.1fms", msptColor, frame.serverMspt()));
            }
            lines.add(new HudLine(sb.toString()));
        }

        if (ModConfig.showCpu) {
            double cpu = hw.systemCpuPercent();
            if (cpu >= 0.0) {
                String cpuColor = cpu < 70 ? "§a" : (cpu < 90 ? "§e" : "§c");
                String procPart = hw.processCpuPercent() >= 0.0
                        ? String.format(Locale.ROOT, " §7| MC %.0f%%", hw.processCpuPercent())
                        : "";
                lines.add(new HudLine(
                        String.format(Locale.ROOT, "§7CPU: %s%.1f%%%s §7(%d 线程)",
                                cpuColor, cpu, procPart, ModConfig.detectedCores),
                        ModConfig.showBars ? cpu : -1.0,
                        barColor(cpu)));
            } else {
                lines.add(new HudLine("§7CPU: §8检测中..."));
            }
        }

        if (ModConfig.showRam) {
            double heapPct = hw.heapMaxMb() > 0 ? (double) hw.heapUsedMb() / hw.heapMaxMb() * 100.0 : 0.0;
            String heapColor = heapPct < 75 ? "§a" : (heapPct < ModConfig.memoryWarnPercent ? "§e" : "§c");
            String warnSuffix = (ModConfig.showMemoryWarning && heapPct >= ModConfig.memoryWarnPercent) ? " §c[高压力]" : "";
            lines.add(new HudLine(
                    String.format(Locale.ROOT, "§7堆内存: %s%.0f%% §7(%d / %d MB)%s",
                            heapColor, heapPct, hw.heapUsedMb(), hw.heapMaxMb(), warnSuffix),
                    ModConfig.showBars ? heapPct : -1.0,
                    barColor(heapPct)));

            if (hw.sysRamTotalMb() > 0) {
                double sysPct = (double) hw.sysRamUsedMb() / hw.sysRamTotalMb() * 100.0;
                lines.add(new HudLine(String.format(Locale.ROOT,
                        "§7系统内存: §f%.1f / %.1f GB §7(%.0f%%) | GC: %d次 %dms",
                        hw.sysRamUsedMb() / 1024.0, hw.sysRamTotalMb() / 1024.0, sysPct,
                        hw.gcCount(), hw.gcTimeMs())));
            }
        }

        if (ModConfig.showGpu) {
            String renderer = AsyncHardwareMonitor.getActiveGpuRenderer();
            if (hw.vramTotalMb() > 0 && hw.vramUsedMb() > 0) {
                double vramPct = Math.min(100.0, (double) hw.vramUsedMb() / hw.vramTotalMb() * 100.0);
                String vramColor = vramPct < 75 ? "§a" : (vramPct < 90 ? "§e" : "§c");
                lines.add(new HudLine(
                        String.format(Locale.ROOT, "§7显卡: §b%s §7显存: %s%d/%dMB (%.0f%%)",
                                shortenGpu(renderer), vramColor, hw.vramUsedMb(), hw.vramTotalMb(), vramPct),
                        ModConfig.showBars ? vramPct : -1.0,
                        barColor(vramPct)));
            } else if (hw.gpuUtilPercent() >= 0.0) {
                double gpuPct = hw.gpuUtilPercent();
                String gpuColor = gpuPct < 75 ? "§a" : (gpuPct < 90 ? "§e" : "§c");
                lines.add(new HudLine(
                        String.format(Locale.ROOT, "§7显卡: §b%s §73D占用: %s%.1f%%",
                                shortenGpu(renderer), gpuColor, gpuPct),
                        ModConfig.showBars ? gpuPct : -1.0,
                        barColor(gpuPct)));
            } else {
                lines.add(new HudLine("§7显卡: §b" + shortenGpu(renderer)));
            }
        }

        if (ModConfig.showOptimizations) {
            String freezePart = ChunkFreezeHandler.areaCount() > 0
                    ? String.format(Locale.ROOT, " %s冻结§8(%d区:%d)",
                            ModConfig.freezeEnabled ? "§a✔" : "§c✘",
                            ChunkFreezeHandler.areaCount(),
                            OptimizationStats.getFrozenEntitiesSkipped() + OptimizationStats.getFrozenBeSkipped())
                    : "";
            lines.add(new HudLine(String.format(Locale.ROOT,
                    "§7优化: %sStruts§8(%d) %s粒子§8(%d/%d) %s阴影§8(%.0fm:%d) %s节流§8(%d) %s流体§8(%d) %s目标§8(%d/%d) %s方块§8(%d)%s",
                    ModConfig.enableStrutCmeFix ? "§a✔" : "§c✘", OptimizationStats.getStrutTicksProtected(),
                    ModConfig.enableParticleBurstGuard ? "§a✔" : "§c✘",
                    OptimizationStats.getLastActiveParticleCount(), OptimizationStats.getParticlesGuarded(),
                    ModConfig.enableFarShadowCull ? "§a✔" : "§c✘",
                    ModConfig.shadowCullDistance, OptimizationStats.getShadowsCulled(),
                    ModConfig.entityThrottleEnabled ? "§a✔" : "§c✘", OptimizationStats.getTicksThrottled(),
                    ModConfig.fluidThrottleEnabled ? "§a✔" : "§c✘", OptimizationStats.getFluidUpdatesThrottled(),
                    ModConfig.goalThrottleEnabled ? "§a✔" : "§c✘",
                    OptimizationStats.getGoalStepsSkipped(), OptimizationStats.getPushStepsSkipped(),
                    ModConfig.beThrottleEnabled ? "§a✔" : "§c✘", OptimizationStats.getBlockEntitiesSkipped(),
                    freezePart)));
        }

        GuiGraphics graphics = event.getGuiGraphics();
        float scale = Float.isFinite(ModConfig.hudScale) ? Math.max(0.5f, Math.min(1.75f, ModConfig.hudScale)) : 0.70f;
        int screenWidth = (int) (graphics.guiWidth() / scale);
        int screenHeight = (int) (graphics.guiHeight() / scale);

        int padding = 5;
        int lineHeight = 10;
        int barAreaHeight = 6;
        int barCount = 0;
        int maxLineWidth = 0;
        for (HudLine line : lines) {
            int w = mc.font.width(line.text());
            if (w > maxLineWidth) maxLineWidth = w;
            if (line.barPercent() >= 0.0) barCount++;
        }

        int boxWidth = maxLineWidth + padding * 2;
        int boxHeight = lines.size() * lineHeight + barCount * barAreaHeight + padding * 2;

        int startX = ModConfig.hudXOffset;
        int startY = ModConfig.hudYOffset;
        if ("top_right".equalsIgnoreCase(ModConfig.hudPosition)) {
            startX = screenWidth - boxWidth - ModConfig.hudXOffset;
        } else if ("bottom_left".equalsIgnoreCase(ModConfig.hudPosition)) {
            startY = screenHeight - boxHeight - ModConfig.hudYOffset;
        } else if ("bottom_right".equalsIgnoreCase(ModConfig.hudPosition)) {
            startX = screenWidth - boxWidth - ModConfig.hudXOffset;
            startY = screenHeight - boxHeight - ModConfig.hudYOffset;
        }
        int maxX = Math.max(2, screenWidth - boxWidth - 2);
        int maxY = Math.max(2, screenHeight - boxHeight - 2);
        startX = Math.max(2, Math.min(startX, maxX));
        startY = Math.max(2, Math.min(startY, maxY));

        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1.0f);

        int bgColor = ((ModConfig.hudBgAlpha & 0xFF) << 24);
        graphics.fill(startX, startY, startX + boxWidth, startY + boxHeight, bgColor);
        graphics.fill(startX - 1, startY - 1, startX + boxWidth + 1, startY, 0xFFFFAA00);

        int currentY = startY + padding;
        int barWidth = boxWidth - padding * 2;
        for (HudLine line : lines) {
            graphics.drawString(mc.font, line.text(), startX + padding, currentY, 0xFFFFFF, false);
            currentY += lineHeight;
            if (line.barPercent() >= 0.0) {
                drawBar(graphics, startX + padding, currentY, barWidth, line.barPercent(), line.barColor());
                currentY += barAreaHeight;
            }
        }
        graphics.pose().popPose();
    }

    private static String shortenGpu(String s) {
        if (s == null) return "未知";
        int idx = s.indexOf('/');
        String trimmed = idx > 0 ? s.substring(0, idx).trim() : s.trim();
        return trimmed.length() > 30 ? trimmed.substring(0, 30) : trimmed;
    }

    private static int barColor(double percent) {
        if (percent < 75.0) return 0xFF55FF55;
        if (percent < 90.0) return 0xFFFFFF55;
        return 0xFFFF5555;
    }

    private static void drawBar(GuiGraphics graphics, int x, int y, int maxWidth, double percent, int fillColor) {
        int barHeight = 3;
        graphics.fill(x, y, x + maxWidth, y + barHeight, 0xAA000000);
        int w = (int) (maxWidth * Math.max(0.0, Math.min(1.0, percent / 100.0)));
        if (w > 0) {
            graphics.fill(x, y, x + w, y + barHeight, fillColor);
        }
    }
}
