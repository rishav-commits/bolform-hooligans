import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const dataDir = path.resolve(__dirname, '../public/app/data');
const outPath = path.resolve(__dirname, '../public/app/core/clinicalLexicon.js');

const hinglish = JSON.parse(fs.readFileSync(path.join(dataDir, 'medical_vocabulary_hinglish.json'), 'utf8'));
const hindi = JSON.parse(fs.readFileSync(path.join(dataDir, 'medical_vocabulary_hindi.json'), 'utf8'));
const english = JSON.parse(fs.readFileSync(path.join(dataDir, 'medical_vocabulary_english.json'), 'utf8'));

// Build unique maps
const medMap = new Map();
const symMap = new Map();
const bodyMap = new Map();

for (const d of [english, hinglish, hindi]) {
  for (const m of d.medicines) {
    const trimmed = m.trim();
    if (trimmed && !medMap.has(trimmed.toLowerCase())) {
      medMap.set(trimmed.toLowerCase(), trimmed);
    }
  }
  for (const s of d.symptoms) {
    const trimmed = s.trim();
    if (trimmed && !symMap.has(trimmed.toLowerCase())) {
      symMap.set(trimmed.toLowerCase(), trimmed);
    }
  }
  for (const b of d.body_parts) {
    const trimmed = b.trim();
    if (trimmed && !bodyMap.has(trimmed.toLowerCase())) {
      bodyMap.set(trimmed.toLowerCase(), trimmed);
    }
  }
}

// Extract all single tokens for NON_NAME vocabulary
const clinicalTokens = new Set();
for (const k of [...medMap.keys(), ...symMap.keys(), ...bodyMap.keys()]) {
  const parts = k.split(/[\s\-_/,\.]+/);
  for (const p of parts) {
    const clean = p.replace(/[^a-zA-Z0-9\u0900-\u097F]/g, '').toLowerCase();
    if (clean.length >= 2) clinicalTokens.add(clean);
  }
}

const headerPart = `/**
 * BolForm Clinical Lexicon
 * On-device deterministic clinical dictionaries for English, Hinglish, and Hindi (Devanagari).
 * Contains:
 * - ${medMap.size} unique medicines
 * - ${symMap.size} unique symptoms
 * - ${bodyMap.size} unique body parts
 * - ${clinicalTokens.size} clinical non-name single words
 *
 * Generated automatically from public/app/data/medical_vocabulary_*.json
 */

export const MEDICINES_MAP = new Map(${JSON.stringify([...medMap.entries()])});
export const SYMPTOMS_MAP = new Map(${JSON.stringify([...symMap.entries()])});
export const BODY_PARTS_MAP = new Map(${JSON.stringify([...bodyMap.entries()])});

export const CLINICAL_NON_NAME_WORDS = new Set(${JSON.stringify([...clinicalTokens])});
`;

const logicPart = String.raw`
/**
 * Checks if a single word is a known clinical/anatomical token
 */
export function isClinicalNonNameWord(word) {
  if (!word) return false;
  return CLINICAL_NON_NAME_WORDS.has(word.toLowerCase());
}

/**
 * Extracts maximal matching clinical symptoms using sliding n-gram window (lengths 6 down to 1)
 */
export function extractClinicalSymptoms(text) {
  if (!text || typeof text !== 'string') return [];
  const clean = text.toLowerCase().replace(/[\u0964\u0965,;!?:()[\]]/g, ' ');
  const tokens = clean.trim().split(/\s+/).filter(Boolean);
  if (tokens.length === 0) return [];

  const covered = new Array(tokens.length).fill(false);
  const found = [];

  for (let len = 6; len >= 1; len--) {
    for (let i = 0; i <= tokens.length - len; i++) {
      let isCovered = false;
      for (let k = i; k < i + len; k++) {
        if (covered[k]) { isCovered = true; break; }
      }
      if (isCovered) continue;

      const phrase = tokens.slice(i, i + len).join(' ');
      if (SYMPTOMS_MAP.has(phrase)) {
        found.push({
          raw: phrase,
          label: SYMPTOMS_MAP.get(phrase),
          startIndex: i,
          endIndex: i + len
        });
        for (let k = i; k < i + len; k++) covered[k] = true;
      }
    }
  }
  return found;
}

/**
 * Extracts clinical medicines with optional attached dosage and dosage forms
 */
const DOSAGE_FORM_RE = /^(?:\d+(?:\.\d+)?\s*(?:mg|ml|mcg|g|iu|एमजी|मिली|ग्राम))?(?:\s*(?:tablet|tab|goli|syrup|capsule|cap|injection|inj|drops|packet|गोली|सिरप|कैप्सूल|इंजेक्शन|बूंदें))?/i;

export function extractClinicalMedicines(text) {
  if (!text || typeof text !== 'string') return [];
  const clean = text.toLowerCase().replace(/[\u0964\u0965,;!?:()[\]]/g, ' ');
  const tokens = clean.trim().split(/\s+/).filter(Boolean);
  if (tokens.length === 0) return [];

  const covered = new Array(tokens.length).fill(false);
  const found = [];

  for (let len = 6; len >= 1; len--) {
    for (let i = 0; i <= tokens.length - len; i++) {
      let isCovered = false;
      for (let k = i; k < i + len; k++) {
        if (covered[k]) { isCovered = true; break; }
      }
      if (isCovered) continue;

      const phrase = tokens.slice(i, i + len).join(' ');
      if (MEDICINES_MAP.has(phrase)) {
        const canonicalName = MEDICINES_MAP.get(phrase);
        let fullValue = canonicalName;
        let nextIdx = i + len;

        // Check if following tokens contain dosage or form
        if (nextIdx < tokens.length) {
          const remainingStr = tokens.slice(nextIdx, Math.min(tokens.length, nextIdx + 3)).join(' ');
          const dfMatch = remainingStr.match(DOSAGE_FORM_RE);
          if (dfMatch && dfMatch[0].trim()) {
            fullValue = canonicalName + ' ' + dfMatch[0].trim();
            const consumedTokens = dfMatch[0].trim().split(/\s+/).length;
            nextIdx += consumedTokens;
          }
        }

        found.push({
          raw: phrase,
          canonicalName,
          fullValue,
          startIndex: i,
          endIndex: nextIdx
        });

        for (let k = i; k < nextIdx; k++) covered[k] = true;
      }
    }
  }
  return found;
}
`;

fs.writeFileSync(outPath, headerPart + logicPart, 'utf8');
console.log('Successfully wrote clinicalLexicon.js (' + (fs.statSync(outPath).size / 1024).toFixed(1) + ' KB)');
