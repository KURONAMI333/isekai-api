package com.kuronami.isekaiapi.fabric.mixin;

import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client fog counterpart of NeoForge's {@code ViewportEvent} hooks: after vanilla
 * computes the fog colour ({@link #isekai$applyFogColor}) and the fog gradient
 * ({@link #isekai$applyFogDistance}), the active worldshape atmosphere override
 * for the camera's dimension/Y-band replaces whichever fields it sets. Fields
 * the descriptor leaves unset keep their vanilla values.
 */
@ApiStatus.Internal
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {

    @Shadow
    private static float fogRed;

    @Shadow
    private static float fogGreen;

    @Shadow
    private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void isekai$applyFogColor(Camera camera, float partialTick, ClientLevel level,
                                             int lightTexture, float skyDarken, CallbackInfo ci) {
        if (level == null || camera == null) return;
        var override = ClientAtmosphereResolver.activeFor(level.dimension(), camera.getPosition().y);
        if (override == null) return;
        override.fogColor().ifPresent(rgb -> {
            fogRed = ((rgb >> 16) & 0xFF) / 255.0F;
            fogGreen = ((rgb >> 8) & 0xFF) / 255.0F;
            fogBlue = (rgb & 0xFF) / 255.0F;
            // Vanilla already issued its clearColor from the old field values before
            // this TAIL handler ran, so rewriting the fields alone would leave the
            // horizon clear colour at the vanilla fog colour. Re-issue it.
            RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
        });
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void isekai$applyFogDistance(Camera camera, FogRenderer.FogMode fogMode,
                                                float viewDistance, boolean thickFog, float partialTick,
                                                CallbackInfo ci) {
        if (fogMode != FogRenderer.FogMode.FOG_TERRAIN && fogMode != FogRenderer.FogMode.FOG_SKY) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        var override = ClientAtmosphereResolver.activeFor(level.dimension(), camera.getPosition().y);
        if (override == null) return;
        override.fogNearDistance().ifPresent(RenderSystem::setShaderFogStart);
        override.fogFarDistance().ifPresent(RenderSystem::setShaderFogEnd);
    }
}
