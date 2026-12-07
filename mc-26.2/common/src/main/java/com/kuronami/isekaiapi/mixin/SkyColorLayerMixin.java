package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inserts the {@code client_atmosphere.sky_color} override into the vanilla
 * environment-attribute stack at the one position that keeps it a <em>base</em>
 * colour: after the biome layer and before the dimension timelines and weather
 * layers that {@code EnvironmentAttributeSystem#addDefaultLayers} adds next.
 *
 * <p>Vanilla resolves {@code SKY_COLOR} as dimension constant → biome positional →
 * timeline modifiers (the day timeline multiplies the colour towards black at
 * night) → weather blend-to-gray → the lightning flash layer
 * {@code ClientLevel} appends itself. Substituting the sampled biome colour and
 * then letting day/night, rain/thunder and lightning still apply is what 1.21.1
 * did (it replaced only the gaussian-sampled base colour in
 * {@code ClientLevel#getSkyColor}). Appending the override at the tail instead
 * would return the descriptor's colour unconditionally and freeze the sky at
 * noon colours through the night.
 *
 * <p>Only loaded on the client: the class is listed under {@code client} in
 * {@code isekai.mixins.json}. The {@code isClientSide} guard keeps the integrated
 * server's {@code ServerLevel} (same JVM) from picking the layer up.
 */
@Mixin(EnvironmentAttributeSystem.class)
public abstract class SkyColorLayerMixin {

    @Inject(method = "addDefaultLayers",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;addBiomeLayer"
                            + "(Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;"
                            + "Lnet/minecraft/core/HolderLookup;"
                            + "Lnet/minecraft/world/level/biome/BiomeManager;)V",
                    shift = At.Shift.AFTER))
    private static void isekai$addSkyColorLayer(EnvironmentAttributeSystem.Builder builder,
                                                Level level,
                                                CallbackInfo ci) {
        if (!level.isClientSide()) return;
        builder.addPositionalLayer(EnvironmentAttributes.SKY_COLOR, (base, pos, interp) -> {
            var override = ClientAtmosphereResolver.activeFor(level.dimension(), pos.y());
            if (override == null) return base;
            return override.skyColor().orElse(base);
        });
    }
}
