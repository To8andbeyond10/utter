# ClariFi Android — Play closed-test prep

Owner: Robby Clark. Package `com.clarifi.mobile`, versionName `0.2.0`, versionCode `2`, targetSdk 36.

This document is the checklist for the first Google Play **closed test** upload. It does not publish the app. Do not upload a debug APK. Play needs a signed Android App Bundle (`.aab`) from a private upload key.

ClariFi shows evidence. It does not prove that a scene is real or that a file was made with AI.

## 1. Create the private upload key

Run this on your own machine. Keep the `.jks` file and passwords offline. Do not commit them. Do not put them in chat, email, or the repository.

```sh
keytool -genkeypair -v \
  -keystore clarifi-upload.jks \
  -alias clarifi-upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -storetype PKCS12
```

`keytool` will ask for a keystore password, your name, and a key password. Use the same password for the keystore and the key. PKCS12 ignores a different key password, and a mismatch will fail the Gradle release build. Store the password in a password manager.

Confirm the alias:

```sh
keytool -list -v -keystore clarifi-upload.jks -alias clarifi-upload
```

Back up `clarifi-upload.jks`. If you lose it before Play App Signing is enabled, you cannot update the app under the same upload identity.

## 2. GitHub secrets for the signed AAB workflow

Repository → Settings → Secrets and variables → Actions → New repository secret.

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 of the `.jks` file (see command below) |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `clarifi-upload` |
| `ANDROID_KEY_PASSWORD` | Key password |

Base64 (Linux / macOS):

```sh
base64 -w 0 clarifi-upload.jks > clarifi-upload.jks.b64
```

On macOS without `-w`:

```sh
base64 clarifi-upload.jks | tr -d '\n' > clarifi-upload.jks.b64
```

Paste the contents of `clarifi-upload.jks.b64` into `ANDROID_KEYSTORE_BASE64`. Delete the `.b64` file afterwards.

Then open **Actions → ClariFi Android release AAB → Run workflow**. Download the `clarifi-release-aab` artifact. That workflow is manual only. The existing debug APK workflow is unchanged.

## 3. Local signed release build

Copy `android/keystore.properties.example` to `android/keystore.properties` (gitignored) and fill in the real path and passwords, **or** export:

```sh
export ANDROID_KEYSTORE_PATH=/absolute/path/to/clarifi-upload.jks
export ANDROID_KEYSTORE_PASSWORD=...
export ANDROID_KEY_ALIAS=clarifi-upload
export ANDROID_KEY_PASSWORD=...
```

```sh
cd android
gradle --no-daemon testDebugUnitTest bundleRelease
```

Output: `android/app/build/outputs/bundle/release/app-release.aab`

A local signed release build of this branch produced a **128 MB** AAB (`133310716` bytes). Play splits by ABI, so a phone download is smaller than the universal APK. Most of the size is the on-device Detectra model, ML Kit OCR models, C2PA native libraries and ONNX Runtime.

16 KB page size: every `arm64-v8a` and `x86_64` `.so` in the release AAB has ELF LOAD alignment of 16384. The release APK also passed `zipalign -c -P 16`. A few 32-bit `armeabi-v7a` / `x86` libraries (`libc++_shared.so`, `libmlkit_google_ocr_pipeline.so`) are still 4 KB aligned. Play’s 16 KB rule applies to 64-bit devices. This prep environment has no 16 KB emulator.

Merged release permissions: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, plus the app’s signature receiver permission. `INTERNET` and `ACCESS_NETWORK_STATE` are removed.

Debug builds still use the committed public `app/debug.keystore`.

## 4. Store listing draft

**App name:** ClariFi

**Short description** (80 characters max):

```
On-device evidence for AI labels and media. ClariFi shows clues, not proof.
```

**Full description:**

