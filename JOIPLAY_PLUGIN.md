# GameMaker plugin for JoiPlay (Butterscotch based)

This copy of Butterscotch's Android app was adapted to work as a JoiPlay plugin.

## What was changed (all under `src/android/frontend`)
- `app/build.gradle.kts`: applicationId `cyou.joiplay.gamemakerxd`, version 1.00.00, no minify,
  release builds are signed with the debug key when `keystore.properties` is missing, the
  "contributors" task no longer fails when the project is not a git checkout.
- `settings.gradle.kts`: the `:backend` (server) module is not included.
- `app/src/main/AndroidManifest.xml`: JoiPlay meta-data (`cyou.joiplay.runtime.types` = `gamemaker`,
  `cyou.joiplay.runtime.version`), the `cyou.joiplay.runtime.gamemaker.run` action on `JoiPlayActivity`,
  no launcher icon, file-access permissions, `GameActivity` forced to landscape, AdMob entries removed.
- `JoiPlayActivity.kt` / `JoiPlayBridge.kt`: receive the JoiPlay game JSON, ask for file access,
  find `data.win`, link the game folder into the Butterscotch library and start `GameActivity`.
- `app/src/main/assets/html/info.html` and `license.html`: the description JoiPlay shows for plugins.

## Build
Open `src/android/frontend` in Android Studio (needs Android SDK 36, NDK and CMake 3.22.1 installed
from the SDK Manager), or run `./gradlew :app:assembleRelease` in that folder.
Result: `app/build/outputs/apk/release/app-release.apk`.

## Update 1.01.00
- App icon: GameMaker logo.
- Single `.exe` games: when the game folder has no `.win` file, `data.win` is cut out of the selected `.exe`
  (it looks for the `FORM`...`GEN8` data header inside the exe) and cached in the library bundle.
- JoiPlay-style on-screen controls (`components/JoiOverlay.kt`): round buttons at the top (show/hide controls,
  star menu, edit), joystick on the left and Z/X/C in one row by default, grey buttons, no hamburger menu and no
  fast-forward button, controls stay inside the safe area (system bars / cutout) and the system bars are kept hidden.
- Editor bar with add button/joystick, undo, save and close; long-press an element to change its size, opacity and key.
- Description page: single exe note, links to this repository and to the original Butterscotch repository.
- The game UI is forced to a left-to-right layout, so the buttons, the top round buttons and the drag direction
  in the editor are not mirrored on right-to-left (Persian) phones.
- Default buttons follow JoiPlay's RPG Maker overlay: ENTER / ESCAPE (wide rectangles), arrow shaped D-pad keys,
  round Z, X, C, SHIFT LEFT and SPACE buttons.
- Top round buttons: keyboard (on-screen QWERTY keyboard), mouse/touch switch (mouse mode = a finger moves a cursor,
  a short tap clicks), edit, star menu (rotate / exit to launcher) and show/hide controls.
