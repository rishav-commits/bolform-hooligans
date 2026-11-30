import { jaroWinkler } from '../core/choiceMatcher.js';

export class ScreenReader {
  static fuzzyMatch(a, b) {
    return jaroWinkler(a, b);
  }

  static findFieldByLabel(doc, labelText, fieldDef) {
    if (!doc) return null;

    // Strategy 1: Exact CSS selector from frozen FormProfile (most reliable)
    if (fieldDef?.selector) {
      const el = doc.querySelector(fieldDef.selector);
      if (el) return { element: el, matchStrategy: 'selector', confidence: 1.0 };
    }

    // Strategy 2: <label> text fuzzy match -> linked input via 'for' or nested
    const labels = Array.from(doc.querySelectorAll('label'));
    for (const lbl of labels) {
      const score = this.fuzzyMatch(lbl.textContent || '', labelText || '');
      if (score > 0.8) {
        const forId = lbl.getAttribute('for');
        const target = forId ? doc.getElementById(forId) : lbl.querySelector('input, select, textarea');
        if (target) return { element: target, matchStrategy: 'label', confidence: score };
      }
    }

    // Strategy 3: aria-label fuzzy match
    const inputs = Array.from(doc.querySelectorAll('input, select, textarea'));
    for (const inp of inputs) {
      const aria = inp.getAttribute('aria-label') || fieldDef?.ariaLabel || '';
      if (aria && this.fuzzyMatch(aria, labelText || '') > 0.8) {
        return { element: inp, matchStrategy: 'aria-label', confidence: 0.88 };
      }
    }

    // Strategy 4: placeholder fuzzy match
    for (const inp of inputs) {
      const ph = inp.getAttribute('placeholder') || '';
      if (ph && this.fuzzyMatch(ph, labelText || '') > 0.8) {
        return { element: inp, matchStrategy: 'placeholder', confidence: 0.85 };
      }
    }

    // Strategy 5: name attribute exact match
    if (fieldDef?.fieldId) {
      const byName = doc.querySelector(`[name="${fieldDef.fieldId}"]`);
      if (byName) return { element: byName, matchStrategy: 'name', confidence: 0.82 };
    }

    return null;
  }

  static findButtonByText(doc, buttonText) {
    if (!doc) return null;
    const buttons = Array.from(doc.querySelectorAll('button, a[role="button"], input[type="submit"]'));
    for (const btn of buttons) {
      const txt = (btn.textContent || btn.value || '').trim();
      if (this.fuzzyMatch(txt, buttonText) > 0.8) {
        return btn;
      }
    }
    return null;
  }

  static detectUnexpectedState(doc) {
    if (!doc) return { isNormal: false, issue: 'Document unavailable' };

    const captcha = doc.querySelector('.captcha, #captcha, iframe[src*="recaptcha"], iframe[src*="turnstile"]');
    if (captcha) {
      return { isNormal: false, issue: 'CAPTCHA or anti-bot gate detected on target form' };
    }

    const fatalAlert = doc.querySelector('[data-bolform-error="fatal"], .session-expired');
    if (fatalAlert && fatalAlert.offsetParent !== null) {
      return { isNormal: false, issue: fatalAlert.textContent?.trim() || 'Unexpected form error state' };
    }

    return { isNormal: true, issue: null };
  }
}
