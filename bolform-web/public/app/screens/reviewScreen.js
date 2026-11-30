import { safeTextContent, sanitizeText } from '../security/sanitizer.js';
import { getCanonicalField } from '../queue/models.js';

const FIELD_SECTIONS = [
  {
    title: '1. Patient Demographics / रोगी विवरण',
    fields: [
      { key: 'patientName', label: 'Patient Name / रोगी का नाम', type: 'text' },
      { key: 'ageYears', label: 'Age (Years) / उम्र', type: 'number' },
      { key: 'gender', label: 'Gender / लिंग', type: 'select', options: ['', 'Female', 'Male', 'Other'] },
      { key: 'householdId', label: 'Household ID / परिवार आईडी', type: 'text' }
    ]
  },
  {
    title: '2. Clinical Vitals & Symptoms / जांच एवं लक्षण',
    fields: [
      { key: 'bpSystolic', label: 'BP Systolic (mmHg)', type: 'number' },
      { key: 'bpDiastolic', label: 'BP Diastolic (mmHg)', type: 'number' },
      { key: 'tempF', label: 'Temperature (°F)', type: 'number' },
      { key: 'symptoms', label: 'Symptoms / लक्षण (comma-separated)', type: 'text' }
    ]
  },
  {
    title: '3. Prescription, Address & Schedule / दवाई, पता एवं तिथि',
    fields: [
      { key: 'medicines', label: 'Medicines / दवाई (comma-separated)', type: 'text', isMedicine: true },
      { key: 'address', label: 'Address / पता', type: 'text' },
      { key: 'visitDate', label: 'Visit Date (ISO)', type: 'date' },
      { key: 'followUpDate', label: 'Follow-up Date', type: 'date' }
    ]
  }
];

