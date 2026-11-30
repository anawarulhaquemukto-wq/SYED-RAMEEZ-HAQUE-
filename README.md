# StudyPulse (Class 1–12 Android App)

## Download StudyPulse APK on GitHub

Choose either **Assets** option below to download `StudyPulse.apk` onto your Android device:

1. **Direct Repository Assets Folder**: Open [`assets/StudyPulse.apk`](assets/StudyPulse.apk) (inside the [`assets/`](assets/) folder) and tap **Download raw file** (see [`assets/StudyPulse.apk.sha256`](assets/StudyPulse.apk.sha256) for SHA-256 verification).
2. **GitHub Releases -> Assets**: Open **Releases** on the right sidebar (`Download StudyPulse (latest)`), expand **Assets**, and tap **`StudyPulse.apk`**.
3. **GitHub Actions Build Artifact**: Open the **Actions** tab -> latest **Download StudyPulse APK** workflow run -> **Download-StudyPulse-APK**.

### Installing on Android
1. Download `StudyPulse.apk` using any option above.
2. Open the APK file on your Android phone and allow **Install unknown apps** if prompted.

---

StudyPulse is a full Android study application built with Kotlin, Jetpack Compose, Material Design 3, Firebase Firestore, Credential Manager Google Sign-In, Jetpack DataStore, Firebase App Check, and Firebase AI Logic (Gemini).

## Included Features
- **Class 1–12 Personalization**: Dedicated grade (Class 1–12) and subject preferences screen synced to Cloud Firestore, with study mode and daily goal settings.
- **Real-Time Daily Streak Counter & Subject Filtering**: Live dashboard streak tracker with animated flame, 7-day completion strip, daily study goal progress bar, and per-subject analytics & streak filtering.
- **Global Light & Night Dark Theme**: Persistent one-tap theme toggle across every screen for comfortable daylight or late-night study sessions.
- **SM-2 Spaced-Repetition Flashcards**: Create decks manually or generate decks with AI, schedule reviews in Firestore (`reviewSchedules`) with ease factor and interval previews, track mastery, and ask the AI tutor from any card.
- **Adaptive Quizzes**: Pulls from your Firestore question bank and AI generator with dynamic difficulty scaling and immediate feedback.
- **Study Groups**: Collaborative Firestore study rooms with shared study notes, real-time group quiz challenges + scoreboard, shared flashcards, and synchronized timers.
- **Conversational AI Tutor Chatbot & Progress Analytics**: Streaming multi-turn study chatbot backed by Firebase AI Logic + App Check alongside interactive mastery charts.

## Pushing From Google AI Studio to GitHub
1. Open the **Settings** menu in AI Studio.
2. Click **Push to GitHub** to upload the full project (including `assets/StudyPulse.apk`) to your GitHub repository.
3. GitHub Actions (`.github/workflows/android-apk.yml`) also automatically rebuilds `StudyPulse.apk` on every push and attaches it under **Releases -> Assets**.

## Opening Locally in Android Studio
Clone your GitHub repository and open the root folder in Android Studio. Gradle (`9.3.1` via `gradle/wrapper/gradle-wrapper.properties`) and `app/google-services.json` are already included in the repository.

## Optional: Signed Release APK on GitHub
To also attach `StudyPulse-release.apk` under **Releases -> Assets**, add these **Repository Secrets** in GitHub (**Settings -> Secrets and variables -> Actions**):
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore (with key alias `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
