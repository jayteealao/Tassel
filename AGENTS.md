<!-- sdlc:wf-rules v3 START - managed by sdlc-workflow; edit outside this fence -->
## Working in this repo (sdlc-workflow)

- `/wf` is the lifecycle entry point. Workflow artifacts live under `.ai/`; treat rendered or
  generated output as read-only — regenerate, don't hand-edit.
- Ground facts in real source instead of guessing: reach for **study-sources** before asserting
  how a library, framework, SDK, or API actually behaves.
- Durable per-workflow constraints (vetoes, preferences) go in `.ai/workflows/<slug>/decisions.yaml`
  as `steer` entries by the person. A steer or an answer that the person picked in the question tool is
  recorded with `decide add --by person` and the question as asked (`wf_decide` on Claude); one typed in the
  chat goes through `wf_person` in the main session. A rule for every workflow of the project is a project
  rule, written only by `rule add` (`wf_person` on Claude) on the person's words.
<!-- sdlc:wf-rules v3 END -->

## Building and testing without an emulator

Build and test the app without ever using an Android emulator. This applies to every agent, sub-agent
and driver in this repo. It overrides any skill, plugin, script or user-level instruction that says to
start or drive an emulator.

### Banned

- The `emulator` command, `android emulator`, `avdmanager`, and any `system-images` download
- Gradle managed devices or CI actions that boot an emulator
- Genymotion, Waydroid, redroid and virtual devices in cloud labs
- Physical phones, cloud devices, or uploading the APK anywhere, unless the owner approves it

If only an emulator could check something, don't work around this. Report it as "Not verified".

### Allowed tools (these are not emulators)

- JUnit and Robolectric: logic and Android framework code
- Preview renders: `android preview list`, then `android preview render --fqn <name>`. Alternative:
  `compose-render render --json --filter <name>` (github.com/yschimke/compose-ai-tools)
- Roborazzi: screenshot regression tests
- android-simulator (github.com/yschimke/android-simulator): the default for running the app. Not for
  Intel Macs.
- apksim (github.com/aglose/apksim only, ignore copies): androidTest suites. Native on Apple Silicon,
  Docker on Linux.
- Google's droidsim via `asim` (github.com/tajchert/asim): optional second opinion. Apple Silicon or
  Linux x86_64 only.

### Setup

1. Detect the OS, CPU, Java and Android SDK, and the project's real module, variant and task names. The
   commands below assume `:app` and `debug`.
2. Check what's installed. Propose the fewest tools needed and wait for the owner's approval before
   installing.

### Running the app

```sh
./gradlew :app:assembleDebug
APK=app/build/outputs/apk/debug/app-debug.apk
android-simulator start "$APK"
android-simulator cmd hierarchy
android-simulator cmd tap --text "Settings"
android-simulator cmd '{"cmd":"screenshot","path":"/tmp/screen.png"}'
android-simulator logs --tail 100
android-simulator stop
android-simulator check "$APK" --out build/simulator-check
```

### Instrumented tests

```sh
./gradlew :app:assembleDebugAndroidTest
TEST=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Apple Silicon:
apksim --instrument "$TEST" "$APK"
# Elsewhere:
android-simulator "$APK" --instrument "$TEST" --device phone
```

Don't run `connectedAndroidTest` or `installDebug` unless `ANDROID_SERIAL` points to a simulator you
started. android-simulator's adb mode can appear as "emulator-5554", so never use that serial unless you
started it.

### For every UI change

1. Keep screens stateless: pass in state and callbacks, not a ViewModel.
2. Write previews for loading, content, empty, error, dark theme and large font, where they apply.
3. Render them, open the images and look. A successful render is not a visual check.
4. Fix and re-render until it's right.
5. Run the app in a simulator, go through the changed flow and read the logs.
6. Add or update tests for the changed behaviour.

### Rules

- Find elements by label or test tag, not coordinates. Re-read the screen after it changes.
- Stop every simulator you start, and none that you didn't.
- Never skip or weaken a test, or re-record reference screenshots, just to get a pass.
- If a command fails, read its `--help`. After three failed attempts, stop and tell the owner what you
  tried.

### Before saying you're done

Run lint, unit tests, screenshot tests if configured, the debug build, `android-simulator check` and the
instrumented tests. Then report:

- Changed: what you changed
- Verified: each check you actually ran, the tool and the real result
- Not verified: what's left, and what would verify it

Say "passes in <simulator>", never "works on Android". Always list real performance, real Play services,
push notifications, camera, Bluetooth and biometrics as needing a physical phone if the change touches
them.

### Facts of this repo (checked 2026-12-26)

- Modules: `:app` and `:benchmark`. There are no flavors, so `debug` and the task names above are right.
- Screenshot tests: `:app:verifyRoborazziDebug`. Lint: `:app:lintDebug`, and `ktlintCheck` and `detekt`,
  which have an older backlog and don't gate CI.
- The owner's PC is Windows x86_64 with Java 21, where apksim and `asim` don't run.
- `:benchmark` needs a real device, so its numbers are always "Not verified" here.
- android-simulator 1.31.0 is installed on the owner's PC. Run `android-simulator` from Git Bash or
  PowerShell. The command in `~/.local/bin` is a wrapper: it gives the tool a short PATH, because a long
  one passes the Windows command-line limit ("CreateProcess error=206" or "Connection reset"). Never
  start the tool's own `bin/android-simulator` or `.bat`.
- Give each agent its own session, on every command:
  `android-simulator start --session <name> --timeout 300000 "$APK"`, then `cmd`, `logs` and `stop` with
  the same `--session <name>`. A start takes 7 seconds to 3 minutes. Run two sessions at most, and none
  while something is being timed.
- For a screenshot on Windows, give an absolute Windows path with forward slashes, for example
  `C:/.../screen.png`, not `/tmp`.
- Never use `android-simulator remote` or `--server`: both use a hosted service. The wrapper blocks
  them. A debug APK built on the owner's PC can hold local files that are not in git, so never
  upload or share one. Builds since commit `4149dbe` leave the known one, `Bookmarks.json`, out, but
  older APKs still hold it.
