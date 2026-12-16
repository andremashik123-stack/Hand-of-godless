# Hand of Godless (Forge 1.20.1)

Build: install JDK 17, copy `gradlew`, `gradlew.bat` and `gradle/` from the official Forge 1.20.1 MDK (or run `gradle wrapper --gradle-version 8.1.1`), then:

    ./gradlew build        # jar in build/libs
    ./gradlew runClient    # test

Keys: R / G / H = actions of the selected power (see tooltips), middle mouse = power menu.
Survival: unlock a power for 30 XP levels in the menu. Creative: everything open. `/godless op true` = unlimited energy + all powers.
Config: `godless-common.toml` (disabledPowers, powersModifyWorld, allowPowersOnPlayers, energy).
