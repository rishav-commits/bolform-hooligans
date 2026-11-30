# BolForm

**BolForm** is an on-device Android application prototype (Kotlin + Jetpack Compose, Material 3, minSdk 33 / Android 13+) designed for ASHA (Accredited Social Health Activist) community health workers in India.

It allows a health worker to dictate a household visit in Hindi or Hinglish once using the **Wispr Flow** Android app, review and confirm the extracted canonical medical record on-device, and automatically fill and save multiple health forms—starting with **ODK Collect** and a secondary mock health form (NCD Registry)—using an Android `AccessibilityService`.

---

## Key Architectural Principles

1. **100% On-Device After Dictation:**
   - Wispr Flow handles speech-to-text into BolForm's transcript input.
   - Zero cloud LLM or backend servers.
   - All extraction, validation, TTS read-back, Room storage, and UI automation run locally on the phone.

2. **No Blind Execution:**
   - Extracted records are strictly presented on the `ReviewScreen`.
   - Only worker-confirmed records enter the fill queue.

3. **Transport Abstraction (`FormTransport`):**
   - Decoupled behind `FormTransport` (`AccessibilityTransport` for apps without an API like ODK Collect, and `MockFormTransport`).

4. **Dual-Service Isolation:**
   - `BolFormAccessibilityService` is scoped strictly to target app packages (`org.odk.collect.android`, `com.bolform.app`).
   - Completely passive unless `QueueManager` has an active `FillJob`, ensuring zero interference with Wispr Flow or normal phone use.

5. **Crash Recovery & Unknown Duplicate Protection (`Verifier`):**
   - Jobs transition to `VERIFYING` in Room *before* tapping Save.
   - Interrupted jobs on startup sweep:
     - `FILLING` -> `NEEDS_ATTENTION` (draft check).
     - `VERIFYING` -> `UNKNOWN` (duplicate check before retry).

---

## 5-Stage Deterministic Extractor Pipeline

1. **Normalise (`HinglishNormalizer`):** Devanagari numerals to ASCII digits, Hinglish/Devanagari number words (`ek sau bees` -> `120`, `pachees` -> `25`), unit normalization (`saal`/`yrs`, `by`/`/`, `°F`).
2. **Split & Correct (`ClauseSplitter`):** Splits text into clauses with exact offsets. Detects self-correction markers (`nahi`, `sorry`, `actually`) and invalidates pre-correction candidate slots.
3. **Extract (`SlotExtractor`):** Window matching around anchors (`umar`, `BP`, `bukhar`, `marij`, `lakshan`, `dawai`). Medicine names are flagged for mandatory health worker confirmation.
4. **Resolve Dates (`DateResolver`):** Resolves relative dates (`aaj`, `kal`, `parso`, `N din pehle`) into ISO-8601 (`YYYY-MM-DD`). Flags ambiguous dates for user review.
5. **Match Choices (`ChoiceMatcher`):** Levenshtein + Jaro-Winkler + phonetic matching against `FormProfile` dropdown options. Flags 0.65–0.85 similarity for review.

---

## Data Layer & Keystore Encryption

- **Encrypted Room Database** powered by SQLCipher (`net.zetetic:android-database-sqlcipher`).
- Passphrase generated and encrypted with an AES-256 GCM key stored in **Android Keystore** (`DatabaseKeyManager`).
- **Entities:**
  - `Visit`: `visitId`, `householdId`, `transcript`, `canonicalValuesJson`, `sourceSentencesJson`, `confirmedAt`, telemetry latencies (`dictationMs`, `editMs`, `validationMs`).
  - `FormProfile`: `profileId`, `targetPackage`, `testedVersionCode`, `formTitle`, `fieldsJson` (`TEXT`, `NUMBER`, `DROPDOWN`, `CHOICE`, `DATE`, safe defaults, transform rules).
  - `FillJob`: `jobId`, `visitId`, `profileId`, `status` (`DRAFT`, `CONFIRMED`, `FILLING`, `VERIFYING`, `SAVED`, `NEEDS_ATTENTION`, `UNKNOWN`), `failedStep`, timings.

---

## Accessibility Automation Engine

- **Single-Flight Queue (`QueueManager`):** One job at a time.
- **Pre-flight Checks:** Verifies `testedVersionCode` against installed package before execution.
- **Keep-Screen-On Overlay:** Attaches a 1x1 transparent `TYPE_ACCESSIBILITY_OVERLAY` view with `FLAG_KEEP_SCREEN_ON` during active fills, cleaned up in `finally`.
- **Screen-by-Screen FSM (`FormRunner` & `ScreenReader`):**
  - 150-200ms debounce settle window.
  - 5s watchdog timeout per step.
  - Normalized label search -> parent question container traversal -> interactive widget detection.
  - Verifies filled values before advancing. Captures on-screen validation errors if `Next` or `Save` is rejected.
- **Return & OEM Fallback:** Brings BolForm to foreground and posts a high-priority notification.

---

## Multi-Form Demonstration

- **Primary:** ODK Collect (`org.odk.collect.android`).
- **Secondary:** Local `MockFormActivity` (`com.bolform.app`).
- One single confirmed dictation fills both forms end-to-end, recording telemetry latencies for each.
