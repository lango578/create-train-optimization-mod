package com.createtrain.optimization.mixin;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opt-3（远距纯视觉方块实体 tick 降频）+ Opt-4（冻结区内 Create Smart BE 整刻跳过）。
 * 计数归属由 BlockEntityThrottleHandler 分流，本 mixin 只负责取消 tick。
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker", remap = false)
public abstract class SmartBlockEntityTickerThrottleMixin {

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void createtrain$markBeThrottleActive(CallbackInfo ci) {
        BlockEntityThrottleHandler.markMixinLoaded();
    }

    @Inject(method = "tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void createtrain$gateBeTick(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity, CallbackInfo ci) {
        if (BlockEntityThrottleHandler.shouldSkip(level, pos, blockEntity)) {
            ci.cancel();
        }
    }
}
