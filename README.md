# Shorts Guard 0.3.4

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

## Version 0.3.4: shorter capture interval and faster image matching

The app requests a screenshot at least 350 ms after the previous request. When processing takes longer, the next request runs as soon as processing finishes. A stricter firmware limit automatically increases the interval. Matching reads only the four icon search regions and produces the same scores and decisions as 0.3.3 on the reference frames and their noise variants.

An in-place update preserves the saved activation and setup checks for the same YouTube version. Run `bash update.sh` and open YouTube.

## Version 0.3.3: faster detection and recovery

The screen is checked every 400 ms instead of every second. Near-exact matches (all four icon correlations at least 0.98, mean at least 0.985, plus the Shorts background) can act on the first fresh frame. Other matching frames retain the existing icon/background thresholds and require two samples at least 300 ms apart. This removes the former three-frame / 1.5-second minimum. The actual supplied card-free report qualifies for first-frame detection. Latency still includes YouTube rendering, Android screenshot capture and processing; no physical-TV timing measurement is available here.

Repeated state events inside the same YouTube window no longer continually reset the detector. Screenshot errors and timeouts discard the current match and retry automatically with a capped backoff, preserving the user's blocking setting. A timed-out request no longer leaves capture permanently busy, and its late callback is ignored. A still-confirmed Short can receive up to three Back attempts at least 1.2 seconds apart; a fresh nonmatching frame rearms the next encounter. Each attempt requires a new confirmed frame and active YouTube focus. The old five-second cooldown is removed.

Completed setup checks remain valid for the same YouTube version. After `bash update.sh`, run `python3 tools/tv.py block`. A `check` or `report` command deliberately pauses blocking; the tool now explicitly reminds you to enable it again. Status includes `strong`, capture/processing time, capture errors and Back attempt counts for diagnosing further misses.

Version 0.3.2 removed the incorrect colored-card requirement. YouTube 7.32.303 also displays title/channel text directly on the background; both card-based and card-free Shorts are supported. User report images remain private and are not committed.

The service uses visual feedback and has no TTS, audio playback or spoken-output calls. `spokenServices` reports enabled spoken-feedback services without changing them. No claim is made that switching this feedback flag alone fixes the TV's narration.

## Audit changes

- Removed the entire unverified accessibility ID/label detection path. Only one call site can send Back, after the visual detector, freshness gate, setup checks, mode and foreground checks all agree.
- Tightened all four icon scores and added a matching Shorts background. A control row alone cannot trigger.
- Act on one near-exact fresh frame, otherwise require two matching frames at least 300 ms apart. Reject future timestamps, duplicates, old frames, gaps and results from an earlier window epoch.
- Invalidate captures on changes of active window and after changing mode. Never act outside an awake, active YouTube window.
- At most three Back attempts per continuous matching encounter, at least 1.2 seconds apart and each supported by a new confirmed frame. A nonmatch rearms. No Home fallback.
- Explicit live checks for a Short, a normal video and a regular advert. Failed checks or a changed YouTube version/build pause activation. Screenshot errors discard the match and retry without silently disabling blocking.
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
