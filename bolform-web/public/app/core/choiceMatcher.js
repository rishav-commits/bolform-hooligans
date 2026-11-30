// Levenshtein + Jaro-Winkler + Hindi phonetic similarity matcher

function phoneticNormalize(str) {
  return String(str || '')
    .toLowerCase()
    .trim()
    .replace(/ph/g, 'f')
    .replace(/bh/g, 'b')
    .replace(/kh/g, 'k')
    .replace(/gh/g, 'g')
    .replace(/dh/g, 'd')
    .replace(/th/g, 't')
    .replace(/aa/g, 'a')
    .replace(/ee/g, 'i')
    .replace(/oo/g, 'u')
    .replace(/[^a-z0-9\s]/g, '');
}

export function levenshteinSimilarity(a, b) {
  const s1 = phoneticNormalize(a);
  const s2 = phoneticNormalize(b);
  if (s1 === s2) return 1;
  if (!s1.length || !s2.length) return 0;

  const dp = Array.from({ length: s1.length + 1 }, () => new Array(s2.length + 1).fill(0));
  for (let i = 0; i <= s1.length; i++) dp[i][0] = i;
  for (let j = 0; j <= s2.length; j++) dp[0][j] = j;

  for (let i = 1; i <= s1.length; i++) {
    for (let j = 1; j <= s2.length; j++) {
      const cost = s1[i - 1] === s2[j - 1] ? 0 : 1;
      dp[i][j] = Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost);
    }
  }
  return 1 - dp[s1.length][s2.length] / Math.max(s1.length, s2.length);
}

export function jaroWinkler(a, b) {
  const s1 = String(a || '').toLowerCase().trim();
  const s2 = String(b || '').toLowerCase().trim();
  if (s1 === s2) return 1;
  if (!s1.length || !s2.length) return 0;

  const matchDist = Math.floor(Math.max(s1.length, s2.length) / 2) - 1;
  const s1Matches = new Array(s1.length).fill(false);
  const s2Matches = new Array(s2.length).fill(false);

  let matches = 0;
  for (let i = 0; i < s1.length; i++) {
    const start = Math.max(0, i - matchDist);
    const end = Math.min(i + matchDist + 1, s2.length);
    for (let j = start; j < end; j++) {
      if (s2Matches[j] || s1[i] !== s2[j]) continue;
      s1Matches[i] = true;
      s2Matches[j] = true;
      matches++;
      break;
    }
  }
  if (matches === 0) return 0;

  let t = 0;
  let k = 0;
  for (let i = 0; i < s1.length; i++) {
    if (!s1Matches[i]) continue;
    while (!s2Matches[k]) k++;
    if (s1[i] !== s2[k]) t++;
    k++;
  }

  const jaro = (matches / s1.length + matches / s2.length + (matches - t / 2) / matches) / 3;
  let prefix = 0;
  for (let i = 0; i < Math.min(4, s1.length, s2.length); i++) {
    if (s1[i] === s2[i]) prefix++;
    else break;
  }
  return jaro + prefix * 0.1 * (1 - jaro);
}

export class ChoiceMatcher {
  static match(input, options) {
    // SECURITY: Freeze options list from FormProfile
    const frozenOptions = Object.freeze([...(options || [])]);
    let bestOption = null;
    let bestScore = 0;

    for (const opt of frozenOptions) {
      const optStr = typeof opt === 'string' ? opt : (opt.label || opt.value || '');
      const jw = jaroWinkler(input, optStr);
      const lev = levenshteinSimilarity(input, optStr);
      const score = Math.max(jw, lev);
      if (score > bestScore) {
        bestScore = score;
        bestOption = opt;
      }
    }

    if (bestScore >= 0.85) {
      return { matched: bestOption, score: bestScore, status: 'AUTO_ACCEPT' };
    }
    if (bestScore >= 0.65) {
      return { matched: bestOption, score: bestScore, status: 'NEEDS_CONFIRMATION' };
    }
    return { matched: null, score: bestScore, status: 'REJECTED' };
  }
}
