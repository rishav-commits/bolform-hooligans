import test from 'node:test';
import assert from 'node:assert/strict';

import { HinglishNormalizer } from '../public/app/core/hinglishNormalizer.js';
import { ClauseSplitter } from '../public/app/core/clauseSplitter.js';
import { SlotExtractor, isValidPersonName, jaroWinkler } from '../public/app/core/slotExtractor.js';
import { ExtractorPipeline } from '../public/app/core/extractorPipeline.js';
import { RecordValidator } from '../public/app/core/recordValidator.js';
import { CLAUSE_INTENT, SLOT_STATUS } from '../public/app/queue/models.js';

const pipeline = new ExtractorPipeline();
const refDate = new Date('2026-11-29T10:00:00Z');

test('1. Stream-of-consciousness without punctuation', () => {
  const res = pipeline.execute(
    'Sunita Devi umar 28 saal mahila BP 120/80 bukhar 101 F sar dard khasi paracetamol di',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Sunita Devi');
  assert.equal(r.ageYears, 28);
  assert.equal(r.gender, 'Female');
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 80);
  assert.equal(r.tempF, 101);
  assert.ok(r.symptoms.includes('Sar dard (Headache)'));
  assert.ok(r.symptoms.includes('Khasi (Cough)'));
  assert.ok(r.medicines.some((m) => /paracetamol/i.test(m)));
});

test('2. Random field order (vitals first, name in middle)', () => {
  const res = pipeline.execute('BP 130/85, bukhar 101 F, Sunita Devi, age 42', refDate);
  const r = res.canonicalRecord;
  assert.equal(r.bpSystolic, 130);
  assert.equal(r.bpDiastolic, 85);
  assert.equal(r.tempF, 101);
  assert.equal(r.patientName, 'Sunita Devi');
  assert.equal(r.ageYears, 42);
});

test('3. Colon / key-value speech never bleeds next label into name', () => {
  const res = pipeline.execute('name :David age: 17', refDate);
  assert.equal(res.canonicalRecord.patientName, 'David');
  assert.equal(res.canonicalRecord.ageYears, 17);
});

test('4. Conversational fillers & pronouns', () => {
  const res = pipeline.execute(
    'aaj maine Sunita Devi ko dekha, unki umar 25 saal hai, BP liya 120/80 aaya',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Sunita Devi');
  assert.equal(r.ageYears, 25);
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 80);
  assert.equal(r.visitDate, '2026-11-29');
});

test('5. Mixed scripts, Devanagari digits, Hindi/English number words, spoken decimals', () => {
  const norm = HinglishNormalizer.normalize(
    'नाम सुनीता देवी। उम्र २८ साल। वजन pachaas kilo। BP ek sau bees bata assi। bukhar 101 दशमलव 4 degree। sugar forty five'
  );
  assert.ok(norm.includes('28 years'));
  assert.ok(norm.includes('50 kg'));
  assert.ok(norm.includes('120/80'));
  assert.ok(norm.includes('101.4 °F'));
  assert.ok(norm.includes('45'));

  const res = pipeline.execute(
    'Marij Geeta Devi, umar २८ saal, BP ek sau bees bata assi, bukhar 101 point 4 F, weight forty five kg',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Geeta Devi');
  assert.equal(r.ageYears, 28);
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 80);
  assert.equal(r.tempF, 101.4);
  assert.equal(r.weightKg, 45);
});

test('6. ClauseSplitter preserves 101.4 decimal while splitting on period before text', () => {
  const norm = HinglishNormalizer.normalize('BP 130/80. बुखार 101.4 F');
  const clauses = ClauseSplitter.split(norm);
  assert.equal(clauses.length, 2);
  assert.ok(clauses[0].text.includes('130/80'));
  assert.ok(clauses[1].text.includes('101.4'));
});

test('7. Correction with replacement overwrites slot and marks CONFIRM', () => {
  const res = pipeline.execute('Marij Anita, BP 140/90 nahi actually 120/80, umar 40, galat bol diya 52 saal', refDate);
  const r = res.canonicalRecord;
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 80);
  assert.equal(r.ageYears, 52);
  assert.equal(res.slotStates.bpSystolic.status, SLOT_STATUS.CONFIRM);
  assert.equal(res.slotStates.ageYears.status, SLOT_STATUS.CONFIRM);
  assert.ok(res.confirmFields.includes('bpSystolic'));
  assert.ok(res.confirmFields.includes('ageYears'));
});

