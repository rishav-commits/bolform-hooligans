export class UINavigator {
  constructor(sessionCrypto, messageSigner) {
    this.openFrames = new Map();
    this.signer = messageSigner;
    this.onFocusCallback = null;
    // SECURITY (Threat T7, T8): Channel name includes random session ID
    this.channelName = `bolform-nav-${sessionCrypto.sessionId}`;
    this.channel = new BroadcastChannel(this.channelName);
    this.messageListeners = new Set();

    this.channel.onmessage = async (e) => {
      // SECURITY: Verify HMAC before processing
      const isValid = await this.signer.verify(e.data);
      if (!isValid) {
        console.warn('Rejected unsigned or expired BroadcastChannel message');
        return;
      }
      for (const listener of this.messageListeners) {
        listener(e.data.payload);
      }
    };
  }

  onMessage(listener) {
    this.messageListeners.add(listener);
    return () => this.messageListeners.delete(listener);
  }

  setFocusHandler(fn) {
    this.onFocusCallback = fn;
  }

  registerFrame(profileId, iframeEl) {
    const existing = this.openFrames.get(profileId);
    this.openFrames.set(profileId, {
      iframeEl,
      url: existing?.url || '',
      status: existing?.status || 'mounted'
    });
  }

  clearFrames() {
    this.openFrames.clear();
  }

  buildFormUrl(formUrl) {
    return `${formUrl}#session=${encodeURIComponent(this.signer.sessionId)}&channel=${encodeURIComponent(this.channelName)}`;
  }

  async openForm(profileId, formUrl) {
    const entry = this.openFrames.get(profileId);
    if (!entry || !entry.iframeEl || !entry.iframeEl.isConnected) {
      throw new Error('TAB_CLOSED');
    }

    const targetUrl = this.buildFormUrl(formUrl);
    entry.url = formUrl;
    entry.status = 'opening';

    // Load or reload the iframe cleanly
    const loadPromise = this.waitForLoad(entry.iframeEl);
    entry.iframeEl.src = targetUrl;
    await loadPromise;

    entry.status = 'ready';
    return entry;
  }

  waitForLoad(iframe, timeoutMs = 8000) {
    return new Promise((resolve, reject) => {
      if (!iframe || !iframe.isConnected) {
        reject(new Error('TAB_CLOSED'));
        return;
      }

      let settled = false;
      const finish = (err) => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        iframe.removeEventListener('load', onLoad);
        if (err) reject(err);
        else resolve();
      };

      const onLoad = () => {
        try {
          if (iframe.contentWindow?.location.origin !== window.location.origin) {
            finish(new Error('CROSS_ORIGIN_BLOCKED'));
            return;
          }
          finish();
        } catch (e) {
          finish(new Error('CROSS_ORIGIN_BLOCKED'));
        }
      };

      const timer = setTimeout(() => finish(), timeoutMs);
      iframe.addEventListener('load', onLoad, { once: true });
    });
  }

  // SECURITY (Threat T9): Origin validation on every DOM access
  getDocument(profileId) {
    const entry = this.openFrames.get(profileId);
    if (!entry || !entry.iframeEl || !entry.iframeEl.isConnected) {
      throw new Error('TAB_CLOSED');
    }

    try {
      if (entry.iframeEl.contentWindow.location.origin !== window.location.origin) {
        throw new Error('ORIGIN_MISMATCH');
      }
    } catch (e) {
      if (e.name === 'SecurityError') throw new Error('CROSS_ORIGIN_BLOCKED');
      throw e;
    }

    const doc = entry.iframeEl.contentDocument;
    if (!doc) throw new Error('TAB_CLOSED');
    return doc;
  }

  isTabClosed(profileId) {
    const entry = this.openFrames.get(profileId);
    return !entry || !entry.iframeEl || !entry.iframeEl.isConnected;
  }

  focusTab(profileId) {
    const entry = this.openFrames.get(profileId);
    if (entry && entry.iframeEl && entry.iframeEl.isConnected) {
      this.onFocusCallback?.(profileId);
      entry.iframeEl.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      return true;
    }
    return false;
  }

  async sendSignedMessage(message) {
    const signed = await this.signer.sign(message);
    this.channel.postMessage(signed);
  }
}
