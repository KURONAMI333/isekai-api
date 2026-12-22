package com.kuronami.isekaiapi.mixin;

import net.minecraft.world.level.levelgen.feature.treedecorators.BeehiveDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code BeehiveDecorator#place} picks a log from the accumulator with
 * {@code get(0)} and no empty check, so a tree whose trunk placer produced no
 * logs at all (an in-build-height origin over void or otherwise unplantable
 * ground — the route {@code ConfiguredFeatureBuildHeightMixin} cannot see)
 * throws {@code IndexOutOfBoundsException} and wedges chunk generation. With
 * no logs there is nowhere to hang a hive, so the decorator simply does
 * nothing.
 */
@Mixin(BeehiveDecorator.class)
public abstract class BeehiveDecoratorEmptyLogsMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void isekai$skipWhenNoLogs(TreeDecorator.Context context, CallbackInfo ci) {
        if (context.logs().isEmpty()) {
            ci.cancel();
        }
    }
}
