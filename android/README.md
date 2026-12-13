# ClariFi for Android

ClariFi looks for AI disclosures in English text. Start with a caption or choose a saved screenshot. The floating monocle is optional. No text match can authenticate an image, a video, a creator or a platform label.

## What changed since the first Milestone 2 build

- The home screen puts screenshot selection and pasted text first. Android shares containing plain text still work. Results appear above the controls with a source and Clear button.
- A single picker selection goes through the same on-device ML Kit reader as an approved live check. The decoder limits image dimensions. A very tall screenshot can lose fine detail, so crop to the post if needed.
- The latest request owns the result. A delayed response cannot replace a newer check or repopulate a cleared result. Only the current findings are kept in memory, without the previous raw excerpt.
- The detector skips HTTP(S) and www links, gives link-only shares their own state and recognizes more questions, denials, wrapped captions and typographic punctuation. It counts a label and its embedded AI phrase once. The limit is 12,000 characters per check.
- The overlay retains edge docking, drag to hide and the ten transparent PNGs from `brand/mascot-opacity/`. Its actions stack at narrow widths or high font scales. A cancelled drag does not turn the button off.

## Build and verification

Open the repository's `android/` directory in Android Studio. Keep the adjacent `brand/` directory. The project uses SDK 36, JDK 17 and Gradle 8.13. It supports Android API 26 and newer.

```sh
cd android
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The current workflow in `.github/workflows/clarifi-android.yml` still uses the original Milestone 1 artifact name. The checked-in debug signing identity is public. Keep it out of release builds. Never distribute a debug build as a Play release.

For an SDK-independent matcher check, from the repository root with a JDK installed, run the following in a POSIX shell.

```sh
classes=$(mktemp -d)
javac -d "$classes" android/app/src/main/java/com/clarifi/mobile/TextSignals.java android/app/src/test/java/com/clarifi/mobile/CaptionChecks.java
java -cp "$classes" com.clarifi.mobile.CaptionChecks
```

This checks matching only. The Gradle suite also checks ranking, source handling, empty input, errors, late callbacks and clearing.

## Phone acceptance checks

| Action | Expected behavior |
| --- | --- |
| With the button off, cancel screenshot selection, then choose a local screenshot showing “Made with Sora 2”. | Cancellation leaves the previous state alone. The new result says Selected screenshot and quotes the disclosure. No overlay access is needed. |
| Paste “This wasn’t made with AI” or “Was this made with AI”. | Neither is treated as a direct disclosure. |
| Share a URL with #AIArt in the path. Then share “#AIArt #Sora #Midjourney” as text. | The link gets guidance instead of a score. The three tags give a moderate text signal. |
| Share identical text twice, rotate, clear the result, and return from another app. | The latest check is shown once. A cleared result stays gone. |
| Start reading a screenshot, then clear it or submit another caption. | The old result cannot reappear when recognition completes. |
| Enable the button. Drag it to each edge, change visibility from 10% to 100%, rotate, then drop on ✕. | The full circle stays tappable, remembers its dock and switches off when dismissed. |
| Cancel a screen check, then approve another. Test protected or blank content. | Every live check requires fresh system approval. Cancellation leaves the button available. Missing text and capture errors do not imply human authorship. |
| Test big fonts, TalkBack and landscape on Android 14–16. | All panel actions are reachable. Details shows the correct result. Check again requests fresh approval. |

## Privacy and remaining limits

The app requests no broad photo-library permission. Screen capture uses a one-time MediaProjection session. ClariFi does not upload the selected image or store a copy. Clearing an analysis removes the result from the app. It has no effect on the original image, clipboard, or source app.

These rules cannot reliably distinguish a caption from a comment, a quotation or an unrelated post in the same frame. Negation, ambiguous tool names, OCR errors and non-English text still need human review. A screenshot of a platform label only shows the wording.

Before public release, validate the merged manifest and dependency behavior, consent flow, foreground-service declarations, privacy disclosures, signing, accessibility and battery impact on real devices.
