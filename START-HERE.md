# Shorts Guard 0.3.5 — clean start

This is a rebuilt **prototype** for Philips 55PUS8808/12 and the official YouTube TV app. It runs on the TV after setup. The included APK is version **0.3.5**, package `com.felix.shortsguard`.

**What is verified:** the APK builds and its signature verifies. All four supplied Shorts reports from YouTube 8.03.302 are recognized, including the sponsored Shorts viewer with two controls. The supplied regular advert and normal video are rejected. The earlier reference frames and synthetic tests also pass.

**What is not verified:** no physical TV is connected here. Back-action behavior, screenshot timing and other YouTube layouts still need a live TV check.

## Update from 0.3.1–0.3.4

With the TV connected through ADB, run:

```bash
bash update.sh
```

Version 0.3.5 expands detection to sponsored Shorts (heart/menu, framed video and background). It keeps the existing signing identity for an in-place update. Because the detection policy changes, previous checks are cleared and blocking pauses. Open YouTube, complete the three checks below, then run `python3 tools/tv.py block`. A sponsored Short counts as a **Short**; the **ad** check must be an advert before/during a normal long video.

Version 0.3.5 requests captures at least 350 ms apart and processes only relevant icon regions. Near-exact four-icon matches plus the Shorts background can trigger on the first fresh frame. Sponsored Shorts always need two matching frames. Capture/processing and YouTube rendering add latency. Screenshot errors retry automatically. If Back has no effect and a Short is still confirmed, it can retry up to three times, at least 1.2 seconds apart.

**Every `check` and `report` command pauses blocking**, including a successful check. Run `python3 tools/tv.py block` afterward. Uploading reports does not complete the setup checks on your TV.

### Unwanted narration

Shorts Guard has no speech/audio output. It registers as a visual-feedback service. In TV Settings → Accessibility / Bedienungshilfen, check whether TalkBack or another screen reader is enabled and turn off the unwanted reader while keeping Shorts Guard enabled. The `status` output now includes `spokenServices`, listing enabled services that advertise spoken feedback. This list is diagnostic; the app never disables another accessibility service automatically.

Then fully close and reopen YouTube. From ADB, `adb shell am force-stop com.google.android.youtube.tv` closes YouTube; reopen it with the TV remote. If narration continues with TalkBack off, share the `spokenServices` field from `python3 tools/tv.py status` so the cause can be checked. An empty list does not rule out YouTube's own narration behavior.

## 1. Clone and connect

Clone this repository into a new directory, then open a terminal inside its `shorts-guard` folder. Run these commands on your own Ubuntu computer, on the same home network as the TV.

ADB is already installed if the earlier version worked. Otherwise: `sudo apt install adb`.

```bash
python3 tools/tv.py connect 192.168.1.50:5555
python3 tools/tv.py devices
```

Replace the example IP with the TV's current address. On the TV, enable USB/network debugging in Developer options and accept the computer's authorization prompt. To reveal Developer options: Settings → System → About → select Android TV OS build seven times. If your firmware uses Wireless debugging, use its pairing and connection ports with `pair` and `connect` instead.

## 2. Remove the old guard and install this version

```bash
python3 tools/tv.py fresh-install
python3 tools/tv.py settings
```

`fresh-install` removes **only Shorts Guard and its settings**, then installs the new APK. It does not remove YouTube or change other apps/accessibility services. It verifies the APK checksum and Android version before uninstalling anything. Android 11/API 30 or newer is required.

On the TV, find **Shorts Guard** in Accessibility / Bedienungshilfen and enable it. Accept its screen-reading/screenshot access. It starts in **observation mode**, so it cannot press Back yet.

Confirm:

```bash
python3 tools/tv.py status
```

The output must include `"appVersion": "0.3.5"`, `"serviceConnected": true` and `"mode": "observe"`.

## 3. Verify real screens before activation

Open the official YouTube app. Before **each** command below, navigate to the described screen on the TV and wait at least **two seconds**. Do not run the three commands while staying on one screen.

| What must be visible on the TV | Command | Expected |
| --- | --- | --- |
| A normal long video, with player controls visible | `python3 tools/tv.py check normal` | `"passed": true` |
| A regular advert playing before/during a normal video | `python3 tools/tv.py check ad` | `"passed": true` |
| A playing Short, with four controls, or sponsored Short with heart/menu and the framed video | `python3 tools/tv.py check short` | `"passed": true` |

All three must pass before blocking can be enabled. Every check pauses blocking. A failed check revokes that check. The app does not independently know whether you labeled the correct screen, so these manual labels matter. The advert check can be completed when the next normal-video advert appears.

If a check fails, stay in observation mode and use the report command below on that screen. The ad check must use an advert in a normal long video, not a sponsored Short. A changed Shorts layout can produce a missed detection; this build prefers leaving a video alone when the layout is uncertain.

## 4. Enable blocking

After the three checks pass:

```bash
python3 tools/tv.py block
```

The TV app also has an **Enable blocking** button once setup is complete. Try a Short, a normal video and an advert again. It should press Back on the first fresh near-exact match, otherwise after two matching frames. Sponsored Shorts always require two frames. The controls must be visible; rendering, capture and processing contribute to the delay.

The computer can now be switched off. The setting is retained across service restarts while the checks remain valid; Android/Philips must keep the accessibility service enabled. A YouTube version change clears the checks and returns to observation mode. Screenshot errors discard the current match and retry automatically without changing the blocking setting.

## Pause or remove

```bash
python3 tools/tv.py observe
```

You can also select **Pause blocking** in the TV app, or turn its accessibility service off.

To remove it:

```bash
python3 tools/tv.py uninstall
```

## If it makes a wrong decision

Keep the incorrectly classified screen visible in YouTube and run:

```bash
python3 tools/tv.py report
```

This pauses blocking and creates `shorts-guard-report.zip` on your computer. It contains **the same 960 × 540 frame that the TV detector actually analyzed**, its scores, current state, freshness and check results. Review the image for personal information before uploading the ZIP here.

Reports are saved only when explicitly requested. Normal operation keeps screen images in memory and discards them. Nothing is uploaded by the app; it has **no Internet permission**.

## Reading status correctly

`current.state` describes the latest observation: `NO_MATCH`, `SHORTS_CANDIDATE`, `SHORTS_CONFIRMED`, `WAITING`, `STALE`, `NOT_YOUTUBE` or `ERROR`. Freshness and age are explicit. `current.layout` identifies `shorts`, `shorts-ad`, or `none`; `scores` contains four or two icon scores for the selected layout. `lastAction` is separate history with its own timestamp; it does not mean the current screen is Shorts.

Opening Shorts Guard's own screen makes `NOT_YOUTUBE` correct. Use the computer's `status` command while YouTube remains visible to inspect live detection.

For several connected devices, put `--serial ADDRESS:PORT` before the command, for example:

```bash
python3 tools/tv.py --serial 192.168.1.50:5555 status
```

## Remaining limits

- Recognizes the calibrated four-control layout and sponsored heart/menu layout from YouTube 8.03.302. Hidden controls, changed icon shapes, focused side panels or future UI changes can prevent detection.
- It exits playback; it does not remove Shorts thumbnails or menus.
- The visual layout remains a heuristic. Three manual checks reduce setup errors but cannot prove every future screen will be classified correctly.
- Sends at most three Back attempts per continuous matching encounter, at least 1.2 seconds apart. Each attempt requires a new confirmed frame. A fresh nonmatching frame rearms the next encounter.
- This is a personal convenience tool, not a tamper-proof parental control.

See `README.md` for implementation and verification details.
