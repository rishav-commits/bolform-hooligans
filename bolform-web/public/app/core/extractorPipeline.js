import { HinglishNormalizer } from './hinglishNormalizer.js';
import { ClauseSplitter } from './clauseSplitter.js';
import { SlotExtractor } from './slotExtractor.js';
import { DateResolver } from './dateResolver.js';
import { CLAUSE_INTENT, SLOT_STATUS, createCanonicalRecord } from '../queue/models.js';

const FIELD_MENTION_PATTERNS = [
  { fields: ['bpSystolic', 'bpDiastolic'], re: /\b(bp|blood\s*pressure)\b/i },
  { fields: ['patientName'], re: /\b(naam|name|marij|patient|rogi)\b/i },
  { fields: ['ageYears'], re: /\b(umar|age|years?)\b/i },
  { fields: ['childAgeMonths'], re: /\b(months?|bacha|shishu)\b/i },
  { fields: ['gender'], re: /\b(gender|ling|mahila|purush)\b/i },
  { fields: ['mobileNumber'], re: /\b(mobile|phone|contact|number)\b/i },
  { fields: ['tempF'], re: /\b(temp(?:erature)?|bukhar|fever)\b/i },
  { fields: ['pulseRate'], re: /\b(pulse|heart\s*rate|hr|dhadkan)\b/i },
  { fields: ['spO2'], re: /\b(spo2|oxygen|saturation)\b/i },
  { fields: ['weightKg'], re: /\b(weight|wajan|vajan)\b/i },
  { fields: ['heightCm'], re: /\b(height|lambai|kad)\b/i },
  { fields: ['bloodSugarMgDl'], re: /\b(sugar|glucose|rbs|fbs)\b/i },
  { fields: ['address'], re: /\b(address|gaon|village|ward)\b/i },
  { fields: ['householdId'], re: /\b(household|hh|parivar)\b/i }
];

function detectMentionedFields(text) {
  const fields = [];
  for (const entry of FIELD_MENTION_PATTERNS) {
    if (entry.re.test(text)) {
      for (const f of entry.fields) {
        if (!fields.includes(f)) fields.push(f);
      }
    }
  }
  return fields;
}

export class ExtractorPipeline {
  execute(transcript, referenceDate = new Date(), defaultHouseholdId = null) {
    // SECURITY: 5-second timeout guard (Threat T3)
    const startTime = performance.now();
    const TIMEOUT = 5000;

    // Stage 1: Normalise
    const normalizedTranscript = HinglishNormalizer.normalize(transcript);
    if (performance.now() - startTime > TIMEOUT) {
      throw new Error('Extraction timeout');
    }

    // Stage 2: Split & Classify
    const clauses = ClauseSplitter.split(normalizedTranscript);
    if (performance.now() - startTime > TIMEOUT) {
      throw new Error('Extraction timeout');
    }

    // Stage 3: Extract
    const slotCandidates = SlotExtractor.extract(clauses);
    if (performance.now() - startTime > TIMEOUT) {
      throw new Error('Extraction timeout');
    }

    const dateCandidates = DateResolver.resolve(clauses, referenceDate);
    const candidates = this.mergeCandidates(slotCandidates, dateCandidates);

    // Stage 4: Merge, Resolve & Confidence
    const {
      canonicalRecord,
      slotStates,
      askBackFields,
      confirmFields
    } = this.resolveSlots(clauses, candidates, defaultHouseholdId);

    const sourceSentences = Object.freeze(this.buildSourceMap(candidates));
    const invalidatedClauses = Object.freeze(clauses.filter((c) => c.isInvalidated));

    return Object.freeze({
      normalizedTranscript,
      clauses: Object.freeze(clauses),
      canonicalRecord,
      candidates: Object.freeze(candidates),
      slotStates: Object.freeze(slotStates),
      askBackFields: Object.freeze(askBackFields),
      confirmFields: Object.freeze(confirmFields),
      sourceSentences,
      invalidatedClauses,
      extractionMs: Math.round(performance.now() - startTime)
    });
  }

