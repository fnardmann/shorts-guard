# Shorts Guard 0.3.4 — clean start

This is a rebuilt **prototype** for Philips 55PUS8808/12 and the official YouTube TV app. It runs on the TV after setup. The included APK is version **0.3.4**, package `com.felix.shortsguard`.

**What is verified:** it compiles, its APK signature verifies, both supplied Short frames (including the card-free live report) are recognized, and the supplied normal-video screenshot is rejected. It also rejects test images with the same four controls pasted onto a normal video or an incomplete Shorts layout.

**What is not verified:** the actual adverts/normal videos that were falsely detected in version 0.2 were never captured. There is no physical TV connected to this workspace. This build therefore includes live setup checks and a report command rather than claiming the real-world false positives are proven fixed.

## Update from 0.3.1–0.3.3

With the TV connected through ADB, run:

```bash
bash update.sh
```

Existing normal/ad/Short checks remain valid for the same YouTube version. The update preserves the active mode. If you had paused blocking, run `python3 tools/tv.py block` to resume. Toggle Shorts Guard off/on in Accessibility if the service does not reconnect, then run `block` again. Open YouTube and try several Shorts and normal videos.

Version 0.3.4 requests captures at least 350 ms apart and processes only the relevant icon regions. Near-exact icons plus the Shorts background can trigger on the first fresh frame; other matches require two frames. Capture/processing and YouTube rendering add latency, so this cannot prevent the first Short image from appearing. Screenshot errors retry automatically. If Back has no effect and a Short is still confirmed, it can retry up to three times, at least 1.2 seconds apart.

**Every `check` and `report` command pauses blocking**, including a successful check. Run `python3 tools/tv.py block` afterward. If updating from 0.3.0 or starting fresh, complete all three setup checks below.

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

The output must include `"appVersion": "0.3.4"`, `"serviceConnected": true` and `"mode": "observe"`.

## 3. Verify real screens before activation

Open the official YouTube app. Before **each** command below, navigate to the described screen on the TV and wait at least **two seconds**. Do not run the three commands while staying on one screen.

| What must be visible on the TV | Command | Expected |
| --- | --- | --- |
| A normal long video, with player controls visible | `python3 tools/tv.py check normal` | `"passed": true` |
| A regular advert playing before/during a normal video | `python3 tools/tv.py check ad` | `"passed": true` |
| A playing Short, with heart/comment/remix/menu controls visible at the right | `python3 tools/tv.py check short` | `"passed": true` |

All three must pass before blocking can be enabled. Every check pauses blocking. A failed check revokes that check. The app does not independently know whether you labeled the correct screen, so these manual labels matter. The advert check can be completed when the next normal-video advert appears.

If a check fails, stay in observation mode and use the report command below on that screen. A changed Shorts layout can produce a missed detection; this build prefers leaving a video alone when the layout is uncertain.

## 4. Enable blocking

After the three checks pass:

```bash
python3 tools/tv.py block
```

The TV app also has an **Enable blocking** button once setup is complete. Try a Short, a normal video and an advert again. It should press Back on the first fresh near-exact match, otherwise after two matching frames. The controls must be visible; rendering, capture and processing contribute to the delay.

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

`current.state` describes the latest observation: `NO_MATCH`, `SHORTS_CANDIDATE`, `SHORTS_CONFIRMED`, `WAITING`, `STALE`, `NOT_YOUTUBE` or `ERROR`. Freshness and age are explicit. `lastAction` is separate history with its own timestamp; it does not mean the current screen is Shorts.

Opening Shorts Guard's own screen makes `NOT_YOUTUBE` correct. Use the computer's `status` command while YouTube remains visible to inspect live detection.

For several connected devices, put `--serial ADDRESS:PORT` before the command, for example:

```bash
python3 tools/tv.py --serial 192.168.1.50:5555 status
```

## Remaining limits

- Recognizes the specific Shorts control layout supplied earlier. Hidden controls, changed icon shapes, focused side panels or future UI changes can prevent detection.
- It exits playback; it does not remove Shorts thumbnails or menus.
- The visual layout remains a heuristic. Three manual checks reduce setup errors but cannot prove every future screen will be classified correctly.
- Sends at most three Back attempts per continuous matching encounter, at least 1.2 seconds apart. Each attempt requires a new confirmed frame. A fresh nonmatching frame rearms the next encounter.
- This is a personal convenience tool, not a tamper-proof parental control.

See `README.md` for implementation and verification details.
