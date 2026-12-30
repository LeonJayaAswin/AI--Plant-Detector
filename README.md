# LeafLens 1.10 for Android 9+

Install LeafLens.apk and tap Take a photo or Choose from gallery. Tap the plant in the preview to zoom if needed, then choose Identify online or Scan on this phone. No account, API key or model download is needed. This is a debug-signed personal build.

## Live scan

Choose Live scan and grant camera access. Aim at one plant and hold steady until the name appears above the preview. Tap its box or name to open the multilingual profile and speech. Continue live scan returns to the camera. If the phone is unsure, tap for a review of the current view. Auto Gemini starts off. Tap Auto Gemini and confirm once to enable it. The app remembers your choice on this device across scans and restarts. Tap Auto Gemini again to keep future scans local. After local identification fails for a detected box and the view remains stable for 1.4 seconds, the app sends one frame and a close-up to Google via Firebase. The name appears automatically. Keep the plant in view until the answer appears. Leaving the camera stops scanning. Reopening it restores your saved setting. An already sent request cannot be recalled. Google may retain or review images on the free tier. Avoid people and private details.

Up to three automatic requests can start per camera session, spaced at least 20 seconds apart. The app compares thumbnails to reuse results and avoid showing an answer after moving to another plant. These comparisons are approximate. Moving the camera significantly can count as a different view, and similar views may share a result. An unavailable service pauses automatic requests for that session. Manual scans and chat have separate controls and share the project's free quota. No automatic requests are sent for a blank view, a view with no detected box, or an accepted local match. BioCLIP is always manual. Details can fetch a Wikipedia summary by name. Live frames are held in memory, without saving a gallery photo.

The scanner uses CameraX 1.5.2 and [Google EfficientDet Lite0](https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/android/lite-model_efficientdet_lite0_detection_metadata_1.tflite) with the bundled COCO label map for potted plants, plus an approximate foliage box and the existing plant classifiers. The focus area can include background or unrelated green objects. A stable view allows additional local comparisons for close or uncertain subjects. This is a single-subject scanner. It cannot reliably track multiple plants, separate intertwined leaves or recognize every species.

See [1.10 preference and live replay results](tests/live-1.10-results.txt). For a fresh test install, run instrumentation modes pref-enable, pref-restart, pref-disabled and pref-enable in separate processes. Then run weather to replay the six public images from tests/photos.txt listed in the results. This mode uses the saved preference and can send unresolved public frames to Google.

The assist-local test uses a private.jpg fixture and a mock scanner. The assist test replays the same image through local scanning and an unbound live view with the real Gemini provider. It transmits the fixture to Google. Use only an approved photo of golden pothos, stored temporarily in build/qa/photos for the test package.

Run the instrumentation test with camera permission granted and `-e mode live`. It opens the camera, passes repeated public fixture frames through the detector, checks a blank frame, and simulates a box tap. See [emulator results](tests/live-results.txt).

## Gemini with Firebase

