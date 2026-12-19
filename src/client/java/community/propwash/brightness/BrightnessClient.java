package community.propwash.brightness;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.propwash.api.PropwashApi;
import de.lardtom.propwash.api.client.PropwashClientApi;
import de.lardtom.propwash.api.input.SwitchSpec;
import de.lardtom.propwash.drone.client.FpvView;
import de.lardtom.propwash.drone.client.PilotSession;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public final class BrightnessClient implements ClientModInitializer {
    private static final Identifier SWITCH = Brightness.id("toggle");
    public static final KeyMapping KEY = new KeyMapping("propwash-brightness.key.toggle", InputConstants.KEY_EQUALS,
            KeyMapping.Category.register(Brightness.id("brightness")));

    private static boolean switchWasOn;

    @Override
    public void onInitializeClient() {
        BrightnessConfig.load();
        KeyMappingHelper.registerKeyMapping(KEY);
        // For a transmitter switch only. The key is ours: Propwash forgets a key's toggle on every server change.
        PropwashApi.switches().register(SwitchSpec.builder(SWITCH).descriptionKey("propwash-brightness.switch.toggle.description").build());
        PropwashClientApi.registerConfigTab(BrightnessTab::new);
        ClientTickEvents.END_CLIENT_TICK.register(BrightnessClient::tick);
    }

    /** Looking through a drone's camera: flying in FPV or watching someone's feed, not line of sight or freecam. */
    public static boolean inDroneView() {
        return PilotSession.INSTANCE.isFpv() || FpvView.spectating();
    }

    public static boolean allowed() {
        return Brightness.allowed.get(Minecraft.getInstance().level);
    }

    private static void tick(Minecraft mc) {
        boolean inView = mc.level != null && inDroneView();
        while (KEY.consumeClick()) {
            if (inView) {
                set(mc, !BrightnessConfig.enabled);
            }
        }
        if (PropwashClientApi.input().flying()) {
            // Only a flip counts, so the key still works while the switch stays where it is.
            boolean on = PropwashClientApi.input().switchActive(SWITCH);
            if (on != switchWasOn) {
                switchWasOn = on;
                set(mc, on);
            }
        } else {
            switchWasOn = false;
        }
    }

    private static void set(Minecraft mc, boolean on) {
        if (!allowed()) {
            mc.gui.hud.setOverlayMessage(Component.translatable("propwash-brightness.blocked"), false);
            return;
        }
        if (on != BrightnessConfig.enabled) {
            BrightnessConfig.enabled = on;
            BrightnessConfig.save();
        }
        mc.gui.hud.setOverlayMessage(on ? Component.translatable("propwash-brightness.on", BrightnessConfig.strength)
                : Component.translatable("propwash-brightness.off"), false);
    }

    /** After Propwash set the light for the drone's view (the pilot's own effects don't count there). */
    public static void brighten(LightmapRenderState state) {
        if (!BrightnessConfig.enabled || !inDroneView() || !allowed()) {
            return;
        }
        float strength = BrightnessConfig.strength / 100.0F;
        // A warden near the drone lowers brightness below the option: keep its darkness.
        float gamma = Minecraft.getInstance().options.gamma().get().floatValue();
        if (gamma > 0.0F) {
            strength *= Mth.clamp(state.brightness / gamma, 0.0F, 1.0F);
        } else if (state.darknessEffectScale > 0.0F) {
            return;
        }
        // Gamma alone leaves unlit places black; night vision's light lifts those.
        state.brightness = Mth.lerp(strength, state.brightness, 1.0F);
        state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, strength);
    }
}
