import { sanitizeFieldValue, sanitizeText } from '../security/sanitizer.js';

export const JOB_STATUS = Object.freeze({
  DRAFT: 'DRAFT',
  CONFIRMED: 'CONFIRMED',
  FILLING: 'FILLING',
  VERIFYING: 'VERIFYING',
  SAVED: 'SAVED',
  NEEDS_ATTENTION: 'NEEDS_ATTENTION',
  UNKNOWN: 'UNKNOWN'
});

export const CLAUSE_INTENT = Object.freeze({
  NORMAL: 'NORMAL',
  CORRECTION_WITH_REPLACEMENT: 'CORRECTION_WITH_REPLACEMENT',
  RETRACTED_ASK_BACK: 'RETRACTED_ASK_BACK',
  UNCERTAIN_ASK_BACK: 'UNCERTAIN_ASK_BACK',
  APPROXIMATE_CONFIRM: 'APPROXIMATE_CONFIRM',
  CONFIRMED: 'CONFIRMED',
  SYMPTOM_NEGATION: 'SYMPTOM_NEGATION'
});

export const SLOT_STATUS = Object.freeze({
  EXTRACTED: 'EXTRACTED',
  CONFIRM: 'CONFIRM',
  ASK_BACK: 'ASK_BACK',
  CONFIRMED: 'CONFIRMED',
  NEGATED: 'NEGATED'
});

function toNullableInt(val) {
  if (val === null || val === undefined || val === '') return null;
  const n = Number.parseInt(val, 10);
  return Number.isFinite(n) ? n : null;
}

function toNullableFloat(val) {
  if (val === null || val === undefined || val === '') return null;
  const n = Number.parseFloat(val);
  return Number.isFinite(n) ? Math.round(n * 10) / 10 : null;
}

function toNullableString(val, maxLen = 500) {
  if (val === null || val === undefined) return null;
  const clean = sanitizeFieldValue(val, maxLen);
  return clean.length > 0 ? clean : null;
}

function toStringArray(arr) {
  if (!Array.isArray(arr)) return Object.freeze([]);
  const cleaned = arr
    .map((item) => sanitizeFieldValue(item, 200))
    .filter((item) => item.length > 0);
  return Object.freeze(cleaned);
}

/**
 * Construct an immutable CanonicalRecord with explicit field assignment.
 * SECURITY: Never uses dynamic property assignment (prevents prototype pollution).
 */
export function createCanonicalRecord(fields = {}) {
  const record = {
    patientName: toNullableString(fields.patientName, 200),
    ageYears: toNullableInt(fields.ageYears),
    childAgeMonths: toNullableInt(fields.childAgeMonths),
    gender: toNullableString(fields.gender, 30),
    mobileNumber: toNullableString(fields.mobileNumber, 20),
    bpSystolic: toNullableInt(fields.bpSystolic),
    bpDiastolic: toNullableInt(fields.bpDiastolic),
    visitDate: toNullableString(fields.visitDate, 20),
    tempF: toNullableFloat(fields.tempF),
    pulseRate: toNullableInt(fields.pulseRate),
    spO2: toNullableInt(fields.spO2),
    weightKg: toNullableFloat(fields.weightKg),
    heightCm: toNullableFloat(fields.heightCm),
    bloodSugarMgDl: toNullableInt(fields.bloodSugarMgDl),
    symptoms: toStringArray(fields.symptoms),
    negatedSymptoms: toStringArray(fields.negatedSymptoms),
    medicines: toStringArray(fields.medicines),
    allergies: toStringArray(fields.allergies),
    pregnancyStatus: toNullableString(fields.pregnancyStatus, 50),
    immunizationStatus: toNullableString(fields.immunizationStatus, 100),
    referralHospital: toNullableString(fields.referralHospital, 200),
    householdId: toNullableString(fields.householdId, 100),
    address: toNullableString(fields.address, 300),
    followUpDate: toNullableString(fields.followUpDate, 20),
    notes: toNullableString(fields.notes, 500)
  };
  return Object.freeze(record);
}

/**
 * Explicit canonical field reader (avoids dynamic indexing on untrusted keys).
 */
