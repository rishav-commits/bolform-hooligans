export class FieldHandler {
  static _getProtoSetter(element, tagName) {
    const win = element.ownerDocument?.defaultView || window;
    if (tagName === 'SELECT') {
      return Object.getOwnPropertyDescriptor(win.HTMLSelectElement.prototype, 'value')?.set;
    }
    if (tagName === 'TEXTAREA') {
      return Object.getOwnPropertyDescriptor(win.HTMLTextAreaElement.prototype, 'value')?.set;
    }
    return Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')?.set;
  }

  static fillField(inputEl, value, widgetType) {
    if (!inputEl) return { success: false, reason: 'Element missing' };

    try {
      const typeUpper = (widgetType || 'TEXT').toUpperCase();

      if (typeUpper === 'DROPDOWN') {
        const nativeSetter = this._getProtoSetter(inputEl, 'SELECT');
        const targetVal = String(value);
        // Match option by value or case-insensitive label
        let matchedVal = targetVal;
        for (const opt of Array.from(inputEl.options || [])) {
          if (
            opt.value.toLowerCase() === targetVal.toLowerCase() ||
            opt.textContent.trim().toLowerCase() === targetVal.toLowerCase()
          ) {
            matchedVal = opt.value;
            break;
          }
        }
        if (nativeSetter) nativeSetter.call(inputEl, matchedVal);
        else inputEl.value = matchedVal;
        inputEl.dispatchEvent(new Event('change', { bubbles: true }));
        return { success: true };
      }

      if (typeUpper === 'CHOICE') {
        const doc = inputEl.ownerDocument;
        const name = inputEl.getAttribute('name');
        const radios = name
          ? Array.from(doc.querySelectorAll(`input[type="radio"][name="${name}"]`))
          : Array.from(inputEl.querySelectorAll('input[type="radio"]'));
        const targetVal = String(value).toLowerCase();
        const match = radios.find(
          (r) =>
            r.value.toLowerCase() === targetVal ||
            (r.dataset.label || '').toLowerCase() === targetVal
        );
        if (!match) return { success: false, reason: `Radio option '${value}' not found` };
        match.checked = true;
        match.dispatchEvent(new Event('click', { bubbles: true }));
        match.dispatchEvent(new Event('change', { bubbles: true }));
        return { success: true };
      }

      // TEXT, TEXTAREA, NUMBER, DATE
      const tag = inputEl.tagName === 'TEXTAREA' ? 'TEXTAREA' : 'INPUT';
      const nativeSetter = this._getProtoSetter(inputEl, tag);
      if (nativeSetter) nativeSetter.call(inputEl, String(value));
      else inputEl.value = String(value);

      inputEl.dispatchEvent(new Event('input', { bubbles: true }));
      inputEl.dispatchEvent(new Event('change', { bubbles: true }));
      return { success: true };
    } catch (err) {
      return { success: false, reason: err.message };
    }
  }

  static readFieldValue(inputEl, widgetType) {
    if (!inputEl) return null;
    const typeUpper = (widgetType || 'TEXT').toUpperCase();

    if (typeUpper === 'DROPDOWN') {
      return inputEl.options?.[inputEl.selectedIndex]?.value ?? '';
    }
    if (typeUpper === 'CHOICE') {
      const doc = inputEl.ownerDocument;
      const name = inputEl.getAttribute('name');
      const checked = name
        ? doc.querySelector(`input[type="radio"][name="${name}"]:checked`)
        : inputEl.querySelector('input[type="radio"]:checked');
      return checked ? checked.value : '';
    }
    return inputEl.value ?? '';
  }
}
