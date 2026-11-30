// SECURITY: AES-GCM encryption for PII fields in IndexedDB
// Key lives only in memory — dies when tab closes

export class SessionCrypto {
  constructor() {
    this.key = null;
    this.sessionId = crypto.randomUUID();
  }

  async init() {
    this.key = await crypto.subtle.generateKey(
      { name: 'AES-GCM', length: 256 },
      false, // NOT extractable — cannot be read from memory via console
      ['encrypt', 'decrypt']
    );
  }

  async encrypt(plaintext) {
    if (!this.key) throw new Error('Crypto not initialized');
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const encoded = new TextEncoder().encode(JSON.stringify(plaintext));
    const ciphertext = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv },
      this.key,
      encoded
    );
    return {
      iv: Array.from(iv),
      data: Array.from(new Uint8Array(ciphertext))
    };
  }

  async decrypt(encrypted) {
    if (!this.key) throw new Error('Crypto not initialized');
    const decrypted = await crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: new Uint8Array(encrypted.iv) },
      this.key,
      new Uint8Array(encrypted.data)
    );
    return JSON.parse(new TextDecoder().decode(decrypted));
  }
}