export function getCanonicalField(record, canonicalKey) {
  if (!record) return null;
  switch (canonicalKey) {
    case 'patientName': return record.patientName;
    case 'ageYears': return record.ageYears;
    case 'childAgeMonths': return record.childAgeMonths;
    case 'gender': return record.gender;
    case 'mobileNumber': return record.mobileNumber;
    case 'bpSystolic': return record.bpSystolic;
    case 'bpDiastolic': return record.bpDiastolic;
    case 'visitDate': return record.visitDate;
    case 'tempF': return record.tempF;
    case 'pulseRate': return record.pulseRate;
    case 'spO2': return record.spO2;
    case 'weightKg': return record.weightKg;
    case 'heightCm': return record.heightCm;
    case 'bloodSugarMgDl': return record.bloodSugarMgDl;
    case 'symptoms': return record.symptoms;
    case 'negatedSymptoms': return record.negatedSymptoms;
    case 'medicines': return record.medicines;
    case 'allergies': return record.allergies;
    case 'pregnancyStatus': return record.pregnancyStatus;
    case 'immunizationStatus': return record.immunizationStatus;
    case 'referralHospital': return record.referralHospital;
    case 'householdId': return record.householdId;
    case 'address': return record.address;
    case 'followUpDate': return record.followUpDate;
    case 'notes': return record.notes;
    default: return null;
  }
}

export function createSlotCandidate({
  fieldName,
  rawValue,
  normalizedValue,
  sourceClause = '',
  startIndex = 0,
  endIndex = 0,
  confidence = 0.8,
  slotStatus = SLOT_STATUS.EXTRACTED,
  intent = CLAUSE_INTENT.NORMAL,
  needsUserConfirmation = false,
  reasonForConfirmation = null,
  selfCorrectionInfo = null
}) {
  return Object.freeze({
    fieldName: sanitizeFieldValue(fieldName, 50),
    rawValue: sanitizeText(rawValue == null ? '' : String(rawValue)),
    normalizedValue,
    sourceClause: sanitizeText(sourceClause),
    startIndex: Number.isFinite(startIndex) ? startIndex : 0,
    endIndex: Number.isFinite(endIndex) ? endIndex : 0,
    confidence: Number.isFinite(confidence) ? confidence : 0.8,
    slotStatus: sanitizeFieldValue(slotStatus, 30) || SLOT_STATUS.EXTRACTED,
    intent: sanitizeFieldValue(intent, 40) || CLAUSE_INTENT.NORMAL,
    needsUserConfirmation: Boolean(needsUserConfirmation),
    reasonForConfirmation: reasonForConfirmation ? sanitizeText(reasonForConfirmation) : null,
    selfCorrectionInfo: selfCorrectionInfo ? Object.freeze({
      originalValue: sanitizeText(String(selfCorrectionInfo.originalValue ?? '')),
      correctedValue: sanitizeText(String(selfCorrectionInfo.correctedValue ?? '')),
      originalClause: sanitizeText(String(selfCorrectionInfo.originalClause ?? '')),
      marker: sanitizeText(String(selfCorrectionInfo.marker ?? ''))
    }) : null
  });
}

export function createValidationIssue({
  fieldName,
  message,
  isFatal = false,
  sourceSentence = '',
  suggestedValue = null
}) {
  return Object.freeze({
    fieldName: sanitizeFieldValue(fieldName, 50),
    message: sanitizeText(message),
    isFatal: Boolean(isFatal),
    sourceSentence: sanitizeText(sourceSentence),
    suggestedValue: suggestedValue != null ? sanitizeText(String(suggestedValue)) : null
  });
}

export function createValidationResult(issues = []) {
  const frozenIssues = Object.freeze(issues.map((i) => createValidationIssue(i)));
  const isValid = !frozenIssues.some((i) => i.isFatal);
  return Object.freeze({ isValid, issues: frozenIssues });
}

export function createVisit({
  visitId = crypto.randomUUID(),
  householdId = null,
  transcript = '',
  canonicalValuesJson = '{}',
  sourceSentencesJson = '{}',
  confirmedAt = Date.now(),
  dictationMs = 0,
  editMs = 0,
  validationMs = 0
}) {
  return Object.freeze({
    visitId,
    householdId: toNullableString(householdId, 100),
    transcript: sanitizeText(transcript),
    canonicalValuesJson,
    sourceSentencesJson,
    confirmedAt,
    dictationMs: Math.max(0, Math.round(dictationMs)),
    editMs: Math.max(0, Math.round(editMs)),
    validationMs: Math.max(0, Math.round(validationMs))
  });
}

export function createFillJob({
  jobId = crypto.randomUUID(),
  visitId,
  profileId,
  status = JOB_STATUS.DRAFT,
  failedStep = null,
  fillMs = 0,
  verifyMs = 0,
  updatedAt = Date.now()
}) {
  return {
    jobId,
    visitId,
    profileId,
    status,
    failedStep,
    fillMs,
    verifyMs,
    updatedAt
  };
}

export function deepFreeze(obj) {
  if (obj === null || typeof obj !== 'object') return obj;
  Object.freeze(obj);
  for (const key of Object.keys(obj)) {
    deepFreeze(obj[key]);
  }
  return obj;
}