test('8. Retraction without replacement clears value and marks ASK_BACK', () => {
  const res = pipeline.execute('Marij Anita, BP 140/90, BP galat bol diya, naam nahi', refDate);
  const r = res.canonicalRecord;
  assert.equal(r.bpSystolic, null);
  assert.equal(r.bpDiastolic, null);
  assert.equal(r.patientName, null);
  assert.equal(res.slotStates.bpSystolic.status, SLOT_STATUS.ASK_BACK);
  assert.equal(res.slotStates.patientName.status, SLOT_STATUS.ASK_BACK);
  assert.ok(res.askBackFields.includes('bpSystolic'));
  assert.ok(res.askBackFields.includes('patientName'));
});

test('9. Uncertainty marks ASK_BACK', () => {
  const res = pipeline.execute('Marij Kavita, umar pata nahi, weight shayad 50 kg', refDate);
  assert.equal(res.slotStates.ageYears.status, SLOT_STATUS.ASK_BACK);
  assert.equal(res.slotStates.weightKg.status, SLOT_STATUS.ASK_BACK);
});

test('10. Approximation extracts value and marks CONFIRM', () => {
  const res = pipeline.execute('Marij Meera, umar lagbhag 45 saal, sugar around 100', refDate);
  assert.equal(res.canonicalRecord.ageYears, 45);
  assert.equal(res.canonicalRecord.bloodSugarMgDl, 100);
  assert.equal(res.slotStates.ageYears.status, SLOT_STATUS.CONFIRM);
  assert.equal(res.slotStates.bloodSugarMgDl.status, SLOT_STATUS.CONFIRM);
});

test('11. Explicit confirmation upgrades confidence to 1.0', () => {
  const res = pipeline.execute('Marij Rekha, BP 120/80, bilkul sahi hai, pakka', refDate);
  assert.equal(res.slotStates.bpSystolic.confidence, 1.0);
  assert.equal(res.slotStates.bpSystolic.status, SLOT_STATUS.CONFIRMED);
});

