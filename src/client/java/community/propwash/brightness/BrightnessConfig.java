package community.propwash.brightness;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BrightnessConfig {
    public static final int MIN_STRENGTH = 5;
    public static final int DEFAULT_STRENGTH = 50;

    private static final Logger LOG = LoggerFactory.getLogger(Brightness.MOD_ID);
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("propwash-brightness.properties");

    public static boolean enabled;
    public static int strength = DEFAULT_STRENGTH;

    private BrightnessConfig() {
    }

    public static void load() {
        if (!Files.exists(FILE)) {
            return;
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(FILE)) {
            p.load(in);
            enabled = Boolean.parseBoolean(p.getProperty("enabled"));
            strength = Math.clamp(Integer.parseInt(p.getProperty("strength", "" + DEFAULT_STRENGTH).trim()), MIN_STRENGTH, 100);
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("Couldn't read {}, using the defaults for what's missing", FILE, e);
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("strength", Integer.toString(strength));
        try (Writer out = Files.newBufferedWriter(FILE)) {
            p.store(out, null);
        } catch (IOException e) {
            LOG.warn("Couldn't write {}", FILE, e);
        }
    }
}
