# BolForm Web App v2 (Hardened)

**Speak once. Confirm once. Fill every form — with every attack surface sealed.**

BolForm Web v2 (`bolform-web` v2.0.0) is a security-hardened, zero-build-step voice-to-form-filling web application designed for ASHA / community health workers. It converts natural, mixed-language (English, Hindi/Devanagari, and Hinglish) clinical speech into validated structured records, lets the worker review and confirm every field, and automatically populates and verifies multiple local mock health portals side by side.

---

## Key Features

- **100% Client-Side Processing** — Normalization, clause splitting, slot/date extraction, validation, TTS read-back, encrypted storage, and form auto-fill run entirely in the browser using vanilla ES modules.
- **Zero Build Step** — Served directly as static assets by a minimal Express (`^4.21.0`) server with strict HTTP security headers.
- **Multilingual Clinical NLP** — Handles stream-of-consciousness speech, out-of-order fields, Hinglish/Devanagari numbers, spoken decimals, relative/natural dates, self-corrections, retractions, uncertainties, approximations, and clinical negations.
- **Deterministic Clinical Lexicon** — Built from English, Hindi, and Hinglish vocabularies containing **4,001 unique medicines**, **5,852 unique symptoms**, **5,945 unique body parts**, and **1,446 clinical non-name tokens** (preventing medical terms from bleeding into patient names).
- **Dual Speech Input + TTS Read-Back** — Supports external dictation (e.g., Wispr Flow Desktop) as well as a built-in Web Speech API (`hi-IN`) STT toggle (default **OFF**, with 60-second silence auto-stop) and Hindi/English `speechSynthesis` read-back on the Review screen.
- **Human-in-the-Loop Multi-Form Filling** — Embeds target forms in same-origin `<iframe>` sandboxes, fills multi-page wizards and card flows, performs post-fill DOM read-back verification (`Verifier`), and stops before final submission so the health worker stays in control.
- **7-Layer Defense-in-Depth** — Sanitizes all inputs, enforces extraction timeouts, verifies SHA-256 profile integrity at boot, signs `BroadcastChannel` messages with HMAC-SHA256, encrypts IndexedDB with a non-extractable session AES-GCM-256 key, and runs in a read-only non-root Docker container bound to localhost.

---

## Architecture & Project Structure

