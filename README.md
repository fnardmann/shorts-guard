# Shorts Guard 0.3.2

Experimental Shorts blocker for the official YouTube Android TV app. Includes the tested-source APK, so updates do not require a local Android build.

## Clone once

```bash
git clone https://github.com/fnardmann/shorts-guard.git
cd shorts-guard
python3 tools/tv.py connect YOUR_TV_IP:5555
python3 tools/tv.py install
```

Follow **[START-HERE.md](START-HERE.md)** to enable the TV accessibility service and complete the normal-video, advert and Short checks. Use `fresh-install` instead of `install` only when you want to remove the previous guard and its saved settings.

## Later updates

```bash
git pull --ff-only
python3 tools/tv.py install
```

Or run `bash update.sh` while your TV is connected through ADB. For multiple devices: `bash update.sh --serial YOUR_TV_IP:5555`.

The repository tracks the current **APK and its SHA-256 checksum**, source, setup tool and tests. App installation updates the TV; `git pull` alone updates files on your computer. Keep the installed guard's existing accessibility permission enabled; toggle the service off/on after an update when the instructions call for it.

The latest build remains a prototype: hidden controls and changed layouts can prevent detection, and the reported live false-positive frames have not been supplied. See the verification notes below.


Start with **START-HERE.md**. This source tree is a rebuild of the earlier prototype, not an additional detector running alongside it.

## Version 0.3.2 correction

The supplied live report reproduces the missed detection in 0.3.1: all four icon correlations are near 0.99 and the background matches, but YouTube 7.32.303 displays title/channel text without colored cards. The card-band requirement was incorrect and is removed. A match now requires the existing four-icon thresholds (each at least 0.90, mean at least 0.94) and the matching Shorts background. The foreground, freshness and three-frame action checks remain in place.

The actual report frame now passes the image regression test, alongside the older card-based Short; the supplied normal-video frame is still rejected. The report image stays private and is not committed. Updating from 0.3.1 preserves completed setup checks for the same YouTube version. Open a Short, run `python3 tools/tv.py check short`, then `python3 tools/tv.py block`.

The service uses visual feedback and has no TTS, audio playback or spoken-output calls. `spokenServices` reports enabled spoken-feedback services without changing them. No claim is made that switching this feedback flag alone fixes the TV's narration.

## Audit changes

- Removed the entire unverified accessibility ID/label detection path. Only one call site can send Back, after the visual detector, freshness gate, setup checks, mode and foreground checks all agree.
- Tightened all four icon scores and added a matching Shorts background. A control row alone cannot trigger.
- Require three unique fresh frames spanning at least 1.5 seconds. Reject future timestamps, duplicates, old frames, gaps and results from an earlier window epoch.
- Invalidate captures on window changes and after changing mode. Never act outside an awake, active YouTube window.
- One Back per encounter, with a five-second cooldown and three nonmatches to rearm. No Home fallback.
- Explicit live checks for a Short, a normal video and a regular advert. Failed checks, changed YouTube version/build or screenshot errors pause activation.
- Structured status separates current classification from action history. All exported images come from the actual detector pipeline and carry a unique request ID.
- Clean-install command targets only `com.felix.shortsguard`. Checksums and API level are checked before deleting the old installation. No system accessibility-setting edits.

## Verification

The build runs pure Java state-machine/setup tests, Python deployment-tool tests and, when supplied, visual fixture tests. `VALIDATION.txt` is the recorded output for the shipped APK. **Two real Short frames (including the newly supplied missed-detection report) and one real normal-video screenshot** are tested. Extra image tests are controlled transformations/negative composites, not real advert fixtures. The older false-positive normal/advert frames remain unavailable. Installer-test ADB output is mocked; no physical TV is connected here. Android lifecycle, capture permission and real Back navigation still require a physical-device check.

Visual templates contain small samples of UI icons only. User screenshots, video content and account data are not included in this download. Normal operation does not write images. The explicit report command saves an image/JSON privately on the TV, then exports a ZIP through ADB.

## Build

Requires a JDK 17+, Bash, zip, Python 3, Android SDK platform 35 and build-tools 35.0.0. The app uses platform APIs only and has no third-party app dependencies.

```bash
export ANDROID_SDK_ROOT=/absolute/path/to/android-sdk
bash build.sh
```

To run image tests too, set `SHORTS_GUARD_SHORTS_SAMPLE` and `SHORTS_GUARD_NORMAL_SAMPLE` to absolute paths before invoking the build. Optionally set `SHORTS_GUARD_REPORT_SAMPLE` to a further real Short report image. The fixture images are intentionally not bundled. The direct build script is the verified build path; the included Gradle project can also be opened in Android Studio (AGP 8.9.2, compatible Gradle 8.11.1; no wrapper is bundled).

The development APK is debuggable to support private `run-as` report exports without root. Its explicit command receiver requires Android's DUMP permission, held by ADB shell. The application requests no Internet or shared-storage permission. It listens to window-state package changes to invalidate pending frames but does not walk other apps' UI contents.

The shipped APK uses the prior development certificate. A local source build creates a new development key unless `SHORTS_GUARD_KEYSTORE` points at an existing compatible key. Keep your generated key for updates. The documented fresh-install path does not depend on matching an older installation's signature.

## Official API references

- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.ScreenshotResult
- https://developer.android.com/tools/adb

Not affiliated with YouTube, Google or Philips.
