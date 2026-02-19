# Jmaks Hunllef Utils

A RuneLite plugin with attack counter, tornado timer, and prayer switch helpers for Hunllef (Gauntlet/Corrupted Gauntlet).

## Building

### Prerequisites
- **JDK 11 or higher** (JDK 17 recommended)
- **Gradle** (to generate the wrapper, or use an IDE with Gradle support)

### Build the plugin JAR

1. **Generate the Gradle wrapper** (one-time setup, if `gradlew` doesn't work):
   - Install Gradle from https://gradle.org/install/ or use your package manager
   - Run: `gradle wrapper`

2. **Build the plugin**:
   ```
   gradlew build
   ```

3. The plugin JAR will be at: `build/libs/attack-counter-1.0-SNAPSHOT.jar`

   **Alternative**: If you have IntelliJ IDEA, you can open the project and use its Gradle integration to build.

## Installation

**Important:** RuneLite only loads plugins from its Plugin Hub. Custom plugins cannot be loaded from the plugins folder. You must run the custom client JAR instead.

1. Build the runnable client with your plugin:
   ```
   gradlew shadowJar
   ```

2. Launch it (this starts RuneLite with Jmaks Hunllef Utils built-in):
   ```
   java -ea -jar build/libs/attack-counter-1.0-SNAPSHOT-all.jar
   ```
   Or use the launcher script: `./run.sh` (Git Bash) or `run.bat` (Windows)

3. Enable "Jmaks Hunllef Utils" in the plugin list (wrench icon).

### Jagex Account Login

If you use a Jagex account, you need to auth through the Jagex Launcher first:

1. Ensure your **RuneLite launcher** is version 2.6.3 or newer.
2. Run **RuneLite (configure)** from the Windows Start menu.
3. In **Client arguments**, add: `--insecure-write-credentials`
4. Click **Save**.
5. Launch RuneLite through the **Jagex Launcher** (log in as normal). This writes credentials to `%USERPROFILE%\.runelite\credentials.properties`.
6. Now run your custom client—it will use those saved credentials.

Do not share `credentials.properties`. Optionally delete it when done to revert to normal login.

## Development / Testing

Run the plugin with the RuneLite client in developer mode:
```
gradlew run
```

This launches RuneLite with your plugin loaded.

## Features

- **Attack counter**: Displays "Attacks: X (switch in Y)" in the top-left corner. Tracks Hunllef attacks with weapon-swap self-correction.
- **Prayer switch warning**: Flash at attack 5, solid overlay at 6 until you swap to the correct weapon.
- **Tornado timer**: Separate overlay with countdown until tornadoes despawn (20 ticks). Repositionable.
- **Reset on login**: Optional config to reset the count when you log in
