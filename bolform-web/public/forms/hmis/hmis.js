import { MessageSigner } from '/app/security/hmac.js';

const reactiveState = {};
let updateCount = 0;

function updateSyncBadge() {
  const badge = document.getElementById('state-sync-badge');
  if (badge) {
    badge.textContent = `Reactive state: ${updateCount} field updates (${Object.keys(reactiveState).filter((k) => reactiveState[k]).length} filled)`;
  }
}

const form = document.getElementById('hmis-form');
for (const el of form.querySelectorAll('input, select, textarea')) {
  const handler = (e) => {
    reactiveState[e.target.name] = e.target.value;
    updateCount++;
    updateSyncBadge();
  };
  el.addEventListener('input', handler);
  el.addEventListener('change', handler);
}

form.addEventListener('submit', (e) => {
  e.preventDefault();
  document.getElementById('hmis-success').classList.remove('hidden');
});

// Join signed BroadcastChannel from URL hash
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
      console.warn('HMIS rejected unsigned BroadcastChannel message');
      return;
    }
    if (e.data.payload.profileId === 'hmis-maternal' && e.data.payload.type === 'READY_TO_SUBMIT') {
      hmacBadge.textContent = '✅ Verified & Ready';
    }
  };
}
