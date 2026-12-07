package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.IsekaiApi;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips running a {@link TreeFeature} when its final placement origin falls outside the level's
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
 * <p>Why limited to {@link TreeFeature}: vanilla contains features such as {@code FossilFeature}
 * and {@code ReplaceBlobsFeature} that intentionally accept an out-of-range origin and clamp it
 * internally. A {@code TreeFeature} can never place logs outside the build height — it produces an
 * empty log list and {@code BeehiveDecorator#place} then calls {@code get(0)} without an empty
 * check, throwing and stalling the server thread.
 */
@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureBuildHeightMixin {

    @Shadow
    @Final
    private Feature<?> feature;

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void isekai$guardBuildHeight(WorldGenLevel level,
                                         ChunkGenerator generator,
                                         RandomSource random,
                                         BlockPos pos,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (!(this.feature instanceof TreeFeature)) return;
        int y = pos.getY();
        if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
            IsekaiApi.LOGGER.debug("[Isekai] skipped out-of-range tree feature at Y={} (build height [{}, {}))",
                    y, level.getMinBuildHeight(), level.getMaxBuildHeight());
            cir.setReturnValue(false);
        }
    }
}
