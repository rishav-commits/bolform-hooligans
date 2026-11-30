// SECURITY: All user-generated text passes through this before rendering or processing
// Wraps DOMPurify (loaded via CDN in index.html)

export const MAX_TRANSCRIPT_LENGTH = 10000;
export const MAX_FIELD_LENGTH = 500;

export function sanitizeText(text) {
  if (typeof text !== 'string') return '';
  if (typeof window !== 'undefined' && window.DOMPurify) {
    return window.DOMPurify.sanitize(text, { ALLOWED_TAGS: [], ALLOWED_ATTR: [] });
  }
  // Fallback if DOMPurify not loaded: strip angle brackets
  return text.replace(/[<>]/g, '');
}

export function validateTranscriptLength(text) {
  if (typeof text !== 'string') {
    return { valid: true, text: '', warning: null };
  }
  if (text.length > MAX_TRANSCRIPT_LENGTH) {
    return {
      valid: false,
      text: text.substring(0, MAX_TRANSCRIPT_LENGTH),
      warning: `Input truncated to ${MAX_TRANSCRIPT_LENGTH.toLocaleString()} characters`
    };
  }
  return { valid: true, text, warning: null };
}

export function sanitizeFieldValue(value, maxLength = MAX_FIELD_LENGTH) {
  const clean = sanitizeText(value == null ? '' : String(value)).trim();
  return clean.length > maxLength ? clean.substring(0, maxLength) : clean;
}

export function safeTextContent(element, text) {
  // SECURITY: Always use textContent, never innerHTML for user data
  if (!element) return;
  element.textContent = sanitizeText(text == null ? '' : String(text));
}
