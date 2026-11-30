import { SLOT_STATUS, createValidationResult } from '../queue/models.js';

export class RecordValidator {
  static validate(record, sourceSentences = {}, referenceDate = new Date(), slotStates = {}) {
    const issues = [];

    // 1. Required: patientName
    if (!record.patientName || record.patientName.trim().length === 0) {
      issues.push({
        fieldName: 'patientName',
        message: 'Patient name is required.',
        isFatal: true,
        sourceSentence: sourceSentences.patientName || ''
      });
    }

    // 2. Age range: 0 - 120
    if (record.ageYears != null && (record.ageYears < 0 || record.ageYears > 120)) {
      issues.push({
        fieldName: 'ageYears',
        message: `Age ${record.ageYears} is out of valid range (0–120 years).`,
        isFatal: true,
        sourceSentence: sourceSentences.ageYears || ''
      });
    }

    // 2b. Child age (months): 0 - 60
    if (record.childAgeMonths != null && (record.childAgeMonths < 0 || record.childAgeMonths > 60)) {
      issues.push({
        fieldName: 'childAgeMonths',
        message: `Child age ${record.childAgeMonths} months is out of valid range (0–60 months).`,
        isFatal: true,
        sourceSentence: sourceSentences.childAgeMonths || ''
      });
    }

    // 3. BP Systolic: 60 - 250
    if (record.bpSystolic != null && (record.bpSystolic < 60 || record.bpSystolic > 250)) {
      issues.push({
        fieldName: 'bpSystolic',
        message: `BP Systolic ${record.bpSystolic} is out of valid range (60–250 mmHg).`,
        isFatal: true,
        sourceSentence: sourceSentences.bpSystolic || ''
      });
    }

    // 4. BP Diastolic: 30 - 150
    if (record.bpDiastolic != null && (record.bpDiastolic < 30 || record.bpDiastolic > 150)) {
      issues.push({
        fieldName: 'bpDiastolic',
        message: `BP Diastolic ${record.bpDiastolic} is out of valid range (30–150 mmHg).`,
        isFatal: true,
        sourceSentence: sourceSentences.bpDiastolic || ''
      });
    }

    // 5. Cross-field: systolic > diastolic (Threat T20)
    if (record.bpSystolic != null && record.bpDiastolic != null && record.bpSystolic <= record.bpDiastolic) {
      issues.push({
        fieldName: 'bpSystolic',
        message: `Systolic (${record.bpSystolic}) must be greater than Diastolic (${record.bpDiastolic}).`,
        isFatal: true,
        sourceSentence: sourceSentences.bpSystolic || sourceSentences.bpDiastolic || ''
      });
    }

    // 6. Hypertension warning: BP sys > 140 or dia > 90
    if (record.bpSystolic != null && record.bpSystolic > 140 && record.bpSystolic <= 250) {
      issues.push({
        fieldName: 'bpSystolic',
        message: `Elevated BP Systolic (${record.bpSystolic} > 140 mmHg) — verify reading.`,
        isFatal: false,
        sourceSentence: sourceSentences.bpSystolic || ''
      });
    }
    if (record.bpDiastolic != null && record.bpDiastolic > 90 && record.bpDiastolic <= 150) {
      issues.push({
        fieldName: 'bpDiastolic',
        message: `Elevated BP Diastolic (${record.bpDiastolic} > 90 mmHg) — verify reading.`,
        isFatal: false,
        sourceSentence: sourceSentences.bpDiastolic || ''
      });
    }

    // 7. Temperature range: 90 - 110 F
    if (record.tempF != null && (record.tempF < 90 || record.tempF > 110)) {
      issues.push({
        fieldName: 'tempF',
        message: `Temperature ${record.tempF}°F is out of valid range (90–110°F).`,
        isFatal: true,
        sourceSentence: sourceSentences.tempF || ''
      });
    } else if (record.tempF != null && record.tempF > 100.4) {
      issues.push({
        fieldName: 'tempF',
        message: `Fever alert: ${record.tempF}°F (> 100.4°F).`,
        isFatal: false,
        sourceSentence: sourceSentences.tempF || ''
      });
    }

    // 8. Pulse rate: 30 - 220 bpm
    if (record.pulseRate != null && (record.pulseRate < 30 || record.pulseRate > 220)) {
      issues.push({
        fieldName: 'pulseRate',
        message: `Pulse rate ${record.pulseRate} bpm is out of valid range (30–220 bpm).`,
        isFatal: true,
        sourceSentence: sourceSentences.pulseRate || ''
      });
    } else if (record.pulseRate != null && (record.pulseRate < 50 || record.pulseRate > 100)) {
      issues.push({
        fieldName: 'pulseRate',
        message: `Abnormal pulse rate (${record.pulseRate} bpm) — verify reading.`,
        isFatal: false,
        sourceSentence: sourceSentences.pulseRate || ''
      });
    }

    // 9. SpO2: 50 - 100%
    if (record.spO2 != null && (record.spO2 < 50 || record.spO2 > 100)) {
      issues.push({
        fieldName: 'spO2',
        message: `SpO2 ${record.spO2}% is out of valid range (50–100%).`,
        isFatal: true,
        sourceSentence: sourceSentences.spO2 || ''
      });
    } else if (record.spO2 != null && record.spO2 < 94) {
      issues.push({
        fieldName: 'spO2',
        message: `Low oxygen saturation alert: SpO2 ${record.spO2}% (< 94%).`,
        isFatal: false,
        sourceSentence: sourceSentences.spO2 || ''
      });
    }

    // 10. Weight: 0.5 - 250 kg
    if (record.weightKg != null && (record.weightKg < 0.5 || record.weightKg > 250)) {
      issues.push({
        fieldName: 'weightKg',
        message: `Weight ${record.weightKg} kg is out of valid range (0.5–250 kg).`,
        isFatal: true,
        sourceSentence: sourceSentences.weightKg || ''
      });
    }

    // 11. Height: 30 - 250 cm
    if (record.heightCm != null && (record.heightCm < 30 || record.heightCm > 250)) {
      issues.push({
        fieldName: 'heightCm',
        message: `Height ${record.heightCm} cm is out of valid range (30–250 cm).`,
        isFatal: true,
        sourceSentence: sourceSentences.heightCm || ''
      });
    }

    // 12. Blood sugar: 20 - 600 mg/dL
    if (record.bloodSugarMgDl != null && (record.bloodSugarMgDl < 20 || record.bloodSugarMgDl > 600)) {
      issues.push({
        fieldName: 'bloodSugarMgDl',
        message: `Blood sugar ${record.bloodSugarMgDl} mg/dL is out of valid range (20–600 mg/dL).`,
        isFatal: true,
        sourceSentence: sourceSentences.bloodSugarMgDl || ''
      });
    } else if (record.bloodSugarMgDl != null && (record.bloodSugarMgDl < 70 || record.bloodSugarMgDl > 200)) {
      issues.push({
        fieldName: 'bloodSugarMgDl',
        message: `Abnormal blood sugar (${record.bloodSugarMgDl} mg/dL) — verify reading.`,
        isFatal: false,
        sourceSentence: sourceSentences.bloodSugarMgDl || ''
      });
    }

    // 13. Mobile number format
    if (record.mobileNumber != null && !/^[6-9]\d{9}$/.test(record.mobileNumber)) {
      issues.push({
        fieldName: 'mobileNumber',
        message: `Mobile number "${record.mobileNumber}" must be a valid 10-digit Indian number.`,
        isFatal: false,
        sourceSentence: sourceSentences.mobileNumber || ''
      });
    }

    // 14. Medicines ALWAYS require explicit confirmation (Threat T19)
    if (Array.isArray(record.medicines) && record.medicines.length > 0) {
      issues.push({
        fieldName: 'medicines',
        message: 'Explicit worker confirmation required for all extracted medicines.',
        isFatal: false,
        sourceSentence: sourceSentences.medicines || ''
      });
    }

    // 15. Future visit date warning (Threat T20)
    if (record.visitDate) {
      const todayIso = referenceDate.toISOString().slice(0, 10);
      if (record.visitDate > todayIso) {
        issues.push({
          fieldName: 'visitDate',
          message: `Visit date (${record.visitDate}) is in the future — please verify.`,
          isFatal: false,
          sourceSentence: sourceSentences.visitDate || ''
        });
      }
    }

    // 16. Surface ASK_BACK and CONFIRM slot statuses
    for (const [fieldName, slot] of Object.entries(slotStates || {})) {
      if (!slot) continue;
      if (slot.status === SLOT_STATUS.ASK_BACK) {
        issues.push({
          fieldName,
          message: `Field "${fieldName}" needs clarification / ask-back from patient.`,
          isFatal: false,
          sourceSentence: slot.sourceClause || ''
        });
      } else if (slot.status === SLOT_STATUS.CONFIRM && fieldName !== 'medicines') {
        issues.push({
          fieldName,
          message: `Field "${fieldName}" was corrected or approximated — please confirm.`,
          isFatal: false,
          sourceSentence: slot.sourceClause || ''
        });
      }
    }

    return createValidationResult(issues);
  }
}
