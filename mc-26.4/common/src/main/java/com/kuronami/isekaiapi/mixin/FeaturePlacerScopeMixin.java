package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.impl.DimensionFeatureScope;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vetoes a scoped feature at the last placement step, independent of the generator.
 *
 * <p>{@code ChunkGeneratorDecorationMixin} scopes features by swapping the biome's generation
 * settings inside {@code ChunkGenerator#applyBiomeDecoration}. A generator that overrides
 * {@code applyBiomeDecoration} as a whole — a common pattern in mods with their own chunk
 * generator — never reaches that call, so the redirect never runs and the remap's originals
 * place next to the guarded copies. {@link DimensionFeatureScope#shouldDrop} holds the same
 * takeover set as values instead of keys, and this head injection rejects them here.
 *
 * <p>Why this exact method: on 26.3 {@code ChunkGenerator#applyBiomeDecoration} calls
 * {@code FeaturePlacer#placeWithBiomeCheck} directly, and {@code SequenceFeature} /
 * {@code OverlayFeature} / bonemeal placement go through {@code FeaturePlacer} too — none of
 * them call {@code PlacedFeature#place}. Both public entrances ({@code place} and
 * {@code placeWithBiomeCheck}) delegate to the private
 * {@code place(PlacedFeature, RandomSource, BlockPos, boolean)}, so one head injection there
 * covers every route into a placed feature. The position passed to it is the feature's
 * candidate origin, which is where {@code WorldGenLevel#getBiome} resolves the biome the
 * chunk generator is decorating.
 *
 * <p>Cost: the {@code hasAnyDrop()} guard returns before any biome lookup when no worldshape
 * declared a drop, so the common case is one volatile read per placed feature.
 */
@Mixin(FeaturePlacer.class)
public abstract class FeaturePlacerScopeMixin {

    @Shadow
    @Final
    private WorldGenLevel level;

    @Inject(method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;"
            + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private void isekai$veto(PlacedFeature feature, RandomSource random, BlockPos pos, boolean biomeCheck,
                             CallbackInfoReturnable<Boolean> cir) {
        if (!DimensionFeatureScope.hasAnyDrop()) return;
        ResourceKey<Level> dimension = this.level.getLevel().dimension();
        Holder<Biome> biome = this.level.getBiome(pos);
        if (DimensionFeatureScope.shouldDrop(dimension, biome, feature)) {
            cir.setReturnValue(false);
        }
    }
}
