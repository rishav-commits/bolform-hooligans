import { CLAUSE_INTENT, SLOT_STATUS, createSlotCandidate } from '../queue/models.js';
import {
  extractClinicalSymptoms,
  extractClinicalMedicines,
  isClinicalNonNameWord,
  CLINICAL_NON_NAME_WORDS
} from './clinicalLexicon.js';

const KNOWN_SYMPTOMS = [
  { re: /\bsar\s*dard\b|\bheadache\b|\bsir\s*dard\b/i, label: 'Sar dard (Headache)' },
  { re: /\bkhasi\b|\bcough(?:ing)?\b|\bkhansi\b/i, label: 'Khasi (Cough)' },
  { re: /\bbh?ukha+r\b|\bfever(?:ish)?\b|\bjwar\b/i, label: 'Bukhar (Fever)' },
  { re: /\bpet\s*dard\b|\bstomach\s*(?:ache|pain)\b|\babdominal\s*pain\b/i, label: 'Pet dard (Stomach pain)' },
  { re: /\bchakkar\b|\bdizz(?:y|iness)\b|\bvertigo\b|\bchakr\b/i, label: 'Chakkar (Dizziness)' },
  { re: /\bkamzori\b|\bweakness\b|\bthakan\b|\bfatigue\b|\btired(?:ness)?\b|\blethargy\b/i, label: 'Kamzori (Weakness)' },
  { re: /\bulti\b|\bvomit(?:ing)?\b|\bnausea\b|\bmatli\b|\bji\s*machlana\b/i, label: 'Ulti (Vomiting)' },
  { re: /\bdast\b|\bdiarrhea\b|\bdiarrhoea\b|\bloose\s*motion\b|\bloose\s*stool\b/i, label: 'Dast (Diarrhea)' },
  { re: /\bsaans\s*phoolna\b|\bbreathlessness\b|\bshortness\s*of\s*breath\b|\bdyspn[eo]a\b/i, label: 'Saans phoolna (Breathlessness)' },
  { re: /\bbadan\s*dard\b|\bbody\s*(?:ache|pain)\b|\bmyalgia\b/i, label: 'Badan dard (Body ache)' },
  { re: /\bjodo\s*(?:me|mein)?\s*dard\b|\bjoint\s*pain\b|\barthralgia\b/i, label: 'Jodo me dard (Joint pain)' },
  { re: /\bgala\s*kharab\b|\bsore\s*throat\b|\bpharyngitis\b|\btonsil(?:itis)?\b/i, label: 'Gala kharab (Sore throat)' },
  { re: /\bjukam\b|\bnazla\b|\brunny\s*nose\b|\bcoryza\b|\bcongestion\b/i, label: 'Jukam (Cold)' },
  { re: /\bsujan\b|\bswelling\b|\bedema\b|\boedema\b/i, label: 'Sujan (Swelling)' },
  { re: /\bkamar\s*dard\b|\blow(?:er)?\s*back\s*pain\b|\blumbago\b/i, label: 'Kamar dard (Lower back pain)' },
  { re: /\bchhati\s*dard\b|\bchest\s*pain\b|\bseena\s*dard\b/i, label: 'Chhati dard (Chest pain)' },
  { re: /\bkaan\s*dard\b|\bear\s*(?:ache|pain)\b|\botitis\b/i, label: 'Kaan dard (Ear pain)' },
  { re: /\baankhon?\s*(?:me|mein)?\s*(?:dard|jalan)\b|\beye\s*pain\b|\bconjunctivitis\b/i, label: 'Aankhon me dard (Eye pain)' },
  { re: /\bpeshab\s*(?:me|mein)?\s*(?:jalan|dard|taklif)\b|\bdysuria\b|\bburning\s*urin(?:e|ation)\b|\buti\b/i, label: 'Peshab jalan (Urinary burning)' },
  { re: /\bkhujli\b|\bitch(?:ing)?\b|\bpruritus\b/i, label: 'Khujli (Itching)' },
  { re: /\brash\b|\bdaane\b|\bchaktte\b|\burticaria\b|\bskin\s*rash\b/i, label: 'Rash (Skin rash)' },
  { re: /\bjalan\b|\bburning\b(?!\s*urin)/i, label: 'Jalan (Burning sensation)' },
  { re: /\bjaundice\b|\bpiliya\b|\bpeelia\b|\bicterus\b/i, label: 'Piliya (Jaundice)' },
  { re: /\bmalaria\b/i, label: 'Malaria' },
  { re: /\bdengue\b/i, label: 'Dengue' },
  { re: /\btb\b|\btuberculosis\b/i, label: 'TB (Tuberculosis)' },
  { re: /\banemia\b|\bkhoon\s*ki\s*kami\b|\banaemia\b/i, label: 'Anemia (Khoon ki kami)' },
  { re: /\bbhookh\s*nahi\b|\bloss\s*of\s*appetite\b|\banorexia\b/i, label: 'Bhookh nahi (Loss of appetite)' },
  { re: /\bneend\s*nahi\b|\binsomnia\b|\bsleep(?:less(?:ness)?|ing\s*difficulty)\b/i, label: 'Neend nahi (Insomnia)' },
  { re: /\bbleeding\b|\bkhoon\s*(?:aa|aana|nikalna|beh)\b|\bhaemorrhage\b|\bhemorrhage\b/i, label: 'Bleeding (Khoon aana)' },
  { re: /\bdischarge\b|\bsraav\b/i, label: 'Discharge (Sraav)' },
  { re: /\bconstipation\b|\bkabz\b|\bqabz\b/i, label: 'Kabz (Constipation)' },
  { re: /\bdehydration\b|\bpaani\s*ki\s*kami\b/i, label: 'Dehydration (Paani ki kami)' },
  { re: /\bhaath\s*pair\s*(?:me|mein)?\s*(?:dard|sunn)\b|\bnumbness\b|\btingling\b/i, label: 'Haath pair dard (Numbness/tingling)' }
];

const MULTI_WORD_SYMPTOMS = [
  ['sar', 'dard'], ['sir', 'dard'], ['pet', 'dard'], ['badan', 'dard'], ['gala', 'kharab'],
  ['saans', 'phoolna'], ['jodo', 'me', 'dard'], ['jodo', 'mein', 'dard'],
  ['kamar', 'dard'], ['chhati', 'dard'], ['kaan', 'dard'], ['peshab', 'jalan'],
  ['loose', 'motion'], ['loose', 'stool'], ['sore', 'throat'], ['body', 'ache'], ['body', 'pain'],
  ['joint', 'pain'], ['stomach', 'pain'], ['stomach', 'ache'], ['back', 'pain'], ['chest', 'pain'],
  ['ear', 'pain'], ['eye', 'pain'], ['shortness', 'of', 'breath'], ['khoon', 'ki', 'kami']
];