```text
bolform-web/
├── server.js                          # Express static server + security headers + SPA fallback
├── Dockerfile                         # Multi-stage node:20-alpine, non-root 'bolform' user
├── docker-compose.yml                 # Localhost-bound (127.0.0.1:3000), read_only, no-new-privileges
├── package.json                       # Single runtime dependency: express
├── scripts/
│   └── build_clinical_lexicon.mjs     # Generates clinicalLexicon.js from medical_vocabulary_*.json
├── tests/
│   ├── pipeline.test.mjs              # 26 end-to-end NLP & validation tests
│   └── test_phrasing_templates.mjs    # 12 phrasing template & boundary-bleed audit tests
└── public/
    ├── index.html                     # Landing page
    ├── profiles/                      # Form schemas & SHA-256 integrity manifest
    │   ├── hmis-maternal.json         # HMIS Maternal Health (single-page, 10 fields)
    │   ├── pm-poshan-nutrition.json   # PM-Poshan Nutrition (3-step wizard)
    │   ├── odk-household-visit.json   # ODK Collect Household Visit (8-card flow)
    │   └── integrity-manifest.json    # Expected SHA-256 hashes verified at app boot
    ├── forms/                         # Local mock health portal targets (loaded in same-origin iframes)
    │   ├── hmis/                      # HMIS Maternal Health mock form
    │   ├── pm-poshan/                 # PM-Poshan 3-step wizard mock form
    │   └── odk/                       # ODK Collect 8-card mock form
    └── app/
        ├── index.html                 # NHM-styled ASHA Health Entry Portal shell
        ├── styles.css                 # Portal styling
        ├── app.js                     # Main BolFormApp orchestrator & boot sequence
        ├── core/                      # Deterministic NLP extraction & validation pipeline
        │   ├── hinglishNormalizer.js  # Script, number-word, & spoken-decimal normalization
        │   ├── clauseSplitter.js      # Clause segmentation & intent classification
        │   ├── slotExtractor.js       # Field extraction using phrasing & boundary rules
        │   ├── dateResolver.js        # Relative & natural Hindi/English date resolution
        │   ├── choiceMatcher.js       # Dropdown/option matching & name validation
        │   ├── clinicalLexicon.js     # Generated multilingual medical dictionaries
        │   ├── recordValidator.js     # Range, cross-field, & slot-status validation
        │   └── extractorPipeline.js   # 4-stage pipeline with 5s timeout & frozen output
        ├── data/                      # Lexicon sources, boundary rules, & phrasing templates
        │   ├── field_boundary_rules.json
        │   ├── spoken_phrasing_templates.json
        │   ├── medical_vocabulary_english.json
        │   ├── medical_vocabulary_hindi.json
        │   └── medical_vocabulary_hinglish.json
        ├── navigator/                 # Multi-form DOM automation & post-fill verification
        │   ├── uiNavigator.js         # Same-origin iframe manager + signed BroadcastChannel
        │   ├── formRunner.js          # Page-by-page fill & verify execution loop
        │   ├── fieldHandler.js        # Input/select/textarea value setter & reader
        │   ├── screenReader.js        # Unexpected form state detector
        │   └── verifier.js            # Post-fill DOM read-back & mismatch reporting
        ├── queue/                     # Encrypted persistence & job lifecycle
        │   ├── db.js                  # Encrypted IndexedDB wrapper (BolFormDB)
        │   ├── models.js              # Frozen canonical record, visit, & fill-job models
        │   └── queueManager.js        # Job queue execution & crash recovery on load
        ├── screens/                   # 4-step UI workflow
        │   ├── transcriptScreen.js    # Dictation / STT input & quick-sample transcripts
        │   ├── reviewScreen.js        # Field review, source backtracking, & TTS read-back
        │   ├── fillProgressScreen.js  # Live portal iframe fill & verification progress
        │   └── reportScreen.js        # Session telemetry, timing, & manual data wipe
        ├── security/                  # Client-side security primitives
        │   ├── sanitizer.js           # DOMPurify wrapper, length limits, textContent helper
        │   ├── crypto.js              # Session-scoped non-extractable AES-GCM-256 key
        │   └── hmac.js                # HMAC-SHA256 BroadcastChannel signing (5s replay window)
        ├── stt/
        │   └── bolformSTT.js          # Web Speech API wrapper (hi-IN, default OFF, 60s timeout)
        └── tts/
            └── ttsManager.js          # Hindi/English speechSynthesis record read-back
```

---

## How It Works

### 1. NLP Extraction Pipeline (`ExtractorPipeline`)
1. **Normalize (`HinglishNormalizer`)** — Normalizes Devanagari digits, Hindi/English number words, spoken decimals, and Hinglish separators.
2. **Split & Classify (`ClauseSplitter`)** — Breaks transcripts into clauses (preserving decimals such as `101.4`) and tags intents such as corrections, retractions, uncertainties, approximations, explicit confirmations, and clinical negations.
3. **Extract (`SlotExtractor` & `DateResolver`)** — Extracts structured candidates for 25 canonical fields (patient demographics, vitals, symptoms, negated symptoms, medicines, allergies, pregnancy/immunization status, household/address, visit/follow-up dates) using `field_boundary_rules.json`, `spoken_phrasing_templates.json`, and `clinicalLexicon.js`.
4. **Resolve & Validate (`ExtractorPipeline` & `RecordValidator`)** — Merges candidates into a frozen canonical record, flags fields needing `CONFIRM` or `ASK_BACK`, checks numeric ranges and cross-field rules, and enforces a 5-second execution timeout.

### 2. Multi-Form Automation & Verification
- At boot, `app.js` fetches the form profiles in `public/profiles/`, verifies each file's **SHA-256** digest against `integrity-manifest.json`, and freezes them with `deepFreeze`.
- After the user reviews and confirms the extracted record (including mandatory explicit confirmation for any prescribed medicines), `QueueManager` and `FormRunner` drive each selected form inside an embedded same-origin `<iframe>` via `UINavigator`.
- `FormRunner` fills fields page by page (`FieldHandler`), advances multi-step wizards (`pm-poshan`) and card flows (`odk`), checks for unexpected page states (`ScreenReader`), and runs `Verifier.verifyPage()` after each page to read back DOM values and flag any mismatches.