test('12. Clinical negation is treated as valid clinical negative, never field retraction', () => {
  const res = pipeline.execute(
    'Marij Sita Devi, BP 118/76, koi taklif nahi hai, bukhar nahi, pregnant nahi',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Sita Devi');
  assert.equal(r.bpSystolic, 118);
  assert.equal(r.bpDiastolic, 76);
  assert.equal(r.pregnancyStatus, 'Not Pregnant');
  assert.ok(r.negatedSymptoms.includes('Bukhar (Fever)'));
  assert.ok(r.negatedSymptoms.includes('No active complaints'));
  assert.equal(r.symptoms.length, 0);
  assert.equal(res.askBackFields.length, 0);
});

test('13. All extended clinical fields extract accurately', () => {
  const res = pipeline.execute(
    'bacha Aarav, 14 mahine, mobile 9876543210, pulse 88 bpm, spo2 97%, weight 10.5 kg, height 78 cm, sugar 95 mg/dl, allergy penicillin, immunization completed, refer to District Hospital, HH-102, address Rampur Ward 4, notes stable',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Aarav');
  assert.equal(r.childAgeMonths, 14);
  assert.equal(r.mobileNumber, '9876543210');
  assert.equal(r.pulseRate, 88);
  assert.equal(r.spO2, 97);
  assert.equal(r.weightKg, 10.5);
  assert.equal(r.heightCm, 78);
  assert.equal(r.bloodSugarMgDl, 95);
  assert.ok(r.allergies.some((a) => /penicillin/i.test(a)));
  assert.ok(/completed/i.test(r.immunizationStatus));
  assert.ok(/District Hospital/i.test(r.referralHospital));
  assert.equal(r.householdId, 'HH-102');
  assert.ok(/Rampur Ward 4/i.test(r.address));
  assert.ok(/stable/i.test(r.notes));
});

test('14. isValidPersonName and Jaro-Winkler reject medical/field typos and role prefixes', () => {
  assert.equal(isValidPersonName('Sunita Devi'), true);
  assert.equal(isValidPersonName('A'), false);
  assert.equal(isValidPersonName('Sunita 123'), false);
  assert.equal(isValidPersonName('One Two Three Four Five'), false);
  assert.equal(isValidPersonName('bukhaar'), false);
  assert.equal(isValidPersonName('paracetmol'), false);
  assert.ok(jaroWinkler('paracetmol', 'paracetamol') > 0.9);

  // Role exclusion on "<word> ka naam"
  const clauses = ClauseSplitter.split('doctor ka naam');
  const cands = SlotExtractor.extract(clauses);
  assert.equal(cands.find((c) => c.fieldName === 'patientName'), undefined);
});

test('15. RecordValidator checks ranges, cross-fields, and slot statuses', () => {
  const res = pipeline.execute(
    'Marij Priya, BP 90/100, spo2 89%, temp 102.5 F, paracetamol 500mg',
    refDate
  );
  const val = RecordValidator.validate(res.canonicalRecord, res.sourceSentences, refDate, res.slotStates);
  assert.equal(val.isValid, false); // systolic <= diastolic is fatal
  assert.ok(val.issues.some((i) => i.fieldName === 'bpSystolic' && i.isFatal));
  assert.ok(val.issues.some((i) => i.fieldName === 'spO2' && !i.isFatal));
  assert.ok(val.issues.some((i) => i.fieldName === 'tempF' && !i.isFatal));
  assert.ok(val.issues.some((i) => i.fieldName === 'medicines' && !i.isFatal));
});

test('16. Deep Hindi & Devanagari phrase extraction test', () => {
  const res = pipeline.execute(
    'रोगी विमला देवी, उम्र पैंतालीस साल, महिला, रक्तचाप 130 बटा 85, कमर दर्द और चक्कर आना, कैल्शियम गोली दिया',
    refDate
  );
  const r = res.canonicalRecord;
  assert.ok(/विमला\s*देवी|Vimala Devi/i.test(r.patientName));
  assert.equal(r.ageYears, 45);
  assert.equal(r.gender, 'Female');
  assert.equal(r.bpSystolic, 130);
  assert.equal(r.bpDiastolic, 85);
  assert.ok(r.symptoms.some((s) => /kamar dard|chakkar/i.test(s)));
  assert.ok(r.medicines.some((m) => /calcium/i.test(m)));
});

test('17. Complex STT noise, multi-clause conjunctions, and units', () => {
  const res = pipeline.execute(
    '[noise] marij Rajesh Kumar (inaudible) umra 34 varsh, BP 120 slash 80, pulse 72 bpm, oxygen 98 feesadi, koi dikkat nahi',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Rajesh Kumar');
  assert.equal(r.ageYears, 34);
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 80);
  assert.equal(r.pulseRate, 72);
  assert.equal(r.spO2, 98);
  assert.ok(r.negatedSymptoms.includes('No active complaints'));
});

test('18. English clinical speech with relative follow-up and household ID variations', () => {
  const res = pipeline.execute(
    'Patient Michael Thomas, age 56 years, male, household id HH-402, blood pressure 135/88, review after 2 weeks',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Michael Thomas');
  assert.equal(r.ageYears, 56);
  assert.equal(r.gender, 'Male');
  assert.equal(r.householdId, 'HH-402');
  assert.equal(r.bpSystolic, 135);
  assert.equal(r.bpDiastolic, 88);
  // Reference date: 2026-11-29. 14 days later = 2026-12-13
  assert.equal(r.followUpDate, '2026-12-13');
});

test('19. Complex English natural date & conversational noise filtering', () => {
  const res = pipeline.execute(
    'You know today I checked patient Sarah Jenkins, she told me house number 88, blood sugar level is 142 mg/dl, next visit on 15th December 2026',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Sarah Jenkins');
  assert.equal(r.bloodSugarMgDl, 142);
  assert.equal(r.householdId, '88');
  assert.equal(r.visitDate, '2026-11-29');
  assert.equal(r.followUpDate, '2026-12-15');
});

test('20. Redundant noise vs field vs actual data in mixed Hinglish', () => {
  // Verifying "family id", "next week", "finding", "advised" don't bleed into patientName
  const res = pipeline.execute(
    'so basically we recorded beneficiary Sunita Sharma, family id HH99, BP was 110/70, advised follow-up next week',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Sunita Sharma');
  assert.equal(r.householdId, 'HH99');
  assert.equal(r.bpSystolic, 110);
  assert.equal(r.bpDiastolic, 70);
  // 7 days later = 2026-12-06
  assert.equal(r.followUpDate, '2026-12-06');
});

test('21. Large vocabulary medicine extraction in English, Hinglish, and Hindi (Threat T19)', () => {
  const res = pipeline.execute(
    'patient Vikram Singh ko Pan D khali pet aur Becosules sham ko diya, sath me Ofloxacin 200 mg 1 tablet di',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Vikram Singh');
  assert.ok(r.medicines.some(m => /Pan D/i.test(m)));
  assert.ok(r.medicines.some(m => /Becosules/i.test(m)));
  assert.ok(r.medicines.some(m => /Ofloxacin/i.test(m)));
  assert.ok(res.confirmFields.includes('medicines'));
});

test('22. Clinical symptom & anatomical body part token differentiation', () => {
  // Ensure "aadhe sir ka dard" and "acute stomach pain" extract as symptoms while "reedh ki haddi" / "kanpati" do not bleed into name
  const res = pipeline.execute(
    'marij Mohan Lal umar 46 saal, aadhe sir ka dard aur acute stomach pain hai, reedh ki haddi me jalan hai',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Mohan Lal');
  assert.equal(r.ageYears, 46);
  assert.ok(r.symptoms.some(s => /sir.*dard|headache|migraine/i.test(s)));
  assert.ok(r.symptoms.some(s => /stomach\s*pain|pet\s*dard/i.test(s)));
});

test('23. Devanagari Hindi clinical vocabulary extraction and confirmation', () => {
  const res = pipeline.execute(
    'मरीज रेखा देवी उम्र ३५ वर्ष, तेज बुखार और सिरदर्द है, पैरासिटामोल ५०० एमजी गोली दी',
    refDate
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'रेखा देवी');
  assert.equal(r.ageYears, 35);
  assert.ok(r.symptoms.some(s => /bukhar|fever|sar.*dard|headache/i.test(s)));
  assert.ok(r.medicines.some(m => /पैरासिटामोल/i.test(m)));
  assert.ok(res.confirmFields.includes('medicines'));
});


test('24. Screenshot-exact multi-line transcript: no name-field bleed, all fields extract', () => {
  const res = pipeline.execute(
    'mareez Rohit Sharma Gender Male umar 40 saal bp 130/90 temperature hai 98.7f\n' +
    'pait dard aur sir dard hai\n' +
    'aspirin di hai 650mg\n' +
    'address rohini sector 9\n' +
    'visit date 11 September 2026\n' +
    'follow up date 13 December 2026\n' +
    'household id 69420 liver ki bimari hai',
    '2026-11-30'
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'Rohit Sharma', 'name must NOT include Gender/Male');
  assert.equal(r.gender, 'Male');
  assert.equal(r.ageYears, 40);
  assert.equal(r.bpSystolic, 130);
  assert.equal(r.bpDiastolic, 90);
  assert.equal(r.tempF, 98.7);
  assert.ok(r.symptoms.length >= 1, 'should extract at least 1 symptom');
  assert.ok(r.medicines.some(m => /aspirin/i.test(m)));
  assert.equal(r.address, 'rohini sector 9');
  assert.equal(r.householdId, '69420');
  assert.equal(r.visitDate, '2026-09-11');
  assert.equal(r.followUpDate, '2026-12-13');
});

test('25. naam hai X gender hai Y - boundary word never bleeds into name', () => {
  const res = pipeline.execute('naam hai rohit sharma gender hai male umar hai 30 saal', '2026-11-30');
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'rohit sharma', 'name must NOT include gender');
  assert.equal(r.gender, 'Male');
  assert.equal(r.ageYears, 30);
});

test('26. Hinglish "hai" separator across all fields (household id hai, visit date hai, temp 37C, bhukhaar)', () => {
  const res = pipeline.execute(
    'rogi ka naam aman Choudhary\n' +
    'ling hai purush\n' +
    'umar hai 28 saal\n' +
    'bp 120/75\n' +
    'temperature hai 37\n' +
    'bhukhaar khaasi aur ulti hai dil ka patient hai\n' +
    'dolo 500mg aur ors ka packet diya hai\n' +
    'pata hai Pitampura sector 6\n' +
    'visit date hai 13 November\n' +
    'follow up date hai 30 November\n' +
    'household id hai 33467',
    '2026-11-30'
  );
  const r = res.canonicalRecord;
  assert.equal(r.patientName, 'aman Choudhary');
  assert.equal(r.gender, 'Male');
  assert.equal(r.ageYears, 28);
  assert.equal(r.bpSystolic, 120);
  assert.equal(r.bpDiastolic, 75);
  assert.equal(r.tempF, 98.6);
  assert.ok(r.symptoms.some(s => /Bukhar/i.test(s)));
  assert.ok(r.symptoms.some(s => /Khasi/i.test(s)));
  assert.ok(r.symptoms.some(s => /Ulti/i.test(s)));
  assert.ok(r.medicines.some(m => /dolo 500mg/i.test(m)));
  assert.ok(r.medicines.some(m => /ors/i.test(m)));
  assert.equal(r.address, 'Pitampura sector 6');
  assert.equal(r.visitDate, '2026-11-13');
  assert.equal(r.followUpDate, '2026-11-30');
  assert.equal(r.householdId, '33467');
});
