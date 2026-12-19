# Propwash: Brightness

An add-on for [Propwash FPV](https://github.com/LardTom/propwash-fpv) that brightens dark places in the drone's camera view. Nothing changes on foot.

| Off | On, strength 100% |
|---|---|
| ![Dark ruins seen from a drone, barely visible](docs/before.webp) | ![The same view with the add-on on: walls and plants clearly visible](docs/after.webp) |

Needs Minecraft 26.3, Fabric with Fabric API, Java 25 and Propwash 0.6.x (tested with 0.6.0).

## For players

Put the jar in your `mods` folder. It works on any server, whether or not the server has it.

- `=` turns it on and off in flight (change the key in Minecraft's controls).
- The **Brightness** tab in Propwash's configurator sets the strength.
- "Brightness" can be put on a transmitter switch.

![The Brightness tab: an on/off button and a strength slider](docs/settings.webp)

Shader packs that do their own lighting may not show the effect.

## For servers

Optional: players without the add-on can still join. On the server it adds a game rule, on by default:

```
/gamerule propwash-brightness:allow_brightness false
```

This turns the add-on off for everyone there. It only reaches this add-on: it doesn't stop other brightness or gamma mods.

## Building

```
./gradlew build
```

The jar ends up in `build/libs`. The first build downloads Propwash; `-PpropwashJar=<path>` uses another version.

Tests, each opening a real game:

- `./gradlew runBrightnessSelftest` puts on FPV goggles at night and measures the picture. Results in `run/selftest/brightness-selftest.txt`.
- `./gradlew runJoinServer` and `runJoinClient` check joining a local server on port 25599. `-Pbare` leaves the add-on out. The server needs `run/server/eula.txt` and a `server.properties` with that port, offline mode and no whitelist.
