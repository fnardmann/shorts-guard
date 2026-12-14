# Shorts Guard

**Block YouTube Shorts on Android TV while keeping the official YouTube app.**

![Shorts Guard TV banner](res/drawable/banner.png)

Shorts Guard recognizes the Shorts player and presses **Back** to leave it, including sponsored Shorts. Normal videos and adverts before or during normal videos remain available. Once configured, it runs on the TV without a connected computer.

[Download APK · v0.3.5](https://github.com/fnardmann/shorts-guard/raw/refs/heads/main/ShortsGuard-0.3.5.apk) · [Setup guide](START-HERE.md) · [Troubleshooting](#troubleshooting) · [Build from source](#build-from-source)

## At a glance

- **Official YouTube app:** no replacement player required.
- **Shorts and sponsored Shorts:** supports both the four-control player and the heart/menu layout used by Shorts adverts.
- **Local processing:** screen analysis happens on the TV; the app has no Internet permission.
- **Explicit activation:** starts in observation mode until the screen checks pass and blocking is enabled.

Shorts thumbnails, shelves and navigation entries remain visible. The app exits the player after its controls appear, so the opening of a Short may still be visible.

## Compatibility

| Component | Requirement / tested configuration |
| --- | --- |
| TV operating system | Android TV 11 / API 30 or newer |
| Tested TV | Philips 55PUS8808/12 |
| Tested YouTube TV version | 8.03.302 |
| Setup computer | ADB, Git and Python 3; commands below use Bash |

Version **0.3.5** passed the user's live TV test on the target setup. Other devices and YouTube layouts have not been verified. YouTube interface changes or hidden controls can prevent detection.

## Install and activate

### 1. Connect and install

Enable ADB debugging on the TV and authorize your computer. Replace `TV_IP:5555` with the TV's address and debugging port.

```bash
git clone https://github.com/fnardmann/shorts-guard.git
cd shorts-guard
python3 tools/tv.py connect TV_IP:5555
python3 tools/tv.py install
```

The installer verifies the APK checksum. For wireless pairing, multiple devices or connection help, see the [setup guide](START-HERE.md#1-clone-and-connect).

### 2. Enable the accessibility service

On the TV, open **Settings → Accessibility → Shorts Guard** and enable the service.

It starts in **observation mode**: it analyzes the screen but does not press Back.

### 3. Complete the three screen checks

Open the correct screen **before each command**, wait at least **two seconds**, then run that row's command on your computer. Each check must return `"passed": true`.

| What is visible on the TV | Command |
| --- | --- |
| A playing Short with its controls visible | `python3 tools/tv.py check short` |
| A normal long video with player controls visible | `python3 tools/tv.py check normal` |
| An advert playing before or during a normal long video | `python3 tools/tv.py check ad` |

**A sponsored Short counts as a Short.** For the advert check, use an advert in a normal long video.

### 4. Turn blocking on

```bash
python3 tools/tv.py block
```

Keep YouTube open and check the status:

```bash
python3 tools/tv.py status
```

Blocking is active when `mode` is `"block"`, `serviceConnected` is `true`, and `checks.ready` is `true`. Try opening a Short; the app should leave the player. You can then turn off your computer.

> **Every screen check and report pauses blocking.** Run `python3 tools/tv.py block` afterward. A status of `SHORTS_CONFIRMED` means a Short was recognized; it does not mean blocking is enabled.

## Update

From your existing clone on `main`, with the TV connected:

```bash
bash update.sh
```

If you tested a development branch, switch back first with `git switch main`.

Version 0.3.5 uses the same signing certificate as 0.3.4 and supports an in-place update. Its expanded detection policy requires fresh screen checks, followed by `python3 tools/tv.py block`. A YouTube version change also clears the checks and pauses blocking.

For multiple connected devices, use `bash update.sh --serial TV_IP:PORT`.

## Troubleshooting

Keep YouTube visible while inspecting detection from your computer.

| Task / symptom | Command or action |
| --- | --- |
| Inspect mode, detection and setup checks | `python3 tools/tv.py status` |
| Shorts recognized, but nothing closes | Check for `mode: "observe"` or `checks.ready: false`; complete the checks and enable blocking |
| Pause blocking | `python3 tools/tv.py observe` |
| Enable / resume blocking after checks pass | `python3 tools/tv.py block` |
| Save the detector's frame and diagnostics | `python3 tools/tv.py report` |
| Save several reports under different names | `python3 tools/tv.py report --output short-1.zip` |
| Remove the app | `python3 tools/tv.py uninstall` |

A report creates a ZIP containing the actual **960 × 540** analyzed frame and diagnostic values. Review the image before sharing it, label the screen type, and resume blocking afterward.

See [START-HERE.md](START-HERE.md) for service recovery, narration issues and detailed status fields.

## Detection and privacy

The detector matches control shapes, spacing and surrounding background regions. The sponsored Shorts layout additionally requires the wide video's light frame edges. Near-exact four-control matches can act on the first fresh frame; sponsored Shorts and other matches require two consecutive frames.

Screenshot requests are at least 350 ms apart and may be slower on the TV. Rendering, capture and processing add delay. The app cannot prevent the first Short frame from appearing.

During normal operation, screen images are processed in memory and discarded. A screenshot and diagnostics are saved only when you explicitly request a report. The app does not upload them.

## Build from source

Requirements: **JDK 17+**, Bash, zip, Python 3, Android SDK platform **35**, and build-tools **35.0.0**.

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
bash build.sh
```

The build produces the signed APK and checksum and runs the timing/setup, synthetic layout and installer tests. Installer tests mock ADB.

| Optional visual-test input | Environment variable |
| --- | --- |
| Short and normal-video images | `SHORTS_GUARD_SHORTS_SAMPLE`, `SHORTS_GUARD_NORMAL_SAMPLE` |
| Additional Short image | `SHORTS_GUARD_REPORT_SAMPLE` |
| Six extracted report directories | `SHORTS_GUARD_REPORTS_DIR` |

For the report suite, extract each ZIP into `shorts-guard-report-1` through `shorts-guard-report-4`, `shorts-guard-report-commercial` and `shorts-guard-report-video` under the selected directory. Private report images are not committed. [VALIDATION.txt](VALIDATION.txt) records the shipped build's results.

The Gradle project uses AGP 8.9.2 with Gradle 8.11.1. The APK is debuggable to allow ADB report export through `run-as`. To preserve in-place updates of your own builds, keep your signing key and set `SHORTS_GUARD_KEYSTORE` to its path. Changing keys requires reinstalling the app and clears its settings.

---

Independent project. No affiliation with YouTube, Google or Philips.
