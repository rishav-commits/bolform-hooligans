import { MessageSigner } from '/app/security/hmac.js';

const reactiveState = {};
let currentCard = 0;
const cards = Array.from(document.querySelectorAll('.odk-card'));
const cardCount = document.getElementById('odk-card-count');
const progressBar = document.getElementById('odk-progress');
const summaryBox = document.getElementById('odk-summary-box');

function renderSummary() {
  if (!summaryBox) return;
  summaryBox.innerHTML = '';
  for (const [k, v] of Object.entries(reactiveState)) {
    if (!v) continue;
    const row = document.createElement('div');
    row.textContent = `${k}: ${v}`;
    summaryBox.appendChild(row);
  }
}

function showCard(idx) {
  currentCard = Math.max(0, Math.min(cards.length - 1, idx));
  cards.forEach((c, i) => c.classList.toggle('hidden', i !== currentCard));
  cardCount.textContent = `Card ${currentCard + 1} / ${cards.length}`;
  progressBar.style.width = `${((currentCard + 1) / cards.length) * 100}%`;
  if (currentCard === cards.length - 1) renderSummary();
}

for (const btn of document.querySelectorAll('.odk-next-btn')) {
  btn.addEventListener('click', () => showCard(currentCard + 1));
}
for (const btn of document.querySelectorAll('.odk-prev-btn')) {
  btn.addEventListener('click', () => showCard(currentCard - 1));
}

const form = document.getElementById('odk-form');
for (const el of form.querySelectorAll('input, select, textarea')) {
  const handler = (e) => {
    reactiveState[e.target.name] = e.target.value;
    if (currentCard === cards.length - 1) renderSummary();
  };
  el.addEventListener('input', handler);
  el.addEventListener('change', handler);
}

form.addEventListener('submit', (e) => {
  e.preventDefault();
  document.getElementById('odk-success').classList.remove('hidden');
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
      console.warn('ODK rejected unsigned BroadcastChannel message');
      return;
    }
    if (e.data.payload.profileId === 'odk-household-visit' && e.data.payload.type === 'READY_TO_SUBMIT') {
      hmacBadge.textContent = '✅ Verified & Ready';
    }
  };
}
