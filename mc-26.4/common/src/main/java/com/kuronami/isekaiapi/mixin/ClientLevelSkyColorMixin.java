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
 * Applies a worldshape's {@code client_atmosphere} fog colour and fog distances to
 * the vanilla environment-attribute stack.
 *
 * <p>On 26.x {@code ClientLevel#getSkyColor} no longer exists; sky and fog values resolve
 * through {@link EnvironmentAttributes}. This mixin appends the fog layers at the tail of
 * {@code addEnvironmentAttributeLayers}, so each band still resolves at the camera Y.
 * Fields the descriptor leaves unset keep their vanilla values.
 *
 * <p>Sky colour is deliberately <em>not</em> handled here: a tail layer would replace the
 * final colour and erase the day/night, weather and lightning steps that run after the
 * biome layer. {@code SkyColorLayerOrderMixin} inserts the sky layer right after the
 * static (biome) layers instead, so those later steps still shade the replaced base
 * colour. Fog colour stays at the tail because on 1.21.1 it was already a final-colour
 * replacement (viewport events), so the tail position is the equivalent behaviour.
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
