import test from 'node:test';
import assert from 'node:assert/strict';
import { ExtractorPipeline } from '../public/app/core/extractorPipeline.js';

const pipeline = new ExtractorPipeline();
const refDate = '2026-11-29';

test('Audit all patientName phrasing patterns', () => {
  const patterns = [
    'patient Rajesh Kumar',
    'patient ka naam Rajesh Kumar hai',
    'rogi ka naam Rajesh Kumar',
    'naam hai Rajesh Kumar',
    'patient name is Rajesh Kumar',
    'mareez ka naam Rajesh Kumar hai',
    'naam likho Rajesh Kumar',
    'ye case Rajesh Kumar ka hai',
    "patient's name is Rajesh Kumar",
    'naam Rajesh Kumar hai',
    'entry karni hai Rajesh Kumar ki',
    'patient Rajesh Kumar ki entry hai'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.equal(res.canonicalRecord.patientName, 'Rajesh Kumar', `Failed pattern: ${p}`);
  }
});

test('Audit all age phrasing patterns', () => {
  const patterns = [
    { text: 'age hai 28', exp: 28 },
    { text: 'age 28 years', exp: 28 },
    { text: 'umar 28 saal hai', exp: 28 },
    { text: 'umra hai 28', exp: 28 },
    { text: 'age is 28', exp: 28 },
    { text: '28 saal ki umar hai', exp: 28 },
    { text: '28 years old', exp: 28 },
    { text: 'umar likho 28', exp: 28 },
    { text: 'bachche ki umar 5 saal hai', exp: 5 },
    { text: 'age 28', exp: 28 },
    { text: 'in ki age 28 hai', exp: 28 }
  ];

  for (const { text, exp } of patterns) {
    const res = pipeline.execute(text, refDate);
    assert.equal(res.canonicalRecord.ageYears, exp, `Failed pattern: ${text}`);
  }
});

test('Audit all gender phrasing patterns', () => {
  const patterns = [
    { text: 'gender Female hai', exp: 'Female' },
    { text: 'gender is Male', exp: 'Male' },
    { text: 'ling mahila', exp: 'Female' },
    { text: 'ling purush hai', exp: 'Male' },
    { text: 'gender likho Female', exp: 'Female' }
  ];

  for (const { text, exp } of patterns) {
    const res = pipeline.execute(text, refDate);
    assert.equal(res.canonicalRecord.gender, exp, `Failed pattern: ${text}`);
  }
});

test('Audit all BP systolic & diastolic phrasing patterns', () => {
  const patterns = [
    { text: 'BP 130/85', sys: 130, dia: 85 },
    { text: 'BP 130 by 85', sys: 130, dia: 85 },
    { text: 'blood pressure 130/85 hai', sys: 130, dia: 85 },
    { text: 'high BP hai 130 by 85', sys: 130, dia: 85 },
    { text: 'BP check kiya 130/85 aaya', sys: 130, dia: 85 },
    { text: 'blood pressure 130 upon 85', sys: 130, dia: 85 },
    { text: 'BP systolic 130', sys: 130 },
    { text: 'upar wala BP 130 hai', sys: 130 },
    { text: 'systolic BP 130', sys: 130 },
    { text: 'BP upar ka 130 hai', sys: 130 },
    { text: 'systolic reading 130', sys: 130 },
    { text: 'BP diastolic 85', dia: 85 },
    { text: 'neeche wala BP 85 hai', dia: 85 },
    { text: 'diastolic BP 85', dia: 85 },
    { text: 'BP neeche ka 85 hai', dia: 85 },
    { text: 'diastolic reading 85', dia: 85 }
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p.text, refDate);
    if (p.sys !== undefined) {
      assert.equal(res.canonicalRecord.bpSystolic, p.sys, `Failed sys on: ${p.text}`);
    }
    if (p.dia !== undefined) {
      assert.equal(res.canonicalRecord.bpDiastolic, p.dia, `Failed dia on: ${p.text}`);
    }
  }
});

test('Audit all temperature phrasing patterns', () => {
  const patterns = [
    'temperature 101',
    'temp 101',
    'bukhar 101 degree hai',
    'taapmaan 101 fahrenheit',
    'temperature hai 101',
    'body temperature 101',
    'temp 101 degree hai',
    'bukhar check kiya 101 aaya',
    'fever 101'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.equal(res.canonicalRecord.tempF, 101, `Failed temp pattern: ${p}`);
  }
});

test('Audit all visitDate phrasing patterns', () => {
  const patterns = [
    { text: 'aaj ki date', exp: '2026-11-29' },
    { text: 'visit date today', exp: '2026-11-29' },
    { text: 'aaj visit kiya', exp: '2026-11-29' },
    { text: 'kal visit kiya tha', exp: '2026-11-28' },
    { text: 'parso gaye the visit pe', exp: '2026-11-27' },
    { text: 'visit date 2026-11-29', exp: '2026-11-29' },
    { text: 'aaj ki tareekh daal do', exp: '2026-11-29' }
  ];

  for (const { text, exp } of patterns) {
    const res = pipeline.execute(text, refDate);
    assert.equal(res.canonicalRecord.visitDate, exp, `Failed visitDate: ${text}`);
  }
});

test('Audit all householdId phrasing patterns', () => {
  const patterns = [
    'household ID HH-402',
    'ghar ka ID HH-402 hai',
    'household number HH-402',
    'parivar ID HH-402',
    'family ID HH-402',
    'household ID hai HH-402',
    'ghar number ka ID HH-402',
    'parivar sankhya HH-402',
    'HH ID HH-402'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.equal(res.canonicalRecord.householdId, 'HH-402', `Failed householdId: ${p}`);
  }
});