const MEDICINE_NAMES = [
  'paracetamol', 'crocin', 'dolo', 'amoxicillin', 'azithromycin', 'pantoprazole',
  'omeprazole', 'ors', 'zinc', 'iron', 'folic', 'ifa', 'metformin', 'amlodipine',
  'cetirizine', 'ibuprofen', 'combiflam', 'albendazole', 'calcium', 'vitamin',
  'metronidazole', 'norflox', 'ciprofloxacin', 'pcm', 'antacid', 'ranitidine',
  'aspirin', 'atorvastatin', 'salbutamol', 'levocetirizine', 'telmisartan',
  'losartan', 'glimepiride', 'insulin', 'cefixime', 'erythromycin', 'diclofenac'
];

const MEDICINE_RE = /\b(paracetamol|crocin|dolo|amoxicillin|azithromycin|pantoprazole|omeprazole|ors|zinc|iron|folic\s*acid|ifa|metformin|amlodipine|cetirizine|ibuprofen|combiflam|albendazole|calcium|vitamin\s*[a-d0-9]*|metronidazole|norflox|ciprofloxacin|pcm|antacid|ranitidine|aspirin|atorvastatin|salbutamol|levocetirizine|telmisartan|losartan|glimepiride|insulin|cefixime|erythromycin|diclofenac)(?:\s+(\d+\s*(?:mg|ml|mcg|g|iu)))?(?:\s+(?:tablet|tab|goli|syrup|capsule|cap|packet|injection|inj|drops))?\b/gi;

const FEMALE_NAME_HINTS = /\b(devi|kumari|begum|bai|ben|kaur|bano|bibi|khatoon|behan|didi)\b/i;

const ROLE_EXCLUSION_WORDS = new Set([
  'doctor', 'dr', 'asha', 'anm', 'nurse', 'pati', 'husband', 'wife', 'patni',
  'pita', 'father', 'mata', 'mother', 'gaon', 'village', 'hospital', 'clinic',
  'sahayika', 'bhai', 'behan', 'sister', 'brother', 'chacha', 'chachi', 'bahu', 'sasur', 'saas'
]);

export const FIELD_BOUNDARY_WORDS = new Set([
  'umar', 'umra', 'age', 'years', 'year', 'saal', 'varsh', 'old', 'months', 'month', 'mahine', 'mahina',
  'bp', 'blood', 'pressure', 'systolic', 'diastolic', 'upar', 'neeche', 'wala', 'wali',
  'bukhar', 'fever', 'temp', 'temperature', 'taapmaan', 'tapman', 'degree', 'fahrenheit', 'celsius',
  'pulse', 'bpm', 'spo2', 'oxygen', 'weight', 'wajan', 'vajan', 'kg',
  'height', 'lambai', 'cm', 'sugar', 'glucose', 'rbs', 'fbs',
  'mahila', 'female', 'aurat', 'purush', 'male', 'aadmi', 'ladka', 'ladki', 'other', 'gender', 'ling', 'sex',
  'mobile', 'phone', 'contact', 'number', 'cell', 'telephone',
  'household', 'hh', 'house', 'ghar', 'parivar', 'pariwar', 'family', 'makaan', 'id',
  'address', 'pata', 'location', 'residence',
  'gaon', 'gaav', 'village', 'ward', 'mohalla', 'colony', 'sector', 'street', 'city', 'district',
  'allergy', 'allergic', 'allergies', 'reaction',
  'pregnant', 'pregnancy', 'garbhvati', 'anc', 'trimester',
  'immunization', 'vaccination', 'vaccine', 'tika', 'dose',
  'refer', 'referred', 'referral', 'hospital', 'clinic', 'phc', 'chc',
  'notes', 'note', 'remark', 'remarks', 'comment', 'comments',
  'symptoms', 'symptom', 'lakshan', 'complaint', 'complaints', 'problem', 'problems', 'findings', 'shikayat', 'bimari',
  'dawai', 'dawa', 'medicine', 'medicines', 'medication', 'medications', 'tablet', 'tablets', 'goli', 'syrup', 'capsule', 'injection', 'mg',
  'aaj', 'kal', 'parso', 'today', 'yesterday', 'tomorrow', 'tareekh', 'tarikh',
  'follow', 'followup', 'visit', 'checkup', 'review', 'date', 'dated', 'agli',
  'patient', 'rogi', 'mareez', 'naam', 'name'
]);

const PRONOUNS_VERBS_FILLERS = new Set([
  'main', 'maine', 'mera', 'meri', 'mere', 'unko', 'unka', 'unki', 'unhe', 'woh', 'wo', 'yeh', 'ye',
  'iska', 'iski', 'iske', 'hum', 'hume', 'humne', 'aap', 'aapka', 'aapki', 'apne',
  'he', 'she', 'his', 'her', 'hers', 'him', 'their', 'theirs', 'them', 'they', 'i', 'my', 'me', 'we', 'our', 'us',
  'you', 'your', 'yours', 'it', 'its', 'this', 'that', 'these', 'those',
  'hai', 'hain', 'tha', 'thi', 'the', 'ho', 'hua', 'hui', 'hue', 'hoga', 'hogi',
  'di', 'diya', 'diye', 'de', 'dena', 'li', 'liya', 'liye', 'le', 'lena',
  'aaya', 'aayi', 'aaye', 'aana', 'dekha', 'dekhi', 'dekhe', 'dekhna',
  'kaha', 'bola', 'boli', 'bole', 'bol', 'bolna', 'bataya', 'batayi', 'bataye', 'batana',
  'raha', 'rahi', 'rahe', 'kar', 'karna', 'karke', 'kiya', 'kiye',
  'is', 'was', 'were', 'has', 'have', 'had', 'been', 'being', 'do', 'does', 'did', 'done',
  'given', 'giving', 'gives', 'gave', 'taken', 'taking', 'takes', 'took',
  'came', 'coming', 'comes', 'come', 'went', 'going', 'goes', 'gone',
  'saw', 'seen', 'seeing', 'sees', 'see', 'told', 'telling', 'tells', 'tell',
  'said', 'saying', 'says', 'say', 'reported', 'reports', 'found', 'finding', 'noted', 'recorded',
  'checked', 'measured', 'prescribed', 'advised', 'suggested', 'recommended',
  'gaya', 'gayi', 'gaye', 'jana', 'chala', 'chali', 'chale',
  'abhi', 'phir', 'aur', 'tatha', 'evam', 'to', 'toh', 'bhi', 'hi', 'se', 'ko', 'ka', 'ki', 'ke',
  'me', 'mein', 'par', 'pe', 'ne', 'wala', 'wali', 'wale',
  'ji', 'sir', 'madam', 'sister', 'didi', 'bhaiya', 'please', 'ok', 'okay', 'alright',
  'actually', 'basically', 'well', 'um', 'uh', 'ah', 'oh', 'like', 'you_know', 'so', 'just', 'also',
  'matlab', 'shayad', 'lagbhag', 'kareeb', 'around', 'about', 'approx', 'bilkul', 'sahi', 'pakka', 'theek',
  'nahi', 'galat', 'sorry', 'confirm', 'confirmed', 'koi', 'taklif', 'dikkat', 'pareshani', 'samasya',
  'yaad', 'maloom', 'naam', 'name', 'marij', 'patient', 'rogi', 'bacha', 'shishu', 'beneficiary', 'labharthi',
  'likho', 'likhna', 'dalo', 'entry', 'karni', 'case'
]);

