# Kryvanta Suite

Shared Android code for the Kryvanta apps (Trilith, Virexon, Lunixis, Olyvexis):

- `UpdateClient`: finds the latest GitHub release (API, then the `releases/latest` redirect when the API is rate limited) and downloads its APK, refusing non-HTTPS redirects.
- `Versions.isNewer`: compares dotted version names.
- `CrashReporter`: records uncaught exceptions, reads the last run's Android exit reason (API 30+) and an optional native crash file, and builds GitHub issue links.
- `SuiteColors` and `res/values/suite_colors.xml`: the shared palette.

The library has no UI and no strings. Each app keeps its own state, text, dialogs, preferences and APK installer.

Diagnostics, video encoders, external display and web stream code stay in each app on purpose.

## Using it in an app

1. Add the submodule:

   ```bash
   git submodule add https://github.com/Kryvanta/kryvanta-suite.git suite
   ```

2. In `settings.gradle(.kts)`:

   ```kotlin
   include(":suite")
   project(":suite").projectDir = file("suite/library")
   ```

   The root build must declare `com.android.library` and `org.jetbrains.kotlin.android` with `apply false`; the library uses the app's versions.

3. In `app/build.gradle(.kts)`: `implementation(project(":suite"))`, and add `submodules: true` to every `actions/checkout` step in CI.

Clone apps with `git clone --recurse-submodules`, or run `git submodule update --init` in an existing checkout.

## Tests

```bash
./gradlew :library:testDebugUnitTest
```

## License

AGPL-3.0-or-later.
