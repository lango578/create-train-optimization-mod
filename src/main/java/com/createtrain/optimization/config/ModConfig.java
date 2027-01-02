package com.createtrain.optimization.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class ModConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("CreateTrainOptimization-Config");
    private static volatile Path configPath;
    private static final Object LOCK = new Object();

    // Hardware info
    public static volatile int detectedCores = Runtime.getRuntime().availableProcessors();

    // Real stability & performance optimization toggles
    public static volatile boolean enableStrutCmeFix = true;
    public static volatile boolean enableParticleBurstGuard = true;
    public static volatile int particleSoftCap = 2500;
    public static volatile int particleHardCap = 4500;
    public static volatile double particleCullDistance = 28.0;
    public static volatile boolean enableFarShadowCull = true;
    public static volatile double shadowCullDistance = 32.0;
    public static volatile boolean showMemoryWarning = true;
    public static volatile int memoryWarnPercent = 88;

    // Opt-1: far passive-entity AI throttle (pure NeoForge event, zero mixin; see docs/PERF_FINDINGS.md)
    public static volatile boolean entityThrottleEnabled = true;
    public static volatile int entityThrottleSkipFactor = 4;
    public static volatile int entityThrottleDistance = 48;
    public static volatile String entityThrottleBlacklist = "create,railways,sable,aeronautics,tacz,touhou_little_maid,ars_nouveau,alexscaves,alexsmobs,cataclysm,dmr,supplementaries,waystones,computercraft,superbwarfare,immersive_aircraft,swem";
    // Opt-2: item-entity tick throttle + far fluid-state refresh interval (3 is coprime with skipFactor=4)
    public static volatile boolean throttleItemsEnabled = true;
    public static volatile boolean fluidThrottleEnabled = true;
    public static volatile int fluidThrottleInterval = 3;
    public static volatile int fluidThrottleDistance = 32;
    // Opt-2b: goal-selector & push throttle inside far-entity pass ticks (skip default 3, coprime with 4)
    public static volatile boolean goalThrottleEnabled = true;
    public static volatile int goalThrottleSkip = 3;
    // Opt-3 (EXPERIMENTAL, default off): be4 实测纯视觉动力 BE tick ≈0.27µs/个，安全面无收益可拿；
    // 重 BE 全是加工件（红线永不节流）。保留给超大规模工厂用户手动开启。
    public static volatile boolean beThrottleEnabled = false;
    public static volatile int beThrottleSkip = 2;
    public static volatile int beThrottleDistance = 48;
    public static volatile String beThrottleWhitelist =
            "com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity,"
            + "com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity,"
            + "com.simibubi.create.content.kinetics.base.DirectionalShaftHalvesBlockEntity,"
            + "com.simibubi.create.content.kinetics.gauge.SpeedGaugeBlockEntity,"
            + "com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity";

    // HUD & Monitoring display settings
    public static volatile boolean enableHud = true;
    public static volatile String hudPosition = "top_left";
    public static volatile int hudXOffset = 10;
    public static volatile int hudYOffset = 10;
    public static volatile boolean showFps = true;
    public static volatile boolean showCpu = true;
    public static volatile boolean showRam = true;
    public static volatile boolean showGpu = false; // Opt-in: only initializes Windows PDH when enabled
    public static volatile boolean showOptimizations = true;
    public static volatile float hudScale = 0.70f;
    public static volatile int hudBgAlpha = 155;
    public static volatile boolean showBars = true;

    private ModConfig() {}

    public static void loadConfig(Path path) {
        synchronized (LOCK) {
            configPath = path;
            detectedCores = Runtime.getRuntime().availableProcessors();
            readConfig();
            clampValues();
            saveConfig();
        }
    }

    public static void reloadConfig() {
        synchronized (LOCK) {
            if (configPath != null) {
                detectedCores = Runtime.getRuntime().availableProcessors();
                readConfig();
                clampValues();
                saveConfig();
            }
        }
    }

    private static void clampValues() {
        particleSoftCap = Math.max(500, Math.min(12000, particleSoftCap));
        particleHardCap = Math.max(particleSoftCap + 500, Math.min(16000, particleHardCap));
        particleCullDistance = Math.max(12.0, Math.min(128.0, particleCullDistance));
        shadowCullDistance = Math.max(8.0, Math.min(96.0, shadowCullDistance));
        memoryWarnPercent = Math.max(60, Math.min(98, memoryWarnPercent));
        entityThrottleSkipFactor = Math.max(2, Math.min(20, entityThrottleSkipFactor));
        entityThrottleDistance = Math.max(0, Math.min(512, entityThrottleDistance));
        fluidThrottleInterval = Math.max(2, Math.min(8, fluidThrottleInterval));
        fluidThrottleDistance = Math.max(0, Math.min(512, fluidThrottleDistance));
        beThrottleSkip = Math.max(2, Math.min(10, beThrottleSkip));
        beThrottleDistance = Math.max(0, Math.min(512, beThrottleDistance));
        goalThrottleSkip = Math.max(2, Math.min(8, goalThrottleSkip));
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

    /** true/1/yes/on (case-insensitive); anything else keeps the current value and warns. */
    private static boolean parseBool(String v, boolean fallback) {
        String s = v.trim();
        if (s.equalsIgnoreCase("true") || s.equals("1") || s.equalsIgnoreCase("yes") || s.equalsIgnoreCase("on")) return true;
        if (s.equalsIgnoreCase("false") || s.equals("0") || s.equalsIgnoreCase("no") || s.equalsIgnoreCase("off")) return false;
        LOGGER.warn("Invalid boolean value '{}' in config, keeping {}", v, fallback);
        return fallback;
    }

    private static void readConfig() {
        if (configPath == null || !Files.exists(configPath)) return;
        java.util.List<String> lines;
        try {
            lines = Files.readAllLines(configPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Unable to read optimization config", e);
            return;
        }
        for (String rawLine : lines) {
            try {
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
                    case "enable_strut_cme_fix" -> enableStrutCmeFix = parseBool(value, enableStrutCmeFix);
                    case "enable_particle_burst_guard" -> enableParticleBurstGuard = parseBool(value, enableParticleBurstGuard);
                    case "particle_soft_cap" -> particleSoftCap = parseInt(value, particleSoftCap);
                    case "particle_hard_cap" -> particleHardCap = parseInt(value, particleHardCap);
                    case "particle_cull_distance" -> particleCullDistance = parseDouble(value, particleCullDistance);
                    case "enable_far_shadow_cull" -> enableFarShadowCull = parseBool(value, enableFarShadowCull);
                    case "shadow_cull_distance" -> shadowCullDistance = parseDouble(value, shadowCullDistance);
                    // show_memory_warning renames enable_memory_guard (the old key stays readable for upgrades)
                    case "show_memory_warning" -> showMemoryWarning = parseBool(value, showMemoryWarning);
                    case "enable_memory_guard" -> showMemoryWarning = parseBool(value, showMemoryWarning);
                    case "memory_warn_percent" -> memoryWarnPercent = parseInt(value, memoryWarnPercent);
                    case "entity_throttle_enabled" -> entityThrottleEnabled = parseBool(value, entityThrottleEnabled);
                    case "entity_throttle_skip_factor" -> entityThrottleSkipFactor = parseInt(value, entityThrottleSkipFactor);
                    case "entity_throttle_distance" -> entityThrottleDistance = parseInt(value, entityThrottleDistance);
                    case "entity_throttle_blacklist" -> entityThrottleBlacklist = value;
                    case "throttle_items_enabled" -> throttleItemsEnabled = parseBool(value, throttleItemsEnabled);
                    case "fluid_throttle_enabled" -> fluidThrottleEnabled = parseBool(value, fluidThrottleEnabled);
                    case "fluid_throttle_interval" -> fluidThrottleInterval = parseInt(value, fluidThrottleInterval);
                    case "fluid_throttle_distance" -> fluidThrottleDistance = parseInt(value, fluidThrottleDistance);
                    case "be_throttle_enabled" -> beThrottleEnabled = parseBool(value, beThrottleEnabled);
                    case "be_throttle_skip" -> beThrottleSkip = parseInt(value, beThrottleSkip);
                    case "be_throttle_distance" -> beThrottleDistance = parseInt(value, beThrottleDistance);
                    case "be_throttle_whitelist" -> beThrottleWhitelist = value;
                    case "goal_throttle_enabled" -> goalThrottleEnabled = parseBool(value, goalThrottleEnabled);
                    case "goal_throttle_skip" -> goalThrottleSkip = parseInt(value, goalThrottleSkip);
                    case "enable_hud" -> enableHud = parseBool(value, enableHud);
                    case "hud_position" -> hudPosition = value.toLowerCase();
                    case "hud_x_offset" -> hudXOffset = parseInt(value, hudXOffset);
                    case "hud_y_offset" -> hudYOffset = parseInt(value, hudYOffset);
                    case "show_fps" -> showFps = parseBool(value, showFps);
                    case "show_cpu" -> showCpu = parseBool(value, showCpu);
                    case "show_ram" -> showRam = parseBool(value, showRam);
                    case "show_gpu" -> showGpu = parseBool(value, showGpu);
                    case "show_optimizations" -> showOptimizations = parseBool(value, showOptimizations);
                    case "hud_scale" -> hudScale = parseFloat(value, hudScale);
                    case "hud_bg_alpha" -> hudBgAlpha = parseInt(value, hudBgAlpha);
                    case "show_bars" -> showBars = parseBool(value, showBars);
                    default -> { /* Ignore deprecated v1.x keys cleanly */ }
                }
            } catch (Exception e) {
                LOGGER.warn("Skipping malformed optimization config line: {}", rawLine, e);
            }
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

    public static void saveConfig() {
        synchronized (LOCK) {
            if (configPath == null) return;
            clampValues();
            try {
                Path parent = configPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                String content = "# Create Train Optimization Engine v2.4.2 Configuration\n"
                        + "# Real Stability & Performance Optimizations\n"
                        + "enable_strut_cme_fix = " + enableStrutCmeFix + "\n"
                        + "enable_particle_burst_guard = " + enableParticleBurstGuard + "\n"
                        + "particle_soft_cap = " + particleSoftCap + "\n"
                        + "particle_hard_cap = " + particleHardCap + "\n"
                        + "particle_cull_distance = " + particleCullDistance + "\n"
                        + "enable_far_shadow_cull = " + enableFarShadowCull + "\n"
                        + "shadow_cull_distance = " + shadowCullDistance + "\n"
                        + "show_memory_warning = " + showMemoryWarning + "\n"
                        + "memory_warn_percent = " + memoryWarnPercent + "\n"
                        + "entity_throttle_enabled = " + entityThrottleEnabled + "\n"
                        + "entity_throttle_skip_factor = " + entityThrottleSkipFactor + "\n"
                        + "entity_throttle_distance = " + entityThrottleDistance + "\n"
                        + "entity_throttle_blacklist = \"" + entityThrottleBlacklist + "\"\n"
                        + "throttle_items_enabled = " + throttleItemsEnabled + "\n"
                        + "fluid_throttle_enabled = " + fluidThrottleEnabled + "\n"
                        + "fluid_throttle_interval = " + fluidThrottleInterval + "\n"
                        + "fluid_throttle_distance = " + fluidThrottleDistance + "\n"
                        + "be_throttle_enabled = " + beThrottleEnabled + "\n"
                        + "be_throttle_skip = " + beThrottleSkip + "\n"
                        + "be_throttle_distance = " + beThrottleDistance + "\n"
                        + "be_throttle_whitelist = \"" + beThrottleWhitelist + "\"\n"
                        + "goal_throttle_enabled = " + goalThrottleEnabled + "\n"
                        + "goal_throttle_skip = " + goalThrottleSkip + "\n"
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
                // Write via temp file + atomic move so a crash mid-save can never truncate the config.
                Path tmp = configPath.resolveSibling(configPath.getFileName().toString() + ".tmp");
                Files.writeString(tmp, content, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                LOGGER.error("Unable to save optimization config", e);
            }
        }
    }
}