const SINGLE_SYMPTOM_WORDS = new Set([
  'khasi', 'cough', 'bukhar', 'fever', 'headache', 'chakkar', 'dizziness', 'dizzy',
  'kamzori', 'weakness', 'ulti', 'vomiting', 'vomit', 'dast', 'diarrhea',
  'jukam', 'cold', 'nazla', 'sujan', 'swelling', 'dard', 'pain', 'khujli', 'rash',
  'jalan', 'thakan', 'fatigue', 'bleeding', 'discharge', 'jaundice', 'piliya', 'malaria', 'dengue', 'tb', 'anemia'
]);

const UNIT_WORDS = new Set([
  'f', 'c', 'fahrenheit', 'celsius', 'kg', 'cm', 'mmhg', 'bpm', 'mg', 'ml', 'mcg', 'g', 'iu',
  'tablet', 'tab', 'goli', 'syrup', 'capsule', 'cap', 'packet', 'degree', 'percent'
]);

export const NON_NAME_SINGLE_WORDS = new Set([
  ...FIELD_BOUNDARY_WORDS,
  ...PRONOUNS_VERBS_FILLERS,
  ...SINGLE_SYMPTOM_WORDS,
  ...MEDICINE_NAMES,
  ...UNIT_WORDS,
  ...ROLE_EXCLUSION_WORDS,
  ...CLINICAL_NON_NAME_WORDS
]);

const MEDICAL_VOCAB_FOR_JW = Array.from(new Set([
  ...FIELD_BOUNDARY_WORDS,
  ...SINGLE_SYMPTOM_WORDS,
  ...MEDICINE_NAMES,
  'taklif', 'dikkat', 'garbhvati', 'mahila', 'purush', 'paracetamol', 'azithromycin', 'ibuprofen', 'amoxicillin'
])).filter((w) => w.length >= 6);

export function jaroWinkler(s1, s2) {
  const a = String(s1 || '').toLowerCase();
  const b = String(s2 || '').toLowerCase();
  if (a === b) return 1.0;
  if (!a.length || !b.length) return 0.0;

  const matchDist = Math.max(0, Math.floor(Math.max(a.length, b.length) / 2) - 1);
  const aMatches = new Array(a.length).fill(false);
  const bMatches = new Array(b.length).fill(false);

  let matches = 0;
  for (let i = 0; i < a.length; i++) {
    const start = Math.max(0, i - matchDist);
    const end = Math.min(i + matchDist + 1, b.length);
    for (let j = start; j < end; j++) {
      if (bMatches[j] || a[i] !== b[j]) continue;
      aMatches[i] = true;
      bMatches[j] = true;
      matches++;
      break;
    }
  }
  if (matches === 0) return 0.0;

  let k = 0;
  let transpositions = 0;
  for (let i = 0; i < a.length; i++) {
    if (!aMatches[i]) continue;
    while (!bMatches[k]) k++;
    if (a[i] !== b[k]) transpositions++;
    k++;
  }

  const jaro = (matches / a.length + matches / b.length + (matches - transpositions / 2) / matches) / 3;
  let prefix = 0;
  for (let i = 0; i < Math.min(4, a.length, b.length); i++) {
    if (a[i] === b[i]) prefix++;
    else break;
  }
  return jaro + prefix * 0.1 * (1 - jaro);
}