export function renderReviewScreen(container, state, callbacks) {
  container.innerHTML = '';

  const wrapper = document.createElement('div');
  wrapper.className = 'max-w-5xl mx-auto w-full p-4 sm:p-6 space-y-4';

  // Header
  const header = document.createElement('div');
  header.className = 'gov-card p-4 flex flex-wrap items-center justify-between gap-3';

  const leftHead = document.createElement('div');
  const h1 = document.createElement('h1');
  h1.className = 'text-lg sm:text-xl font-bold text-blue-900';
  h1.textContent = 'Review & Confirm Extracted Record / प्रविष्टि सत्यापन';
  const timing = document.createElement('div');
  timing.className = 'text-xs text-gray-500 mt-0.5';
  timing.textContent = `Extracted in ${state.extractionMs} ms • Validated in ${state.validationMs} ms`;
  leftHead.append(h1, timing);

  const ttsRow = document.createElement('div');
  ttsRow.className = 'flex flex-wrap items-center gap-2';

  const ttsHiBtn = document.createElement('button');
  ttsHiBtn.type = 'button';
  ttsHiBtn.className = 'px-3 py-1.5 rounded bg-blue-900 text-white text-xs font-semibold hover:bg-blue-800';
  ttsHiBtn.textContent = 'Read Back (Hindi)';
  ttsHiBtn.addEventListener('click', () => callbacks.onSpeak(true));

  const ttsEnBtn = document.createElement('button');
  ttsEnBtn.type = 'button';
  ttsEnBtn.className = 'px-3 py-1.5 rounded bg-blue-50 text-blue-900 border border-blue-300 text-xs font-semibold hover:bg-blue-100';
  ttsEnBtn.textContent = 'Read Back (English)';
  ttsEnBtn.addEventListener('click', () => callbacks.onSpeak(false));

  const ttsStopBtn = document.createElement('button');
  ttsStopBtn.type = 'button';
  ttsStopBtn.className = 'px-2.5 py-1.5 rounded bg-gray-200 text-gray-800 text-xs font-semibold hover:bg-gray-300';
  ttsStopBtn.textContent = 'Stop';
  ttsStopBtn.addEventListener('click', () => callbacks.onStopSpeak());

  ttsRow.append(ttsHiBtn, ttsEnBtn, ttsStopBtn);
  header.append(leftHead, ttsRow);
  wrapper.appendChild(header);

  // Validation Summary Banner
  const issues = state.validationResult?.issues || [];
  if (issues.length > 0) {
    const valCard = document.createElement('div');
    const hasFatal = issues.some((i) => i.isFatal);
    valCard.className = hasFatal
      ? 'bg-red-600 border border-red-700 text-white rounded p-3.5 space-y-1 shadow-sm'
      : 'bg-yellow-50 border border-yellow-400 text-yellow-900 rounded p-3.5 space-y-1';
    const valTitle = document.createElement('div');
    valTitle.className = 'text-sm font-bold';
    valTitle.textContent = hasFatal ? 'Validation Errors (Must Fix Before Filling)' : 'Validation Advisories';
    valCard.appendChild(valTitle);

    for (const issue of issues) {
      const item = document.createElement('div');
      item.className = 'text-xs flex items-center gap-1.5';
      safeTextContent(item, `${issue.isFatal ? '• [FATAL]' : '• [WARN]'} ${issue.fieldName}: ${issue.message}`);
      valCard.appendChild(item);
    }
    wrapper.appendChild(valCard);
  }

  // Structured NIC-style Form Sections
  const record = state.canonicalRecord;
  const sourceMap = state.sourceSentences || {};
  const candidates = state.candidates || [];

  for (const section of FIELD_SECTIONS) {
    const secCard = document.createElement('div');
    secCard.className = 'bg-white border border-gray-300 rounded overflow-hidden shadow-sm';

    const secHeader = document.createElement('div');
    secHeader.className = 'bg-gray-100 border-b border-gray-300 px-4 py-2 text-xs font-bold uppercase tracking-wide text-blue-900';
    secHeader.textContent = section.title;
    secCard.appendChild(secHeader);

    const grid = document.createElement('div');
    grid.className = 'grid grid-cols-1 md:grid-cols-2 gap-4 p-4';

    for (const def of section.fields) {
      const cell = document.createElement('div');
      const fieldIssues = issues.filter((i) => i.fieldName === def.key);
      const isFatal = fieldIssues.some((i) => i.isFatal);
      const isWarn = fieldIssues.length > 0 && !isFatal;

      cell.className = 'space-y-1';

      const labelRow = document.createElement('div');
      labelRow.className = 'flex items-center justify-between gap-2';
      const lbl = document.createElement('label');
      lbl.className = 'text-xs font-semibold text-gray-800';
      lbl.textContent = def.label;
      labelRow.appendChild(lbl);

      if (isFatal) {
        const errTag = document.createElement('span');
        errTag.className = 'text-xs font-bold text-red-700 bg-red-100 px-1.5 py-0.5 rounded';
        errTag.textContent = 'Invalid';
        labelRow.appendChild(errTag);
      }

      cell.appendChild(labelRow);

      // Self-correction notice
      const corrCandidate = candidates.find((c) => c.fieldName === def.key && c.selfCorrectionInfo);
      if (corrCandidate) {
        const corrBadge = document.createElement('div');
        corrBadge.className = 'text-xs bg-yellow-50 border border-yellow-300 text-yellow-900 px-2 py-0.5 rounded font-medium';
        safeTextContent(
          corrBadge,
          `Corrected: "${corrCandidate.selfCorrectionInfo.originalValue}" → "${corrCandidate.selfCorrectionInfo.correctedValue}"`
        );
        cell.appendChild(corrBadge);
      }

      const rawVal = getCanonicalField(record, def.key);
      const displayVal = Array.isArray(rawVal) ? rawVal.join(', ') : (rawVal == null ? '' : String(rawVal));

      let inputEl;
      if (def.type === 'select') {
        inputEl = document.createElement('select');
        for (const optVal of def.options) {
          const opt = document.createElement('option');
          opt.value = optVal;
          opt.textContent = optVal || '-- Select --';
          if (optVal === displayVal) opt.selected = true;
          inputEl.appendChild(opt);
        }
      } else {
        inputEl = document.createElement('input');
        inputEl.type = def.type;
        if (def.key === 'tempF') inputEl.step = '0.1';
        inputEl.value = displayVal;
      }
      inputEl.className = `w-full border rounded px-2.5 py-1.5 text-sm bg-white focus:outline-none focus:ring-1 ${
        isFatal
          ? 'border-red-500 bg-red-50 focus:ring-red-600'
          : isWarn
            ? 'border-yellow-400 focus:ring-yellow-500'
            : 'border-gray-300 focus:border-blue-800 focus:ring-blue-800'
      }`;
      inputEl.addEventListener('change', (e) => {
        callbacks.onFieldEdit(def.key, sanitizeText(e.target.value));
      });
      cell.appendChild(inputEl);

      // Medicine mandatory confirmation (Threat T19)
      if (def.isMedicine && Array.isArray(rawVal) && rawVal.length > 0) {
        const medBox = document.createElement('div');
        medBox.className = 'bg-yellow-50 border border-yellow-300 rounded p-2 space-y-1.5 mt-1';
        const medHeader = document.createElement('div');
        medHeader.className = 'text-xs font-bold text-yellow-900';
        medHeader.textContent = 'Confirm Medicines (Required before filling):';
        medBox.appendChild(medHeader);

        for (const med of rawVal) {
          const isConfirmed = Boolean(state.confirmedMedicines?.[med]);
          const row = document.createElement('div');
          row.className = 'flex items-center justify-between gap-2 text-xs';
          const medName = document.createElement('span');
          medName.className = 'font-medium text-gray-900';
          safeTextContent(medName, med);

          const cBtn = document.createElement('button');
          cBtn.type = 'button';
          cBtn.className = isConfirmed
            ? 'px-2.5 py-1 rounded bg-green-700 text-white font-semibold'
            : 'px-2.5 py-1 rounded bg-yellow-600 text-white font-semibold hover:bg-yellow-700';
          cBtn.textContent = isConfirmed ? 'Confirmed' : 'Confirm';
          cBtn.addEventListener('click', () => callbacks.onConfirmMedicine(med));

          row.append(medName, cBtn);
          medBox.appendChild(row);
        }
        cell.appendChild(medBox);
      }

      // Source sentence backtracking (subtle)
      const src = sourceMap[def.key];
      if (src) {
        const srcEl = document.createElement('div');
        srcEl.className = 'text-xs text-gray-400 truncate';
        srcEl.title = `Source: "${src}"`;
        safeTextContent(srcEl, `Source: "${src}"`);
        cell.appendChild(srcEl);
      }

      grid.appendChild(cell);
    }

    secCard.appendChild(grid);
    wrapper.appendChild(secCard);
  }

  // Target Forms Selection
  const formsCard = document.createElement('div');
  formsCard.className = 'gov-card p-4 space-y-3';

  const formsHeaderRow = document.createElement('div');
  formsHeaderRow.className = 'flex flex-wrap items-center justify-between gap-2';

  const formsTitle = document.createElement('div');
  formsTitle.className = 'text-sm font-bold text-blue-900';
  formsTitle.textContent = 'Select Target Government Portals to Fill (Mock Simulation Forms):';

  const mockHeaderBadge = document.createElement('span');
  mockHeaderBadge.className = 'mock-pill';
  mockHeaderBadge.textContent = '🧪 Local Mock Sandbox Only';

  formsHeaderRow.append(formsTitle, mockHeaderBadge);
  formsCard.appendChild(formsHeaderRow);

  const mockNotice = document.createElement('div');
  mockNotice.className = 'bg-yellow-50 border border-yellow-300 text-yellow-900 rounded px-3 py-2 text-xs';
  mockNotice.textContent =
    'ℹ️ Simulation Notice: These are local mock demonstration forms replicating HMIS Maternal Health, PM-Poshan Nutrition, and ODK Collect layouts — not connected to live Government of India portals.';
  formsCard.appendChild(mockNotice);

  const formsRow = document.createElement('div');
  formsRow.className = 'grid grid-cols-1 md:grid-cols-3 gap-3';

  for (const profile of state.profiles) {
    const lbl = document.createElement('label');
    lbl.className = 'flex items-start gap-2.5 p-2.5 rounded border border-gray-200 bg-gray-50 hover:bg-blue-50 hover:border-blue-300 text-sm cursor-pointer transition-colors';
    const cb = document.createElement('input');
    cb.type = 'checkbox';
    cb.checked = state.selectedProfileIds.includes(profile.profileId);
    cb.className = 'h-4 w-4 mt-0.5 text-blue-900 shrink-0';
    cb.addEventListener('change', (e) => {
      callbacks.onToggleProfile(profile.profileId, e.target.checked);
    });

    const textCol = document.createElement('div');
    textCol.className = 'flex flex-col gap-1';

    const span = document.createElement('span');
    span.className = 'font-semibold text-gray-900 leading-tight';
    safeTextContent(span, profile.formTitle);

    const mockTag = document.createElement('span');
    mockTag.className = 'mock-pill self-start';
    mockTag.textContent = 'Mock Form (Demo)';

    textCol.append(span, mockTag);
    lbl.append(cb, textCol);
    formsRow.appendChild(lbl);
  }
  formsCard.appendChild(formsRow);
  wrapper.appendChild(formsCard);

  // Action Buttons
  const meds = Array.isArray(record.medicines) ? record.medicines : [];
  const allMedsConfirmed = meds.every((m) => Boolean(state.confirmedMedicines?.[m]));
  const hasFatal = !state.validationResult?.isValid;
  const hasProfiles = state.selectedProfileIds.length > 0;

  const footer = document.createElement('div');
  footer.className = 'flex flex-wrap items-center justify-between gap-3 pt-2';

  const backBtn = document.createElement('button');
  backBtn.type = 'button';
  backBtn.className = 'px-4 py-2 rounded-md bg-gray-200 text-gray-800 text-sm font-semibold hover:bg-gray-300';
  backBtn.textContent = '← Back to Transcript';
  backBtn.addEventListener('click', () => callbacks.onBack());

  const fillBtn = document.createElement('button');
  fillBtn.type = 'button';
  fillBtn.className = 'px-6 py-2.5 rounded-md gov-btn-submit font-semibold disabled:opacity-50 disabled:cursor-not-allowed';
  fillBtn.textContent = 'Confirm & Fill All →';
  fillBtn.disabled = !allMedsConfirmed || hasFatal || !hasProfiles || state.isStartingFill;

  if (!allMedsConfirmed) {
    fillBtn.title = 'Please confirm all medicine items first';
  } else if (hasFatal) {
    fillBtn.title = 'Please resolve fatal validation errors first';
  }

  fillBtn.addEventListener('click', () => {
    fillBtn.disabled = true; // Debounce against double-click (Threat T11)
    callbacks.onConfirmAndFill();
  });

  footer.append(backBtn, fillBtn);
  wrapper.appendChild(footer);

  container.appendChild(wrapper);
}
