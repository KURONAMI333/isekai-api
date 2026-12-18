package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Applies a worldshape's {@code client_atmosphere.sky_color} to the vanilla sky-colour path.
 *
 * <p>Vanilla derives the sky colour by gaussian-sampling the sky colour of the biomes around
 * the camera, then applies the day/night factor, rain and thunder desaturation and the
 * lightning flash. A biome's sky colour is shared by every dimension that uses that biome, so a
 * dimension-wide override cannot be expressed through {@code AtmosphereOverride}. This
 * replaces only the sampled base colour; every later step stays vanilla's.
 *
 * <p>The sampled result is modified at the local-variable store rather than by redirecting
 * {@code CubicSampler.gaussianSampleVec3}, so sky-colour mods that redirect that call
 * (Sodium, Embeddium) can be installed alongside this one.
 *
 * <p>Only loaded on the client: the class is listed under {@code client} in
 * {@code isekai.mixins.json}.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelSkyColorMixin {

    @ModifyVariable(method = "getSkyColor", at = @At("STORE"), ordinal = 2)
    private Vec3 isekai$overrideSkySample(Vec3 sampled, Vec3 pos, float partialTick) {
        ClientLevel level = (ClientLevel) (Object) this;
        Integer rgb = ClientAtmosphereResolver.activeSkyColor(level.dimension(), pos.y());
        return rgb != null ? Vec3.fromRGB24(rgb) : sampled;
    }
}
