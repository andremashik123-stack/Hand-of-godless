# Hand of Godless (Forge 1.20.1) - client mod

Put the jar into the `mods` folder of your client. Singleplayer / LAN host works with the client install alone.
On a dedicated server the mod must be installed on the server too (powers run server-side); without it the mod
loads harmlessly and powers are inactive.

Build: JDK 17; copy `gradlew`, `gradlew.bat`, `gradle/` from the Forge 1.20.1 MDK (or `gradle wrapper`), then `./gradlew build`.

Controls: R / G / H = actions of the selected power (tooltips in the menu). Middle mouse = power menu
(click = select/unlock for 30 levels, Shift+click = upgrade rank I-III). `/godless pocket` = personal pocket dimension.
`/godless op true` = unlimited energy and all powers. Config: godless-common.toml.
