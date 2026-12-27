package com.createtrain.optimization.mixin;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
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
 * Opt-3：远距纯视觉方块实体 tick 降频。
 *
 * 注入点（Create 6.0.10 javap 实证）：
 * com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker
 *   public void tick(Level, BlockPos, BlockState, T extends BlockEntity)
 * ——它是所有 SmartBlockEntity 的服务端 tick 包装器（KineticBlockEntity/Millstone/Fan 的
 * 每刻入口都在其内部），本注入只在其 HEAD 处按"精确类名白名单+距离+相位"跳过整刻，
 * 白名单外（磨粉机/搅拌器/风机/压力机等加工件）永不生效。
 * @Pseudo+require=0：缺 Create 时静默跳过（本模组场景不应发生，但保持与上游 mixin 纪律一致）。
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
            OptimizationStats.recordBlockEntityTickSkipped();
            ci.cancel();
        }
    }
}
