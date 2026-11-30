# BolForm Web App v2 (Hardened)

**Speak once. Confirm once. Fill every form — with every attack surface sealed.**

BolForm Web v2 is a security-hardened, zero-build-step web port of the BolForm Android health worker voice-to-form-filling app.

## Core Principles

1. **Zero cloud after dictation** — extraction, validation, TTS read-back, and multi-tab form filling run 100% client-side in vanilla ES modules.
2. **Zero build step** — vanilla HTML/CSS/JS with Express serving static files and strict security headers.
3. **Defense-in-depth** — 7 security layers covering 24 threat vectors:
   - Layer 1: DOMPurify sanitization, 10,000-char limit, `textContent`-only rendering
   - Layer 2: 5s extraction timeout, self-correction detection (`nahi`, `sorry`, `actually`, `matlab`), mandatory medicine confirmation, range & cross-field validation
   - Layer 3: Human-in-the-loop Review screen, source-sentence backtracking, Hindi/English TTS read-back
   - Layer 4: Post-fill DOM read-back verification (`Verifier`) with mismatch highlighting
   - Layer 5: Session-scoped HMAC-SHA256 signed `BroadcastChannel` + `window.location.origin` validation
   - Layer 6: Session-scoped non-extractable AES-GCM-256 encrypted IndexedDB + auto-clear on `beforeunload` + manual wipe button
   - Layer 7: Strict CSP, localhost-only binding (`127.0.0.1:3000`), non-root read-only Docker container, single npm dependency (`express`)
4. **Human-in-the-loop** — BolForm fills and verifies fields, then stops before submit so the health worker reviews and submits.
5. **Dual speech input** — Wispr Flow Desktop (primary, offline) + built-in Web Speech API STT toggle (default **OFF**, with cloud disclosure).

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

## Demo Flow

1. Allow pop-ups for `localhost:3000` when prompted so Tab A can open HMIS, PM-Poshan, and ODK tabs.
2. On the Transcript screen, type/dictate via Wispr Flow, toggle **Built-in STT** ON, or click a quick sample (e.g., **Sunita Devi**).
3. Click **Extract & Review** — verify self-corrections, source clauses, and explicitly confirm any medicine items.
4. Optionally click **Read Back (Hindi/English)** for TTS verification.
5. Select target forms and click **Confirm & Fill All** to watch Tab B (HMIS), Tab C (PM-Poshan 3-page wizard), and Tab D (ODK 8-card flow) fill and verify in real time.
6. Review telemetry on the Report screen, or click **Clear All Data Now** at any time to wipe encrypted IndexedDB.