test('Audit all address phrasing patterns', () => {
  const patterns = [
    'ghar ka pata hai Rampur',
    'address Rampur',
    'pata hai Rampur',
    'ghar ka address Rampur',
    'rehte hain Rampur mein',
    'address is Rampur',
    'pata likho Rampur',
    'Rampur ke rehne wale hain',
    'house address Rampur'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.ok(
      res.canonicalRecord.address && res.canonicalRecord.address.includes('Rampur'),
      `Failed address: ${p} (got ${res.canonicalRecord.address})`
    );
  }
});

test('Audit all followUpDate phrasing patterns', () => {
  const patterns = [
    { text: 'follow up date 2026-12-10', exp: '2026-12-10' },
    { text: 'agli visit 2026-12-10 ko hai', exp: '2026-12-10' },
    { text: 'agle hafte bulaya hai', exp: '2026-12-06' },
    { text: '5 din baad phir dikhana hai', exp: '2026-12-04' },
    { text: 'next visit date is 2026-12-10', exp: '2026-12-10' },
    { text: 'dobara jaanch ke liye 2026-12-10 ko aana hai', exp: '2026-12-10' },
    { text: 'follow up after 5 days', exp: '2026-12-04' },
    { text: 'agli tareekh 2026-12-10 daal do', exp: '2026-12-10' },
    { text: '5 din baad follow up karna hai', exp: '2026-12-04' }
  ];

  for (const { text, exp } of patterns) {
    const res = pipeline.execute(text, refDate);
    assert.equal(res.canonicalRecord.followUpDate, exp, `Failed followUpDate: ${text}`);
  }
});

test('Audit all symptoms phrasing patterns', () => {
  const patterns = [
    'khasi; bukhar hai',
    'symptoms khasi aur bukhar',
    'lakshan hain khasi, bukhar',
    'chakkar aa rahe hain aur kamzori lag rahi hai',
    'patient ko khasi, bukhar hai',
    'symptoms are cough, fever',
    'khasi aur bukhar ki shikayat hai',
    'lakshan likho: khasi, bukhar',
    'complaining of cough and fever'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.ok(res.canonicalRecord.symptoms.length >= 1, `Failed symptoms on: ${p}`);
  }
});

test('Audit all medicines phrasing patterns', () => {
  const patterns = [
    'Paracetamol diya',
    'dawai di hai Paracetamol',
    'medicines: Paracetamol, Ibuprofen',
    'dawa likho Paracetamol',
    'Paracetamol aur Ibuprofen di hai',
    'goli di hai Paracetamol aur Ibuprofen',
    'prescribed Paracetamol',
    'dawai mein Paracetamol aur Ibuprofen diya',
    'Paracetamol ki goli di hai',
    'medicines given: Paracetamol'
  ];

  for (const p of patterns) {
    const res = pipeline.execute(p, refDate);
    assert.ok(res.canonicalRecord.medicines.length >= 1, `Failed medicines on: ${p}`);
  }
});

test('Prevent greedy extraction bleed across adjacent fields (noise/boundary rules)', () => {
  // Test 1: 'Rohit Sharma Gender' bleed prevention
  const res1 = pipeline.execute('patient Rohit Sharma Gender Male', refDate);
  assert.equal(res1.canonicalRecord.patientName, 'Rohit Sharma');
  assert.equal(res1.canonicalRecord.gender, 'Male');

  // Test 2: 'hai' / 'umar' bleed prevention
  const res2 = pipeline.execute('naam Rohit Sharma hai umar 32 saal', refDate);
  assert.equal(res2.canonicalRecord.patientName, 'Rohit Sharma');
  assert.equal(res2.canonicalRecord.ageYears, 32);

  // Test 3: 'ID' bleed prevention in householdId
  const res3 = pipeline.execute('household ID HH-502 hai', refDate);
  assert.equal(res3.canonicalRecord.householdId, 'HH-502');
  assert.notEqual(res3.canonicalRecord.householdId, 'ID');

  // Test 4: 'mein' / 'hai' filler stripping in address
  const res4 = pipeline.execute('ghar ka pata Rampur mein hai', refDate);
  assert.equal(res4.canonicalRecord.address, 'Rampur');

  // Test 5: Key-value label bleed
  const res5 = pipeline.execute('patient: David age: 24 BP: 120/80', refDate);
  assert.equal(res5.canonicalRecord.patientName, 'David');
  assert.equal(res5.canonicalRecord.ageYears, 24);
  assert.equal(res5.canonicalRecord.bpSystolic, 120);
  assert.equal(res5.canonicalRecord.bpDiastolic, 80);

  // Test 6: Exact transcript from user UI screenshot
  const screenshotText = 'Patient: Rohit Sharma Gender: male Umar hai: 40 saal BP: 130/30 Temperature hai: 97 Pet dard. 50 mg Address hai: Rohini Sector 9 Visit date: 11 September Follow-up date: 13 September Household ID: 6412 Liver ki bimari';
  const res6 = pipeline.execute(screenshotText, new Date('2026-11-29'));
  const r6 = res6.canonicalRecord;
  assert.equal(r6.patientName, 'Rohit Sharma');
  assert.notEqual(r6.patientName, 'Rohit Sharma Gender');
  assert.equal(r6.gender, 'Male');
  assert.equal(r6.ageYears, 40);
  assert.equal(r6.bpSystolic, 130);
  assert.equal(r6.bpDiastolic, 30);
  assert.equal(r6.tempF, 97);
  assert.equal(r6.householdId, '6412');
  assert.notEqual(r6.householdId, 'ID');
  assert.equal(r6.address, 'Rohini Sector 9');
  assert.notEqual(r6.address, 'hai');
  assert.equal(r6.visitDate, '2026-09-11');
  assert.equal(r6.followUpDate, '2026-09-13');
});
