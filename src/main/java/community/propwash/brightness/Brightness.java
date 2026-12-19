package community.propwash.brightness;

import de.lardtom.propwash.api.PropwashApi;
import de.lardtom.propwash.api.worldrule.WorldRule;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public final class Brightness implements ModInitializer {
    public static final String MOD_ID = "propwash-brightness";

    /** Propwash makes this a gamerule and tells every client its value; a server without this mod counts as allowing it. */
    public static WorldRule<Boolean> allowed;

    @Override
    public void onInitialize() {
        allowed = PropwashApi.worldRules().registerBoolean(id("allow_brightness"), true);
        // Changing it doesn't split a course's lap records.
        PropwashApi.worldRules().raceNeutral(allowed);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
