package com.createtrain.optimization.mixin;

import com.createtrain.optimization.entity.EntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Opt-2: 远距实体流体状态检查降频（服务端）。
 *
 * javap 实证（neoforge-21.1.266-client.jar）：Entity.baseTick 调用本方法一次且
 * 返回值直接 pop；ItemEntity.tick 因走自己的路径，每刻共调用两次——远距物品
 * 属于重复劳动。本注入只做"到相位才执行"，不改方法内部语义：被跳过刻维持
 * 上一次流体状态（wasTouchingWater 等字段不变），玩家/骑乘/命名/黑名单实体不生效。
 */
@Mixin(Entity.class)
public abstract class EntityFluidThrottleMixin {

    @Inject(method = "updateInWaterStateAndDoFluidPushing()Z", at = @At("HEAD"), cancellable = true)
    private void createtrain$throttleFluidUpdate(CallbackInfoReturnable<Boolean> cir) {
        if (!OptimizationStats.isFluidMixinLoaded()) {
            OptimizationStats.markFluidMixinLoaded();
        }
        Entity self = (Entity) (Object) this;
        if (EntityThrottleHandler.shouldSkipFluidUpdate(self)) {
            OptimizationStats.recordFluidUpdateThrottled();
            cir.setReturnValue(self.isInWater());
        }
    }
}
