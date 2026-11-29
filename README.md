# Confident Chromatic Gradient Tuner (ccgt)

**Confident Chromatic Gradient Tuner** (ccgt) is an ad-free, functional, and intuitive tuner for musical instruments. Originally inspired by console curses guitar tuners and the pioneering audio works of Bjørn Roche, this app brings powerful and accurate pitch detection directly to your device.

## ✨ Features

* **Ad-Free:** Enjoy a completely uninterrupted tuning experience with no advertisements.
* **Multiple Designs:** Choose your preferred tuning interface from three distinct views:
  * Classic Needle View
  * Fluid Gradient Display
  * Console View of the Pitch (legacy)
* **Customizable Reference:** Easily adjust the A4 reference frequency in the settings. Convenient presets for **440 Hz** and **442 Hz** are included.
* **Noise-Resistant:** Struggling to tune in a loud environment? The app utilizes previously learned profiles of your instrument to maintain stable and accurate tuning even with background noise.
* **Privacy-First:** All learned instrument profiles are processed and stored locally. To ensure your privacy, these profiles are automatically deleted as soon as you close the app.

## 🔧 Technical Details

Instead of relying solely on standard FFT (Fast Fourier Transform) methods, this tuner utilizes the highly accurate **YIN pitch detection algorithm**. Before pitch detection, microphone audio is captured at 48 kHz and denoised with **DeepFilterNet** via the AndroidDeepFilterNet library (other capture rates fall back to unfiltered audio). Moreover profiles of the users instrument are learned and used for reconstruction of noisy samples.

### 🙏 Credits & Acknowledgments
* **Bjørn Roche:** This tuner originated from some of his early works, which inspired the initial journey into coding audio processing.
* **DeepFilterNet / AndroidDeepFilterNet:** Neural noise suppression used to clean incoming audio before pitch detection.

## 🛠️ Build and Install

This is an Android application built with Java and Gradle (Kotlin DSL).

### Prerequisites
* Android Studio (Latest stable version recommended)
* Java Development Kit (JDK) 11 or higher

### Building from Source
1. Clone the repository:
   ```bash
   git clone https://github.com/pterodactylus42/ccgt.git
   ```
2. Open the project directory in Android Studio.
3. Allow Gradle to sync the project dependencies.
4. Build and run the project on your connected device or emulator.

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

Permissions of this strong copyleft license are conditioned on making available the complete source code of licensed works and modifications, which include larger works employing a licensed work, under the same license. Copyright and licence notices must be preserved. Contributors provide an express grant of patent rights.

See the [LICENSE](LICENSE) file for the full legal text.

---

*Greetings, and don't forget to play your guitar!* 🎸
