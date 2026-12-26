package com.createtrain.optimization.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("CreateTrainOptimization-Config");
    private static volatile Path configPath;

    // Hardware info
    public static int detectedCores = Runtime.getRuntime().availableProcessors();

    // Real stability & performance optimization toggles
    public static boolean enableStrutCmeFix = true;
    public static boolean enableParticleBurstGuard = true;
    public static int particleSoftCap = 2500;
    public static int particleHardCap = 4500;
    public static double particleCullDistance = 28.0;
    public static boolean enableFarShadowCull = true;
    public static double shadowCullDistance = 32.0;
    public static boolean enableMemoryGuard = true;
    public static int memoryWarnPercent = 88;

    // HUD & Monitoring display settings
    public static boolean enableHud = true;
    public static String hudPosition = "top_left";
    public static int hudXOffset = 10;
    public static int hudYOffset = 10;
    public static boolean showFps = true;
    public static boolean showCpu = true;
    public static boolean showRam = true;
    public static boolean showGpu = false; // Opt-in: only initializes Windows PDH when enabled
    public static boolean showOptimizations = true;
    public static float hudScale = 0.70f;
    public static int hudBgAlpha = 155;
    public static boolean showBars = true;

    private ModConfig() {}

    public static synchronized void loadConfig(Path path) {
        configPath = path;
        detectedCores = Runtime.getRuntime().availableProcessors();
        readConfig();
        clampValues();
        saveConfig();
    }

    public static synchronized void reloadConfig() {
        if (configPath != null) {
            detectedCores = Runtime.getRuntime().availableProcessors();
            readConfig();
            clampValues();
            saveConfig();
        }
    }

    private static void clampValues() {
        particleSoftCap = Math.max(500, Math.min(12000, particleSoftCap));
        particleHardCap = Math.max(particleSoftCap + 500, Math.min(16000, particleHardCap));
        particleCullDistance = Math.max(12.0, Math.min(128.0, particleCullDistance));
        shadowCullDistance = Math.max(8.0, Math.min(96.0, shadowCullDistance));
        memoryWarnPercent = Math.max(60, Math.min(98, memoryWarnPercent));
        hudScale = Math.max(0.5f, Math.min(1.75f, hudScale));
        hudBgAlpha = Math.max(0, Math.min(255, hudBgAlpha));
        hudXOffset = Math.max(0, Math.min(1000, hudXOffset));
        hudYOffset = Math.max(0, Math.min(1000, hudYOffset));
        if (!isValidHudPosition(hudPosition)) {
            hudPosition = "top_left";
        }
    }

    public static boolean isValidHudPosition(String pos) {
        return "top_left".equalsIgnoreCase(pos)
                || "top_right".equalsIgnoreCase(pos)
                || "bottom_left".equalsIgnoreCase(pos)
                || "bottom_right".equalsIgnoreCase(pos);
    }

    private static void readConfig() {
        if (configPath == null || !Files.exists(configPath)) return;
        try {
            for (String rawLine : Files.readAllLines(configPath, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] pair = line.split("=", 2);
                if (pair.length != 2) continue;
                String key = pair[0].trim();
                String value = pair[1].trim();
                int commentIdx = value.indexOf('#');
                if (commentIdx >= 0) {
                    value = value.substring(0, commentIdx).trim();
                }
                value = value.replace("\"", "").trim();
                if (value.isEmpty()) continue;

                switch (key) {
                    case "enable_strut_cme_fix" -> enableStrutCmeFix = Boolean.parseBoolean(value);
                    case "enable_particle_burst_guard" -> enableParticleBurstGuard = Boolean.parseBoolean(value);
                    case "particle_soft_cap" -> particleSoftCap = parseInt(value, particleSoftCap);
                    case "particle_hard_cap" -> particleHardCap = parseInt(value, particleHardCap);
                    case "particle_cull_distance" -> particleCullDistance = parseDouble(value, particleCullDistance);
                    case "enable_far_shadow_cull" -> enableFarShadowCull = Boolean.parseBoolean(value);
                    case "shadow_cull_distance" -> shadowCullDistance = parseDouble(value, shadowCullDistance);
                    case "enable_memory_guard" -> enableMemoryGuard = Boolean.parseBoolean(value);
                    case "memory_warn_percent" -> memoryWarnPercent = parseInt(value, memoryWarnPercent);
                    case "enable_hud" -> enableHud = Boolean.parseBoolean(value);
                    case "hud_position" -> hudPosition = value.toLowerCase();
                    case "hud_x_offset" -> hudXOffset = parseInt(value, hudXOffset);
                    case "hud_y_offset" -> hudYOffset = parseInt(value, hudYOffset);
                    case "show_fps" -> showFps = Boolean.parseBoolean(value);
                    case "show_cpu" -> showCpu = Boolean.parseBoolean(value);
                    case "show_ram" -> showRam = Boolean.parseBoolean(value);
                    case "show_gpu" -> showGpu = Boolean.parseBoolean(value);
                    case "show_optimizations" -> showOptimizations = Boolean.parseBoolean(value);
                    case "hud_scale" -> hudScale = parseFloat(value, hudScale);
                    case "hud_bg_alpha" -> hudBgAlpha = parseInt(value, hudBgAlpha);
                    case "show_bars" -> showBars = Boolean.parseBoolean(value);
                    default -> { /* Ignore deprecated v1.x keys cleanly */ }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Unable to read optimization config cleanly, using defaults for unread fields", e);
        }
    }

    private static int parseInt(String v, int fallback) {
        try { return Integer.parseInt(v); } catch (NumberFormatException e) { return fallback; }
    }

    private static float parseFloat(String v, float fallback) {
        try { return Float.parseFloat(v); } catch (NumberFormatException e) { return fallback; }
    }

    private static double parseDouble(String v, double fallback) {
        try { return Double.parseDouble(v); } catch (NumberFormatException e) { return fallback; }
    }

    public static synchronized void saveConfig() {
        if (configPath == null) return;
        clampValues();
        try {
            if (configPath.getParent() != null) {
                Files.createDirectories(configPath.getParent());
            }
            String content = "# Create Train Optimization Engine v2.0.0 Configuration\n"
                    + "# Real Stability & Performance Optimizations\n"
                    + "enable_strut_cme_fix = " + enableStrutCmeFix + "\n"
                    + "enable_particle_burst_guard = " + enableParticleBurstGuard + "\n"
                    + "particle_soft_cap = " + particleSoftCap + "\n"
                    + "particle_hard_cap = " + particleHardCap + "\n"
                    + "particle_cull_distance = " + particleCullDistance + "\n"
                    + "enable_far_shadow_cull = " + enableFarShadowCull + "\n"
                    + "shadow_cull_distance = " + shadowCullDistance + "\n"
                    + "enable_memory_guard = " + enableMemoryGuard + "\n"
                    + "memory_warn_percent = " + memoryWarnPercent + "\n"
                    + "\n"
                    + "# HUD & Monitoring\n"
                    + "enable_hud = " + enableHud + "\n"
                    + "hud_position = \"" + hudPosition + "\"\n"
                    + "hud_x_offset = " + hudXOffset + "\n"
                    + "hud_y_offset = " + hudYOffset + "\n"
                    + "show_fps = " + showFps + "\n"
                    + "show_cpu = " + showCpu + "\n"
                    + "show_ram = " + showRam + "\n"
                    + "show_gpu = " + showGpu + "\n"
                    + "show_optimizations = " + showOptimizations + "\n"
                    + "hud_scale = " + hudScale + "\n"
                    + "hud_bg_alpha = " + hudBgAlpha + "\n"
                    + "show_bars = " + showBars + "\n";
            Files.writeString(configPath, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Unable to save optimization config", e);
        }
    }
}
