import { MessageSigner } from '/app/security/hmac.js';

const reactiveState = {};
let currentStep = 0;
const pages = Array.from(document.querySelectorAll('.poshan-page'));
const stepIndicator = document.getElementById('step-indicator');

function showStep(idx) {
  currentStep = Math.max(0, Math.min(pages.length - 1, idx));
  pages.forEach((p, i) => p.classList.toggle('hidden', i !== currentStep));
  stepIndicator.textContent = `Step ${currentStep + 1} of ${pages.length}`;
}

for (const btn of document.querySelectorAll('.poshan-next-btn')) {
  btn.addEventListener('click', () => showStep(currentStep + 1));
}
for (const btn of document.querySelectorAll('.poshan-prev-btn')) {
  btn.addEventListener('click', () => showStep(currentStep - 1));
}

const form = document.getElementById('poshan-form');
for (const el of form.querySelectorAll('input, select, textarea')) {
  const handler = (e) => {
    reactiveState[e.target.name] = e.target.value;
  };
  el.addEventListener('input', handler);
  el.addEventListener('change', handler);
}

form.addEventListener('submit', (e) => {
  e.preventDefault();
  document.getElementById('poshan-success').classList.remove('hidden');
});

const params = new URLSearchParams(window.location.hash.replace(/^#/, ''));
const sessionId = params.get('session');
const channelName = params.get('channel');
const hmacBadge = document.getElementById('hmac-status');

if (sessionId && channelName) {
  const signer = new MessageSigner(sessionId);
  const channel = new BroadcastChannel(channelName);
  hmacBadge.textContent = '🔒 HMAC Connected';
  channel.onmessage = async (e) => {
    const valid = await signer.verify(e.data);
    if (!valid) {
      console.warn('PM-Poshan rejected unsigned BroadcastChannel message');
      return;
    }
    if (e.data.payload.profileId === 'pm-poshan-nutrition' && e.data.payload.type === 'READY_TO_SUBMIT') {
      hmacBadge.textContent = '✅ Verified & Ready';
    }
  };
}
