# StudyPulse (Class 1–12 Android App)

StudyPulse is an Android study companion built with Kotlin, Jetpack Compose, Material Design 3, Firebase Firestore, Credential Manager Google Sign-In, and Firebase AI Logic (Gemini).

## Downloading the Installable APK

### Option 1: Directly from Google AI Studio
1. Open the **Settings** menu in AI Studio.
2. Choose **Push to GitHub** to sync this repository to your GitHub account, or choose the **APK / AAB export** option in Settings to generate and download the package directly.

### Option 2: Automatically from GitHub (APK Releases & Artifacts)
This repository includes a GitHub Actions workflow (`.github/workflows/android-apk.yml`) that builds the installable `.apk` automatically:

- **GitHub Actions Artifact (every push to `main` / `master`):**
  1. Open your repository on GitHub and go to the **Actions** tab.
  2. Select the latest **Build and Release Android APK** run.
  3. Download **StudyPulse-APK** from **Artifacts** and extract `StudyPulse-debug.apk`.
- **GitHub Releases (direct `.apk` download link):**
  - Push a version tag (for example `git tag v1.0.0 && git push origin v1.0.0`), **or**
  - Go to **Actions -> Build and Release Android APK -> Run workflow** with **Publish APK as a downloadable GitHub Release** checked.
  - Anyone can then download the `.apk` directly from your repository's **Releases** page.

### Optional: Signed Release APK on GitHub
To also build `StudyPulse-release.apk` in GitHub Actions, add these **Repository Secrets** in GitHub (**Settings -> Secrets and variables -> Actions**):
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore (with key alias `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
