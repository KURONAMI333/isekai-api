package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies a worldshape's {@code client_atmosphere} fog values (fog colour and fog
 * distances) to the vanilla environment-attribute stack.
 *
 * <p>On 26.x {@code ClientLevel#getSkyColor} no longer exists; sky and fog values
 * resolve through {@link EnvironmentAttributes}. The fog layers are appended at the
 * tail of {@code addEnvironmentAttributeLayers}, so the descriptor's colour/distance
 * replaces the final resolved value — the same position the fog colour occupied on
 * 1.21.1, where it was applied to the rendered fog colour after every vanilla step.
 * Fields the descriptor leaves unset keep their vanilla values.
 *
 * <p>{@code sky_color} is deliberately NOT handled here: a tail layer would discard
 * the value the layer below it produced, wiping day/night, weather and lightning
 * shading. It is inserted right after the biome layer instead — see
 * {@code SkyColorLayerMixin}.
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
            return override.fogColor().orElse(base);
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
}
