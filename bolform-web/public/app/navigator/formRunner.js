import { ScreenReader } from './screenReader.js';
import { FieldHandler } from './fieldHandler.js';
import { Verifier } from './verifier.js';
import { getCanonicalField, JOB_STATUS } from '../queue/models.js';

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

export class FormRunner {
  async runFillJob(job, profile, canonicalRecord, navigator, callbacks = {}) {
    const fillStartTime = performance.now();
    let totalVerifyMs = 0;

    // 1. Open or reuse tab (synchronously opened tabs may already be in navigator.openTabs)
    try {
      await navigator.openForm(profile.profileId, profile.formUrl);
    } catch (e) {
      if (e.message === 'POPUP_BLOCKED') {
        callbacks.onPopupBlocked?.(profile.profileId);
        return { status: JOB_STATUS.NEEDS_ATTENTION, failedStep: 'Pop-ups blocked', fillMs: 0, verifyMs: 0 };
      }
      if (e.message === 'TAB_CLOSED') {
        return { status: JOB_STATUS.NEEDS_ATTENTION, failedStep: 'Tab closed before fill', fillMs: 0, verifyMs: 0 };
      }
      throw e;
    }

    // 2. Iterate pages in profile
    for (const page of profile.pages) {
      await sleep(300);

      // SECURITY (Threat T10): Check tab closure before accessing DOM
      if (navigator.isTabClosed(profile.profileId)) {
        return {
          status: JOB_STATUS.NEEDS_ATTENTION,
          failedStep: `Tab closed on page ${page.pageIndex + 1}`,
          fillMs: Math.round(performance.now() - fillStartTime),
          verifyMs: totalVerifyMs
        };
      }

      let doc;
      try {
        doc = navigator.getDocument(profile.profileId);
      } catch (e) {
        return {
          status: JOB_STATUS.NEEDS_ATTENTION,
          failedStep: e.message,
          fillMs: Math.round(performance.now() - fillStartTime),
          verifyMs: totalVerifyMs
        };
      }

      // SECURITY: Check for unexpected state before filling
      const stateCheck = ScreenReader.detectUnexpectedState(doc);
      if (!stateCheck.isNormal) {
        callbacks.onUnexpectedState?.(profile.profileId, stateCheck.issue);
        return {
          status: JOB_STATUS.NEEDS_ATTENTION,
          failedStep: stateCheck.issue,
          fillMs: Math.round(performance.now() - fillStartTime),
          verifyMs: totalVerifyMs
        };
      }

      // Fill each field on this page
      for (const field of page.fields) {
        // SECURITY (Threat T10): Check tab still open before every field fill
        if (navigator.isTabClosed(profile.profileId)) {
          return {
            status: JOB_STATUS.NEEDS_ATTENTION,
            failedStep: `Tab closed before filling ${field.fieldId}`,
            fillMs: Math.round(performance.now() - fillStartTime),
            verifyMs: totalVerifyMs
          };
        }

        let value = getCanonicalField(canonicalRecord, field.canonicalKey);
        if (value == null) continue;
        if (Array.isArray(value)) {
          if (value.length === 0) continue;
          value = value.join(', ');
        }

        const found = ScreenReader.findFieldByLabel(doc, field.label, field);
        if (!found?.element) {
          callbacks.onFieldNotFound?.(profile.profileId, field);
          continue;
        }

        const result = FieldHandler.fillField(found.element, String(value), field.widgetType);
        callbacks.onFieldFilled?.(profile.profileId, field, result);

        // 150ms pause between fields for reactive UI & visibility
        await sleep(150);
      }

      // Verify all fields on this page
      const verifyStart = performance.now();
      const verifyResult = Verifier.verifyPage(doc, page, canonicalRecord);
      totalVerifyMs += Math.round(performance.now() - verifyStart);
      callbacks.onPageVerified?.(profile.profileId, page.pageIndex, verifyResult);

      await navigator.sendSignedMessage({
        type: 'PAGE_VERIFIED',
        profileId: profile.profileId,
        pageIndex: page.pageIndex,
        allMatch: verifyResult.allMatch
      });

      if (!verifyResult.allMatch) {
        for (const mm of verifyResult.mismatches) {
          const el = doc.querySelector(mm.selector);
          if (el) el.style.border = '3px solid #FFC107';
        }
        return {
          status: JOB_STATUS.NEEDS_ATTENTION,
          failedStep: `Verification mismatch on page ${page.pageIndex + 1} (${verifyResult.mismatches.map((m) => m.fieldId).join(', ')})`,
          fillMs: Math.round(performance.now() - fillStartTime),
          verifyMs: totalVerifyMs
        };
      }

      // Advance to next page (unless last page)
      if (page.pageIndex < profile.pages.length - 1 && page.advanceButtonSelector) {
        const advBtn = doc.querySelector(page.advanceButtonSelector);
        if (!advBtn) {
          return {
            status: JOB_STATUS.NEEDS_ATTENTION,
            failedStep: `Advance button not found on page ${page.pageIndex + 1}`,
            fillMs: Math.round(performance.now() - fillStartTime),
            verifyMs: totalVerifyMs
          };
        }
        advBtn.click();
        await sleep(500);
        if (navigator.isTabClosed(profile.profileId)) {
          return {
            status: JOB_STATUS.NEEDS_ATTENTION,
            failedStep: 'Tab closed during page transition',
            fillMs: Math.round(performance.now() - fillStartTime),
            verifyMs: totalVerifyMs
          };
        }
      }
    }

    // 3. STOP before submit (human-in-the-loop)
    await navigator.sendSignedMessage({
      type: 'READY_TO_SUBMIT',
      profileId: profile.profileId
    });
    callbacks.onReadyToSubmit?.(profile.profileId);

    const fillMs = Math.round(performance.now() - fillStartTime);
    return { status: JOB_STATUS.SAVED, failedStep: null, fillMs, verifyMs: totalVerifyMs };
  }
}
