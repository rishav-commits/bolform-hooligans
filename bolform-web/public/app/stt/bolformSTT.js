import { sanitizeText } from '../security/sanitizer.js';

export class BolFormSTT {
  constructor() {
    this.recognition = null;
    this.isEnabled = false; // SECURITY (Threat T22): DEFAULT OFF
    this.isListening = false;
    this.interimTranscript = '';
    this.onResult = null;
    this.onError = null;
    this.onStateChange = null;
    this.silenceTimer = null;
    this.supported =
      typeof window !== 'undefined' &&
      ('webkitSpeechRecognition' in window || 'SpeechRecognition' in window);
  }

  _resetSilenceTimer() {
    if (this.silenceTimer) clearTimeout(this.silenceTimer);
    if (!this.isListening) return;
    // SECURITY (Threat T22): Auto-stop after 60s of silence
    this.silenceTimer = setTimeout(() => {
      if (this.isListening) {
        this.stopListening();
        this.onError?.('Auto-stopped after 60 seconds of silence.');
      }
    }, 60000);
  }

  enable() {
    if (!this.supported) {
      this.onError?.('Web Speech API not supported in this browser. Use Chrome or Edge.');
      return false;
    }

    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    this.recognition = new SpeechRecognition();
    this.recognition.continuous = true;
    this.recognition.interimResults = true;
    this.recognition.lang = 'hi-IN';
    this.recognition.maxAlternatives = 1;

    this.recognition.onresult = (event) => {
      this._resetSilenceTimer();
      let interim = '';
      let final = '';
      for (let i = event.resultIndex; i < event.results.length; i++) {
        const transcript = event.results[i][0].transcript;
        if (event.results[i].isFinal) {
          final += transcript + ' ';
        } else {
          interim += transcript;
        }
      }
      // SECURITY: Sanitize speech output just like typed input
      if (final.trim()) {
        const cleanFinal = sanitizeText(final.trim());
        this.onResult?.(cleanFinal, true);
      }
      const cleanInterim = sanitizeText(interim);
      this.interimTranscript = cleanInterim;
      this.onResult?.(cleanInterim, false);
    };

    this.recognition.onerror = (event) => {
      if (event.error === 'no-speech') return;
      this.onError?.(event.error || 'Speech recognition error');
    };

    this.recognition.onend = () => {
      if (this.isListening && this.isEnabled) {
        try {
          this.recognition.start();
        } catch {
          // already started
        }
      } else {
        this.onStateChange?.(false);
      }
    };

    this.isEnabled = true;
    return true;
  }

  startListening() {
    if (!this.isEnabled || !this.recognition) return;
    this.isListening = true;
    this._resetSilenceTimer();
    try {
      this.recognition.start();
    } catch {
      // already started
    }
    this.onStateChange?.(true);
  }

  stopListening() {
    this.isListening = false;
    this.interimTranscript = '';
    if (this.silenceTimer) {
      clearTimeout(this.silenceTimer);
      this.silenceTimer = null;
    }
    try {
      this.recognition?.stop();
    } catch {
      // ignore if not running
    }
    this.onStateChange?.(false);
  }

  disable() {
    this.stopListening();
    this.recognition = null;
    this.isEnabled = false;
  }
}
