import { SessionCrypto } from './security/crypto.js';
import { MessageSigner } from './security/hmac.js';
import { ExtractorPipeline } from './core/extractorPipeline.js';
import { RecordValidator } from './core/recordValidator.js';
import { BolFormSTT } from './stt/bolformSTT.js';
import { TtsManager } from './tts/ttsManager.js';
import { UINavigator } from './navigator/uiNavigator.js';
import { FormRunner } from './navigator/formRunner.js';
import { BolFormDB } from './queue/db.js';
import { QueueManager } from './queue/queueManager.js';
import {
  createCanonicalRecord,
  createFillJob,
  createVisit,
  deepFreeze,
  JOB_STATUS
} from './queue/models.js';
import { renderTranscriptScreen } from './screens/transcriptScreen.js';
import { renderReviewScreen } from './screens/reviewScreen.js';
import { renderFillProgressScreen, updateFillProgressDOM } from './screens/fillProgressScreen.js';
import { renderReportScreen } from './screens/reportScreen.js';

const PROFILE_FILES = [
  '/profiles/hmis-maternal.json',
  '/profiles/pm-poshan-nutrition.json',
  '/profiles/odk-household-visit.json'
];

async function sha256Hex(text) {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return 'sha256-' + Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, '0')).join('');
}

async function loadAndVerifyProfiles(db) {
  const manifestRes = await fetch('/profiles/integrity-manifest.json');
  if (!manifestRes.ok) throw new Error('Failed to load profile integrity manifest');
  const manifest = await manifestRes.json();

  const verifiedProfiles = [];
  for (const url of PROFILE_FILES) {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`Failed to load profile ${url}`);
    const rawText = await res.text();
    const profile = JSON.parse(rawText);
    const expectedHash = manifest.profiles?.[profile.profileId];
    const actualHash = await sha256Hex(rawText);

    // SECURITY (Threat T13): Refuse to use tampered profile
    if (!expectedHash || expectedHash !== actualHash) {
      throw new Error(`Integrity check failed for profile ${profile.profileId}`);
    }

    const frozenProfile = deepFreeze(profile);
    await db.saveProfile(frozenProfile);
    verifiedProfiles.push(frozenProfile);
  }
  return verifiedProfiles;
}

class BolFormApp {
  constructor() {
    this.root = document.getElementById('app-root');
    this.extractor = new ExtractorPipeline();
    this.tts = new TtsManager();
    this.stt = new BolFormSTT();

    this.state = {
      screen: 'transcript',
      householdId: '',
      transcript: '',
      dictationStartTime: null,
      dictationMs: 0,
      extractionMs: 0,
      validationMs: 0,
      reviewStartTime: null,
      editMs: 0,
      canonicalRecord: null,
      candidates: [],
      sourceSentences: {},
      validationResult: null,
      confirmedMedicines: {},
      profiles: [],
      selectedProfileIds: [],
      fillJobs: [],
      jobProgress: {},
      activePortalTab: null,
      isStartingFill: false,
      sttEnabled: false,
      sttListening: false,
      sttInterim: '',
      sttError: null,
      sttSupported: this.stt.supported
    };
  }

