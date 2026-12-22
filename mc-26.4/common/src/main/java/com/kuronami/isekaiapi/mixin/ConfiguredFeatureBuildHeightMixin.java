package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.IsekaiApi;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips running a {@link TreeFeature} when its final placement origin falls outside the level's
 * build height {@code [minBuildHeight, maxBuildHeight)}.
 *
 * <p>Why {@code TreeFeature#place}: in 26.3 the configured-feature layer is gone and
 * {@code PlacedFeature#place} runs at the chunk origin (normally {@code minBuildHeight}) before
 * the {@code PlacementModifier} chain computes the real candidate positions, so guarding there
 * would check the pre-modifier origin. A modifier (such as {@code surface_relative} over void or
 * a downward offset) can produce a candidate below {@code minBuildHeight}; guarding at
 * {@code TreeFeature#place} checks the final resolved position for every route — placement
 * modifiers, nested selectors, and direct calls.
 *
 * <p>Why limited to {@link TreeFeature}: vanilla contains features such as {@code FossilFeature}
 * and {@code ReplaceBlobsFeature} that intentionally accept an out-of-range origin and clamp it
 * internally. A {@code TreeFeature} can never place logs outside the build height — it produces an
 * empty log list and {@code BeehiveDecorator#place} then calls {@code get(0)} without an empty
 * check, throwing and stalling the server thread.
 */
@Mixin(TreeFeature.class)
public abstract class ConfiguredFeatureBuildHeightMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void isekai$guardBuildHeight(WorldGenLevel level,
                                         ChunkGenerator generator,
                                         RandomSource random,
                                         BlockPos pos,
                                         CallbackInfoReturnable<Boolean> cir) {
        int y = pos.getY();
        if (y < level.getMinY() || y >= level.getMaxY()) {
            IsekaiApi.LOGGER.debug("[Isekai] skipped out-of-range tree feature at Y={} (build height [{}, {}))",
                    y, level.getMinY(), level.getMaxY());
            cir.setReturnValue(false);
        }
    }
}
