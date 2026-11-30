import { CLAUSE_INTENT } from '../queue/models.js';

// ═══════════════════════════════════════════════════════════════════════════════
// STAGE 2: ClauseSplitter — Intent-Aware Clause Segmenter
// Handles: Sentence boundaries, clinical negation vs field retraction,
//          uncertainty, approximation, correction with/without replacement,
//          explicit confirmation, and all Hindi/Hinglish/English variants.
// ═══════════════════════════════════════════════════════════════════════════════

// ─── Uncertainty: "I don't know", "not sure", "can't remember" ─────────────
const UNCERTAIN_RE = /\b(pata\s+nahi|maloom\s+nahi|yaad\s+nahi|shayad|confirm\s+nahi|sure\s+nahi|not\s+sure|don'?t\s+know|maybe|ho\s+sakta\s+hai|pata\s+na|kuch\s+yaad\s+nahi|maalum\s+nahi|kya\s+pata|samajh\s+nahi|idea\s+nahi|uncertain|unsure|probably|shaayad|no\s+idea)\b/i;

// ─── Clinical negation: denying a symptom/condition, NOT retracting a field ─
const CLINICAL_NEGATION_RE = new RegExp(
  [
    // "no complaints" patterns (Hindi)
    '\\bkoi\\s+(?:taklif|dikkat|pareshani|samasya|lakshan|symptom|complaint|problem|shikayat|bimari|rog|takleef)\\s+nahi\\b',
    '\\bkuch\\s+(?:taklif|dikkat|pareshani)\\s+nahi\\b',
    '\\bsab\\s+(?:normal|theek|sahi|thik)\\s+hai\\b',
    // "no complaints" patterns (English)
    '\\bno\\s+(?:symptoms?|complaints?|problems?|issues?|concerns?|abnormalit(?:y|ies))\\b',
    '\\beverything\\s+(?:normal|fine|ok|okay|good)\\b',
    '\\bnormal\\s+(?:hai|report|findings?)\\b',
    // Specific symptom negations (Hindi): "<symptom> nahi"
    '\\b(?:bukhar|fever|khasi|cough|sar\\s*dard|headache|pet\\s*dard|badan\\s*dard|dard|pain|ulti|vomiting|dast|diarrhea|chakkar|dizziness|kamzori|weakness|jukam|cold|nazla|sujan|swelling|saans\\s*phoolna|breathlessness|gala\\s*kharab|sore\\s*throat|khujli|itching|rash|jalan|kamar\\s*dard|chhati\\s*dard|loose\\s*motion|anemia|jaundice|malaria|dengue|tb)\\s+nahi\\b',
    // Specific symptom negations (English): "no <symptom>"
    '\\bno\\s+(?:fever|cough|headache|pain|vomiting|diarrhea|dizziness|weakness|cold|swelling|bleeding|discharge|rash|itching|breathlessness|nausea)\\b',
    // Pregnancy negation
    '\\b(?:pregnant|garbhvati|garbhwati)\\s+nahi\\b',
    '\\bnot\\s+pregnant\\b',
    '\\bgarbh\\s+nahi\\b',
    // Allergy negation
    '\\b(?:allergy|allergic)\\s+nahi\\b',
    '\\bno\\s+allerg(?:y|ies)\\b',
    '\\bkoi\\s+allergy\\s+nahi\\b',
    // Diabetes / other condition negations
    '\\b(?:diabetes|sugar|madhumeh)\\s+nahi\\b',
    '\\bno\\s+(?:diabetes|sugar|hypertension|asthma|epilepsy|tb|malaria|dengue|hiv)\\b'
  ].join('|'),
  'i'
);

// ─── Approximation markers ─────────────────────────────────────────────────
const APPROX_RE = /\b(lagbhag|kareeb|karib|around|about|approx(?:imately)?|takhriban|takreeban|andaazan|andazan|aas\s*paas|more\s*or\s*less|rough(?:ly)?|estimated?|barabar|bhi\s+ho\s+sakta|thereabouts)\b/i;

// ─── Explicit confirmation markers ─────────────────────────────────────────
const CONFIRMED_RE = /\b(bilkul\s+sahi|sahi\s+hai|pakka|pakki|confirm(?:ed)?|bilkul\s+theek|theek\s+hai|exact(?:ly)?|sach|correct|verified|confirmed\s+hai|haan\s+sahi|yes\s+correct|bilkul|sure\s+hai|definitely|haan\s+pakka|yahi\s+hai|confirmed)\b/i;

// ─── Retraction-only: retract/delete without giving a replacement ──────────
const RETRACTION_ONLY_RE = /\b(hata\s+do|hata\s+dena|hatao|cancel|retract|delete|erase|galat\s+hai|chhodo|chod\s+do|mat\s+likho|mat\s+likhna|nikalo|nikal\s+do|remove|mita\s+do|woh\s+nahi|wo\s+nahi|rehne\s+do|ignore\s+karo|skip\s+karo|skip)\b/i;

// ─── Correction markers (may have replacement data after them) ─────────────
const CORRECTION_MARKERS_RE = /\b(nahi\s+actually|nahi\s+sorry|sorry\s+actually|galat\s+bol\s+diya|galti\s+se|i\s+mean|actually|sorry|matlab|correction|na\s+na|wait\s+wait|ruko|arrey\s+nahi|are\s+nahi|nahi\s+nahi|nahi\s+matlab|maaf\s+kijiye|maaf\s+karna|let\s+me\s+correct|i\s+meant|nahi)\b/i;

// ─── Empty tail after a correction marker: just filler ─────────────────────
const EMPTY_TAIL_RE = /^(?:hai|hain|tha|thi|the|ho\s+gaya|bol\s+diya|diya|kar\s+diya|kiya|likh\s+diya|bola|boli|na|ji|\s)*$/i;

function classifyNonCorrectionIntent(text) {
  if (UNCERTAIN_RE.test(text)) return CLAUSE_INTENT.UNCERTAIN_ASK_BACK;
  if (CLINICAL_NEGATION_RE.test(text)) return CLAUSE_INTENT.SYMPTOM_NEGATION;
  if (RETRACTION_ONLY_RE.test(text)) return CLAUSE_INTENT.RETRACTED_ASK_BACK;
  if (APPROX_RE.test(text)) return CLAUSE_INTENT.APPROXIMATE_CONFIRM;
  if (CONFIRMED_RE.test(text)) return CLAUSE_INTENT.CONFIRMED;
  return CLAUSE_INTENT.NORMAL;
}

function makeClause(text, startIndex, endIndex, overrides = {}) {
  return {
    text,
    startIndex,
    endIndex,
    intent: overrides.intent || CLAUSE_INTENT.NORMAL,
    isCorrected: Boolean(overrides.isCorrected),
    isInvalidated: Boolean(overrides.isInvalidated),
    isRetracted: Boolean(overrides.isRetracted),
    correctedFrom: overrides.correctedFrom ?? null,
    correctionMarker: overrides.correctionMarker ?? null
  };
}

export class ClauseSplitter {
  static split(normalizedText) {
    if (!normalizedText || typeof normalizedText !== 'string') return [];

    // Split on !?,;\n।॥, '.' NOT followed by a digit (keeps 101.4 intact),
    // or clause conjunctions (aur, phir, uske baad, tatha, lekin, magar, par, fir)
    const boundaryRe = /(?:[!?,;\n।॥]+|\.(?!\d)|\s+\b(?:aur|phir|uske\s+baad|tatha|lekin|magar|parantu|fir)\b\s+)/gi;
    const rawClauses = [];
    let lastIndex = 0;
    let match;

    while ((match = boundaryRe.exec(normalizedText)) !== null) {
      const text = normalizedText.slice(lastIndex, match.index).trim();
      if (text.length > 0) {
        const startOffset = normalizedText.indexOf(text, lastIndex);
        rawClauses.push({
          text,
          startIndex: startOffset,
          endIndex: startOffset + text.length
        });
      }
      lastIndex = match.index + match[0].length;
    }

    const tail = normalizedText.slice(lastIndex).trim();
    if (tail.length > 0) {
      const startOffset = normalizedText.indexOf(tail, lastIndex);
      rawClauses.push({
        text: tail,
        startIndex: startOffset,
        endIndex: startOffset + tail.length
      });
    }

    // ─── Second pass: disambiguate 'nahi' and classify ClauseIntent ────────
    // Priority order:
    //   1. Uncertainty phrases (always ASK_BACK, even if 'nahi' is present)
    //   2. Clinical negations (symptom nahi → SYMPTOM_NEGATION, never retraction)
    //   3. Retraction-only phrases (delete/cancel without replacement)
    //   4. Correction markers (nahi + replacement data → CORRECTION_WITH_REPLACEMENT)
    //   5. Approximation / Confirmation
    //   6. NORMAL
    const processed = [];
    for (let i = 0; i < rawClauses.length; i++) {
      const clause = rawClauses[i];

      // 1. Uncertainty check FIRST
      if (UNCERTAIN_RE.test(clause.text)) {
        processed.push(makeClause(clause.text, clause.startIndex, clause.endIndex, {
          intent: CLAUSE_INTENT.UNCERTAIN_ASK_BACK
        }));
        continue;
      }

      // 2. Clinical negation check BEFORE correction/retraction
      if (CLINICAL_NEGATION_RE.test(clause.text)) {
        processed.push(makeClause(clause.text, clause.startIndex, clause.endIndex, {
          intent: CLAUSE_INTENT.SYMPTOM_NEGATION
        }));
        continue;
      }

      // 3. Retraction-only check
      if (RETRACTION_ONLY_RE.test(clause.text) && !CORRECTION_MARKERS_RE.test(clause.text)) {
        processed.push(makeClause(clause.text, clause.startIndex, clause.endIndex, {
          intent: CLAUSE_INTENT.RETRACTED_ASK_BACK,
          isRetracted: true
        }));
        continue;
      }

      // 4. Correction markers
      const corrMatch = CORRECTION_MARKERS_RE.exec(clause.text);
      if (!corrMatch) {
        processed.push(makeClause(clause.text, clause.startIndex, clause.endIndex, {
          intent: classifyNonCorrectionIntent(clause.text)
        }));
        continue;
      }

      const marker = corrMatch[0];
      const beforeText = clause.text.slice(0, corrMatch.index).trim();
      const afterText = clause.text.slice(corrMatch.index + marker.length).trim();
      const hasReplacement = afterText.length > 0 && !EMPTY_TAIL_RE.test(afterText);

      if (beforeText.length > 0 && hasReplacement) {
        // Inline self-correction with replacement: "BP 140/90 nahi actually 120/80"
        processed.push(makeClause(beforeText, clause.startIndex, clause.startIndex + beforeText.length, {
          intent: CLAUSE_INTENT.CORRECTION_WITH_REPLACEMENT,
          isInvalidated: true,
          correctionMarker: marker
        }));
        const afterStart = clause.startIndex + corrMatch.index + marker.length;
        processed.push(makeClause(afterText, afterStart, clause.endIndex, {
          intent: CLAUSE_INTENT.CORRECTION_WITH_REPLACEMENT,
          isCorrected: true,
          correctedFrom: beforeText,
          correctionMarker: marker
        }));
      } else if (beforeText.length === 0 && hasReplacement) {
        // Cross-clause correction: "galat bol diya 52 years"
        let invalidatedText = null;
        for (let j = processed.length - 1; j >= 0; j--) {
          if (!processed[j].isInvalidated && !processed[j].isRetracted) {
            processed[j] = {
              ...processed[j],
              isInvalidated: true,
              correctionMarker: marker
            };
            invalidatedText = processed[j].text;
            break;
          }
        }
        processed.push(makeClause(afterText, clause.startIndex + corrMatch.index + marker.length, clause.endIndex, {
          intent: CLAUSE_INTENT.CORRECTION_WITH_REPLACEMENT,
          isCorrected: true,
          correctedFrom: invalidatedText,
          correctionMarker: marker
        }));
      } else {
        // Retraction without replacement: "BP galat bol diya", "naam nahi", "rehne do"
        processed.push(makeClause(clause.text, clause.startIndex, clause.endIndex, {
          intent: CLAUSE_INTENT.RETRACTED_ASK_BACK,
          isRetracted: true,
          correctionMarker: marker
        }));
      }
    }

    return processed;
  }
}
