# Building SentinelAC

## Prerequisites

- **JDK 21** (Temurin/OpenJDK recommended). Check with `java -version`.
- An internet connection for the **first** build (Gradle downloads Minecraft,
  Yarn mappings, Fabric Loader/API and the Loom plugin; everything is cached
  afterwards).

No Gradle installation is needed — the wrapper (`gradlew`) downloads the
right version automatically.

## Build the jar

```bash
# Linux / macOS
./gradlew build

# Windows
gradlew.bat build
```

Output:

```
build/libs/sentinelac-1.0.0.jar          ← the distributable mod (use this)
build/libs/sentinelac-1.0.0-sources.jar  ← source archive (not a mod)
```

Because `bundle_fabric_api=true` in `gradle.properties`, Fabric API is nested
inside the jar (Fabric's standard "jar-in-jar" mechanism). The single jar is
all a server needs. If your modpack already ships Fabric API, set the
property to `false` for a much smaller jar.

## Run a development server/client

```bash
./gradlew runServer   # dev server with the mod loaded (accept eula.txt in run/)
./gradlew runClient   # dev client for singleplayer testing
```

## Updating Minecraft/Fabric versions

All versions live in `gradle.properties`:

```properties
minecraft_version=1.21.6
yarn_mappings=1.21.6+build.1
loader_version=0.16.14
fabric_version=0.128.0+1.21.6
```

Look up the current matching set at <https://fabricmc.net/develop/> and
update the four values together. `yarn_mappings` build numbers increase over
time (e.g. `+build.2`); any build for the same Minecraft version works.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `Unsupported class file major version` | You are not on JDK 21. |
| `Could not resolve net.fabricmc:yarn:...` / `fabric-api` | The version string doesn't exist — copy the exact versions from <https://fabricmc.net/develop/> into `gradle.properties`. |
| `Could not resolve plugin fabric-loom` | Network/proxy blocking `maven.fabricmc.net`; allow it or configure Gradle proxy settings. |
| A handful of `cannot find symbol` errors after bumping the Minecraft version | Yarn occasionally renames methods between releases. The version-sensitive calls are deliberately concentrated in `util/PlayerUtil.java` and `util/TextUtil.java` — fix the name there once and everything compiles. Check the rename on <https://linkie.shedaniel.dev/> (Yarn mappings browser). |
| Mixin warnings like `Skipping injection ... onPlayerMove` in the log | Harmless by design: packet hooks use `require = 0`, so on a renamed target the affected check goes dormant instead of crashing. Update the method name in `mixin/ServerPlayNetworkHandlerMixin.java` to restore it. |

## Reproducibility notes

- The Gradle wrapper pins Gradle 8.14; Loom `1.10-SNAPSHOT` matches the
  1.21.x toolchain.
- `./gradlew build --refresh-dependencies` forces a clean re-resolve if a
  cached artifact is corrupted.