  async boot() {
    // 1. Init SessionCrypto
    this.sessionCrypto = new SessionCrypto();
    await this.sessionCrypto.init();

    // 2. Init MessageSigner
    this.signer = new MessageSigner(this.sessionCrypto.sessionId);

    // 3. Init Encrypted IndexedDB
    this.db = new BolFormDB(this.sessionCrypto);
    await this.db.open();

    // 4-6. Load, verify SHA-256, and freeze FormProfiles
    this.state.profiles = await loadAndVerifyProfiles(this.db);
    this.state.selectedProfileIds = this.state.profiles.map((p) => p.profileId);

    // 7. Init Navigator, Runner, QueueManager
    this.navigator = new UINavigator(this.sessionCrypto, this.signer);
    this.formRunner = new FormRunner();
    this.queueManager = new QueueManager(this.db, this.formRunner, this.navigator);

    // 8. Crash recovery
    await this.queueManager.recoverOnLoad();

    // 9. Wire STT callbacks (default OFF)
    this.stt.onResult = (text, isFinal) => {
      if (isFinal) {
        this.state.transcript = this.state.transcript
          ? `${this.state.transcript} ${text}`
          : text;
        this.state.sttInterim = '';
        if (!this.state.dictationStartTime) this.state.dictationStartTime = performance.now();
        this.state.dictationMs = Math.round(performance.now() - this.state.dictationStartTime);
        if (this.state.screen === 'transcript') this.render();
      } else {
        this.state.sttInterim = text;
        if (this.state.screen === 'transcript') this.render();
      }
    };
    this.stt.onError = (msg) => {
      this.state.sttError = msg;
      if (this.state.screen === 'transcript') this.render();
    };
    this.stt.onStateChange = (listening) => {
      this.state.sttListening = listening;
      if (this.state.screen === 'transcript') this.render();
    };

    // SECURITY (Threat T6): Auto-clear on tab close
    window.addEventListener('beforeunload', () => {
      this.tts.stop();
      this.stt.disable();
      this.db.clearAll();
    });

    // Hash-based router
    window.addEventListener('hashchange', () => {
      const hash = window.location.hash.replace('#', '');
      if (['transcript', 'review', 'filling', 'report'].includes(hash)) {
        if (hash === 'review' && !this.state.canonicalRecord) {
          window.location.hash = '#transcript';
          return;
        }
        if (this.state.screen !== hash) {
          this.state.screen = hash;
          this.render();
        }
      }
    });

    window.location.hash = '#transcript';
    this.render();
  }

  navigate(screen) {
    this.state.screen = screen;
    window.location.hash = `#${screen}`;
    this.render();
  }

  _fillScreenCallbacks() {
    return {
      onViewTab: (profileId) => this.navigator.focusTab(profileId),
      onRegisterFrame: (profileId, iframeEl) => this.navigator.registerFrame(profileId, iframeEl),
      onBindFocusHandler: (fn) => this.navigator.setFocusHandler(fn),
      onRetryJob: async (jobId) => {
        await this.queueManager.retryJob(jobId, this._queueCallbacks());
        this.state.fillJobs = await this.db.getAllJobs();
        updateFillProgressDOM(this.state, this._fillScreenCallbacks());
      },
      onViewReport: () => this.navigate('report')
    };
  }

