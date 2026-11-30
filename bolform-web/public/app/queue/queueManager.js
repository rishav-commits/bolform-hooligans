import { JOB_STATUS } from './models.js';

export class QueueManager {
  constructor(db, formRunner, navigator) {
    this.db = db;
    this.formRunner = formRunner;
    this.navigator = navigator;
    this.isProcessing = false; // SECURITY (Threat T11): Single-flight mutex
  }

  async startProcessingQueue(callbacks = {}) {
    if (this.isProcessing) return;
    this.isProcessing = true;

    try {
      const jobs = await this.db.getJobsByStatus(JOB_STATUS.CONFIRMED);
      for (const job of jobs) {
        await this.db.updateJobStatus(job.jobId, JOB_STATUS.FILLING);
        callbacks.onJobStatus?.(job.jobId, job.profileId, JOB_STATUS.FILLING);

        const profile = await this.db.getProfile(job.profileId);
        const visit = await this.db.getVisit(job.visitId);
        if (!profile || !visit) {
          await this.db.updateJobStatus(job.jobId, JOB_STATUS.NEEDS_ATTENTION, {
            failedStep: 'Missing profile or visit record'
          });
          callbacks.onJobStatus?.(job.jobId, job.profileId, JOB_STATUS.NEEDS_ATTENTION, {
            failedStep: 'Missing profile or visit record'
          });
          continue;
        }

        const record = JSON.parse(visit.canonicalValuesJson);
        const result = await this.formRunner.runFillJob(job, profile, record, this.navigator, callbacks);

        await this.db.updateJobStatus(job.jobId, result.status, result);
        callbacks.onJobStatus?.(job.jobId, job.profileId, result.status, result);
      }
    } finally {
      this.isProcessing = false;
    }
  }

  async retryJob(jobId, callbacks = {}) {
    if (this.isProcessing) return;
    await this.db.updateJobStatus(jobId, JOB_STATUS.CONFIRMED, { failedStep: null });
    await this.startProcessingQueue(callbacks);
  }

  async recoverOnLoad() {
    // SECURITY (Threat T10): Crash recovery
    const filling = await this.db.getJobsByStatus(JOB_STATUS.FILLING);
    for (const j of filling) {
      await this.db.updateJobStatus(j.jobId, JOB_STATUS.NEEDS_ATTENTION, {
        failedStep: 'Interrupted while filling'
      });
    }
    const verifying = await this.db.getJobsByStatus(JOB_STATUS.VERIFYING);
    for (const j of verifying) {
      await this.db.updateJobStatus(j.jobId, JOB_STATUS.UNKNOWN, {
        failedStep: 'Interrupted while verifying'
      });
    }
  }
}
