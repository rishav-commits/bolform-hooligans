import { createSlotCandidate } from '../queue/models.js';

function toIsoDate(date) {
  if (!date) return null;
  const dObj = typeof date === 'string' ? new Date(date) : date;
  if (isNaN(dObj.getTime())) return null;
  const y = dObj.getFullYear();
  const m = String(dObj.getMonth() + 1).padStart(2, '0');
  const d = String(dObj.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function addDays(baseDate, days) {
  const b = typeof baseDate === 'string' ? new Date(baseDate) : baseDate;
  const d = new Date(b.getTime());
  d.setDate(d.getDate() + days);
  return d;
}

const MONTH_NAMES = new Map([
  ['jan', 1], ['january', 1], ['januari', 1],
  ['feb', 2], ['february', 2], ['februari', 2],
  ['mar', 3], ['march', 3],
  ['apr', 4], ['april', 4],
  ['may', 5], ['mai', 5],
  ['jun', 6], ['june', 6],
  ['jul', 7], ['july', 7],
  ['aug', 8], ['august', 8], ['agast', 8],
  ['sep', 9], ['sept', 9], ['september', 9], ['sitambar', 9],
  ['oct', 10], ['october', 10], ['aktubar', 10],
  ['nov', 11], ['november', 11], ['navambar', 11],
  ['dec', 12], ['december', 12], ['disambar', 12]
]);

export class DateResolver {
  static resolve(clauses, referenceDate = new Date()) {
    const ref = (typeof referenceDate === 'string' ? new Date(referenceDate) : referenceDate) || new Date();
    const candidates = [];
    const todayIso = toIsoDate(ref);
    let foundVisitDate = false;

    for (const clause of clauses) {
      if (clause.isInvalidated) continue;
      const text = clause.text;

      // Follow-up context markers across English, Hinglish, Hindi:
      // "follow up", "follow-up", "next visit", "see again", "review after",
      // "agli baar", "dobara", "agle hafte", "next week", "dubara aana", "bulaya", "dikhana"
      const isFollowUp = /\b(?:follow\s*-?\s*up|next\s+visit|see\s+again|review(?:\s+after|\s+on)?|come\s+back|next\s+checkup|dobara|agli\s*(?:baar|visit|tareekh|tarikh|date)|agle\s*(?:hafte|mahine)|wapas|punah|dikhana|bulaya)\b/i.test(text);

      // 1. Explicit ISO date: YYYY-MM-DD
      const isoMatch = text.match(/\b(20\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])\b/);
      if (isoMatch) {
        const dateStr = isoMatch[0];
        const fieldName = isFollowUp ? 'followUpDate' : 'visitDate';
        if (fieldName === 'visitDate') foundVisitDate = true;
        const isFuture = dateStr > todayIso;
        candidates.push(createSlotCandidate({
          fieldName,
          rawValue: isoMatch[0],
          normalizedValue: dateStr,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.98,
          needsUserConfirmation: fieldName === 'visitDate' && isFuture,
          reasonForConfirmation: fieldName === 'visitDate' && isFuture ? 'Future visit date detected' : null
        }));
        continue;
      }

      // 2. Explicit numeric date: DD/MM/YYYY or DD-MM-YYYY
      const dmyMatch = text.match(/\b(0?[1-9]|[12]\d|3[01])[\/\-](0?[1-9]|1[0-2])[\/\-](20\d{2})\b/);
      if (dmyMatch) {
        const d = String(dmyMatch[1]).padStart(2, '0');
        const m = String(dmyMatch[2]).padStart(2, '0');
        const y = dmyMatch[3];
        const dateStr = `${y}-${m}-${d}`;
        const fieldName = isFollowUp ? 'followUpDate' : 'visitDate';
        if (fieldName === 'visitDate') foundVisitDate = true;
        const isFuture = dateStr > todayIso;
        candidates.push(createSlotCandidate({
          fieldName,
          rawValue: dmyMatch[0],
          normalizedValue: dateStr,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.95,
          needsUserConfirmation: fieldName === 'visitDate' && isFuture,
          reasonForConfirmation: fieldName === 'visitDate' && isFuture ? 'Future visit date detected' : null
        }));
        continue;
      }

      // 3. Natural English Month Dates: e.g. "15th August 2026", "Visit date: 11 September", "Follow-up date: 13 September"
      const monthPattern = '(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?|sitambar|disambar|navambar|aktubar|agast)';
      const naturalMonthRe = new RegExp(
        '(?:\\b(visit\\s*(?:date)?|follow\\s*-?\\s*up\\s*(?:date)?|tareekh|tarikh|date)(?:\\s+(?:hai|is|he|ko))?\\s*[:\\-]?\\s*)?' +
        '(\\b(0?[1-9]|[12]\\d|3[01])(?:st|nd|rd|th)?\\s+(' + monthPattern + ')(?:\\s+(20\\d{2}))?\\b)',
        'gi'
      );

      let nm;
      let matchedAnyNaturalMonth = false;
      while ((nm = naturalMonthRe.exec(text)) !== null) {
        const prefixContext = (nm[1] || '').toLowerCase();
        const day = Number.parseInt(nm[3], 10);
        const monthStr = nm[4].toLowerCase();
        const year = nm[5] ? Number.parseInt(nm[5], 10) : ref.getFullYear();

        if (MONTH_NAMES.has(monthStr)) {
          matchedAnyNaturalMonth = true;
          const m = String(MONTH_NAMES.get(monthStr)).padStart(2, '0');
          const d = String(day).padStart(2, '0');
          const dateStr = `${year}-${m}-${d}`;
          const isExplicitVisit = /visit/i.test(prefixContext);
          const isExplicitFollowUp = /follow/i.test(prefixContext);
          const isFollowUpDate = isExplicitFollowUp || (!isExplicitVisit && isFollowUp);
          const fieldName = isFollowUpDate ? 'followUpDate' : 'visitDate';
          if (fieldName === 'visitDate') foundVisitDate = true;
          const isFuture = dateStr > todayIso;
          candidates.push(createSlotCandidate({
            fieldName,
            rawValue: nm[0],
            normalizedValue: dateStr,
            sourceClause: text,
            startIndex: clause.startIndex,
            endIndex: clause.endIndex,
            confidence: 0.95,
            needsUserConfirmation: fieldName === 'visitDate' && isFuture,
            reasonForConfirmation: fieldName === 'visitDate' && isFuture ? 'Future visit date detected' : null
          }));
        }
      }
      if (matchedAnyNaturalMonth) continue;

      // 4. Relative time in English:
      // "after 3 days", "in 5 days", "3 days later", "2 weeks later", "after 1 week", "next week", "next month"
      const relEnglishMatch = text.match(/\b(?:after|in)\s+(\d{1,2})\s*(days?|weeks?|months?)\b/i)
        || text.match(/\b(\d{1,2})\s*(days?|weeks?|months?)\s*(?:later|afterwards)\b/i);
      if (relEnglishMatch) {
        const count = Number.parseInt(relEnglishMatch[1], 10);
        const unit = relEnglishMatch[2].toLowerCase();
        let daysToAdd = count;
        if (unit.startsWith('week')) daysToAdd = count * 7;
        else if (unit.startsWith('month')) daysToAdd = count * 30;

        const resolved = toIsoDate(addDays(ref, daysToAdd));
        candidates.push(createSlotCandidate({
          fieldName: 'followUpDate',
          rawValue: relEnglishMatch[0],
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.9
        }));
        continue;
      }

      if (/\bnext\s+week\b|\bagle\s+hafte\b/i.test(text)) {
        const resolved = toIsoDate(addDays(ref, 7));
        candidates.push(createSlotCandidate({
          fieldName: 'followUpDate',
          rawValue: text.match(/\bnext\s+week\b|\bagle\s+hafte\b/i)[0],
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.9
        }));
        continue;
      }

      if (/\bnext\s+month\b|\bagle\s+mahine\b/i.test(text)) {
        const resolved = toIsoDate(addDays(ref, 30));
        candidates.push(createSlotCandidate({
          fieldName: 'followUpDate',
          rawValue: text.match(/\bnext\s+month\b|\bagle\s+mahine\b/i)[0],
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.88
        }));
        continue;
      }

      // 5. Relative days in Hindi/Hinglish:
      // "N din baad", "N din pehle", "N hafte baad"
      const relDaysMatch = text.match(/\b(\d{1,2})\s*(?:din|hafte|mahine)\s*(pehle|baad)\b/i);
      if (relDaysMatch) {
        const n = Number.parseInt(relDaysMatch[1], 10);
        const isWeeks = /\bhafte\b/i.test(relDaysMatch[0]);
        const isMonths = /\bmahine\b/i.test(relDaysMatch[0]);
        const mult = isWeeks ? 7 : isMonths ? 30 : 1;
        const dir = (relDaysMatch[2] && relDaysMatch[2].toLowerCase() === 'pehle') ? -(n * mult) : (n * mult);
        const resolved = toIsoDate(addDays(ref, dir));
        const fieldName = dir > 0 || isFollowUp ? 'followUpDate' : 'visitDate';
        if (fieldName === 'visitDate') foundVisitDate = true;
        candidates.push(createSlotCandidate({
          fieldName,
          rawValue: relDaysMatch[0],
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.88,
          needsUserConfirmation: fieldName === 'visitDate' && resolved > todayIso,
          reasonForConfirmation: fieldName === 'visitDate' && resolved > todayIso ? 'Future visit date detected' : null
        }));
        continue;
      }

      // 6. Named day words: today, yesterday, tomorrow, aaj, kal, parso
      if (/\b(?:aaj(?:\s+ki\s+(?:date|tareekh|tarikh))?|today|visit\s+date\s+today|aaj\s+visit\s+kiya)\b/i.test(text) && !isFollowUp) {
        foundVisitDate = true;
        candidates.push(createSlotCandidate({
          fieldName: 'visitDate',
          rawValue: text.match(/\b(?:aaj(?:\s+ki\s+(?:date|tareekh|tarikh))?|today|visit\s+date\s+today|aaj\s+visit\s+kiya)\b/i)[0],
          normalizedValue: todayIso,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.95
        }));
      } else if (/\b(kal|yesterday|tomorrow)\b/i.test(text)) {
        const word = text.match(/\b(kal|yesterday|tomorrow)\b/i)[0].toLowerCase();
        const delta = word === 'tomorrow' || isFollowUp ? 1 : -1;
        const resolved = toIsoDate(addDays(ref, delta));
        const fieldName = isFollowUp || word === 'tomorrow' ? 'followUpDate' : 'visitDate';
        if (fieldName === 'visitDate') foundVisitDate = true;
        candidates.push(createSlotCandidate({
          fieldName,
          rawValue: word,
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.88
        }));
      } else if (/\bparso\b/i.test(text)) {
        const delta = isFollowUp ? 2 : -2;
        const resolved = toIsoDate(addDays(ref, delta));
        const fieldName = isFollowUp ? 'followUpDate' : 'visitDate';
        if (fieldName === 'visitDate') foundVisitDate = true;
        candidates.push(createSlotCandidate({
          fieldName,
          rawValue: 'parso',
          normalizedValue: resolved,
          sourceClause: text,
          startIndex: clause.startIndex,
          endIndex: clause.endIndex,
          confidence: 0.85
        }));
      }
    }

    if (!foundVisitDate) {
      candidates.push(createSlotCandidate({
        fieldName: 'visitDate',
        rawValue: todayIso,
        normalizedValue: todayIso,
        sourceClause: 'Default (today)',
        startIndex: 0,
        endIndex: 0,
        confidence: 0.75
      }));
    }

    return candidates;
  }
}
