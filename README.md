# StudyPulse (Class 1–12 Android App)

> **Download the StudyPulse App (`StudyPulse.apk`)**
> 1. On this GitHub repository page, click **Releases** on the right sidebar (labeled **Download StudyPulse (latest)**).
> 2. Under **Assets**, tap **`StudyPulse.apk`** to download the Android installer directly to your phone or computer.
> 3. Alternatively, open the **Actions** tab -> latest **Download StudyPulse APK** run -> **Download-StudyPulse-APK**.

StudyPulse is a full Android study application built with Kotlin, Jetpack Compose, Material Design 3, Firebase Firestore, Credential Manager Google Sign-In, and Firebase AI Logic (Gemini).

## Included Features
- **Class 1–12 Personalization**: Grade-level and subject customization, study mode preferences, and personalized AI study plans.
- **Flashcards & Spaced Repetition**: Create decks manually or generate decks with AI, track mastery, and ask the AI tutor directly from any card.
- **Adaptive Quizzes**: Pulls from your Firestore question bank and AI generator with dynamic difficulty scaling and immediate feedback.
- **AI Tutor Chat**: Streaming conversational tutor tailored to your class level, subjects, and weak topics.
- **Progress Analytics**: Interactive charts for quiz trends, subject mastery, and difficulty breakdown.
- **Group Study Sessions**: Real-time collaborative study rooms and shared flashcards.

## Pushing From Google AI Studio to GitHub
1. Open the **Settings** menu in AI Studio.
2. Click **Push to GitHub** to upload this entire project to your GitHub repository.
3. Once pushed, GitHub Actions (`.github/workflows/android-apk.yml`) automatically builds `StudyPulse.apk` and creates the **Download StudyPulse (latest)** release on your repository's **Releases** sidebar.
   *(You can also export an APK/AAB or ZIP directly from the AI Studio **Settings** menu.)*

## Opening Locally in Android Studio
Clone your GitHub repository and open the root folder in Android Studio. Gradle (`9.3.1` via `gradle/wrapper/gradle-wrapper.properties`) and `app/google-services.json` are already included in the repository.

## Optional: Signed Release APK on GitHub
To also attach `StudyPulse-release.apk` to the GitHub Release, add these **Repository Secrets** in GitHub (**Settings -> Secrets and variables -> Actions**):
- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore (with key alias `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