---

## Security Model (Defense-in-Depth)

| Layer | Controls Implemented |
| :--- | :--- |
| **Input & DOM Sanitization** | `DOMPurify` sanitization (`ALLOWED_TAGS: []`, `ALLOWED_ATTR: []`), 10,000-character transcript limit, 500-character field limit, and `textContent`-only rendering (`safeTextContent`). |
| **Extraction Guardrails** | 5-second pipeline timeout, explicit fixed-key state (preventing prototype/property injection), Jaro-Winkler & clinical-lexicon name filtering, and range/cross-field validation. |
| **Human-in-the-Loop** | Mandatory Review screen with source-clause backtracking, `ASK_BACK`/`CONFIRM` prompts, explicit medicine checkboxes, Hindi/English TTS read-back, and manual form submission. |
| **Post-Fill Verification** | `Verifier` reads back every filled DOM element and reports `not_found` or `value_mismatch` discrepancies before marking a job saved. |
| **Cross-Context Messaging** | `UINavigator` scopes `BroadcastChannel` names to the random `sessionId` and `MessageSigner` signs/verifies payloads with **HMAC-SHA256** and a 5-second replay window. |
| **Ephemeral Encrypted Storage** | `SessionCrypto` generates a non-extractable **AES-GCM-256** `CryptoKey` in memory for `BolFormDB` (IndexedDB). Data is wiped on `beforeunload` and via the **Clear All Data Now** button. |
| **Server & Container Hardening** | Strict CSP, `X-Frame-Options: SAMEORIGIN`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy` (`microphone=(self)`), `no-store` cache headers, localhost binding (`127.0.0.1:3000`), non-root Alpine container, `read_only: true`, and `no-new-privileges:true`. |

---

## Quick Start

### Option A: Docker Compose (Recommended)
```bash
cd bolform-web
docker compose up --build
```
Open `http://localhost:3000` in Chrome or Edge.

> **Note:** If `npm ci` requires an updated lockfile for your environment, run `npm install --package-lock-only` once before `docker compose up --build`.

### Option B: Local Node.js
```bash
cd bolform-web
npm install
npm start
```
Open `http://localhost:3000` in Chrome or Edge.

---

## Demo Flow

1. On the **Transcript** screen, type or dictate via **Wispr Flow** or toggle **Built-in STT** ON (uses browser Web Speech API), or click a quick sample transcript.
2. Click **Extract & Review** to inspect extracted fields, self-corrections, source-sentence backtracking, and confirm any medicine items.
3. Optionally use **Read Back (Hindi/English)** for TTS verification.
4. Select target forms (**HMIS Maternal Health**, **PM-Poshan Nutrition**, **ODK Collect Household Visit**) and click **Confirm & Fill All** to watch the embedded portals fill and verify in real time.
5. Inspect timing and verification telemetry on the **Report** screen, or click **Clear All Data Now** at any time to wipe encrypted IndexedDB.

---

## Development & Testing

### Run Tests
The test suite uses Node.js's built-in test runner (`node:test`) with zero external test dependencies:

```bash
npm test
# or directly:
node --test tests/pipeline.test.mjs tests/test_phrasing_templates.mjs
```

All **38 tests** cover:
- Unpunctuated stream-of-consciousness and out-of-order speech
- Mixed English, Hindi (Devanagari), and Hinglish phrasing
- Self-corrections, retractions, uncertainties, approximations, and clinical negations
- Large-vocabulary medicine, symptom, and body-part extraction
- Phrasing template audits and boundary-bleed prevention across all canonical fields

### Rebuild Clinical Lexicon
If you update any of the JSON files in `public/app/data/medical_vocabulary_*.json`, regenerate `public/app/core/clinicalLexicon.js` with:

```bash
node scripts/build_clinical_lexicon.mjs
```
