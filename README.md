# Shorts Guard

**Close YouTube Shorts on Android TV while keeping the official YouTube app.**

![Shorts Guard TV banner](res/drawable/banner.png)

Shorts Guard detects the Shorts player and presses **Back** on your TV. It runs on the TV after setup, so you can turn off your computer once blocking is enabled.

[Install](#install) · [Update](#update) · [Troubleshoot](#troubleshoot) · [Build from source](#build-from-source)

## Install

Built for the **Philips 55PUS8808/12** with the official YouTube TV app. You’ll need **Android TV 11 or later**, an ADB connection to the TV, and Git and Python 3 on your computer. The repository includes the signed **0.3.5 APK** and its checksum.

1. **Install the app.** Enable ADB debugging on the TV and authorize your computer. Replace `TV_IP:5555` with your TV’s address and debugging port. For wireless pairing and connection help, see the [setup guide](START-HERE.md#1-clone-and-connect).

   ```bash
   git clone https://github.com/fnardmann/shorts-guard.git
   cd shorts-guard
   python3 tools/tv.py connect TV_IP:5555
   python3 tools/tv.py install
   ```

2. **Enable the service.** On the TV, open **Settings → Accessibility** and enable **Shorts Guard**. The service starts in observation mode.

3. **Check and activate.** Test a Short, a normal video, and an advert while each is visible on the TV. Follow the [screen checks](START-HERE.md#3-verify-real-screens-before-activation), then run:

   ```bash
   python3 tools/tv.py block
   ```

## Update

With the TV connected through ADB, run this from your existing clone:

```bash
bash update.sh
```

This pulls and installs the latest APK. Version 0.3.5 adds a detection layout, so it pauses blocking and requires fresh Short, normal-video and regular-ad checks. Follow the [screen checks](START-HERE.md#3-verify-real-screens-before-activation), then run `python3 tools/tv.py block`. If you have several ADB devices, use `bash update.sh --serial TV_IP:PORT`.

## How it works

The app checks screenshots of the active YouTube window for either four Shorts controls with their surrounding layout, or the sponsored Shorts viewer with heart/menu controls, two light video-frame edges and empty background regions. Ordinary adverts before/during normal videos are kept separate from adverts inside the Shorts viewer. Version 0.3.5 requests captures at least **350 ms apart**, with a longer interval if required by the TV. A near-exact four-control match can trigger on the first fresh frame. Other matches, including every sponsored Shorts match, need two consecutive frames.

Shorts thumbnails and shelves remain visible. Blocking starts once the player’s controls appear, so you may see the opening of a Short. Hidden controls or changes to YouTube’s layout can cause a miss.

Screen analysis runs locally and discards frames during regular use. The app has no Internet permission. A report saves a screenshot and diagnostics only when you request one.

## Troubleshoot

| Task | Command |
| --- | --- |
| See what the app is detecting | `python3 tools/tv.py status` |
| Pause blocking | `python3 tools/tv.py observe` |
| Resume blocking | `python3 tools/tv.py block` |
| Save the frame the detector used | `python3 tools/tv.py report` |
| Remove Shorts Guard | `python3 tools/tv.py uninstall` |

**Every check and report pauses blocking.** Run `block` again when you’re done. Keep YouTube visible while running `status` or `report`, and review the report image before sharing it. A YouTube version change requires fresh setup checks. The [setup guide](START-HERE.md) covers recovery and reading the diagnostics.

## Build from source

The build needs JDK 17+, Bash, zip, Python 3, Android SDK platform 35 and build-tools 35.0.0.

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
bash build.sh
```

The build runs Java tests for detection timing and setup checks, plus Python tests for the installer. It also runs synthetic sponsored-layout tests on every build. Set `SHORTS_GUARD_SHORTS_SAMPLE` and `SHORTS_GUARD_NORMAL_SAMPLE` to local image paths to run the visual tests. An additional Short image can be supplied with `SHORTS_GUARD_REPORT_SAMPLE`. The [validation log](VALIDATION.txt) records the results for the shipped APK, including the four new Shorts reports, one regular advert and one normal video, plus three earlier reference frames. To replay the six new reports locally, extract each ZIP into `shorts-guard-report-1` through `-4`, `-commercial` and `-video` under one directory and set `SHORTS_GUARD_REPORTS_DIR` to that directory. The private images/reports are not committed. The installer tests mock ADB, and the timing measurements cover image matching on a computer.

The included Gradle project uses AGP 8.9.2 and is compatible with Gradle 8.11.1. The APK is debuggable so ADB can export app-private reports via `run-as`. For in-place updates of your own builds, keep your signing key and point `SHORTS_GUARD_KEYSTORE` at it. Switching signing keys requires [a fresh install](START-HERE.md#2-remove-the-old-guard-and-install-this-version), which clears the app’s settings.

*Independent project. No affiliation with YouTube, Google, or Philips.*
