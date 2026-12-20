# Mohammed Ibrahim AI — Android project

A Kotlin / Jetpack Compose agent that drives **Google Chrome** through the Android **AccessibilityService**,
*understands each task before acting*, verifies the real outcome, and takes **one** MediaProjection screenshot
only after a task is verified as completed.

> Honest status: this source was written in an environment **without a JDK or Android SDK**, so it has
> **not been compiled or run on a device** by the author. Build it in Android Studio (steps below) and expect
> to fix small compile issues. Pure logic (policy, understanding, verification) has a JUnit suite
> (`app/src/test`) and a behaviour-equivalent TypeScript twin that *was* executed (see the companion web app).

## Build

1. Install **Android Studio Koala (2024.1.1)** or newer (JDK 17 is bundled).
2. `File ▸ Open` this `android/` folder, let Gradle sync (it generates the Gradle wrapper jar if needed:
   `gradle wrapper --gradle-version 8.9`).
3. Run unit tests: `./gradlew testDebugUnitTest`
4. Build the APK: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
5. Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

Min SDK 26 (Android 8), target SDK 35.

## First run (on the phone)

1. Open the app, allow notifications.
2. **Dashboard ▸ Enable page access** → turn on “Mohammed Ibrahim AI” in Accessibility. (Android shows a warning;
   the service is restricted to `com.android.chrome` only.)
3. **Dashboard ▸ Grant evidence permission** (optional now; it is requested again after a verified task if missing).
4. **Tasks ▸ Add task** (paste instructions, using the button names in quotes) or *Read instructions from Chrome*.
5. **Dashboard ▸ Start Agent.**

## Modules (package `com.mohammedibrahim.ai`)

| Module | Files | Responsibility |
|---|---|---|
| `domain` | `Models.kt`, `TextNorm.kt` | Pure data types, Arabic/English normalisation |
| `ai` | `TaskUnderstandingEngine`, `VisualUnderstandingEngine`, `ReasoningEngine`, `VerificationEngine`, `EngagementPolicy`, `llm/LlmClient` | The four “brains” + hard policy guard |
| `browser` | `AgentAccessibilityService`, `PageReader`, `ActionExecutor`, `ChromeLauncher` | Chrome integration |
| `capture` | `ScreenCaptureService`, `ProjectionPermissionActivity`, `EvidenceCapturer` | MediaProjection, one-shot screenshot |
| `data` | `Db.kt` (Room), `SettingsStore` (EncryptedSharedPreferences) | History + settings |
| `agent` | `AgentOrchestrator`, `AgentForegroundService` | Pipeline + keep-alive |
| `ui` | Compose screens | Dashboard, Tasks, Evidence, Settings (EN/AR, RTL) |

## AI services, keys and cost

* **Works with no API key.** The default brain is on-device, deterministic and free.
* **Optional cloud LLM** (Settings ▸ AI provider): any OpenAI-compatible `/chat/completions` endpoint
  (OpenAI, OpenRouter, Groq, Ollama/LM Studio on LAN…). You type the key in the app; it is stored encrypted
  (Android Keystore) and never in source/BuildConfig.
* It is called only when (a) you turned on *Send task and page text to the AI provider*, and (b) the local
  planner is stuck or found no steps, plus once per task to refine the interpretation and once for the
  verification audit. Typical cost with `gpt-4o-mini`-class models: **≈ 1–4 short requests per task
  (< 3k tokens each) → well under US$0.01 per task** at 2025 list prices (check your provider’s current pricing).
* The LLM can **refine** understanding and **veto** a success verdict. It can never relax the policy,
  approve a verification on its own, or trigger a screenshot.

## Safety rules enforced in code

* `EngagementPolicy` refuses tasks asking for likes, follows, subscriptions, watch/view counts, comments,
  reviews/ratings, ad clicks and *timed visit-the-page* traffic — in the understanding engine, the reasoning
  engine and the action executor. It never solves or bypasses CAPTCHAs (it stops and asks you).
* Password fields are never read or filled.
* Accessibility service scoped to Chrome; no gestures, no keylogging, no screenshot capability.

## Screenshot policy (as implemented)

`VerificationEngine → Verdict.VERIFIED → VerifiedProof → EvidenceCapturer.capture() → ScreenCaptureService.captureOnce()`.
Granting MediaProjection creates **no** VirtualDisplay. A VirtualDisplay exists for ~0.5 s inside `captureOnce`, is
released, and the PNG goes to app-private storage. On Android 14+ the token is single-use, so consent is asked
again (notification) for each verified task; if you do not grant it in 90 s the task is stored as
“Completed (no screenshot)”.

## Known limitations

* **Chrome DOM is not accessible.** Only what Chrome exposes in its accessibility tree is visible (text, roles,
  clickable state). Canvas-only, image-only or heavily obfuscated controls may be invisible; the agent then stops
  and asks you. An *optional* integrated WebView/GeckoView browser would give full DOM access (JS injection) at
  the cost of leaving Chrome (no Chrome cookies/extensions, and some sites block WebViews). It is deliberately
  **not** silently substituted.
* Launching Chrome from the background relies on the accessibility service context; some OEMs restrict this.
* Android 14+ shows the MediaProjection consent per capture; “single app” sharing must be avoided — choose the entire screen.
* Dynamic log text (the “thinking” lines) is English; all UI labels are localised EN/AR.
* Not compiled/tested on a device by the author (see top).
