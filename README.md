# StudyPulse (Class 1–12 Android App)

StudyPulse is a full Android study application built with Kotlin, Jetpack Compose, Material Design 3, Firebase Firestore, Credential Manager Google Sign-In, and Firebase AI Logic (Gemini).

## Included Features
- **Class 1–12 Personalization**: Grade-level and subject customization, study mode preferences, and personalized AI study plans.
- **Flashcards & Spaced Repetition**: Create decks manually or generate decks with AI, track mastery, and ask the AI tutor directly from any card.
- **Adaptive Quizzes**: Pulls from your Firestore question bank and AI generator with dynamic difficulty scaling and immediate feedback.
- **AI Tutor Chat**: Streaming conversational tutor tailored to your class level, subjects, and weak topics.
- **Progress Analytics**: Interactive charts for quiz trends, subject mastery, and difficulty breakdown.
- **Group Study Sessions**: Real-time collaborative study rooms and shared flashcards.

## Pushing the Full App to GitHub & Downloading the APK

### 1. Push to GitHub from Google AI Studio
1. Open the **Settings** menu in AI Studio.
2. Select **Push to GitHub** to upload this entire Android project (source code, Gradle setup, Firebase config, and GitHub Actions workflow) to your GitHub repository.
   *(You can also download an APK/AAB or project ZIP directly from the same AI Studio **Settings** menu.)*

### 2. Automatic APK Downloads on GitHub
Once pushed to GitHub, `.github/workflows/android-apk.yml` automatically builds the full app and makes the APK available to download:
- **GitHub Releases (`latest` or `v*` tags)**: Every push to `main` / `master` (and every `v*` tag) publishes `StudyPulse-debug.apk` directly on your repository's **Releases** page.
- **GitHub Actions Artifacts**: Every workflow run under the **Actions** tab also uploads `StudyPulse-APK`.

### 3. Opening Locally in Android Studio
Clone your GitHub repository and open the root folder in Android Studio. Gradle (`9.3.1` via `gradle/wrapper/gradle-wrapper.properties`) and `app/google-services.json` are already included in the repository.

### 4. Optional: Signed Release APK on GitHub
To also build `StudyPulse-release.apk` in GitHub Actions, add these **Repository Secrets** in GitHub (**Settings -> Secrets and variables -> Actions**):
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore (with key alias `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
