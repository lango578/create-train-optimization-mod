package com.createtrain.optimization;

import com.createtrain.optimization.client.KeyInputHandler;
import com.createtrain.optimization.command.OptCommands;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.hud.PerformanceHudOverlay;
import com.createtrain.optimization.monitor.AsyncHardwareMonitor;
import com.createtrain.optimization.monitor.FrameTelemetryTracker;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CreateTrainOptimizationMod.MOD_ID)
public class CreateTrainOptimizationMod {
    public static final String MOD_ID = "createtrain_optimization";
    public static final Logger LOGGER = LoggerFactory.getLogger("CreateTrainOptimization");

    public CreateTrainOptimizationMod(IEventBus modEventBus) {
        ModConfig.loadConfig(FMLPaths.CONFIGDIR.get().resolve("createtrain_optimization.toml"));
        LOGGER.info("[CreateTrainOptimization v2.4.2] Loaded config (cores={}, strutCmeFix={}, particleGuard={}, farShadowCull={}, entityThrottle={}, throttleItems={}, fluidThrottle={}, beThrottle={}, goalThrottle={})",
                ModConfig.detectedCores,
                ModConfig.enableStrutCmeFix,
                ModConfig.enableParticleBurstGuard,
                ModConfig.enableFarShadowCull,
                ModConfig.entityThrottleEnabled,
                ModConfig.throttleItemsEnabled,
                ModConfig.fluidThrottleEnabled,
                ModConfig.beThrottleEnabled,
                ModConfig.goalThrottleEnabled);

        modEventBus.addListener(this::onCommonSetup);
        com.createtrain.optimization.entity.EntityThrottleHandler.refreshFromConfig();
        com.createtrain.optimization.entity.EntityThrottleHandler.register();
        com.createtrain.optimization.blockentity.BlockEntityThrottleHandler.refreshFromConfig();
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            FrameTelemetryTracker.init();
            AsyncHardwareMonitor.start();
            NeoForge.EVENT_BUS.addListener(FrameTelemetryTracker::onRenderFramePre);
            NeoForge.EVENT_BUS.addListener(PerformanceHudOverlay::onRenderGuiPost);
            NeoForge.EVENT_BUS.addListener(KeyInputHandler::onClientTick);
            modEventBus.addListener(KeyInputHandler::onRegisterKeyMappings);
            LOGGER.info("[CreateTrainOptimization v2.4.2] Registered client telemetry, async HW monitor, HUD & keybind (O).");
        }
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("[CreateTrainOptimization v2.4.2] Common setup complete.");
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        OptCommands.register(event.getDispatcher());
    }
}
