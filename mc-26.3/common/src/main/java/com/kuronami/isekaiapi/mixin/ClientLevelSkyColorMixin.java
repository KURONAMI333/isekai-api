package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies a worldshape's {@code client_atmosphere} (sky colour, fog colour and fog
 * distances) to the vanilla environment-attribute stack.
 *
 * <p>On 26.x {@code ClientLevel#getSkyColor} no longer exists; sky and fog values resolve
 * through {@link EnvironmentAttributes}. This mixin appends positional layers at the tail of
 * {@code addEnvironmentAttributeLayers}, so each band still resolves at the camera Y while
 * vanilla keeps every later step (day/night, weather, lightning flash, biome sampling).
 * Fields the descriptor leaves unset keep their vanilla values.
 *
 * <p>Only loaded on the client: the class is listed under {@code client} in
 * {@code isekai.mixins.json}.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelSkyColorMixin {

    @Inject(method = "addEnvironmentAttributeLayers",
            at = @At("TAIL"))
    private void isekai$addAtmosphereLayers(EnvironmentAttributeSystem.Builder builder,
                                            CallbackInfoReturnable<EnvironmentAttributeSystem.Builder> cir) {
        ClientLevel level = (ClientLevel) (Object) this;
        builder.addPositionalLayer(EnvironmentAttributes.SKY_COLOR, (base, pos, interp) -> {
            var override = ClientAtmosphereResolver.activeFor(level.dimension(), pos.y());
            if (override == null) return base;
            return override.skyColor().<Vector3fc>map(ClientLevelSkyColorMixin::colorOf).orElse(base);
        });
        builder.addPositionalLayer(EnvironmentAttributes.FOG_COLOR, (base, pos, interp) -> {
            var override = ClientAtmosphereResolver.activeFor(level.dimension(), pos.y());
            if (override == null) return base;
            return override.fogColor().<Vector3fc>map(ClientLevelSkyColorMixin::colorOf).orElse(base);
        });
        builder.addPositionalLayer(EnvironmentAttributes.FOG_START_DISTANCE, (base, pos, interp) -> {
            var override = ClientAtmosphereResolver.activeFor(level.dimension(), pos.y());
            if (override == null) return base;
            return override.fogNearDistance().orElse(base);
        });
        builder.addPositionalLayer(EnvironmentAttributes.FOG_END_DISTANCE, (base, pos, interp) -> {
            var override = ClientAtmosphereResolver.activeFor(level.dimension(), pos.y());
            if (override == null) return base;
            return override.fogFarDistance().orElse(base);
        });
    }

    private static Vector3fc colorOf(int rgb) {
        return net.minecraft.util.ARGB.vector3fFromRGB24(rgb);
    }
}