1. In the [Firebase console](https://console.firebase.google.com/) create a project on Spark. Leave billing unlinked. The supplied Android registration uses `leaf.lens`. This installs separately from `garden.leaflens` builds. If both registrations are present in the JSON the build prefers the original `garden.leaflens` identity.
2. Open Firebase AI Logic, choose Get started and select Gemini Developer API. Finish the wizard in the same project. Never copy a Gemini secret or service account file into this app.
3. In Project settings → General → Your apps, download the Android `google-services.json` to the folder containing build.gradle. This file is git-ignored. Run `./build.ps1` and install LeafLens.apk. For development without Firebase use `./build.ps1 -AllowUnconfigured`. That writes build/LeafLens-local.apk with the Gemini buttons hidden.
4. For distribution use a release signing key, register the release SHA-256 certificate with Play Integrity in App Check and verify requests before enabling enforcement. A sideloaded debug APK on a plain Android emulator cannot attest as a Play release. Use a separate test project for emulator work if enforcement is active. The phone build installs Play Integrity. For the emulator only, use ./build.ps1 -EmulatorCheck and register the debug token privately under App Check → Apps → Manage debug tokens. Never distribute this test APK. Remove the token from App Check when finished. Use ./build.ps1 again to produce the phone APK.

**Identify with Gemini** sends a resized view and a shadow-corrected crop to Google through Firebase AI Logic. Only pixels are passed from the bitmap. The Gemini Developer API free tier has quotas and may use content for product improvement. Avoid sending private data. The scanner checks for a scientific binomial and four language scripts and compares the suggestion against the phone classifier. Matching labels can still be wrong. The Google service is separate from BioCLIP and failures never forward photos to another provider automatically. See [Firebase pricing](https://firebase.google.com/docs/ai-logic/pricing).

**Ask Gemini** sends only the current question, selected language and tentative species name. Each question is independent. The offline guide remains available.

**Try BioCLIP instead** (Identify online in local builds) sends a resized JPEG, stripped of original file metadata, to the public [Imageomics BioCLIP 2 demo on Hugging Face](https://huggingface.co/spaces/imageomics/bioclip-2-demo). Avoid photos containing faces or private details. This is an external service, and its operators may process or retain uploaded images. Cancel stops waiting and cannot recall a photo already sent. The free endpoint worked without a key in the tests, but availability, limits and response times depend on the host.

The app cross-checks the prediction with a local model. Ambiguous photos can trigger a second online request using a closer view with lifted shadows. The app checks surviving foliage and looks for species-level candidates. A weak match can prompt a retry. Treat possible matches as suggestions and check the alternatives.

**Compare indoor vines** keeps the photo on the phone and limits the comparison to nine climbing or trailing plants. Use it only when you already know the plant is an indoor vine. Include surviving leaves even if most of the vine is dry. An unrelated plant can still resemble one of the nine. The wider local reference index covers 25 species.

**Scan on this phone** keeps the image on the device. The on-device classifier compares three centre crops and nine overlapping tiles at several exposures, with channel correction and mirror checks, with 2,101 plant labels and a non-plant class. It can misidentify unsupported species and non-plants. The score and margin filters are heuristic. For dried plants include remaining leaves and flowers. At night use a lamp or flash. Brightening cannot recover missing detail.

After a scan LeafLens automatically loads an online Wikipedia introduction for the selected language when available. Requests disclose the botanical name, language and normal connection metadata to Wikimedia. Wikipedia article text is credited in the app and licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Article availability and quality vary by language.

Each of the 2,101 local plant labels has a built-in profile in English, Tamil, Telugu and Hindi. Profiles use localized templates with scientific names retained. They give family, growth form, biome and up to five native regions where available, plus identification notes. A scientific synonym may appear in the profile. Fourteen moss, liverwort and algae labels have shorter group descriptions. Profiles are generated from records and editorial notes, without individual botanical or translation review.

For online matches outside the built-in set, a short localized family or group note and any available Wikipedia introduction are shown.

Listen uses the selected Android text-to-speech engine. Install the required voices through Android settings if needed. The system speech engine may process text online. [eSpeak NG](https://github.com/espeak-ng/espeak-ng/releases/tag/1.52.0) was used for emulator tests and is not bundled.

The offline guide uses local keyword matching for water, light, dry or yellow leaves and the current result. Offline questions stay local. Home clears the current result and chat.

## Build and sources

Run ./build.ps1 in PowerShell with JDK 17 and Gradle 9.1.0 on PATH or the Unity Gradle fallback. The first build downloads Android and Firebase dependencies into build/gradle-cache. Use ANDROID_HOME with platform android-36 and build tools 36.0.0 or the local Unity SDK fallback. Retain local.jks for updates. The build uses the included Java jars and native libraries for arm64-v8a, armeabi-v7a and x86_64.

* Google AIY vision classifier plants V1, TFLite version 3 and embedded English labels, Apache 2.0. https://www.kaggle.com/models/google/aiy/tfLite/vision-classifier-plants-v1/3
* TensorFlow Lite and TensorFlow Lite API 2.14.0, Apache 2.0. https://repo.maven.apache.org/maven2/org/tensorflow/
* License in assets/LICENSE-TFLite.

* Royal Botanic Gardens, Kew. [World Checklist of Vascular Plants](https://sftp.kew.org/pub/data-repositories/WCVP/), June 2026 download. Adapted under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). The build includes selected fields and regional summaries translated into four languages. To regenerate, put wcvp.zip in build/qa, then run python tools/profiles.py followed by python tools/describe.py. Names use accepted records where available, with spelling normalization and species-level fallbacks for some infraspecific labels.

* [DINOv2 Small Q4](https://huggingface.co/onnx-community/dinov2-small) from [Meta DINOv2](https://huggingface.co/facebook/dinov2-small), Apache 2.0. Microsoft ONNX Runtime Android 1.22.0, MIT. See the licenses and notices in assets.
* The index uses 226 CC0 iNaturalist photos listed in [reference sources](tools/reference-sources.tsv). To regenerate it with NumPy, Pillow and ONNX Runtime installed, run python tools/reference_index.py. The script caches the public images in build/qa/ref. Only feature vectors and labels are packaged for comparison.

## Gemini checks

Rebuild tests with ./tests/build.ps1 after the app so the test package targets the installed application ID. The instrumentation option `-e mode prepare` creates Gemini image inputs on the emulator and exercises the parser using fixture responses. No image is uploaded in this mode. The option `-e mode gemini` makes live Google requests for every JPG in build/qa/photos, including private.jpg if present. Only use images approved for Google processing. Test photos are packaged in the separate test APK only. Remove it after testing.

## Online verification

[Version 1.6 emulator results](tests/final-species-results.txt) include public online examples and separate on-device vine tests. The supplied damaged vine was used during development and is excluded from the reference index and public test set.


The online test requires connectivity and sends the public Wikimedia fixtures to BioCLIP. Run the instrumentation procedure below with `-e mode online` before the test component. The log records the displayed result and whether the phone model and BioCLIP agree. The photo set is small and was used for development.

See [version 1.5 test log](tests/online-results.txt). Android 9 x86_64, live BioCLIP 2 requests without credentials. Species and broader suggestions are separate counts. A comparison button is not a species determination.

| Input | Species | Genus or family | Retry |
|---|---:|---:|---:|
| Ordinary plant photos | 3 | 2 | 0 |
| Nighttime photos | 1 | 4 | 1 |
| Dried plant photos | 1 | 3 | 2 |
| Illustration | 0 | 1 | 0 |
| Unrelated photos | 0 | 0 | 3 |

The night and dried sunflower close-ups also passed the gallery UI flow. Results from the public endpoint can vary. This run checked gallery selection and recognition, not physical camera hardware. Prior speech results below refer to the earlier build.

## Version 1.3 Android verification

Tested with an Android 9 Google APIs x86_64 virtual device and eSpeak NG 1.52.0. The development set uses Wikimedia file titles as references. It is small, includes several landscape shots and was used to tune the filters. Results do not predict general accuracy. Dry or dormant appearance alone cannot confirm death.

* Build LeafLens with ./build.ps1. Save the test URLs from tests/photos.txt under build/qa/photos with the indicated names plus .jpg. Run ./tests/build.ps1. Install LeafLens.apk and build/check/app.apk on the emulator and run adb shell am instrument -w garden.leaflens.tests/garden.leaflens.Check. Read adb logcat -d -s LeafCheck:I for results.
* The Android test loads test images from its own APK, calls the production classifier, opens the result screen, and exercises speech. It checks playback completion and sample amplitudes of separately synthesized WAV files. It also requests mango articles in all four languages. It does not simulate the physical camera or assess pronunciation.
* Compile tests/LanguageCheck.java against build/classes, libs/* and android.jar and run garden.leaflens.LanguageCheck. The check covers row alignment, script, length and locales for all 8,404 profiles.
* tests/photos.py preserves the older 1.2 desktop approximation for comparison. Use the instrumentation test for current results.

### Results for 1.3

See [emulator results](tests/emulator-results.txt). Playback completed and WAV peaks were nonzero in all four languages using the scanned mango profile at 1.65x speech rate. The earlier short example also passed at normal speed. After a final change to reject unstable image matches, the photo and article tests were rerun. Speech code was unchanged. The gallery flow was checked separately with the night hibiscus photo.

| Set | Matched reference | Retry |
|---|---:|---:|
| Ordinary plant photos | 5 | 0 |
| Nighttime plant photos | 3 | 3 |
| Dried or dead plants | 1 | 5 |
| Botanical illustration | 0 | 1 |
| Unrelated photos | 0 | 3 |

Both original night sunflower photos still need a retry. The three nighttime matches were hibiscus and two dandelion photos. The only dry match was a close sunflower image. Some labels identify only the plant group, so a matching reference does not confirm the exact species. These examples were used during development.
