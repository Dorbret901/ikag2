# Underworld 0.4.0-alpha.1 (source)

**Status:** 0.5.0 phases 1-3 partly done. Not yet compiled against Minecraft or tested in game.

## Underworld City: map inside your own JAR (sekali saja)
1. Build the mod, then put `underworld-0.5.0-alpha.2.jar` and your Midtown map **ZIP** in the `tools` folder.
2. Double-click `tools/pack-map.bat` (Windows). It creates `underworld-0.5.0-alpha.2-PRIVATE.jar`.
3. Put only the PRIVATE jar in `mods`. Create New World, World tab, **World Type: Underworld City**.

Each new world gets its own copy of the city. The map is by **basverhagen**, whose terms forbid uploading it:
never put the map or the PRIVATE jar on GitHub or give it to anyone. Extracting the map into
`.minecraft/config/underworld/city/` still works instead of packing.

## Stage 2: restaurant
- Customers arrive wanting to order. Right-click to take the order, cook at the smoker (two uses), right-click to serve.
  Sneak + right-click talks instead. The name above each customer shows what they need.
- Customers only come while you are at the shop or an employee is on shift. More come at 12-14 and 18-20,
  and to a clean, decorated shop. They leave after waiting too long.
- Good service earns tips; each visit leaves a star review. Regulars greet you differently.
- Staff roles: all-rounder, cashier, cook, waiter, cleaner. Change role, give a raise or fire on **Orders and staff**.
- Not included: groups or families, takeaway, special orders, manager role, staff schedules you can edit.

## Stage 1 fixes
- Residents can open wooden doors, and are moved on if they make no progress.
- Diners and staff keep the same chair or work spot.
- A shop with no stock and no money gets ingredients on supplier credit at midnight.
- A save with broken routes or orders is repaired; the earlier data is kept in the save as `simBackup`.

## New in alpha.2
- Fixed: "this is not the prepared Midtown map". The mod now recognises the original map from 24 restaurant blocks
  (75% must match) and installs the four objects itself after you press **Siapkan dunia**. The start pack is optional.
- Nothing is changed if the map is not recognised or a target position is occupied; the screen says why. B checks again.
- A saved city is no longer disabled when the lectern or smoker is later broken.
- Residents no longer disappear during a conversation or update while you are in another dimension.

## Build
- On your PC (JDK 17 installed): in this folder run `gradlew.bat build` (Linux/macOS: `bash gradlew build`).
- Or push this folder to a GitHub repository; the included Action builds it. Download the `underworld-jar` artifact.
- The JAR is `build/libs/underworld-0.4.0-alpha.1.jar`. Do not use the `-sources` JAR.

If the build fails, send the whole error text.

## Play
1. Use a copy of the Midtown map (original or with the start pack), then confirm the setup screen.
2. Mods folder: Fabric API for 1.20.1 and this JAR. Remove the 0.1.2 JAR.
3. Right-click residents to talk. B (or the lectern/barrel) opens the business screen, the smoker cooks, H hides the HUD.

## Test checklist
Spawn and HUD; a resident turns, gestures and the dialogue opens; Close/History work; skins differ and stay after reload;
customers sit at 10:00–22:00; take, cook and serve an order and watch cash change; save and reload.

## Included
Gesture controller (greet, talk, explain, nod, shake, happy, angry, nervous, confused, eat), dialogue screen with live
portrait and history, 16 generated skins, HUD, business screen, hire/raise in dialogue, Vic's deliveries, street network
and seating from the real map.

## Partial or missing
- Daily life uses the 0.1.2 schedules. Sitting/eating only for customers; chats are gesture-only; police walk random points.
- No crime system beyond delivery suspicion; no NPC reaction to player actions beyond greetings and rudeness.
- No smartphone, city map, journal or inventory screens. No kitchen mini-game, ingredient items or equipment upgrades.
- Police station, park, warehouse, homes and hideout are assigned street points, not identified buildings.

## Changed from 0.1.2
- `/uw` commands and the flat-city builder are removed. The resident list and `/uw citizen` details have no screen yet.
- New save name (`underworld_manhattan`); 0.1.2 flat-world saves are not carried over.
- `core` was recovered by decompiling your JAR (not your original source: comments and formatting are lost).
  Before changes to the city layout it produced byte-identical saves to 0.1.2 over 20 runs of 14 days.

## Tests
`java -cp out MapCheckTest test/fixtures/original.txt test/fixtures/startpack.txt` after compiling `test/*.java`.

`javac -d out src/main/java/com/underworld/mod/core/*.java test/CoreTest.java && java -cp out CoreTest`
