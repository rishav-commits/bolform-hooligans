// SECURITY (Threat T5, T6): Encrypted IndexedDB with session-scoped DB name and AES-GCM PII encryption

export class BolFormDB {
  constructor(sessionCrypto) {
    this.crypto = sessionCrypto;
    this.dbName = `bolform_${sessionCrypto.sessionId.substring(0, 8)}`;
    this.db = null;
  }

  async open() {
    if (this.db) return this.db;
    return new Promise((resolve, reject) => {
      const req = indexedDB.open(this.dbName, 1);
      req.onupgradeneeded = (event) => {
        const db = event.target.result;
        if (!db.objectStoreNames.contains('visits')) {
          db.createObjectStore('visits', { keyPath: 'visitId' });
        }
        if (!db.objectStoreNames.contains('fillJobs')) {
          const jobStore = db.createObjectStore('fillJobs', { keyPath: 'jobId' });
          jobStore.createIndex('status', 'status', { unique: false });
          jobStore.createIndex('visitId', 'visitId', { unique: false });
        }
        if (!db.objectStoreNames.contains('formProfiles')) {
          db.createObjectStore('formProfiles', { keyPath: 'profileId' });
        }
      };
      req.onsuccess = (event) => {
        this.db = event.target.result;
        resolve(this.db);
      };
      req.onerror = () => reject(req.error);
    });
  }

  _tx(storeName, mode = 'readonly') {
    if (!this.db) throw new Error('Database not open');
    return this.db.transaction(storeName, mode).objectStore(storeName);
  }

  async saveVisit(visit) {
    // SECURITY: Encrypt PII fields before storing
    const encryptedRecord = {
      visitId: visit.visitId,
      householdId: visit.householdId,
      data: await this.crypto.encrypt({
        transcript: visit.transcript,
        canonicalValuesJson: visit.canonicalValuesJson,
        sourceSentencesJson: visit.sourceSentencesJson
      }),
      confirmedAt: visit.confirmedAt,
      dictationMs: visit.dictationMs,
      editMs: visit.editMs,
      validationMs: visit.validationMs
    };
    return new Promise((resolve, reject) => {
      const req = this._tx('visits', 'readwrite').put(encryptedRecord);
      req.onsuccess = () => resolve(visit.visitId);
      req.onerror = () => reject(req.error);
    });
  }

  async getVisit(visitId) {
    const row = await new Promise((resolve, reject) => {
      const req = this._tx('visits', 'readonly').get(visitId);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => reject(req.error);
    });
    if (!row) return null;
    const decrypted = await this.crypto.decrypt(row.data);
    return {
      visitId: row.visitId,
      householdId: row.householdId,
      transcript: decrypted.transcript,
      canonicalValuesJson: decrypted.canonicalValuesJson,
      sourceSentencesJson: decrypted.sourceSentencesJson,
      confirmedAt: row.confirmedAt,
      dictationMs: row.dictationMs,
      editMs: row.editMs,
      validationMs: row.validationMs
    };
  }

  async saveJob(job) {
    return new Promise((resolve, reject) => {
      const req = this._tx('fillJobs', 'readwrite').put({ ...job, updatedAt: Date.now() });
      req.onsuccess = () => resolve(job);
      req.onerror = () => reject(req.error);
    });
  }

  async getJobsByStatus(status) {
    return new Promise((resolve, reject) => {
      const idx = this._tx('fillJobs', 'readonly').index('status');
      const req = idx.getAll(status);
      req.onsuccess = () => resolve(req.result || []);
      req.onerror = () => reject(req.error);
    });
  }

  async getAllJobs() {
    return new Promise((resolve, reject) => {
      const req = this._tx('fillJobs', 'readonly').getAll();
      req.onsuccess = () => resolve(req.result || []);
      req.onerror = () => reject(req.error);
    });
  }

  async updateJobStatus(jobId, status, extra = {}) {
    const existing = await new Promise((resolve, reject) => {
      const req = this._tx('fillJobs', 'readonly').get(jobId);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => reject(req.error);
    });
    if (!existing) return null;
    const updated = {
      ...existing,
      status,
      failedStep: extra.failedStep !== undefined ? extra.failedStep : existing.failedStep,
      fillMs: extra.fillMs !== undefined ? extra.fillMs : existing.fillMs,
      verifyMs: extra.verifyMs !== undefined ? extra.verifyMs : existing.verifyMs,
      updatedAt: Date.now()
    };
    return this.saveJob(updated);
  }

  async saveProfile(profile) {
    return new Promise((resolve, reject) => {
      const req = this._tx('formProfiles', 'readwrite').put(profile);
      req.onsuccess = () => resolve(profile);
      req.onerror = () => reject(req.error);
    });
  }

  async getProfile(profileId) {
    return new Promise((resolve, reject) => {
      const req = this._tx('formProfiles', 'readonly').get(profileId);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => reject(req.error);
    });
  }

  clearAll() {
    // SECURITY: Wipe all data (called on session end or manual wipe)
    try {
      if (this.db) {
        this.db.close();
        this.db = null;
      }
      indexedDB.deleteDatabase(this.dbName);
    } catch {
      // best effort on beforeunload
    }
  }
}
