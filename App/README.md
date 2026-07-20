# SMART-BP Demo App

An Android demo application that uses the SMART-BP model to automatically transcribe blood pressure readings from a photo of a BP monitor display.

The app captures an image of the monitor, runs on-device inference via [Chaquopy](https://chaquo.com/chaquopy/) (Python-for-Android), and displays the detected SBP (systolic) / DBP (diastolic) / HR (heart rate) values.

---

## App Flow

```
CameraIntro → TakePhoto → Review → (loop back to CameraIntro)
```

<img width="216" height="480" alt="image" src="https://github.com/user-attachments/assets/9c9a5773-28a9-44fc-9799-6b10bbc0b028" /> 
<img width="216" height="480" alt="image" src="https://github.com/user-attachments/assets/05496c04-4213-4dd8-b66e-46e9fa36164a" />
<img width="216" height="480" alt="image" src="https://github.com/user-attachments/assets/7ef5534e-90dd-4132-b162-bd23b6997b3d" />
<img width="216" height="480" alt="image" src="https://github.com/user-attachments/assets/515af21f-579c-4fca-bccd-9205bd35b719" />

https://github.com/user-attachments/assets/4da91f32-c084-4492-8303-ddad071ba2ab



1. **CameraIntro** — Select a BP monitor frame overlay to guide taking a high quality image; **choosing a certain frame will not affect the input of the model**. Then tap the camera icon.
2. **TakePhoto** — Align the monitor in the camera view and tap the camera icon to capture the photo. The image is saved to the phone's storage and inference runs in a background thread. If any value cannot be detected, a retake is offered (**up to 3 times**); after that the app moves on regardless.
3. **Review** — The captured photo is shown with the transcribed SBP / DBP / HR values. Undetected values are shown as "Number could not be detected" and logged as `NaN` in the [CSV file](#data-storage). Tap the restart icon to return to the start.

---

## Prerequisites

| Tool | Version |
|------|---------|
| Android Studio | Hedgehog or newer |
| Android SDK | API 34+ (minSdk 34, compileSdk 36) |
| NDK | r25 or newer |
| Python | 3.8.x (for Chaquopy build step — see below) |
| Chaquopy | 16.1.0 |

---

## Building

### 1. Set the Chaquopy build Python path

Chaquopy requires a Python 3.8 interpreter on your host machine to package the Python environment. Open `app/build.gradle` and set `buildPython` inside the `python {}` block:

```groovy
python {
    version "3.8"
    buildPython "/path/to/your/python3.8"  // <-- edit this line
    pip {
        install "numpy"
        install "opencv-python"
        install "torch"
        install "torchvision"
        install "tflite-runtime"
    }
}
```

You can use `which python3.8` (or `pyenv which python3.8` if using pyenv) to find the path.

> **Note:** Chaquopy requires a commercial license for production use. A free evaluation license is available for personal and educational projects. See [chaquo.com/chaquopy](https://chaquo.com/chaquopy/).

### 2. Build and run

Open the project in Android Studio and click **Run**, or build from the command line:

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

### 3. Release signing (optional)

Create a `keystore.properties` file in the project root (this file is git-ignored):

```properties
storeFile=/path/to/your.jks
storePassword=yourStorePassword
keyAlias=yourKeyAlias
keyPassword=yourKeyPassword
```

Then uncomment `signingConfig signingConfigs.release` in the `release` build type in `app/build.gradle`.

---

## Project Structure

```
app/src/main/
├── java/com/ibme/bptranscriptiondemoapp/
│   ├── BpTranscriptionDemoApp.java   # Application class; starts Python runtime
│   ├── CameraIntro.java              # Launcher: frame selection screen
│   ├── TakePhoto.java                # Camera capture + SMART-BP inference
│   ├── Review.java                   # Results display
│   ├── BaseActivity.java             # Shared lifecycle helpers
│   ├── BaseCameraActivity.java       # Camera setup, image save, CSV logging, retake logic
│   ├── BaseCameraSetupActivity.java  # Frame overlay selection UI
│   ├── BaseReviewActivity.java       # Image display and result formatting
│   ├── CameraPreview.java            # SurfaceView camera preview
│   └── utils/
│       ├── Constants.java            # App-wide constants (paths, Intent extras, filenames, retake limit)
│       └── Utils.java                # Bitmap decode, screen dimension helpers
└── python/
    ├── SMART-BP_float16.tflite       # SMART-BP TFLite model (float16)
    └── SMART-BP_tflite.py            # SMART-BP TFLite inference (Chaquopy)
```

## Data Storage

All output is saved to the device's public Documents folder:

```
Documents/SMART-BP_demo_app/
├── original_bp_image_<timestamp_ms>.jpg        # Raw captured image
├── transcribed_bp_image_<timestamp_ms>.jpg     # SMART-BP annotated image
└── bp_transcription.csv                        # Session log
```

The CSV is created on the first successful capture and appended to on each subsequent one. Its columns are:

| Column | Description |
|--------|-------------|
| `timestamp_ms` | Unix timestamp (ms) of the capture |
| `sbp` | Detected systolic value, or `NaN` if not detected |
| `dbp` | Detected diastolic value, or `NaN` if not detected |
| `hr` | Detected heart rate value, or `NaN` if not detected |
| `file_name` | Filename of the corresponding raw image |

---

## Permissions

| Permission | Why needed |
|-----------|------------|
| `CAMERA` | Capture BP monitor photos |
| `READ/WRITE_EXTERNAL_STORAGE` | Save captured images and inference logs |
| `MANAGE_EXTERNAL_STORAGE` | Required on Android 11+ for session folder access |
| `READ_MEDIA_IMAGES` | Android 13+ scoped storage |
| `INTERNET` | Required by Chaquopy package download at build time |

---

## Third-Party Libraries

| Library | License                          |
|--------|----------------------------------|
| [Chaquopy](https://chaquo.com/chaquopy/) | Commercial (free for evaluation) |
| [Glide](https://github.com/bumptech/glide) | BSD / Apache 2.0                 |
| [AndroidX / Material](https://developer.android.com/jetpack) | Apache 2.0                       |
| [YOLOv8 (Ultralytics)](https://github.com/ultralytics/ultralytics) | AGPL-3.0                         |
| [tflite-runtime](https://www.tensorflow.org/lite) | Apache 2.0                       |
| [NumPy](https://numpy.org/) | BSD-3-Clause                     |
| [OpenCV (opencv-python)](https://github.com/opencv/opencv-python) | Apache 2.0                       |
| [PyTorch](https://pytorch.org/) | BSD-3-Clause                     |
| [torchvision](https://github.com/pytorch/vision) | BSD-3-Clause                     |

---

## License

This repository is released under the GNU Affero General Public License v3.0 (AGPL-3.0).

See the [LICENSE](../LICENSE) file for details.

## Commercial Licensing

This repository contains software and model weights derived from or trained using the Ultralytics YOLOv8 framework.

Commercial users should be aware that use of this repository may require licenses from both:

1. Ultralytics (YOLOv8)
2. The authors of this repository

Ultralytics licensing information is available at: https://www.ultralytics.com/license

For commercial licensing of this repository, dataset, model weights, or related intellectual property, please contact: gari@gatech.edu

---

## References

The design and structural backend of this app were adapted from the following research:

1. Katebi N, Bremer W, Nguyen T, Phan D, Jeff J, Armstrong K, Phabian-Millbrook P, Platner M, Carroll K, Shoai B, Rohloff P, Boulet SL, Franklin CG, Clifford GD. Automated Image Transcription for Perinatal Blood Pressure Monitoring Using Mobile Health Technology. PLOS Digital Health 2024 October 2; 3 (10): p. e0000588.

2. Stroux L, Martinez B, Ixen EC, King N, Hall-Clifford R, Rohloff P, Clifford GD. An mHealth monitoring system for traditional birth attendant-led antenatal risk assessment in rural Guatemala. Journal of Medical Engineering & Technology 2016 November 16; 40 (7-8): pp. 356-371.

3. Martinez B, Hall-Clifford R, Coyote E, Stroux L, Valderrama CE, Aaron C, Francis A, Hendren C, Rohloff P, Clifford GD. Agile development of a smartphone app for perinatal monitoring in a resource-constrained setting. Journal of Health Informatics in Developing Countries 2017 April 30; 11 (1).

**Adapted by:** Sri Sravya Potluru