```
ClariFi checks one item at a time and shows the evidence behind the result.

Choose a photo or video, paste or share a caption, or tap the floating monocle and approve a single screen frame. ClariFi looks at three things:

• Content Credentials, when the original file carries a signed C2PA record
• Visual analysis from an on-device model, marked experimental
• Text clues such as AI labels, creator disclosures and AI hashtags

Every result names its source. A platform label, a signed credential and a visual guess are not the same kind of evidence. ClariFi shows clues. It does not prove that a scene is real or that a file was made with AI.

Checks run on the phone. The app requests no internet permission, keeps no scan history, and has no account, ads or analytics. The photo picker reads only the item you select. The floating button appears only after you turn it on. Each screen check asks for Android's capture consent; cancel and nothing is read.

Visual scores are experimental and can be wrong on screenshots, compressed posts, art, or unfamiliar generators. Content Credentials bind a claim to a file; they do not prove the scene happened. Treat ClariFi as a reading aid, not a verdict.
```

**Category:** Tools (or Productivity)

**Contact email:** use the address you monitor for Play and tester mail.

**Privacy policy URL:** https://getclarifi.vercel.app/privacy

The live privacy page must include the Android section before you submit the closed test. After this branch is merged into the site deploy, confirm that URL.

**Store graphics** (generated from `brand/`):

- `android/store/icon-512.png` — 512×512 Play icon
- `android/store/feature-graphic-1024x500.png` — 1024×500 feature graphic

Phone screenshots: this prep VM has no emulator (`/dev/kvm` is absent). Capture these on a phone or emulator, portrait, no debug banners:

1. Home screen: “Check a post”, Choose image or video, paste field, floating button off, privacy policy link
2. Photo picker open over ClariFi
3. Result screen after a photo: Content Credentials, visual analysis, text clues
4. Overlay permission prompt or the system “Display over other apps” screen, then the monocle on top of another app
5. Android screen-capture consent dialog after tapping the monocle
6. Result panel next to the monocle after a screen check
7. Floating button visibility slider on the home screen

Need at least 2 phone screenshots for the listing; 4–8 is better.

## 5. Data safety answers

Answer from the Android app binary, not the website.

| Question | Answer |
| --- | --- |
| Does the app collect or share user data? | No |
| Is all user data encrypted in transit? | Not applicable — the app has no internet permission and does not transmit user data |
| Can users request deletion? | Not applicable — the app does not collect data off the device. Uninstalling removes local bubble preferences |
| Account creation | No accounts |
| Ads | No |
| Data types collected | None. Photos, videos, captions and screen frames are processed on device and are not collected by ClariFi |
| Approximate / precise location | Not collected |
| Personal info, financial, health, messages, audio | Not collected |
| Photos and videos | Not collected. The user selects a file or approves one screen frame; analysis stays on the phone |
| App activity, app info and performance, device IDs | Not collected |
| Data shared with third parties | No |
| Independent security review | No |

The marketing site waitlist and Android beta form are separate from the app. If Play asks about the privacy policy, the policy page covers both.

## 6. Content rating notes

Complete the IARC questionnaire in Play Console.

- Violence, sexuality, language, controlled substances: none in the app
- User-generated content: the app does not host a feed or social graph. Users can inspect their own files and whatever is on screen when they approve a capture. There is no sharing of results to other users
- Digital purchases: none
- Location sharing: none
- Expected rating: Everyone / PEGI 3, unless the questionnaire flags unrestricted web access. ClariFi does not include a browser. The privacy policy opens in the system browser

If a captured screen happens to show mature content from another app, that content is not distributed by ClariFi.

## 7. Foreground service declarations

Play Console → App content → Foreground service permissions. Declare both types. Upload an unlisted demo video a reviewer can open while signed out.

### specialUse — overlay bubble (`OverlayService`)

**Manifest subtype:** User-activated persistent floating button for on-demand AI disclosure checks

**Use case:** Other / special use. A user-started floating button that stays visible over other apps so the user can request one on-demand check. No other FGS type covers a persistent overlay control.

**Description:**

```
ClariFi shows a floating monocle only after the user turns on the floating button and grants Display over other apps. The overlay is a button. It does not read the screen, tap inside other apps, or capture anything by itself. A persistent notification stays visible while the button is on. The user can drag the button, change its visibility, drop it on the dismiss target, or turn it off in ClariFi.
```

