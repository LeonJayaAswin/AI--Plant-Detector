# LeafLens 1.3 for Android 9+

Install LeafLens.apk and tap Take a photo or Choose from gallery. Centre one plant, check the preview and tap Identify plant. No account, API key or model download is needed. This is a debug-signed personal build.

The on-device classifier compares three centre crops and nine overlapping tiles at several exposures, with channel correction and mirror checks, with 2,101 plant labels and a non-plant class. It can misidentify unsupported species and non-plants. The score and margin filters are heuristic. For dried plants include remaining leaves and flowers. At night use a lamp or flash. Brightening cannot recover missing detail.

After a scan LeafLens automatically loads an online Wikipedia introduction for the selected language when available. Requests disclose the botanical name, language and normal connection metadata to Wikimedia. Photos stay on the phone. Wikipedia article text is credited in the app and licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Article availability and quality vary by language.

Each of the 2,101 plant labels has a built-in profile in English, Tamil, Telugu and Hindi. Profiles use localized templates with scientific names retained. They give family, growth form, biome and up to five native regions where available, plus identification notes. A scientific synonym may appear in the profile. Fourteen moss, liverwort and algae labels have shorter group descriptions. Profiles are generated from records and editorial notes, without individual botanical or translation review.

Listen uses the selected Android text-to-speech engine. Install the required voices through Android settings if needed. The system speech engine may process text online. [eSpeak NG](https://github.com/espeak-ng/espeak-ng/releases/tag/1.52.0) was used for emulator tests and is not bundled.

Chat uses local keyword matching for water, light, dry or yellow leaves and the current result. It does not use a generative service. Photos and chat stay local. Home clears the current result and chat.

## Build and sources

Run ./build.ps1 in PowerShell with JDK 17 on PATH. Use ANDROID_HOME with platform android-36 and build tools 36.0.0 or the local Unity SDK fallback. Retain local.jks for updates. The build uses the included Java jars and native libraries for arm64-v8a, armeabi-v7a and x86_64.

* Google AIY vision classifier plants V1, TFLite version 3 and embedded English labels, Apache 2.0. https://www.kaggle.com/models/google/aiy/tfLite/vision-classifier-plants-v1/3
* TensorFlow Lite and TensorFlow Lite API 2.14.0, Apache 2.0. https://repo.maven.apache.org/maven2/org/tensorflow/
* License in assets/LICENSE-TFLite.

* Royal Botanic Gardens, Kew. [World Checklist of Vascular Plants](https://sftp.kew.org/pub/data-repositories/WCVP/), June 2026 download. Adapted under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). The build includes selected fields and regional summaries translated into four languages. To regenerate, put wcvp.zip in build/qa, then run python tools/profiles.py followed by python tools/describe.py. Names use accepted records where available, with spelling normalization and species-level fallbacks for some infraspecific labels.

## Android verification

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