  mergeCandidates(slotCandidates, dateCandidates) {
    return [...slotCandidates, ...dateCandidates];
  }

  resolveSlots(clauses, candidates, defaultHouseholdId) {
    // Explicit field state — never dynamic property assignment on untrusted keys (Threat T4)
    const state = {
      patientName: null,
      ageYears: null,
      childAgeMonths: null,
      gender: null,
      mobileNumber: null,
      bpSystolic: null,
      bpDiastolic: null,
      visitDate: null,
      tempF: null,
      pulseRate: null,
      spO2: null,
      weightKg: null,
      heightCm: null,
      bloodSugarMgDl: null,
      symptoms: [],
      negatedSymptoms: [],
      medicines: [],
      allergies: [],
      pregnancyStatus: null,
      immunizationStatus: null,
      referralHospital: null,
      householdId: defaultHouseholdId || null,
      address: null,
      followUpDate: null,
      notes: null
    };

    const slotStates = {};
    let lastUpdatedFields = [];

    const setSlotState = (fieldName, status, confidence, sourceClause) => {
      slotStates[fieldName] = Object.freeze({
        status,
        confidence,
        sourceClause
      });
    };

    // Apply extracted candidates in order
    for (const c of candidates) {
      switch (c.fieldName) {
        case 'patientName':
          state.patientName = c.normalizedValue;
          setSlotState('patientName', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['patientName'];
          break;
        case 'ageYears':
          state.ageYears = c.normalizedValue;
          setSlotState('ageYears', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['ageYears'];
          break;
        case 'childAgeMonths':
          state.childAgeMonths = c.normalizedValue;
          setSlotState('childAgeMonths', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['childAgeMonths'];
          break;
        case 'gender':
          if (!state.gender || c.confidence >= 0.9) {
            state.gender = c.normalizedValue;
            setSlotState('gender', c.slotStatus, c.confidence, c.sourceClause);
            lastUpdatedFields = ['gender'];
          }
          break;
        case 'mobileNumber':
          state.mobileNumber = c.normalizedValue;
          setSlotState('mobileNumber', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['mobileNumber'];
          break;
        case 'bpSystolic':
          state.bpSystolic = c.normalizedValue;
          setSlotState('bpSystolic', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['bpSystolic', 'bpDiastolic'];
          break;
        case 'bpDiastolic':
          state.bpDiastolic = c.normalizedValue;
          setSlotState('bpDiastolic', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'visitDate':
          state.visitDate = c.normalizedValue;
          setSlotState('visitDate', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'tempF':
          state.tempF = c.normalizedValue;
          setSlotState('tempF', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['tempF'];
          break;
        case 'pulseRate':
          state.pulseRate = c.normalizedValue;
          setSlotState('pulseRate', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['pulseRate'];
          break;
        case 'spO2':
          state.spO2 = c.normalizedValue;
          setSlotState('spO2', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['spO2'];
          break;
        case 'weightKg':
          state.weightKg = c.normalizedValue;
          setSlotState('weightKg', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['weightKg'];
          break;
        case 'heightCm':
          state.heightCm = c.normalizedValue;
          setSlotState('heightCm', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['heightCm'];
          break;
        case 'bloodSugarMgDl':
          state.bloodSugarMgDl = c.normalizedValue;
          setSlotState('bloodSugarMgDl', c.slotStatus, c.confidence, c.sourceClause);
          lastUpdatedFields = ['bloodSugarMgDl'];
          break;
        case 'symptoms':
          if (!state.symptoms.includes(c.normalizedValue)) state.symptoms.push(c.normalizedValue);
          setSlotState('symptoms', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'negatedSymptoms':
          if (!state.negatedSymptoms.includes(c.normalizedValue)) state.negatedSymptoms.push(c.normalizedValue);
          setSlotState('negatedSymptoms', SLOT_STATUS.NEGATED, c.confidence, c.sourceClause);
          break;
        case 'medicines':
          if (!state.medicines.includes(c.normalizedValue)) state.medicines.push(c.normalizedValue);
          setSlotState('medicines', SLOT_STATUS.CONFIRM, c.confidence, c.sourceClause);
          break;
        case 'allergies':
          if (!state.allergies.includes(c.normalizedValue)) state.allergies.push(c.normalizedValue);
          setSlotState('allergies', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'pregnancyStatus':
          state.pregnancyStatus = c.normalizedValue;
          setSlotState('pregnancyStatus', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'immunizationStatus':
          state.immunizationStatus = c.normalizedValue;
          setSlotState('immunizationStatus', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'referralHospital':
          state.referralHospital = c.normalizedValue;
          setSlotState('referralHospital', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'householdId':
          state.householdId = c.normalizedValue;
          setSlotState('householdId', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'address':
          state.address = c.normalizedValue;
          setSlotState('address', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'followUpDate':
          state.followUpDate = c.normalizedValue;
          setSlotState('followUpDate', c.slotStatus, c.confidence, c.sourceClause);
          break;
        case 'notes':
          state.notes = c.normalizedValue;
          setSlotState('notes', c.slotStatus, c.confidence, c.sourceClause);
          break;
        default:
          break;
      }
    }

    // Apply clause-level retractions, uncertainties, and explicit confirmations
    for (const clause of clauses) {
      if (clause.intent === CLAUSE_INTENT.RETRACTED_ASK_BACK) {
        const mentioned = detectMentionedFields(clause.text);
        const targets = mentioned.length > 0 ? mentioned : lastUpdatedFields;
        for (const f of targets) {
          if (f in state) {
            state[f] = Array.isArray(state[f]) ? [] : null;
          }
          setSlotState(f, SLOT_STATUS.ASK_BACK, 0.0, clause.text);
        }
      } else if (clause.intent === CLAUSE_INTENT.UNCERTAIN_ASK_BACK) {
        const mentioned = detectMentionedFields(clause.text);
        const targets = mentioned.length > 0 ? mentioned : lastUpdatedFields;
        for (const f of targets) {
          setSlotState(f, SLOT_STATUS.ASK_BACK, 0.4, clause.text);
        }
      } else if (clause.intent === CLAUSE_INTENT.CONFIRMED) {
        const mentioned = detectMentionedFields(clause.text);
        const targets = mentioned.length > 0 ? mentioned : Object.keys(slotStates);
        for (const f of targets) {
          const prev = slotStates[f];
          if (prev && prev.status !== SLOT_STATUS.ASK_BACK && prev.status !== SLOT_STATUS.NEGATED) {
            const nextStatus = f === 'medicines' ? SLOT_STATUS.CONFIRM : SLOT_STATUS.CONFIRMED;
            setSlotState(f, nextStatus, 1.0, prev.sourceClause);
          }
        }
      }
    }

    const askBackFields = [];
    const confirmFields = [];
    for (const [field, info] of Object.entries(slotStates)) {
      if (info.status === SLOT_STATUS.ASK_BACK) askBackFields.push(field);
      if (info.status === SLOT_STATUS.CONFIRM) confirmFields.push(field);
    }

    return {
      canonicalRecord: createCanonicalRecord(state),
      slotStates,
      askBackFields,
      confirmFields
    };
  }

  buildCanonicalRecord(candidates, defaultHouseholdId) {
    return this.resolveSlots([], candidates, defaultHouseholdId).canonicalRecord;
  }

  buildSourceMap(candidates) {
    const map = {};
    for (const c of candidates) {
      if (c.fieldName === 'symptoms' || c.fieldName === 'medicines' || c.fieldName === 'allergies' || c.fieldName === 'negatedSymptoms') {
        map[c.fieldName] = map[c.fieldName] ? `${map[c.fieldName]}; ${c.sourceClause}` : c.sourceClause;
      } else {
        map[c.fieldName] = c.sourceClause;
      }
    }
    return map;
  }
}
