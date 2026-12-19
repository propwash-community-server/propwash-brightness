package community.propwash.brightness;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import de.lardtom.propwash.build.DroneBuild;
import de.lardtom.propwash.content.ContentIds;
import de.lardtom.propwash.core.CoreComponents;
import de.lardtom.propwash.drone.DroneInteractions;
import de.lardtom.propwash.drone.DroneModule;
import de.lardtom.propwash.drone.QuadcopterEntity;
import de.lardtom.propwash.drone.client.PilotSession;
import de.lardtom.propwash.input.client.DeviceOnboarding;
import de.lardtom.propwash.ui.client.ConfiguratorScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dev only (runBrightnessSelftest): puts on goggles at night and measures how bright the picture is, outside
 * and in a sealed dark room, with the usual brightness tricks and with this add-on. Results in
 * brightness-selftest.txt, pictures in screenshots/brightness.
 */
public final class BrightnessSelftest implements ClientModInitializer {
    private static final String WORLD = "brightness-selftest";

    private interface Action {
        void run(Minecraft mc) throws Exception;
    }

    private interface Until {
        boolean done(Minecraft mc) throws Exception;
    }

    private record Step(String name, Action start, int settle, Until until) {
    }

    private final List<Step> steps = new ArrayList<>();
    private final List<String> results = new ArrayList<>();
    private final Map<String, Double> light = new LinkedHashMap<>();
    private CompletableFuture<?> server = CompletableFuture.completedFuture(null);
    private QuadcopterEntity drone;
    private int at;
    private int inStep;
    private boolean ended;

