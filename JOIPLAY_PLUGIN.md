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
