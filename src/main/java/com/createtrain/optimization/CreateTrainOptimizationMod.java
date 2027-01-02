package com.createtrain.optimization;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.command.OptCommands;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.entity.EntityThrottleHandler;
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
        LOGGER.info("[CreateTrainOptimization v2.5.0] Loaded config (cores={}, strutCmeFix={}, particleGuard={}, farShadowCull={}, entityThrottle={}, throttleItems={}, fluidThrottle={}, beThrottle={}, goalThrottle={}, freeze={})",
                ModConfig.detectedCores,
                ModConfig.enableStrutCmeFix,
                ModConfig.enableParticleBurstGuard,
                ModConfig.enableFarShadowCull,
                ModConfig.entityThrottleEnabled,
                ModConfig.throttleItemsEnabled,
                ModConfig.fluidThrottleEnabled,
                ModConfig.beThrottleEnabled,
                ModConfig.goalThrottleEnabled,
                ModConfig.freezeEnabled);

        modEventBus.addListener(this::onCommonSetup);
        EntityThrottleHandler.refreshFromConfig();
        EntityThrottleHandler.register();
        ChunkFreezeHandler.refreshFromConfig();
        BlockEntityThrottleHandler.refreshFromConfig();
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.createtrain.optimization.client.ClientHooks.registerClient(modEventBus, LOGGER);
        }
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("[CreateTrainOptimization v2.5.0] Common setup complete.");
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        OptCommands.register(event.getDispatcher());
    }
}
