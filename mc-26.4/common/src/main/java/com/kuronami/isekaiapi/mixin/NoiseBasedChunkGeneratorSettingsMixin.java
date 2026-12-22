package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.impl.injection.NoiseSettingsReplaceable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Lets the coexistence applier swap a noise generator's settings holder for a
 * rebuilt one without losing the dimension's vanilla stability verdict.
 *
 * <p>Vanilla's {@code stable(key)} compares the holder's key, and a rebuilt
 * settings object can only be carried by a direct (keyless) holder — so a
 * plain swap would flip stock overworld / nether / end generators to
 * "experimental" the moment any surface rule or router wrap lands. This
 * mixin remembers the key the generator was constructed with (captured at
 * the tail of its constructor, before any swap can happen) and answers
 * {@code true} from {@code stable} for that original key. Every other key
 * keeps vanilla's answer, so genuinely different settings still report
 * unstable.
 */
@ApiStatus.Internal
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorSettingsMixin implements NoiseSettingsReplaceable {

    @Shadow
    @Final
    @Mutable
    private Holder<NoiseGeneratorSettings> settings;

    @Unique
    private Optional<ResourceKey<NoiseGeneratorSettings>> isekai$originalSettingsKey;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void isekai$captureOriginalKey(CallbackInfo ci) {
        this.isekai$originalSettingsKey = this.settings.unwrapKey();
    }

    @Inject(method = "stable", at = @At("HEAD"), cancellable = true)
    private void isekai$stableForOriginalKey(ResourceKey<NoiseGeneratorSettings> key,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (this.isekai$originalSettingsKey != null
                && this.isekai$originalSettingsKey.map(k -> k.equals(key)).orElse(false)) {
            cir.setReturnValue(true);
        }
    }

    @Unique
    @Override
    public void isekai$replaceSettings(Holder<NoiseGeneratorSettings> newSettings) {
        if (this.isekai$originalSettingsKey == null) {
            this.isekai$originalSettingsKey = this.settings.unwrapKey();
        }
        this.settings = newSettings;
    }
}