export function isValidPersonName(candidate) {
  if (!candidate || typeof candidate !== 'string') return false;
  const cleaned = candidate.replace(/^[:\-\s.,]+|[:\-\s.,]+$/g, '').replace(/\s+/g, ' ').trim();
  if (cleaned.length < 2 || /\d/.test(cleaned)) return false;

  const tokens = cleaned.split(/\s+/);
  if (tokens.length === 0 || tokens.length > 4) return false;

  for (const rawTok of tokens) {
    const tok = rawTok.replace(/[.,:'"-]/g, '').toLowerCase();
    if (tok.length < 2) return false;
    if (NON_NAME_SINGLE_WORDS.has(tok)) return false;
    if (tok.length >= 5) {
      for (const vocab of MEDICAL_VOCAB_FOR_JW) {
        if (jaroWinkler(tok, vocab) >= 0.88) return false;
      }
    }
  }
  return true;
}

function cleanNameTokens(tokens) {
  const result = [];
  for (let i = 0; i < tokens.length; i++) {
    const raw = tokens[i];
    if (/:$/.test(raw)) break; // label: token
    if (i + 1 < tokens.length && tokens[i + 1] === ':') break;
    const stripped = raw.replace(/^[:\-,]+|[:\-,]+$/g, '');
    if (!stripped || /\d/.test(stripped)) break;
    const lower = stripped.toLowerCase();
    if (FIELD_BOUNDARY_WORDS.has(lower) || NON_NAME_SINGLE_WORDS.has(lower)) break;
    result.push(stripped);
    if (result.length >= 4) break;
  }
  return result.join(' ').trim();
}

// Build a dynamic negative-lookahead pattern from FIELD_BOUNDARY_WORDS
// so the regex itself can NEVER capture a boundary word as part of the name.
const _boundaryAlt = Array.from(FIELD_BOUNDARY_WORDS).join('|');
const _nameTokenRe = `(?!(?:${_boundaryAlt})\\b)[A-Za-z\\u0900-\\u097F][A-Za-z\\u0900-\\u097F.'\\-]*`;
const _anchorRe = new RegExp(
  `\\b(?:marij|mareez|patient(?:\\s*'?s\\s*name)?|rogi|bacha|shishu|naam|name)` +
  `(?:\\s+ka\\s*naam)?\\s*(?:hai|is|likho|likhna|dalo|:)?\\s*[:\\-]?\\s*` +
  `(${_nameTokenRe}(?:\\s+${_nameTokenRe}){0,5})`, 'iu'
);

function extractTier1AnchoredName(text) {
  // Match "naam/name/marij/patient/rogi/bacha/shishu [: is hai likho] <Name>"
  // Uses dynamic negative-lookahead so boundary words (gender, age, bp, etc.) are NEVER captured.
  const m = text.match(_anchorRe);
  if (m) {
    const candidate = cleanNameTokens(m[1].trim().split(/\s+/));
    if (isValidPersonName(candidate)) return candidate;
  }

  // Template pattern: "ye case <Name> ka hai"
  const caseMatch = text.match(/\b(?:ye\s+case|case\s+hai|case)\s+([A-Za-z\u0900-\u097F\s]{2,50}?)\s+ka\s+hai\b/iu);
  if (caseMatch) {
    const candidate = cleanNameTokens(caseMatch[1].trim().split(/\s+/));
    if (isValidPersonName(candidate)) return candidate;
  }

  // Template pattern: "entry karni hai <Name> ki" or "patient <Name> ki entry hai"
  const entryMatch = text.match(/\bentry\s+karni\s+hai\s+([A-Za-z\u0900-\u097F\s]{2,50}?)\s+ki\b/iu)
    || text.match(/\b(?:patient|marij|rogi)?\s*([A-Za-z\u0900-\u097F\s]{2,50}?)\s+ki\s+entry\s+hai\b/iu);
  if (entryMatch) {
    const candidate = cleanNameTokens(entryMatch[1].trim().split(/\s+/));
    if (isValidPersonName(candidate)) return candidate;
  }

  // Template pattern: "naam <Name> hai"
  const naamHaiMatch = text.match(/\bnaam\s+([A-Za-z\u0900-\u097F\s]{2,50}?)\s+hai\b/iu);
  if (naamHaiMatch) {
    const candidate = cleanNameTokens(naamHaiMatch[1].trim().split(/\s+/));
    if (isValidPersonName(candidate)) return candidate;
  }

  // STT-misheard "<word> ka naam <Name>" (excluding roles like doctor, asha, pati, gaon)
  const _misheardRe = new RegExp(
    `\\b([A-Za-z\\u0900-\\u097F]+)\\s+ka\\s+naam\\s*[:\\-]?\\s*` +
    `(${_nameTokenRe}(?:\\s+${_nameTokenRe}){0,4})`, 'iu'
  );
  const mm = text.match(_misheardRe);
  if (mm && !ROLE_EXCLUSION_WORDS.has(mm[1].toLowerCase())) {
    const candidate = cleanNameTokens(mm[2].trim().split(/\s+/));
    if (isValidPersonName(candidate)) return candidate;
  }

  return null;
}

function extractTier2LeadingName(text) {
  const tokens = text.trim().split(/\s+/);
  const candidate = cleanNameTokens(tokens);
  return isValidPersonName(candidate) ? candidate : null;
}

function extractTier3GapName(clauses) {
  for (const clause of clauses) {
    if (
      clause.isInvalidated ||
      clause.isRetracted ||
      clause.intent === CLAUSE_INTENT.SYMPTOM_NEGATION ||
      clause.intent === CLAUSE_INTENT.UNCERTAIN_ASK_BACK ||
      clause.intent === CLAUSE_INTENT.RETRACTED_ASK_BACK
    ) {
      continue;
    }

    const rawTokens = clause.text.trim().split(/\s+/);
    const consumed = new Array(rawTokens.length).fill(false);

    // Mark multi-word symptoms
    const lowerTokens = rawTokens.map((t) => t.replace(/[.,!?;:'"°%]/g, '').toLowerCase());
    for (const phrase of MULTI_WORD_SYMPTOMS) {
      for (let i = 0; i <= lowerTokens.length - phrase.length; i++) {
        let match = true;
        for (let k = 0; k < phrase.length; k++) {
          if (lowerTokens[i + k] !== phrase[k]) {
            match = false;
            break;
          }
        }
        if (match) {
          for (let k = 0; k < phrase.length; k++) consumed[i + k] = true;
        }
      }
    }

    // Mark single tokens
    for (let i = 0; i < rawTokens.length; i++) {
      const raw = rawTokens[i];
      const tok = lowerTokens[i];
      if (
        !tok ||
        /:$/.test(raw) ||
        /^:/.test(raw) ||
        /\d/.test(raw) ||
        NON_NAME_SINGLE_WORDS.has(tok) ||
        (tok.length >= 5 && MEDICAL_VOCAB_FOR_JW.some((v) => jaroWinkler(tok, v) >= 0.88))
      ) {
        consumed[i] = true;
      }
    }

    // Find longest valid 1..4 token unconsumed run
    let best = null;
    let i = 0;
    while (i < rawTokens.length) {
      if (consumed[i]) {
        i++;
        continue;
      }
      let j = i;
      while (j < rawTokens.length && !consumed[j]) j++;
      const slice = rawTokens.slice(i, Math.min(j, i + 4)).map((t) => t.replace(/^[:\-,]+|[:\-,]+$/g, ''));
      const cand = slice.join(' ').trim();
      if (isValidPersonName(cand)) {
        if (!best || cand.split(/\s+/).length > best.split(/\s+/).length) {
          best = cand;
        }
      }
      i = j;
    }

    if (best) {
      return { name: best, clause };
    }
  }
  return null;
}

function buildCorrectionMeta(clause, normalizedValue) {
  if (!clause.isCorrected || !clause.correctedFrom) return null;
  const numMatch = clause.correctedFrom.match(/(\d{2,3}\s*\/\s*\d{2,3}|\d+(?:\.\d+)?)/);
  return {
    originalValue: numMatch ? numMatch[1].replace(/\s+/g, '') : clause.correctedFrom,
    correctedValue: String(normalizedValue),
    originalClause: clause.correctedFrom,
    marker: clause.correctionMarker || 'correction'
  };
}

function resolveSlotStatus(clause, defaultStatus = SLOT_STATUS.EXTRACTED) {
  if (clause.intent === CLAUSE_INTENT.CORRECTION_WITH_REPLACEMENT || clause.intent === CLAUSE_INTENT.APPROXIMATE_CONFIRM) {
    return SLOT_STATUS.CONFIRM;
  }
  if (clause.intent === CLAUSE_INTENT.UNCERTAIN_ASK_BACK) {
    return SLOT_STATUS.ASK_BACK;
  }
  if (clause.intent === CLAUSE_INTENT.CONFIRMED) {
    return SLOT_STATUS.CONFIRMED;
  }
  return defaultStatus;
}

export class SlotExtractor {
  static extract(clauses) {
    const candidates = [];
    let foundNameInPass1 = false;

    const pushNameCandidate = (name, clause) => {
      foundNameInPass1 = true;
      const slotStatus = resolveSlotStatus(clause);
      candidates.push(createSlotCandidate({
        fieldName: 'patientName',
        rawValue: name,
        normalizedValue: name,
        sourceClause: clause.text,
        startIndex: clause.startIndex,
        endIndex: clause.endIndex,
        confidence: slotStatus === SLOT_STATUS.CONFIRMED ? 1.0 : 0.92,
        slotStatus,
        intent: clause.intent,
        needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
        selfCorrectionInfo: buildCorrectionMeta(clause, name)
      }));
      if (FEMALE_NAME_HINTS.test(name)) {
        candidates.push(createSlotCandidate({
          fieldName: 'gender',
          rawValue: name,
          normalizedValue: 'Female',
          sourceClause: clause.text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.72,
          slotStatus: SLOT_STATUS.EXTRACTED,
          intent: clause.intent
        }));
      }
    };

    for (let idx = 0; idx < clauses.length; idx++) {
      const clause = clauses[idx];
      if (clause.isInvalidated || clause.isRetracted) continue;

      const text = clause.text;
      const contextText = clause.isCorrected && clause.correctedFrom
        ? `${clause.correctedFrom} -> ${text}`
        : text;
      const slotStatus = resolveSlotStatus(clause);
      const baseConf = slotStatus === SLOT_STATUS.CONFIRMED ? 1.0 : slotStatus === SLOT_STATUS.CONFIRM ? 0.8 : 0.92;

      // Handle clinical negations separately so we never extract positive symptoms or retract fields
      if (clause.intent === CLAUSE_INTENT.SYMPTOM_NEGATION) {
        if (/\b(?:pregnant|garbhvati)\s+nahi\b|\bnot\s+pregnant\b/i.test(text)) {
          candidates.push(createSlotCandidate({
            fieldName: 'pregnancyStatus',
            rawValue: text,
            normalizedValue: 'Not Pregnant',
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.95,
            slotStatus: SLOT_STATUS.NEGATED,
            intent: clause.intent
          }));
        }
        if (/\b(?:allergy|allergic)\s+nahi\b|\bno\s+allerg(?:y|ies)\b/i.test(text)) {
          candidates.push(createSlotCandidate({
            fieldName: 'allergies',
            rawValue: text,
            normalizedValue: 'None',
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.95,
            slotStatus: SLOT_STATUS.NEGATED,
            intent: clause.intent
          }));
        }
        for (const sym of KNOWN_SYMPTOMS) {
          if (sym.re.test(text)) {
            candidates.push(createSlotCandidate({
              fieldName: 'negatedSymptoms',
              rawValue: text.match(sym.re)[0],
              normalizedValue: sym.label,
              sourceClause: text,
              startIndex: clause.startIndex,
              endIndex: clause.endIndex,
              confidence: 0.92,
              slotStatus: SLOT_STATUS.NEGATED,
              intent: clause.intent
            }));
          }
        }
        if (/\bkoi\s+(?:taklif|dikkat|pareshani|samasya|lakshan|symptom|complaint)\s+nahi\b|\bno\s+(?:symptoms?|complaints?|problems?)\b/i.test(text)) {
          candidates.push(createSlotCandidate({
            fieldName: 'negatedSymptoms',
            rawValue: text,
            normalizedValue: 'No active complaints',
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.95,
            slotStatus: SLOT_STATUS.NEGATED,
            intent: clause.intent
          }));
        }
        continue;
      }

      // 1. Patient Name (Tier 1 Anchored, Tier 2 Leading Clause 0)
      const tier1Name = extractTier1AnchoredName(text);
      if (tier1Name) {
        pushNameCandidate(tier1Name, clause);
      } else if (idx === 0 && !foundNameInPass1 && clause.intent !== CLAUSE_INTENT.UNCERTAIN_ASK_BACK) {
        const tier2Name = extractTier2LeadingName(text);
        if (tier2Name) pushNameCandidate(tier2Name, clause);
      }

      // 2. Child Age (months) & Age (years)
      const childAgeMatch = text.match(/\b(\d{1,2})\s*months?\b/i);
      if (childAgeMatch) {
        const monthsVal = Number.parseInt(childAgeMatch[1], 10);
        candidates.push(createSlotCandidate({
          fieldName: 'childAgeMonths',
          rawValue: childAgeMatch[0],
          normalizedValue: monthsVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, monthsVal)
        }));
      }

      const ageMatch = text.match(/\b(\d{1,3})\s*(?:years|years\s*old|saal|varsh)\b/i)
        || text.match(/\b(?:umar|umra|age|aayu)\s*(?:is|hai|likho|:|lagbhag|kareeb|around|about|approx(?:imately)?\s*)*\s*(\d{1,3})\b(?!\s*months?)/i)
        || text.match(/\b(?:bachche\s+ki\s+umar|in\s+ki\s+age|unki\s+umar)\s*(?:is|hai|:)?\s*(\d{1,3})\b/i);
      if (ageMatch) {
        const ageVal = Number.parseInt(ageMatch[1], 10);
        candidates.push(createSlotCandidate({
          fieldName: 'ageYears',
          rawValue: ageMatch[0],
          normalizedValue: ageVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, ageVal)
        }));
      }

      // 3. Explicit Gender
      if (/\b(mahila|female|aurat|stri|lady|woman|ladki)\b/i.test(text)) {
        candidates.push(createSlotCandidate({
          fieldName: 'gender',
          rawValue: text.match(/\b(mahila|female|aurat|stri|lady|woman|ladki)\b/i)[0],
          normalizedValue: 'Female',
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.95,
          slotStatus,
          intent: clause.intent
        }));
      } else if (/\b(purush|male|aadmi|man|mard|ladka)\b/i.test(text)) {
        candidates.push(createSlotCandidate({
          fieldName: 'gender',
          rawValue: text.match(/\b(purush|male|aadmi|man|mard|ladka)\b/i)[0],
          normalizedValue: 'Male',
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.95,
          slotStatus,
          intent: clause.intent
        }));
      }

      // 4. Mobile Number (10-digit Indian)
      const mobileMatch = text.match(/(?:\+91[\s-]?)?\b([6-9]\d{9})\b/);
      if (mobileMatch) {
        candidates.push(createSlotCandidate({
          fieldName: 'mobileNumber',
          rawValue: mobileMatch[0],
          normalizedValue: mobileMatch[1],
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.95,
          slotStatus,
          intent: clause.intent
        }));
      }

      // 5. Blood Pressure (Systolic / Diastolic)
      const bpMatch = text.match(/(?:(?:bp|blood\s*pressure)(?:\s+(?:hai|is|he))?\s*[:\-]?\s*)?(\d{2,3})\s*\/\s*(\d{2,3})/i);
      if (bpMatch) {
        const sys = Number.parseInt(bpMatch[1], 10);
        const dia = Number.parseInt(bpMatch[2], 10);
        const corrMetaSys = buildCorrectionMeta(clause, `${sys}/${dia}`);
        candidates.push(createSlotCandidate({
          fieldName: 'bpSystolic',
          rawValue: `${sys}/${dia}`,
          normalizedValue: sys,
          sourceClause: clause.isCorrected ? contextText : text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: corrMetaSys
        }));
        candidates.push(createSlotCandidate({
          fieldName: 'bpDiastolic',
          rawValue: `${sys}/${dia}`,
          normalizedValue: dia,
          sourceClause: clause.isCorrected ? contextText : text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: corrMetaSys
        }));
      } else {
        // Isolated Systolic: "BP systolic 130", "upar wala BP 130 hai", "systolic BP 130", "BP upar ka 130 hai", "systolic reading 130"
        const sysMatch = text.match(/\b(?:systolic(?:\s+(?:bp|reading))?|(?:upar\s*wala|upar\s*ka)\s*(?:bp)?|bp\s*(?:systolic|upar\s*ka))\s*(?:is|hai|:)?\s*(\d{2,3})\b/i);
        if (sysMatch) {
          const sys = Number.parseInt(sysMatch[1], 10);
          candidates.push(createSlotCandidate({
            fieldName: 'bpSystolic',
            rawValue: sysMatch[0],
            normalizedValue: sys,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: baseConf,
            slotStatus,
            intent: clause.intent,
            needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
            selfCorrectionInfo: buildCorrectionMeta(clause, sys)
          }));
        }

        // Isolated Diastolic: "BP diastolic 85", "neeche wala BP 85 hai", "diastolic BP 85", "BP neeche ka 85 hai", "diastolic reading 85"
        const diaMatch = text.match(/\b(?:diastolic(?:\s+(?:bp|reading))?|(?:neeche\s*wala|neeche\s*ka)\s*(?:bp)?|bp\s*(?:diastolic|neeche\s*ka))\s*(?:is|hai|:)?\s*(\d{2,3})\b/i);
        if (diaMatch) {
          const dia = Number.parseInt(diaMatch[1], 10);
          candidates.push(createSlotCandidate({
            fieldName: 'bpDiastolic',
            rawValue: diaMatch[0],
            normalizedValue: dia,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: baseConf,
            slotStatus,
            intent: clause.intent,
            needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
            selfCorrectionInfo: buildCorrectionMeta(clause, dia)
          }));
        }
      }

      // 6. Temperature (Fahrenheit)
      const tempMatch = text.match(/(?:temp(?:erature)?|body\s*temperature|bukhar|fever|taapmaan|tapman)(?:\s*(?:is|hai|tha|thi|aaya|aayi|mila|liya|check\s*kiya|dekha|:|\s)+)?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(?:°?\s*([fc]|fahrenheit|celsius|degree))?/i)
        || text.match(/(\d{2,3}(?:\.\d{1,2})?)\s*°?\s*(f|fahrenheit|c|celsius)\b/i);
      if (tempMatch) {
        let tempVal = Number.parseFloat(tempMatch[1]);
        const unit = (tempMatch[2] || '').toLowerCase();
        if ((unit.startsWith('c') || (!unit.startsWith('f') && tempVal >= 30 && tempVal <= 45)) && tempVal >= 30 && tempVal <= 45) {
          tempVal = Math.round(((tempVal * 9) / 5 + 32) * 10) / 10;
        }
        candidates.push(createSlotCandidate({
          fieldName: 'tempF',
          rawValue: tempMatch[0],
          normalizedValue: tempVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, tempVal)
        }));
      }

      // 7. Pulse Rate
      const pulseMatch = text.match(/\b(?:pulse|heart\s*rate|hr|dhadkan|naadi)\s*(?:rate)?\s*(?:is|hai|:)?\s*(\d{2,3})\s*(?:bpm)?\b/i)
        || text.match(/\b(\d{2,3})\s*bpm\b/i);
      if (pulseMatch) {
        const pulseVal = Number.parseInt(pulseMatch[1], 10);
        candidates.push(createSlotCandidate({
          fieldName: 'pulseRate',
          rawValue: pulseMatch[0],
          normalizedValue: pulseVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, pulseVal)
        }));
      }

      // 8. SpO2
      const spo2Match = text.match(/\b(?:spo2|o2|oxygen|saturation)\s*(?:level)?\s*(?:is|hai|:)?\s*(\d{2,3})\s*%?/i)
        || text.match(/\b(\d{2,3})\s*%\s*(?:spo2|oxygen)\b/i);
      if (spo2Match) {
        const spo2Val = Number.parseInt(spo2Match[1], 10);
        candidates.push(createSlotCandidate({
          fieldName: 'spO2',
          rawValue: spo2Match[0],
          normalizedValue: spo2Val,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, spo2Val)
        }));
      }

      // 9. Weight (kg)
      const weightMatch = text.match(/\b(?:weight|wajan|vajan|bhar)\s*(?:is|hai|:|lagbhag|kareeb|around|about|approx(?:imately)?\s*)*\s*(\d{1,3}(?:\.\d{1,2})?)\s*(?:kg)?\b/i)
        || text.match(/\b(\d{1,3}(?:\.\d{1,2})?)\s*kg\b/i);
      if (weightMatch) {
        const weightVal = Number.parseFloat(weightMatch[1]);
        candidates.push(createSlotCandidate({
          fieldName: 'weightKg',
          rawValue: weightMatch[0],
          normalizedValue: weightVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, weightVal)
        }));
      }

      // 10. Height (cm)
      const heightMatch = text.match(/\b(?:height|lambai|kad)\s*(?:is|hai|:)?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(?:cm)?\b/i)
        || text.match(/\b(\d{2,3}(?:\.\d{1,2})?)\s*cm\b/i);
      if (heightMatch) {
        const heightVal = Number.parseFloat(heightMatch[1]);
        candidates.push(createSlotCandidate({
          fieldName: 'heightCm',
          rawValue: heightMatch[0],
          normalizedValue: heightVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, heightVal)
        }));
      }

      // 11. Blood Sugar (mg/dL)
      const sugarMatch = text.match(/\b(?:blood\s*sugar|sugar|glucose|rbs|fbs|ppbs)\s*(?:level)?\s*(?:is|hai|:|lagbhag|kareeb|around|about|approx(?:imately)?\s*)*\s*(\d{2,3})\s*(?:mg\/?dl)?\b/i)
        || text.match(/\b(\d{2,3})\s*mg\/?dl\b/i);
      if (sugarMatch) {
        const sugarVal = Number.parseInt(sugarMatch[1], 10);
        candidates.push(createSlotCandidate({
          fieldName: 'bloodSugarMgDl',
          rawValue: sugarMatch[0],
          normalizedValue: sugarVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: baseConf,
          slotStatus,
          intent: clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM,
          selfCorrectionInfo: buildCorrectionMeta(clause, sugarVal)
        }));
      }

      // 12. Symptoms
      const seenSymptomLabels = new Set();
      for (const sym of KNOWN_SYMPTOMS) {
        if (sym.re.test(text)) {
          seenSymptomLabels.add(sym.label.toLowerCase());
          candidates.push(createSlotCandidate({
            fieldName: 'symptoms',
            rawValue: text.match(sym.re)[0],
            normalizedValue: sym.label,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.9,
            slotStatus,
            intent: clause.intent
          }));
        }
      }

      // Also extract from extended clinical vocabulary
      const lexSymptoms = extractClinicalSymptoms(text);
      for (const s of lexSymptoms) {
        const k = s.label.toLowerCase();
        if (!seenSymptomLabels.has(k)) {
          seenSymptomLabels.add(k);
          candidates.push(createSlotCandidate({
            fieldName: 'symptoms',
            rawValue: s.raw,
            normalizedValue: s.label,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.92,
            slotStatus,
            intent: clause.intent
          }));
        }
      }

      // 13. Medicines — SECURITY (Threat T19): ALWAYS require explicit user confirmation
      const seenMeds = new Set();
      MEDICINE_RE.lastIndex = 0;
      let medMatch;
      while ((medMatch = MEDICINE_RE.exec(text)) !== null) {
        const medFull = medMatch[0].replace(/\s+/g, ' ').trim();
        seenMeds.add(medFull.toLowerCase());
        candidates.push(createSlotCandidate({
          fieldName: 'medicines',
          rawValue: medFull,
          normalizedValue: medFull,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.85,
          slotStatus: SLOT_STATUS.CONFIRM,
          intent: clause.intent,
          needsUserConfirmation: true,
          reasonForConfirmation: 'Medicine name & dosage MUST be explicitly confirmed by health worker',
          selfCorrectionInfo: buildCorrectionMeta(clause, medFull)
        }));
      }

      // Also extract from extended clinical medicines vocabulary
      const lexMeds = extractClinicalMedicines(text);
      for (const m of lexMeds) {
        const key = m.canonicalName.toLowerCase();
        if (!seenMeds.has(key) && !seenMeds.has(m.fullValue.toLowerCase())) {
          seenMeds.add(key);
          seenMeds.add(m.fullValue.toLowerCase());
          candidates.push(createSlotCandidate({
            fieldName: 'medicines',
            rawValue: m.fullValue,
            normalizedValue: m.fullValue,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.88,
            slotStatus: SLOT_STATUS.CONFIRM,
            intent: clause.intent,
            needsUserConfirmation: true,
            reasonForConfirmation: 'Medicine name & dosage MUST be explicitly confirmed by health worker',
            selfCorrectionInfo: buildCorrectionMeta(clause, m.fullValue)
          }));
        }
      }

      // 14. Allergies
      const allergyMatch = text.match(/\b(?:allergy|allergic(?:\s*to)?)\s*(?:is|hai|:|to)?\s*([A-Za-z0-9\s.-]{2,60})/i);
      if (allergyMatch) {
        const val = allergyMatch[1].replace(/\b(hai|is|to)\b/gi, '').trim();
        if (val.length >= 2) {
          candidates.push(createSlotCandidate({
            fieldName: 'allergies',
            rawValue: allergyMatch[0],
            normalizedValue: val,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.88,
            slotStatus,
            intent: clause.intent
          }));
        }
      }

      // 15. Pregnancy Status
      if (/\b(pregnant|garbhvati|anc|garbh\s*se)\b/i.test(text)) {
        const trimMatch = text.match(/\b(1st|2nd|3rd|first|second|third|pehla|doosra|teesra)\s*(?:trimester|mahina|months?)\b/i);
        const statusVal = trimMatch ? `Pregnant (${trimMatch[0]})` : 'Pregnant';
        candidates.push(createSlotCandidate({
          fieldName: 'pregnancyStatus',
          rawValue: text.match(/\b(pregnant|garbhvati|anc|garbh\s*se)\b/i)[0],
          normalizedValue: statusVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.92,
          slotStatus,
          intent: clause.intent
        }));
      }

      // 16. Immunization Status
      const immMatch = text.match(/\b(?:immunization|vaccination|tika(?:karan)?)\s*(?:status)?\s*(?:is|hai|:)?\s*(complete|completed|pending|due|partial|up\s*to\s*date|done|ho\s*gaya|nahi\s*hua|baaki)\b/i)
        || text.match(/\b(bcg|opv|dpt|pentavalent|measles|mr|tt|td|rotavirus|pcv)\s*(?:vaccine|tika|dose)?\s*(?:done|given|diya|lag\s*gaya|pending|due)?\b/i);
      if (immMatch) {
        candidates.push(createSlotCandidate({
          fieldName: 'immunizationStatus',
          rawValue: immMatch[0],
          normalizedValue: immMatch[0].trim(),
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.88,
          slotStatus,
          intent: clause.intent
        }));
      }

      // 17. Referral Hospital
      const refMatch = text.match(/\b(?:refer(?:red)?\s*(?:to)?|referral\s*(?:hospital)?)\s*(?:is|hai|:|to|ko)?\s*([A-Za-z0-9\s.-]{2,80})/i);
      if (refMatch) {
        const refVal = refMatch[1].replace(/\b(hospital\s*ko|ko|bheja|hai)\b.*$/i, '').trim() || refMatch[1].trim();
        candidates.push(createSlotCandidate({
          fieldName: 'referralHospital',
          rawValue: refMatch[0],
          normalizedValue: refVal,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.88,
          slotStatus,
          intent: clause.intent
        }));
      }

      // 18. Household ID (English, Hinglish, Devanagari)
      // Handles: "household id 104", "household id hai 33467", "house no 45", "hh-401", "ghar sankhya 12", "family id HH99", "makaan number 8"
      const hhMatch = text.match(/\b(hh[-_][A-Za-z0-9_-]{1,20})\b/i)
        || text.match(/\b(?:hh|household|house|ghar|parivar|pariwar|family|makaan|makan)(?:\s*(?:id|no|num|number|code|sankhya|kramank|#|:))(?:\s+(?:hai|is|he))?(?:\s*[:=])?\s+([A-Za-z0-9_-]{1,20})\b/i)
        || text.match(/\b(?:hh|household|ghar|parivar)(?:\s+(?:hai|is|he))?\s+([A-Za-z0-9_-]{2,20})\b/i);
      if (hhMatch) {
        const rawHh = hhMatch[1].replace(/^[:#\s-]+/, '').trim();
        const lowerHh = rawHh.toLowerCase();
        if (
          rawHh.length >= 1 &&
          !FIELD_BOUNDARY_WORDS.has(lowerHh) &&
          !/^(?:id|number|no|code|sankhya|hai|ka|ki|ke)$/i.test(lowerHh)
        ) {
          candidates.push(createSlotCandidate({
            fieldName: 'householdId',
            rawValue: hhMatch[0],
            normalizedValue: rawHh.toUpperCase(),
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.92,
            slotStatus,
            intent: clause.intent
          }));
        }
      }

      // 19. Address (do not match "pata nahi")
      if (!/\bpata\s+nahi\b/i.test(text)) {
        const addrMatch = text.match(/\b(?:ghar\s*ka\s*(?:pata|address)|house\s*address|address|pata|gaon|village|ward|mohalla)(?:\s+(?:hai|is|likho|he))?\s*[:\-]?\s*([A-Za-z0-9\s,.-]{2,120})/i)
          || text.match(/\brehte\s+hain\s+([A-Za-z0-9\s,.-]{2,80})\s+mein\b/i)
          || text.match(/\b([A-Za-z0-9\s,.-]{2,80})\s+ke\s+rehne\s+wale\s+hain\b/i);
        if (addrMatch) {
          const rawCaptured = addrMatch[1] || addrMatch[0];
          let addrVal = rawCaptured
            .replace(/\b(visit\s*date|follow\s*-?\s*up|household|hh|id|umar|umra|age|bp|temp|bukhar|mobile|phone|gender|ling|sex|symptoms|lakshan|dawai|medicines|liver|bimari)\b.*$/i, '')
            .trim();
          let prev;
          do {
            prev = addrVal;
            addrVal = addrVal.replace(/\s+(?:mein|me|ko|ke|ka|ki|se|par|pe|is|are|in|at|to|hai|hain|tha|thi|the|likho|daal\s*do|bhi|hi)\s*$/i, '').trim();
          } while (addrVal !== prev);
          if (addrVal.length >= 2 && !FIELD_BOUNDARY_WORDS.has(addrVal.toLowerCase())) {
            candidates.push(createSlotCandidate({
              fieldName: 'address',
              rawValue: addrMatch[0],
              normalizedValue: addrVal,
              sourceClause: text,
              startIndex: clause.startIndex,
              endIndex: clause.endIndex,
              confidence: 0.85,
              slotStatus,
              intent: clause.intent
            }));
          }
        }
      }

      // 20. Notes
      const notesMatch = text.match(/\b(?:note|notes|remark|remarks|tippani)\s*(?:is|hai|:)?\s*([A-Za-z0-9\s,.-]{2,200})/i);
      if (notesMatch) {
        candidates.push(createSlotCandidate({
          fieldName: 'notes',
          rawValue: notesMatch[0],
          normalizedValue: notesMatch[1].trim(),
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.85,
          slotStatus,
          intent: clause.intent
        }));
      }
    }

    // Tier 3 (Pass-2 Gap-Based Extraction) if no patientName found in Pass 1
    if (!foundNameInPass1) {
      const gapResult = extractTier3GapName(clauses);
      if (gapResult) {
        const slotStatus = resolveSlotStatus(gapResult.clause);
        candidates.push(createSlotCandidate({
          fieldName: 'patientName',
          rawValue: gapResult.name,
          normalizedValue: gapResult.name,
          sourceClause: gapResult.clause.text,
          startIndex: gapResult.clause.startIndex,
          endIndex: gapResult.clause.endIndex,
          confidence: 0.85,
          slotStatus,
          intent: gapResult.clause.intent,
          needsUserConfirmation: slotStatus === SLOT_STATUS.CONFIRM
        }));
        if (FEMALE_NAME_HINTS.test(gapResult.name)) {
          candidates.push(createSlotCandidate({
            fieldName: 'gender',
            rawValue: gapResult.name,
            normalizedValue: 'Female',
            sourceClause: gapResult.clause.text,
            startIndex: gapResult.clause.startIndex,
            endIndex: gapResult.clause.endIndex,
            confidence: 0.72,
            slotStatus: SLOT_STATUS.EXTRACTED,
            intent: gapResult.clause.intent
          }));
        }
      }
    }

    return candidates;
  }
}
