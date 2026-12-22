package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Inserts the {@code client_atmosphere.sky_color} positional layer at the biome
 * position in the vanilla layer stack, so day/night, weather and lightning shading
 * still apply on top of the replaced base colour — the 1.21.1 behaviour.
 *
 * <p>{@code Builder#addDefaultLayers} adds the static layers (dimension, then biome)
 * first and the dynamic layers (dimension-type timelines, then weather) second.
 * Appending the sky-colour layer at the tail (as a plain {@code ClientLevel} hook
 * would) makes its {@code override.orElse(base)} discard {@code base} entirely:
 * the day timeline's multiply to black at night and the rain darkening would vanish
 * and the sky would stay at noon colour all night. Inserting right after
 * {@code addStaticLayers} — i.e. after the biome layer, before timelines/weather —
 * replaces only the sampled biome sky colour and leaves every later step vanilla,
 * matching the README ("day/night, rain/thunder and lightning shading still apply").
 *
 * <p>{@code ClientLevelSkyColorMixin} keeps owning fog colour/distances at the tail:
 * on 1.21.1 the fog colour was already a final-colour replacement via viewport
 * events, so the tail position is equivalent there. Only the sky had a
 * base-colour-plus-shading split.
 *
 * <p>Only loaded on the client: the class is listed under {@code client} in
 * {@code isekai.mixins.json}. The {@code isClientSide} guard keeps the lambda inert
 * if the builder is ever assembled for a logic side.
 */
@Mixin(EnvironmentAttributeSystem.Builder.class)
public abstract class SkyColorLayerOrderMixin {

    @Inject(method = "addDefaultLayers",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;"
                            + "addStaticLayers(Lnet/minecraft/world/level/LevelAccessor;)"
                            + "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;",
                    shift = At.Shift.AFTER))
    private void isekai$addSkyColorLayer(Level level,
                                         CallbackInfoReturnable<EnvironmentAttributeSystem.Builder> cir) {
        if (!level.isClientSide()) return;
        ResourceKey<Level> dimension = level.dimension();
        ((EnvironmentAttributeSystem.Builder) (Object) this).addPositionalLayer(
                EnvironmentAttributes.SKY_COLOR, (base, pos, interp) -> {
                    var override = ClientAtmosphereResolver.activeFor(dimension, pos.y());
                    if (override == null) return base;
                    return override.skyColor().<Vector3fc>map(
                            rgb -> net.minecraft.util.ARGB.vector3fFromRGB24(rgb)).orElse(base);
                });
    }
}
