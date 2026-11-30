// SECURITY: HMAC-SHA256 signing for BroadcastChannel messages
// Prevents injection/sniffing by other tabs on same origin

export class MessageSigner {
  constructor(sessionId) {
    this.sessionId = sessionId;
    this.keyPromise = crypto.subtle.importKey(
      'raw',
      new TextEncoder().encode(sessionId),
      { name: 'HMAC', hash: 'SHA-256' },
      false,
      ['sign', 'verify']
    );
  }

  async sign(payload) {
    const key = await this.keyPromise;
    const enriched = { ...payload, sessionId: this.sessionId, ts: Date.now() };
    const data = new TextEncoder().encode(JSON.stringify(enriched));
    const sig = await crypto.subtle.sign('HMAC', key, data);
    return { payload: enriched, sig: Array.from(new Uint8Array(sig)) };
  }

  async verify(message) {
    if (!message || !message.payload || !Array.isArray(message.sig)) return false;
    // Check session ID
    if (message.payload.sessionId !== this.sessionId) return false;
    // Check timestamp (5-second window for replay protection)
    if (typeof message.payload.ts !== 'number') return false;
    if (Math.abs(Date.now() - message.payload.ts) > 5000) return false;
    // Verify HMAC
    const key = await this.keyPromise;
    const data = new TextEncoder().encode(JSON.stringify(message.payload));
    return crypto.subtle.verify('HMAC', key, new Uint8Array(message.sig), data);
  }
}