    @Override
    public void onInitializeClient() {
        // A plugged-in transmitter would open its setup dialog (which pauses the world) and fly the drone.
        DeviceOnboarding.INSTANCE.simulate(List.of());
        step("title screen", mc -> { }, 0, mc -> mc.gui.screen() instanceof TitleScreen);
        step("create world", BrightnessSelftest::createWorld, 0, mc -> mc.level != null && mc.player != null && mc.gui.screen() == null);
        step("night", mc -> commands("time set 18000", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false"), 20, null);
        scene("outside");
        step("dark room", mc -> commands("fill 96 -60 -8 112 -50 8 stone hollow", "tp @p 104 -59 0"), 40, null);
        scene("room");
        checks();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    /** Places a drone, flies it in FPV (disarmed on the ground) and takes every picture. */
    private void scene(String s) {
        step(s + ": place drone", mc -> onServer(mc, this::placeAndBind), 10, null);
        step(s + ": goggles view (no FPV)", mc -> gamma(mc, 0.5), 0, null);
        picture(s + "/on foot/vanilla 50%");
        step("gamma 1500% on foot", mc -> gamma(mc, 15.0), 0, null);
        picture(s + "/on foot/gamma 1500%");
        step("enabled on foot", mc -> { gamma(mc, 0.5); ours(true, 100); }, 0, null);
        picture(s + "/on foot/add-on 100%");
        step(s + ": FPV", mc -> {
            ours(false, 50);
            onServer(mc, this::startFpv);
        }, 60, mc -> PilotSession.INSTANCE.isFpv());
        picture(s + "/fpv/vanilla 50%");
        step("slider 100%", mc -> gamma(mc, 1.0), 0, null);
        picture(s + "/fpv/vanilla 100%");
        step("gamma 1500%", mc -> gamma(mc, 15.0), 0, null);
        picture(s + "/fpv/gamma 1500%");
        step("night vision", mc -> {
            gamma(mc, 0.5);
            commands("effect give @p night_vision infinite 0 true");
        }, 20, null);
        picture(s + "/fpv/night vision");
        step("add-on 50%", mc -> {
            commands("effect clear @p");
            ours(true, 50);
        }, 20, null);
        picture(s + "/fpv/add-on 50%");
        step("add-on 100%", mc -> ours(true, 100), 0, null);
        picture(s + "/fpv/add-on 100%");
        step("rule off", mc -> commands("gamerule propwash-brightness:allow_brightness false"), 20, null);
        picture(s + "/fpv/add-on 100%, rule off");
        if (s.equals("room")) {
            return;
        }
        step("rule on, stop flying", mc -> {
            commands("gamerule propwash-brightness:allow_brightness true");
            ours(false, 50);
            PilotSession.INSTANCE.requestStop();
        }, 40, mc -> !PilotSession.INSTANCE.isFpv());
    }

    private void checks() {
        step("key while rule is off", mc -> press(), 3, null);
        step("", mc -> {
            check(BrightnessConfig.enabled, "with the rule off the key changes nothing");
            commands("gamerule propwash-brightness:allow_brightness true");
        }, 20, null);
        step("key", mc -> press(), 3, null);
        step("", mc -> {
            check(!BrightnessConfig.enabled, "key turns it off in FPV");
            press();
        }, 3, null);
        step("", mc -> {
            check(BrightnessConfig.enabled, "key turns it on again");
            check(Files.readString(mc.gameDirectory.toPath().resolve("config/propwash-brightness.properties")).contains("enabled=true"),
                    "setting saved in config/propwash-brightness.properties");
            PilotSession.INSTANCE.requestStop();
        }, 40, mc -> !PilotSession.INSTANCE.isFpv());
        step("key on foot", mc -> press(), 3, null);
        step("settings tab", mc -> ConfiguratorScreen.open(null, BrightnessTab.ID), 20, null);
        picture("tab");
        step("", mc -> {
            check(mc.gui.screen() instanceof ConfiguratorScreen c && BrightnessTab.ID.equals(c.activeTab().id()) && c.tabErrors().isEmpty(),
                    "settings tab opens without errors");
            // This screen pauses singleplayer, so the rule only reaches the client with it closed.
            mc.gui.setScreen(null);
            commands("gamerule propwash-brightness:allow_brightness false");
        }, 20, null);
        step("settings tab, rule off", mc -> ConfiguratorScreen.open(null, BrightnessTab.ID), 20, null);
        picture("tab, rule off");
        step("compare", mc -> {
            check(BrightnessConfig.enabled, "key does nothing on foot");
            light.forEach((name, value) -> result(String.format(Locale.ROOT, "LIGHT %6.2f  %s", value, name)));
            for (String s : List.of("outside", "room")) {
                double base = light.get(s + "/fpv/vanilla 50%");
                check(light.get(s + "/fpv/add-on 50%") > base + 5, s + ": 50% is brighter than vanilla");
                check(light.get(s + "/fpv/add-on 100%") > light.get(s + "/fpv/add-on 50%") + 5, s + ": 100% is brighter than 50%");
                check(Math.abs(light.get(s + "/fpv/add-on 100%, rule off") - base) < 1.5, s + ": rule off looks like vanilla");
                check(Math.abs(light.get(s + "/on foot/add-on 100%") - light.get(s + "/on foot/vanilla 50%")) < 1.5, s + ": no effect on foot");
            }
        }, 0, null);
    }

    private void step(String name, Action start, int settle, Until until) {
        steps.add(new Step(name, start, settle, until));
    }

    private void picture(String name) {
        step(name, mc -> {
            light.remove(name);
            // The lightmap is redone once a tick; let a few frames pass.
        }, 6, null);
        step(name, mc -> Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                light.put(name, ground(image));
                Path file = mc.gameDirectory.toPath().resolve("screenshots/brightness/" + name.replaceAll("[^a-z0-9]+", "_") + ".png");
                Files.createDirectories(file.getParent());
                image.writeToFile(file);
            } catch (IOException e) {
                result("FAIL screenshot " + name + ": " + e);
            }
        }), 0, mc -> light.containsKey(name));
    }

    /** Average brightness (0-255) of the ground at the bottom of the picture, left of the hotbar and right of the voltage. */
    private static double ground(NativeImage image) {
        long sum = 0;
        int n = 0;
        for (int y = image.getHeight() * 91 / 100; y < image.getHeight() * 99 / 100; y += 2) {
            for (int x = image.getWidth() * 15 / 100; x < image.getWidth() * 27 / 100; x += 2) {
                int c = image.getPixel(x, y);
                sum += (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
                n += 3;
            }
        }
        return (double) sum / n;
    }

    private void tick(Minecraft mc) {
        if (ended) {
            return;
        }
        try {
            if (at >= steps.size()) {
                finish(mc);
                return;
            }
            Step step = steps.get(at);
            if (inStep == 0) {
                step.start.run(mc);
            }
            inStep++;
            if (server.isCompletedExceptionally()) {
                throw new IllegalStateException("server: " + server.exceptionNow());
            }
            if (inStep > step.settle && server.isDone() && (step.until == null || step.until.done(mc))) {
                at++;
                inStep = 0;
            } else if (inStep > 20 * (mc.level == null ? 60 : 15)) {
                throw new IllegalStateException("timeout; screen=" + mc.gui.screen() + " paused=" + mc.isPaused()
                        + " server=" + server.isDone() + " session drone=" + PilotSession.INSTANCE.drone()
                        + " fpv=" + PilotSession.INSTANCE.isFpv() + " pilotMode=" + (drone == null ? null : drone.pilotMode()));
            }
        } catch (Exception e) {
            result("FAIL step '" + steps.get(at).name + "': " + e);
            finish(mc);
        }
    }

    private void onServer(Minecraft mc, java.util.function.Consumer<MinecraftServer> work) {
        MinecraftServer s = mc.getSingleplayerServer();
        server = CompletableFuture.runAsync(() -> work.accept(s), s);
    }

    private void commands(String... commands) {
        onServer(Minecraft.getInstance(), s -> {
            for (String c : commands) {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c);
            }
        });
    }

