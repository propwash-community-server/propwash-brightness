package community.propwash.brightness.mixin;

import community.propwash.brightness.BrightnessClient;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Priority above the default 1000: Propwash resets the same values at the same place, ours must come after. */
@Mixin(value = LightmapRenderStateExtractor.class, priority = 2000)
public abstract class LightmapRenderStateExtractorMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private void propwash_brightness$brighten(LightmapRenderState renderState, float partialTicks, CallbackInfo ci) {
        if (renderState.needsUpdate) {
            BrightnessClient.brighten(renderState);
        }
    }
}
