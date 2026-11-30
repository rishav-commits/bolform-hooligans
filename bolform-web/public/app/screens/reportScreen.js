import { safeTextContent } from '../security/sanitizer.js';
import { JOB_STATUS } from '../queue/models.js';

export function renderReportScreen(container, state, callbacks) {
  container.innerHTML = '';

  const wrapper = document.createElement('div');
  wrapper.className = 'max-w-5xl mx-auto w-full p-4 sm:p-6 space-y-4';

  const savedCount = state.fillJobs.filter((j) => j.status === JOB_STATUS.SAVED).length;
  const totalCount = state.fillJobs.length;

  const header = document.createElement('div');
  header.className = 'gov-card p-4 flex flex-wrap items-center justify-between gap-3';
  const h1 = document.createElement('h1');
  h1.className = 'text-lg sm:text-xl font-bold text-blue-900';
  h1.textContent = 'Visit Completion & Telemetry Report / प्रविष्टि पूर्ण एवं रिपोर्ट';

  const summaryBadge = document.createElement('span');
  summaryBadge.className = `px-3 py-1 rounded text-xs font-bold border ${
    savedCount === totalCount && totalCount > 0
      ? 'bg-green-50 text-green-800 border-green-300'
      : 'bg-yellow-50 text-yellow-800 border-yellow-300'
  }`;
  summaryBadge.textContent = `${savedCount}/${totalCount} Forms Saved`;

  header.append(h1, summaryBadge);
  wrapper.appendChild(header);

  // Section 1: Telemetry Table
  const tableCard = document.createElement('div');
  tableCard.className = 'bg-white border border-gray-300 rounded overflow-hidden shadow-sm';
  const tTitle = document.createElement('div');
  tTitle.className = 'bg-gray-100 border-b border-gray-300 px-4 py-2 text-xs font-bold uppercase tracking-wide text-blue-900';
  tTitle.textContent = '1. Pipeline & Multi-Tab Telemetry / प्रक्रिया विवरण';
  tableCard.appendChild(tTitle);

  const tableWrap = document.createElement('div');
  tableWrap.className = 'p-4';
  const table = document.createElement('table');
  table.className = 'w-full text-sm text-left border-collapse';
  const rows = [
    ['Patient Name', state.canonicalRecord?.patientName || '--'],
    ['Household ID', state.canonicalRecord?.householdId || state.householdId || '--'],
    ['Dictation Time', `${state.dictationMs || 0} ms`],
    ['Extraction Time', `${state.extractionMs || 0} ms`],
    ['Validation Time', `${state.validationMs || 0} ms`],
    ['Worker Review/Edit Time', `${state.editMs || 0} ms`]
  ];

  for (const [k, v] of rows) {
    const tr = document.createElement('tr');
    tr.className = 'border-b border-gray-200 last:border-b-0';
    const td1 = document.createElement('td');
    td1.className = 'py-2 font-semibold text-gray-700 w-1/2';
    td1.textContent = k;
    const td2 = document.createElement('td');
    td2.className = 'py-2 font-mono text-gray-900';
    safeTextContent(td2, String(v));
    tr.append(td1, td2);
    table.appendChild(tr);
  }
  tableWrap.appendChild(table);
  tableCard.appendChild(tableWrap);
  wrapper.appendChild(tableCard);

  // Section 2: Per-form summary
  const formsCard = document.createElement('div');
  formsCard.className = 'bg-white border border-gray-300 rounded overflow-hidden shadow-sm';
  const fTitle = document.createElement('div');
  fTitle.className = 'bg-gray-100 border-b border-gray-300 px-4 py-2 text-xs font-bold uppercase tracking-wide text-blue-900';
  fTitle.textContent = '2. Form Status Summary / प्रपत्र स्थिति सारांश';
  formsCard.appendChild(fTitle);

  const formsBody = document.createElement('div');
  formsBody.className = 'p-4 divide-y divide-gray-200';
  for (const job of state.fillJobs) {
    const profile = state.profiles.find((p) => p.profileId === job.profileId);
    const row = document.createElement('div');
    row.className = 'flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm';

    const name = document.createElement('span');
    name.className = 'font-semibold text-gray-800';
    safeTextContent(name, profile ? profile.formTitle : job.profileId);

    const status = document.createElement('span');
    status.className = `font-mono text-xs px-2 py-0.5 rounded border ${
      job.status === JOB_STATUS.SAVED
        ? 'bg-green-50 text-green-800 border-green-300'
        : 'bg-yellow-50 text-yellow-800 border-yellow-300'
    }`;
    safeTextContent(
      status,
      `${job.status} (Fill: ${job.fillMs || 0} ms, Verify: ${job.verifyMs || 0} ms)`
    );

    row.append(name, status);
    formsBody.appendChild(row);
  }
  formsCard.appendChild(formsBody);
  wrapper.appendChild(formsCard);

  // Security Notice
  const secNotice = document.createElement('div');
  secNotice.className = 'bg-blue-50 border border-blue-200 text-blue-900 rounded p-3 text-xs flex flex-wrap items-center justify-between gap-2';
  const secMsg = document.createElement('span');
  secMsg.textContent = 'Data is encrypted in IndexedDB and will be cleared automatically when you close this tab.';
  const clearBtn = document.createElement('button');
  clearBtn.type = 'button';
  clearBtn.className = 'px-3 py-1 rounded bg-red-600 text-white font-semibold hover:bg-red-700';
  clearBtn.textContent = 'Clear All Data Now';
  clearBtn.addEventListener('click', () => callbacks.onClearAllData());
  secNotice.append(secMsg, clearBtn);
  wrapper.appendChild(secNotice);

  // Next Actions
  const actions = document.createElement('div');
  actions.className = 'flex flex-wrap items-center justify-between gap-3';

  const sameHhBtn = document.createElement('button');
  sameHhBtn.type = 'button';
  sameHhBtn.className = 'px-5 py-2.5 rounded-md gov-btn-primary font-semibold';
  sameHhBtn.textContent = 'Next Person (Same Household)';
  sameHhBtn.addEventListener('click', () => callbacks.onNextPersonSameHousehold());

  const newHhBtn = document.createElement('button');
  newHhBtn.type = 'button';
  newHhBtn.className = 'px-5 py-2.5 rounded-md bg-gray-700 text-white font-semibold hover:bg-gray-800';
  newHhBtn.textContent = 'New Household';
  newHhBtn.addEventListener('click', () => callbacks.onNewHousehold());

  actions.append(sameHhBtn, newHhBtn);
  wrapper.appendChild(actions);

  container.appendChild(wrapper);
}