**If the task is deferred:** The monocle would not appear when the user asked for it, so they could not start a check while looking at another app.

**If the task is interrupted:** The button disappears until the user opens ClariFi and turns it on again. No capture continues.

### mediaProjection — one-frame screen check (`CaptureService`)

**Use case:** Media or content projection with the MediaProjection API. ClariFi captures one frame after the system consent dialog, then stops.

**Description:**

```
When the user taps the monocle, Android shows the screen-capture consent dialog. If the user approves, ClariFi starts a short mediaProjection foreground service, reads a single frame, ends the projection, and analyses that frame on the device. If the user cancels, nothing is captured. ClariFi does not record video, stream the screen, or capture in the background.
```

**If the task is deferred:** The one-frame check would miss the post the user is looking at.

**If the task is interrupted:** The check stops, the user sees an error, and they can try again. No further frames are taken.

### Demo video shot list

Record on a real phone, one take, under two minutes. Show:

1. Open ClariFi. Show the home screen and the floating-button switch.
2. Turn the floating button on. Show the overlay permission if it appears, then the monocle.
3. Pull down the notification shade: “ClariFi bubble is active”.
4. Open another app (a sample feed or photo). Show the monocle still visible.
5. Tap the monocle. Show Android’s screen-capture consent dialog.
6. Approve. Show the brief “ClariFi screen check” notification, then the result panel.
7. Tap the monocle again and cancel consent. Show that nothing is captured.
8. Return to ClariFi, turn the floating button off, and show the notification gone.

Upload as unlisted YouTube (or another link that opens signed-out). Paste the same URL into both FGS declarations if Play allows one video that covers both features; otherwise record two short clips from the same session.

## 8. Other Play Console declarations

- **Ads:** No
- **News app:** No
- **COVID / health:** No
- **Government:** No
- **Financial features:** No
- **Target audience:** 18+ is the safer closed-test choice for a solo first upload; the app is not designed for children
- **Photo and video permissions:** ClariFi uses the system photo picker, not `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`. If Play asks, say the app does not request broad media access
- **SYSTEM_ALERT_WINDOW:** Used only for the user-started floating button. Explain that in the permission declaration if Play asks
- **QUERY_ALL_PACKAGES:** not requested

## 9. Closed track checklist

1. Create a Play Console developer account if you do not already have one, and complete identity verification.
2. Create app → ClariFi → App → default language English (United States) → App → Free.
3. Dashboard: set privacy policy URL to `https://getclarifi.vercel.app/privacy`.
4. Store listing: paste the draft above, upload icon, feature graphic, and phone screenshots.
5. Store settings: category Tools, contact email, no ads.
6. App content: privacy policy, ads, content rating, target audience, news, COVID, data safety, government apps, financial features, foreground service declaration, and any overlay permission form Play shows.
7. Create a Google Group and add tester Gmail addresses. Closed testing for a new personal account currently needs testers opted in for 14 days; confirm the current Play Console requirement when you create the track.
8. Testing → Closed testing → Create track (for example `closed-testers`).
9. Countries: start with the countries where your testers live.
10. Testers: add the Google Group. Copy the opt-in link.
11. Create a release on the closed track. Upload `app-release.aab` signed with your upload key. Play App Signing: let Google manage the app signing key and keep your upload key.
12. Release notes: `First closed test. On-device checks for a chosen file, pasted text, or one approved screen frame. ClariFi shows evidence, not proof.`
13. Review and roll out to the closed track only. Do not promote to production.
14. Paste the Google Group URL and Play opt-in URL into `site/android-beta/index.html` (`GOOGLE_GROUP_URL` and `PLAY_OPT_IN_URL`), then deploy the site when you are ready.
15. Install from the opt-in link on a real phone. Repeat the phone acceptance list in `android/README.md`, including airplane mode, overlay, cancel-on-consent, and the privacy policy link.

## 10. What this repository does not do

- It does not create your upload key or GitHub secrets.
- It does not upload to Play or deploy the website.
- It does not run a 16 KB emulator (this environment has no KVM). Alignment of bundled `.so` files is checked from the AAB after `bundleRelease`.
