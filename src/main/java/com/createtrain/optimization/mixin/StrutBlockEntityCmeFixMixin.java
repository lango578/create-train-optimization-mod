package com.createtrain.optimization.mixin;

import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.runtime.OptimizationStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Set;

/**
 * Fixes a real server-tick ConcurrentModificationException crash in Struts
 * (com.cake.struts.content.block.StrutBlockEntity.tick), where the tick loop
 * iterates directly over {@code this.connections} (a HashSet) and invokes
 * {@code this.removeConnection(otherPos)} inside the loop.
 */
@Pseudo
@Mixin(targets = "com.cake.struts.content.block.StrutBlockEntity", remap = false)
public abstract class StrutBlockEntityCmeFixMixin {

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void createtrain$markStrutFixActive(CallbackInfo ci) {
        OptimizationStats.markStrutMixinLoaded();
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"
            ),
            require = 0
    )
    private Iterator<?> createtrain$snapshotConnectionsIterator(Set<?> connections) {
        if (ModConfig.enableStrutCmeFix && connections != null) {
            OptimizationStats.recordStrutTickProtected();
            return new ArrayList<>(connections).iterator();
        }
        return connections.iterator();
    }
}
