package community.propwash.brightness;

import de.lardtom.propwash.input.client.DeviceOnboarding;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;

/** Dev only: says whether the client got onto the server and what it knows of the rule, then closes after 5 s in the world. */
public final class JoinProbe implements ClientModInitializer {
    private final boolean addon = FabricLoader.getInstance().isModLoaded("propwash-brightness");
    private String last = "";
    private int inWorld;

    @Override
    public void onInitializeClient() {
        DeviceOnboarding.INSTANCE.simulate(List.of());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.gui.screen() instanceof DisconnectedScreen screen) {
            say("DISCONNECTED " + screen.getNarrationMessage().getString());
            mc.stop();
        } else if (mc.level != null && mc.player != null) {
            say("IN WORLD add-on=" + addon + (addon ? " allowed=" + BrightnessClient.allowed() : ""));
            if (++inWorld == 20 * 5) {
                say("STILL IN WORLD after 5 s");
                mc.stop();
            }
        }
    }

    private void say(String line) {
        if (!line.equals(last)) {
            last = line;
            System.out.println("[join-probe] " + line);
        }
    }
}