  render() {
    switch (this.state.screen) {
      case 'transcript':
        renderTranscriptScreen(this.root, this.state, {
          onHouseholdChange: (hh) => {
            this.state.householdId = hh;
          },
          onTranscriptChange: (text) => {
            if (!this.state.dictationStartTime && text.trim().length > 0) {
              this.state.dictationStartTime = performance.now();
            }
            if (this.state.dictationStartTime && text.trim().length > 0) {
              this.state.dictationMs = Math.round(performance.now() - this.state.dictationStartTime);
            }
            this.state.transcript = text;
          },
          onToggleSTT: (enable) => {
            this.state.sttError = null;
            if (enable) {
              const ok = this.stt.enable();
              if (ok) {
                this.state.sttEnabled = true;
                this.stt.startListening();
              }
            } else {
              this.stt.disable();
              this.state.sttEnabled = false;
              this.state.sttListening = false;
              this.state.sttInterim = '';
            }
            this.render();
          },
          onStartSTT: () => {
            this.state.sttError = null;
            this.stt.startListening();
          },
          onStopSTT: () => {
            this.stt.stopListening();
          },
          onClearAndRestartSTT: () => {
            this.stt.stopListening();
            this.state.transcript = '';
            this.state.sttInterim = '';
            this.state.dictationStartTime = null;
            this.state.dictationMs = 0;
            this.stt.startListening();
            this.render();
          },
          onExtract: () => {
            if (this.state.sttListening) this.stt.stopListening();
            const res = this.extractor.execute(
              this.state.transcript,
              new Date(),
              this.state.householdId || null
            );
            const valStart = performance.now();
            const valResult = RecordValidator.validate(
              res.canonicalRecord,
              res.sourceSentences,
              new Date(),
              res.slotStates
            );
            this.state.validationMs = Math.round(performance.now() - valStart);
            this.state.extractionMs = res.extractionMs;
            this.state.canonicalRecord = res.canonicalRecord;
            this.state.candidates = res.candidates;
            this.state.sourceSentences = res.sourceSentences;
            this.state.validationResult = valResult;
            this.state.confirmedMedicines = {};
            this.state.reviewStartTime = performance.now();
            this.navigate('review');
          },
          onClearAllData: () => this.clearAllData()
        });
        break;

      case 'review':
        renderReviewScreen(this.root, this.state, {
          onSpeak: (useHindi) => this.tts.speakRecord(this.state.canonicalRecord, useHindi),
          onStopSpeak: () => this.tts.stop(),
          onFieldEdit: (key, val) => {
            const cur = { ...this.state.canonicalRecord };
            if (key === 'symptoms' || key === 'medicines') {
              cur[key] = val.split(',').map((s) => s.trim()).filter(Boolean);
              if (key === 'medicines') this.state.confirmedMedicines = {};
            } else {
              cur[key] = val === '' ? null : val;
            }
            this.state.canonicalRecord = createCanonicalRecord(cur);
            const valStart = performance.now();
            this.state.validationResult = RecordValidator.validate(
              this.state.canonicalRecord,
              this.state.sourceSentences
            );
            this.state.validationMs = Math.round(performance.now() - valStart);
            this.render();
          },
          onConfirmMedicine: (med) => {
            this.state.confirmedMedicines = {
              ...this.state.confirmedMedicines,
              [med]: !this.state.confirmedMedicines[med]
            };
            this.render();
          },
          onToggleProfile: (profileId, checked) => {
            if (checked && !this.state.selectedProfileIds.includes(profileId)) {
              this.state.selectedProfileIds = [...this.state.selectedProfileIds, profileId];
            } else if (!checked) {
              this.state.selectedProfileIds = this.state.selectedProfileIds.filter((id) => id !== profileId);
            }
            this.render();
          },
          onBack: () => {
            this.tts.stop();
            this.navigate('transcript');
          },
          onConfirmAndFill: () => this.startFilling()
        });
        break;

      case 'filling':
        renderFillProgressScreen(this.root, this.state, this._fillScreenCallbacks());
        break;

      case 'report':
        renderReportScreen(this.root, this.state, {
          onClearAllData: () => this.clearAllData(),
          onNextPersonSameHousehold: () => {
            const hh = this.state.canonicalRecord?.householdId || this.state.householdId;
            this.resetVisitState(hh);
            this.navigate('transcript');
          },
          onNewHousehold: () => {
            this.resetVisitState('');
            this.navigate('transcript');
          }
        });
        break;
    }
  }

  _queueCallbacks() {
    return {
      onJobStatus: (jobId, profileId, status, extra = {}) => {
        this.state.fillJobs = this.state.fillJobs.map((j) =>
          j.jobId === jobId ? { ...j, status, ...extra } : j
        );
        if (status === JOB_STATUS.FILLING) {
          this.navigator.focusTab(profileId);
        }
        if (this.state.screen === 'filling') {
          updateFillProgressDOM(this.state, this._fillScreenCallbacks());
        }
      },
      onFieldFilled: (profileId) => {
        const cur = this.state.jobProgress[profileId] || { filled: 0, verifiedPages: 0 };
        this.state.jobProgress[profileId] = { ...cur, filled: cur.filled + 1 };
        if (this.state.screen === 'filling') {
          updateFillProgressDOM(this.state, this._fillScreenCallbacks());
        }
      },
      onPageVerified: (profileId, pageIndex, res) => {
        const cur = this.state.jobProgress[profileId] || { filled: 0, verifiedPages: 0 };
        this.state.jobProgress[profileId] = {
          ...cur,
          verifiedPages: res.allMatch ? cur.verifiedPages + 1 : cur.verifiedPages
        };
        if (this.state.screen === 'filling') {
          updateFillProgressDOM(this.state, this._fillScreenCallbacks());
        }
      }
    };
  }

