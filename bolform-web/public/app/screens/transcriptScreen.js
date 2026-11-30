import {
  MAX_TRANSCRIPT_LENGTH,
  sanitizeText,
  validateTranscriptLength,
  safeTextContent
} from '../security/sanitizer.js';

const QUICK_SAMPLES = [
  {
    label: 'Sunita Devi',
    text: 'Marij Sunita Devi, umar 45 saal, BP 120/80 hai, bukhar 101.4 F, sar dard aur khasi hai, paracetamol 500mg diya'
  },
  {
    label: 'Ramesh Kumar',
    text: 'Patient Ramesh Kumar, age 58 years, male, BP 152/94, chakkar aur kamzori hai, amlodipine 5mg tablet diya, address Rampur Ward 4'
  },
  {
    label: 'Anita',
    text: 'Marij Anita Kumari, umar 26 saal, mahila, BP 110/72, temp 98.6 F, iron folic acid tablet diya, aaj visit'
  },
  {
    label: 'Rafiq',
    text: 'Patient Rafiq Alam, age 8 years, male, dast aur ulti hai, temp 100.8 F, ORS packet aur zinc 20mg diya'
  }
];

export function renderTranscriptScreen(container, state, callbacks) {
  container.innerHTML = '';

  const wrapper = document.createElement('div');
  wrapper.className = 'max-w-5xl mx-auto w-full p-4 sm:p-6 space-y-4';

  // Header
  const header = document.createElement('header');
  header.className = 'gov-card p-4 flex flex-wrap items-center justify-between gap-3';

  const brand = document.createElement('div');
  brand.className = 'flex items-center gap-2';
  const title = document.createElement('h1');
  title.className = 'text-lg sm:text-xl font-bold text-blue-900';
  title.textContent = '📝 Patient Dictation & Intake / रोगी विवरण प्रविष्टि';
  brand.append(title);

  const controls = document.createElement('div');
  controls.className = 'flex flex-wrap items-center gap-4';

  // STT Toggle
  const sttWrap = document.createElement('div');
  sttWrap.className = 'flex items-center gap-2';
  const sttLabel = document.createElement('span');
  sttLabel.className = 'text-sm font-medium text-gray-700';
  sttLabel.textContent = '🎤 Built-in STT';

  const toggleBtn = document.createElement('button');
  toggleBtn.type = 'button';
  toggleBtn.setAttribute('aria-pressed', String(state.sttEnabled));
  toggleBtn.className = `stt-toggle-track ${state.sttEnabled ? 'is-on bg-red-600' : 'bg-gray-300'}`;
  if (!state.sttSupported) {
    toggleBtn.disabled = true;
    toggleBtn.title = 'Not supported in this browser. Use Chrome or Edge.';
    toggleBtn.className += ' opacity-50 cursor-not-allowed';
  }
  const thumb = document.createElement('span');
  thumb.className = 'stt-toggle-thumb';
  toggleBtn.appendChild(thumb);

  const sttStatusText = document.createElement('span');
  sttStatusText.className = `text-xs font-bold ${state.sttEnabled ? 'text-red-600' : 'text-gray-500'}`;
  sttStatusText.textContent = state.sttEnabled ? 'ON' : 'OFF';

  toggleBtn.addEventListener('click', () => {
    callbacks.onToggleSTT(!state.sttEnabled);
  });

  sttWrap.append(sttLabel, toggleBtn, sttStatusText);
  controls.append(sttWrap);
  header.append(brand, controls);
  wrapper.appendChild(header);

  // Info Banner (solid blue matching Extract & Review button, white text)
  const infoBanner = document.createElement('div');
  infoBanner.className = 'bg-blue-600 border border-blue-700 text-white font-medium rounded-lg p-3 text-sm';
  infoBanner.textContent = 'Dictate via Wispr Flow Desktop or type below. 100% on-device processing. Zero cloud calls.';
  wrapper.appendChild(infoBanner);

  // STT Cloud Disclosure Banner (orange, shown when STT is ON)
  if (state.sttEnabled) {
    const sttBanner = document.createElement('div');
    sttBanner.className = 'bg-yellow-50 border border-yellow-400 text-yellow-900 rounded-lg p-3 space-y-2';

    const warnLine = document.createElement('div');
    warnLine.className = 'text-sm font-medium';
    warnLine.textContent = '⚠️ Browser STT may send audio to cloud for processing. For fully offline speech, use Wispr Flow Desktop.';

    const recRow = document.createElement('div');
    recRow.className = 'flex flex-wrap items-center justify-between gap-2';

    const recLeft = document.createElement('div');
    recLeft.className = 'flex items-center gap-2 text-sm font-semibold';
    if (state.sttListening) {
      const dot = document.createElement('span');
      dot.className = 'rec-dot';
      const txt = document.createElement('span');
      txt.className = 'text-red-700';
      txt.textContent = 'Listening... speak in Hindi/Hinglish (REC)';
      recLeft.append(dot, txt);
    } else {
      const txt = document.createElement('span');
      txt.className = 'text-gray-700';
      txt.textContent = 'STT paused.';
      recLeft.append(txt);
    }

    const recBtns = document.createElement('div');
    recBtns.className = 'flex items-center gap-2';

    const stopBtn = document.createElement('button');
    stopBtn.type = 'button';
    stopBtn.className = 'px-3 py-1 rounded bg-red-600 text-white text-xs font-semibold hover:bg-red-700';
    stopBtn.textContent = state.sttListening ? '⏹️ Stop' : '▶️ Resume';
    stopBtn.addEventListener('click', () => {
      if (state.sttListening) callbacks.onStopSTT();
      else callbacks.onStartSTT();
    });

    const restartBtn = document.createElement('button');
    restartBtn.type = 'button';
    restartBtn.className = 'px-3 py-1 rounded bg-gray-700 text-white text-xs font-semibold hover:bg-gray-800';
    restartBtn.textContent = '🔄 Clear & Restart';
    restartBtn.addEventListener('click', () => {
      callbacks.onClearAndRestartSTT();
    });

    recBtns.append(stopBtn, restartBtn);
    recRow.append(recLeft, recBtns);
    sttBanner.append(warnLine, recRow);

    if (state.sttError) {
      const errDiv = document.createElement('div');
      errDiv.className = 'text-xs text-red-700 font-medium';
      safeTextContent(errDiv, state.sttError);
      sttBanner.appendChild(errDiv);
    }

    wrapper.appendChild(sttBanner);
  }

  // Transcript Box Card
  const card = document.createElement('div');
  card.className = 'bg-white rounded-lg shadow p-4 space-y-3';

  const counterRow = document.createElement('div');
  counterRow.className = 'flex items-center justify-between text-xs text-gray-600';
  const lbl = document.createElement('span');
  lbl.className = 'font-semibold text-sm text-gray-800';
  lbl.textContent = 'Patient Dictation Transcript (10,000 char limit)';
  const counter = document.createElement('span');
  counter.className = 'font-mono';
  counter.textContent = `${(state.transcript || '').length}/${MAX_TRANSCRIPT_LENGTH}`;
  counterRow.append(lbl, counter);

  const barBg = document.createElement('div');
  barBg.className = 'w-full h-1.5 bg-gray-200 rounded overflow-hidden';
  const barFill = document.createElement('div');
  barFill.className = 'h-full bg-blue-600 progress-bar-fill';
  const pct = Math.min(100, Math.round(((state.transcript || '').length / MAX_TRANSCRIPT_LENGTH) * 100));
  barFill.style.width = `${pct}%`;
  barBg.appendChild(barFill);

  const textarea = document.createElement('textarea');
  textarea.rows = 6;
  textarea.placeholder = 'Speak via Wispr Flow Desktop, toggle Built-in STT ON, or type/select a sample below...';
  textarea.className = 'w-full border border-gray-300 rounded-md p-3 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500';
  textarea.value = state.transcript || '';

  const truncWarn = document.createElement('div');
  truncWarn.className = 'text-xs text-red-600 font-medium hidden';

  const interimBox = document.createElement('div');
  interimBox.className = 'text-xs text-gray-500 italic min-h-[1rem]';
  safeTextContent(interimBox, state.sttInterim ? `Interim: ${state.sttInterim}` : '');

  const extractBtn = document.createElement('button');
  extractBtn.type = 'button';
  extractBtn.className = 'w-full sm:w-auto px-6 py-2.5 rounded-md bg-blue-600 text-white font-semibold hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed';
  extractBtn.textContent = 'Extract & Review →';
  extractBtn.disabled = !(state.transcript && state.transcript.trim().length > 0);

  const dictationLabel = document.createElement('div');
  dictationLabel.className = 'text-xs text-gray-500';
  dictationLabel.textContent = `⏱️ Dictation: ${state.dictationMs > 0 ? `${state.dictationMs} ms` : '-- ms'}`;

  const updateTextareaUI = (rawVal) => {
    const clean = sanitizeText(rawVal);
    const { valid, text, warning } = validateTranscriptLength(clean);
    if (!valid) {
      textarea.value = text;
      safeTextContent(truncWarn, warning);
      truncWarn.classList.remove('hidden');
    } else {
      truncWarn.classList.add('hidden');
    }
    counter.textContent = `${text.length}/${MAX_TRANSCRIPT_LENGTH}`;
    barFill.style.width = `${Math.min(100, Math.round((text.length / MAX_TRANSCRIPT_LENGTH) * 100))}%`;
    extractBtn.disabled = text.trim().length === 0;
    callbacks.onTranscriptChange(text);
    dictationLabel.textContent = `⏱️ Dictation: ${state.dictationMs > 0 ? `${state.dictationMs} ms` : '-- ms'}`;
  };

  textarea.addEventListener('input', (e) => {
    updateTextareaUI(e.target.value);
  });

  extractBtn.addEventListener('click', () => {
    callbacks.onExtract();
  });

  // Quick Samples
  const samplesWrap = document.createElement('div');
  samplesWrap.className = 'space-y-1.5';
  const samplesTitle = document.createElement('div');
  samplesTitle.className = 'text-xs font-semibold text-gray-600';
  samplesTitle.textContent = 'Quick Samples:';
  const samplesRow = document.createElement('div');
  samplesRow.className = 'flex flex-wrap gap-2';

  for (const sample of QUICK_SAMPLES) {
    const sBtn = document.createElement('button');
    sBtn.type = 'button';
    sBtn.className = 'px-3 py-1.5 text-xs bg-gray-100 hover:bg-gray-200 border border-gray-300 rounded-md font-medium text-gray-800';
    sBtn.textContent = sample.label;
    sBtn.addEventListener('click', () => {
      textarea.value = sample.text;
      updateTextareaUI(sample.text);
    });
    samplesRow.appendChild(sBtn);
  }
  samplesWrap.append(samplesTitle, samplesRow);

  const actionRow = document.createElement('div');
  actionRow.className = 'flex flex-wrap items-center justify-between gap-3 pt-2';
  actionRow.append(dictationLabel, extractBtn);

  card.append(counterRow, barBg, textarea, truncWarn, interimBox, samplesWrap, actionRow);
  wrapper.appendChild(card);

  // Security Footer
  const footer = document.createElement('footer');
  footer.className = 'bg-gray-200 rounded-lg p-3 flex flex-wrap items-center justify-between gap-3 text-xs text-gray-700';
  const secText = document.createElement('span');
  secText.textContent = '🔒 All processing runs in your browser. No data sent to any server. Data encrypted & auto-cleared on close.';
  const clearBtn = document.createElement('button');
  clearBtn.type = 'button';
  clearBtn.className = 'px-3 py-1.5 rounded bg-red-100 text-red-800 hover:bg-red-200 font-semibold border border-red-300';
  clearBtn.textContent = '🗑️ Clear All Data Now';
  clearBtn.addEventListener('click', () => {
    callbacks.onClearAllData();
  });
  footer.append(secText, clearBtn);
  wrapper.appendChild(footer);

  container.appendChild(wrapper);
}
