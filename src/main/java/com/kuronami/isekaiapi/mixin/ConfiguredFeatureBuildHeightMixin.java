package com.kuronami.isekaiapi.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips running a configured feature when its final placement origin falls outside the level's
 * build height {@code [minBuildHeight, maxBuildHeight)}.
 *
 * <p>Why {@code ConfiguredFeature#place} rather than {@code PlacedFeature#placeWithContext}:
 * chunk decoration invokes {@code PlacedFeature} at the chunk origin (normally
 * {@code minBuildHeight}) and lets the {@code PlacementModifier} chain compute the real candidate
 * positions. A modifier (such as {@code surface_relative} over void or a downward offset) can
 * produce a candidate below {@code minBuildHeight}. Guarding at {@code ConfiguredFeature#place}
 * checks the final resolved position for every route — placement modifiers, nested selectors, and
 * direct calls — without blocking a placed feature whose initial origin is later lifted into range.
 *
 * <p>Regression target: a vanilla tree with {@code BeehiveDecorator} placed below
 * {@code minBuildHeight} produces an empty log list, and {@code BeehiveDecorator#place} indexes
 * {@code get(0)} without an empty check, throwing and stalling the server thread.
 */
@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureBuildHeightMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void isekai$guardBuildHeight(WorldGenLevel level,
                                         ChunkGenerator generator,
                                         RandomSource random,
                                         BlockPos pos,
                                         CallbackInfoReturnable<Boolean> cir) {
        int y = pos.getY();
        if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
            cir.setReturnValue(false);
        }
    }
}
