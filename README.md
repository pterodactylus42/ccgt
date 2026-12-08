# Confident Chromatic Gradient Tuner (ccgt)

**Confident Chromatic Gradient Tuner** (ccgt) is an ad-free, functional, and intuitive tuner for musical instruments. Originally inspired by console curses guitar tuners and the pioneering audio works of Bjørn Roche, this app brings powerful and accurate pitch detection directly to your device.

[![Get it on F-Droid](https://f-droid.org/badge/get-it-on.png)](https://f-droid.org/en/packages/de.fff.ccgt/)

## ✨ Features

* **Ad-Free:** Enjoy a completely uninterrupted tuning experience with no advertisements.
* **Multiple Designs:** Choose your preferred tuning interface:
  * Classic Needle View
  * Pitch Histogram
  * Spectrum Viewer
  * Console View of the Pitch
* **Original v1.53 View:** Long-press the tuning fork on the main screen to open a faithful recreation of the classic black ccgt console, complete with live spectrum, ASCII pitch history, and calibration controls. Long-press the `ccgt` title or press Back to return.
* **Customizable Reference:** Easily adjust the A4 reference frequency in the settings. Convenient presets for **440 Hz** and **442 Hz** are included.
* **Noise-Resistant:** The app combines **DeepFilterNet** neural noise suppression with previously learned instrument profiles to maintain stable and accurate tuning in noisy environments.
* **Adjustable Noise Attenuation:** Tune DeepFilterNet from **5% to 30% in 5% steps** in the settings to balance background-noise removal against natural instrument detail.
* **Privacy-First:** Microphone audio is processed on-device and is never recorded or transmitted. Learned instrument profiles are processed and stored locally and are automatically deleted as soon as you close the app.

## 🔧 Technical Details

Instead of relying solely on standard FFT (Fast Fourier Transform) methods, this tuner utilizes the highly accurate **YIN pitch detection algorithm**. Before pitch detection, microphone audio is captured at 48 kHz and denoised with **DeepFilterNet** via the AndroidDeepFilterNet library; other capture rates fall back to unfiltered audio. The noise attenuation is adjustable in Settings from **5% to 30% in 5% steps** (default **10%**). In addition, profiles of the user's instrument are learned and used to reconstruct noisy samples.

### 🙏 Credits & Acknowledgments
* **Bjørn Roche:** This tuner originated from some of his early works, which inspired the initial journey into coding audio processing.
* **DeepFilterNet / AndroidDeepFilterNet:** Neural noise suppression used to clean incoming audio before pitch detection.

## 🛠️ Build and Install

This is an Android application built with **Kotlin** and Gradle (Kotlin DSL).

### Prerequisites
* Android Studio (Latest stable version recommended)
* Java Development Kit (JDK) 17 or higher

### Building from Source
1. Clone the repository:
   ```bash
   git clone https://github.com/pterodactylus42/ccgt.git
   ```
2. Open the project directory in Android Studio.
3. Allow Gradle to sync the project dependencies.
4. Build and run the project on your connected device or emulator.

### Tests
* Unit tests: `./gradlew test`
* Instrumented tests (requires a connected device or emulator): `./gradlew connectedAndroidTest`

## Documentation

* Architecture overview: [doc/arc42.md](doc/arc42.md)
* Audio pipeline design: [doc/audioPipeline.md](doc/audioPipeline.md)

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

Permissions of this strong copyleft license are conditioned on making available the complete source code of licensed works and modifications, which include larger works employing a licensed work, under the same license. Copyright and licence notices must be preserved. Contributors provide an express grant of patent rights.

See the [LICENSE](LICENSE) file for the full legal text.

---

*Greetings, and don't forget to play your guitar!* 🎸