  async startFilling() {
    if (this.state.isStartingFill) return;
    this.state.isStartingFill = true;
    this.tts.stop();

    if (this.state.reviewStartTime) {
      this.state.editMs = Math.round(performance.now() - this.state.reviewStartTime);
    }

    const visit = createVisit({
      householdId: this.state.canonicalRecord.householdId || this.state.householdId,
      transcript: this.state.transcript,
      canonicalValuesJson: JSON.stringify(this.state.canonicalRecord),
      sourceSentencesJson: JSON.stringify(this.state.sourceSentences),
      dictationMs: this.state.dictationMs,
      editMs: this.state.editMs,
      validationMs: this.state.validationMs
    });
    await this.db.saveVisit(visit);

    const jobs = [];
    this.state.jobProgress = {};
    for (const pid of this.state.selectedProfileIds) {
      const job = createFillJob({
        visitId: visit.visitId,
        profileId: pid,
        status: JOB_STATUS.CONFIRMED
      });
      await this.db.saveJob(job);
      jobs.push(job);
      this.state.jobProgress[pid] = { filled: 0, verifiedPages: 0 };
    }

    this.state.fillJobs = jobs;
    this.state.activePortalTab = jobs[0]?.profileId || null;
    this.state.isStartingFill = false;

    // Navigate FIRST so the embedded iframes mount in the DOM before FormRunner runs
    this.navigate('filling');

    await this.queueManager.startProcessingQueue(this._queueCallbacks());
    this.state.fillJobs = await this.db.getAllJobs();
    if (this.state.screen === 'filling') {
      updateFillProgressDOM(this.state, this._fillScreenCallbacks());
    }
  }

  resetVisitState(keepHouseholdId = '') {
    this.navigator?.clearFrames();
    this.state.householdId = keepHouseholdId;
    this.state.transcript = '';
    this.state.dictationStartTime = null;
    this.state.dictationMs = 0;
    this.state.extractionMs = 0;
    this.state.validationMs = 0;
    this.state.reviewStartTime = null;
    this.state.editMs = 0;
    this.state.canonicalRecord = null;
    this.state.candidates = [];
    this.state.sourceSentences = {};
    this.state.validationResult = null;
    this.state.confirmedMedicines = {};
    this.state.fillJobs = [];
    this.state.jobProgress = {};
    this.state.activePortalTab = null;
  }

  async clearAllData() {
    this.tts.stop();
    this.stt.disable();
    this.state.sttEnabled = false;
    this.state.sttListening = false;
    this.db.clearAll();
    await this.db.open();
    for (const p of this.state.profiles) {
      await this.db.saveProfile(p);
    }
    this.resetVisitState('');
    this.navigate('transcript');
  }
}

const app = new BolFormApp();
app.boot().catch((err) => {
  const root = document.getElementById('app-root');
  if (root) {
    root.innerHTML = '';
    const box = document.createElement('div');
    box.className = 'max-w-lg mx-auto mt-12 p-6 bg-red-50 border border-red-300 rounded-lg text-red-900 space-y-2';
    const h = document.createElement('h2');
    h.className = 'font-bold text-lg';
    h.textContent = 'BolForm Security Boot Failure';
    const p = document.createElement('p');
    p.className = 'text-sm';
    p.textContent = err.message;
    box.append(h, p);
    root.appendChild(box);
  }
});
