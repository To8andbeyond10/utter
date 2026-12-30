# ClariFi Android 0.2.0

ClariFi checks one item at a time. The Android photo picker accepts an image or a video. The floating monocle checks one screen frame after system consent. Pasting or sharing text works independently.

## Read the evidence

| Section | Scope | Limits |
| --- | --- | --- |
| Content Credentials | C2PA Android 0.1.2 reads and verifies the active embedded manifest of a selected file. Reports the SDK validation state and recognized creation, AI composite, digital capture or edit declarations. | Android 9+ and seekable supported files up to 256 MB. No online trust list, revocation lookup or remote manifest request. No custom trust anchors ship here. Expect valid signatures with unidentified signers. A signature binds a claim to a file and cannot establish whether a scene is true. |
| Visual analysis | Detectra v3 runs through ONNX Runtime on the phone. Each image uses a 384 px center crop after scaling the short edge to 440 px and ImageNet normalization. Video requests frames near 15%, 50% and 85% of duration. | The still-image detector samples appearance. It cannot verify a video, speech, face swaps or motion. Frames may repeat. Borders, compression, screen UI, art, recropping or a changed generator may skew results. |
| Text clues | Bundled ML Kit Latin OCR reads visible words, or the middle frame of a clip. English rules inspect at most 12,000 characters. A shared URL is skipped. | A clue may belong to a comment or another post. A copied label carries no verified provenance. |

The model output uses experimental display bands. Sigmoid values of at least 0.90 flag a sample, values at or below 0.10 show no strong pattern, and intermediate values remain inconclusive. These bands have not been calibrated for this app. Samples with a short side below 224 px or a failed read are excluded from the count. No combined authenticity score is computed.

## Privacy and control

The app requests no broad library access. The merged manifest removes internet and biometric permissions. ClariFi keeps the current summary and matched phrases in memory, with no scan history. Clear discards the result and suppresses late callbacks. It does not delete the source media or necessarily interrupt a decoding operation already in progress. The system picker may obtain a cloud-backed item from the user's media provider.

## Build

Keep the adjacent brand folder. Use JDK 17, Gradle 8.13, Android SDK 36, Python 3 and curl. The build downloads the SDK and model. Device checks do not download model files. Third-party notices are included in the assets.

```sh
cd android
gradle --no-daemon testDebugUnitTest assembleDebug
```

The test task includes a desktop ONNX runtime probe that executes the bundled graph on two different synthetic inputs. This verifies graph compatibility on the build host. It does not measure classification accuracy or exercise Android native libraries. The JVM tests cover caption examples, state transitions, report parsing and sample aggregation.

The repository workflow keeps the original artifact name. Extract app-debug.apk from the successful build of the desired commit. The shared public debug key is for testing only. Use a private signing identity for release.

Signed Play builds use `bundleRelease`. Configure `android/keystore.properties` or the `ANDROID_KEYSTORE_*` environment variables. The manual GitHub Actions workflow **ClariFi Android release AAB** builds a signed bundle from repository secrets. See [`PLAY_RELEASE.md`](PLAY_RELEASE.md) for the keytool command, secrets, store listing draft and closed-test checklist.

## Phone acceptance before release

1. Check a local photo, an original file with known signed provenance, an altered copy, a screenshot and a file with no credentials. Compare the original against a reference C2PA reader. Test in airplane mode.
2. Choose a short MP4. Verify the three sample times and midpoint caption. Check an unreadable file, short clip, low-resolution image and large video. Watch for memory pressure on repeated checks.
3. Check a post on screen and cancel the next prompt. Confirm the monocle returns, validation requires the original file, and closing or clearing cannot resurrect stale content. Drag the monocle to either side, set 10–100% visibility and drop on ✕.
4. Paste “This wasn’t made with AI”, share a link containing #AIArt, then share three distinct tags. Inspect the text section. Check rotation, large fonts, TalkBack, reduced motion and Android 8 fallback.
5. Benchmark a labeled set of original photos, artwork, AI images and social reposts by platform. Report false positives, missed detections and inconclusive rates separately. Review dependency licenses, privacy disclosures, foreground-service permissions, ABI compatibility and private release signing before distribution.

## Upstream references

- [C2PA Android](https://github.com/contentauth/c2pa-android/releases/tag/0.1.2)
- [Detectra model and preprocessing](https://huggingface.co/TensorFold/detectra-v1)
- [ONNX Runtime](https://github.com/microsoft/onnxruntime/tree/v1.23.2)
