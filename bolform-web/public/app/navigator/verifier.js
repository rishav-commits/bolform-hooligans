import { FieldHandler } from './fieldHandler.js';
import { getCanonicalField } from '../queue/models.js';

export class Verifier {
  static verifyPage(doc, pageDef, canonicalRecord) {
    const mismatches = [];
    let verifiedCount = 0;
    let totalChecked = 0;

    for (const field of pageDef.fields) {
      let expected = getCanonicalField(canonicalRecord, field.canonicalKey);
      if (expected == null) continue;
      if (field.transform === 'joinComma' && Array.isArray(expected)) {
        expected = expected.join(', ');
      } else if (Array.isArray(expected)) {
        expected = expected.join(', ');
      }
      if (String(expected).trim() === '') continue;

      totalChecked++;
      const element = doc.querySelector(field.selector);
      if (!element) {
        mismatches.push({
          fieldId: field.fieldId,
          selector: field.selector,
          expected: String(expected),
          actual: null,
          reason: 'not_found'
        });
        continue;
      }

      const actual = FieldHandler.readFieldValue(element, field.widgetType);
      const expectedStr = String(expected).trim();
      const actualStr = String(actual ?? '').trim();

      if (actualStr.toLowerCase() !== expectedStr.toLowerCase()) {
        mismatches.push({
          fieldId: field.fieldId,
          selector: field.selector,
          expected: expectedStr,
          actual: actualStr,
          reason: 'value_mismatch'
        });
      } else {
        verifiedCount++;
      }
    }

    return {
      allMatch: mismatches.length === 0,
      mismatches,
      verifiedCount,
      totalChecked
    };
  }
}