    private void placeAndBind(MinecraftServer s) {
        ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.setYRot(-90.0F);
        player.setXRot(10.0F);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), -90.0F, 10.0F);
        BlockPos ground = player.blockPosition().below().east(2);
        ItemStack stack = new ItemStack(DroneModule.DRONE_ITEM.get());
        stack.set(CoreComponents.DRONE_BUILD.get(), DroneBuild.FREESTYLE);
        stack.set(CoreComponents.BATTERY_CHARGE.get(), 1.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(ground.above()), Direction.UP, ground, false)));
        List<QuadcopterEntity> drones = player.level().getEntitiesOfClass(QuadcopterEntity.class, new AABB(ground).inflate(2.0));
        if (drones.isEmpty()) {
            throw new IllegalStateException("no drone placed at " + ground);
        }
        drone = drones.getFirst();
        ItemStack remote = new ItemStack(DroneModule.REMOTE.get());
        remote.set(CoreComponents.BOUND_DRONE.get(), DroneInteractions.binding(drone));
        player.setItemInHand(InteractionHand.MAIN_HAND, remote);
    }

    private void startFpv(MinecraftServer s) {
        ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ContentIds.item(ContentIds.GOGGLES_CREATIVE).orElseThrow()));
        player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND);
        if (!drone.isFlownBy(player.getUUID())) {
            throw new IllegalStateException("not flying the drone");
        }
    }

    /** Past 100% like gamma mods do: straight into the field, the option itself refuses it. */
    private static void gamma(Minecraft mc, double value) throws ReflectiveOperationException {
        Field field = OptionInstance.class.getDeclaredField("value");
        field.setAccessible(true);
        field.set(mc.options.gamma(), value);
    }

    private static void ours(boolean enabled, int strength) {
        BrightnessConfig.enabled = enabled;
        BrightnessConfig.strength = strength;
    }

    private static void press() {
        KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_EQUALS));
    }

    private void check(boolean ok, String what) {
        result((ok ? "PASS " : "FAIL ") + what);
    }

    private void result(String line) {
        results.add(line);
        System.out.println("[brightness-selftest] " + line);
    }

    private void finish(Minecraft mc) {
        ended = true;
        try {
            Files.write(mc.gameDirectory.toPath().resolve("brightness-selftest.txt"), results);
        } catch (IOException e) {
            System.out.println("[brightness-selftest] couldn't write results: " + e);
        }
        mc.stop();
    }

    private static void createWorld(Minecraft mc) throws IOException {
        Path saves = mc.getLevelSource().getBaseDir();
        if (Files.isDirectory(saves)) {
            try (Stream<Path> worlds = Files.list(saves)) {
                for (Path world : worlds.filter(p -> p.getFileName().toString().startsWith(WORLD)).toList()) {
                    try (Stream<Path> files = Files.walk(world)) {
                        for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
        }
        CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
        if (!(mc.gui.screen() instanceof CreateWorldScreen screen)) {
            throw new IllegalStateException("no CreateWorldScreen");
        }
        WorldCreationUiState ui = screen.getUiState();
        ui.setName(WORLD);
        Holder<WorldPreset> flat = ui.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT);
        ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(flat));
        ui.setSeed("1");
        ui.setGenerateStructures(false);
        ui.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button button && Component.translatable("selectWorld.create").getString().equals(button.getMessage().getString())) {
                button.onPress(new MouseButtonInfo(1, 0));
                return;
            }
        }
        throw new IllegalStateException("no create button");
    }
}
