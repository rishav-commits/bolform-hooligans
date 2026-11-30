import { sanitizeText, validateTranscriptLength } from '../security/sanitizer.js';

// ═══════════════════════════════════════════════════════════════════════════════
// STAGE 1: HinglishNormalizer — Massively Expanded for Real-World ASHA Speech
// Handles: Devanagari, Hindi, Hinglish, English, STT-misheard variants,
//          number words (0-999+), compound hundreds, spoken decimals,
//          BP separators, unit normalization, and noisy transcription patterns.
// ═══════════════════════════════════════════════════════════════════════════════

const DEVANAGARI_DIGITS = {
  '०': '0', '१': '1', '२': '2', '३': '3', '४': '4',
  '५': '5', '६': '6', '७': '7', '८': '8', '९': '9'
};

// Complete Hindi number words 0–100, plus common STT-misheard variants
const HINDI_NUMBERS = new Map([
  // 0
  ['shunya', 0], ['sifar', 0], ['sifr', 0],
  // 1-9 (with STT variants)
  ['ek', 1], ['ik', 1],
  ['do', 2], ['doh', 2],
  ['teen', 3], ['tin', 3],
  ['char', 4], ['chaar', 4],
  ['panch', 5], ['paanch', 5], ['paach', 5],
  ['chhah', 6], ['chhe', 6], ['cheh', 6], ['che', 6], ['chheh', 6],
  ['saat', 7], ['sat', 7], ['saath_num', 7],
  ['aath', 8], ['ath', 8], ['aatt', 8],
  ['nau', 9], ['nou', 9],
  // 10-19
  ['das', 10], ['duss', 10],
  ['gyarah', 11], ['gyara', 11], ['gyaarah', 11],
  ['barah', 12], ['baara', 12], ['baarah', 12],
  ['terah', 13], ['tera', 13], ['teyrah', 13],
  ['chaudah', 14], ['chauda', 14], ['choudah', 14],
  ['pandrah', 15], ['pandra', 15], ['pandara', 15],
  ['solah', 16], ['sola', 16], ['solha', 16],
  ['satrah', 17], ['satra', 17], ['satrha', 17],
  ['atharah', 18], ['athara', 18], ['atthara', 18],
  ['unnis', 19], ['unnees', 19], ['unis', 19],
  // 20-29
  ['bees', 20], ['bis', 20], ['beees', 20],
  ['ikkees', 21], ['ikkis', 21], ['ikees', 21], ['ekees', 21],
  ['baais', 22], ['baaees', 22], ['bais', 22], ['baees', 22],
  ['teis', 23], ['teyis', 23], ['teis', 23],
  ['chaubis', 24], ['chaubees', 24], ['choubis', 24],
  ['pachis', 25], ['pachchees', 25], ['pachees', 25], ['pachchis', 25],
  ['chhabbis', 26], ['chabbis', 26], ['chhabbees', 26],
  ['sattais', 27], ['sattaees', 27], ['satais', 27],
  ['atthais', 28], ['atthaees', 28], ['athais', 28],
  ['untees', 29], ['untis', 29], ['untiis', 29],
  // 30-39
  ['tees', 30], ['tis', 30], ['tiis', 30],
  ['ikattees', 31], ['ikattis', 31], ['iktis', 31],
  ['battees', 32], ['battis', 32], ['batees', 32],
  ['taintees', 33], ['taintis', 33], ['teyintis', 33],
  ['chautees', 34], ['chautis', 34], ['chauntis', 34],
  ['paintees', 35], ['paintis', 35], ['paitees', 35],
  ['chhattees', 36], ['chhattis', 36], ['chattis', 36],
  ['saintees', 37], ['saintis', 37],
  ['adtees', 38], ['adtis', 38], ['artees', 38],
  ['untaalees', 39], ['untalis', 39], ['untalees', 39],
  // 40-49
  ['chaalees', 40], ['chalis', 40], ['chaalis', 40], ['chalees', 40],
  ['iktaalees', 41], ['iktalis', 41], ['iktaalis', 41],
  ['bayaalees', 42], ['bayalis', 42], ['bayaalis', 42],
  ['taitaalees', 43], ['taitalis', 43],
  ['chavaalees', 44], ['chavalis', 44], ['chauvalis', 44],
  ['paintaalees', 45], ['paintalis', 45], ['paitalis', 45],
  ['chhiyaalees', 46], ['chhiyalis', 46], ['chhialis', 46],
  ['saintaalees', 47], ['saintalis', 47],
  ['adtaalees', 48], ['adtalis', 48], ['artalis', 48],
  ['unchaas', 49], ['unchas', 49], ['unchalis', 49],
  // 50-59
  ['pachaas', 50], ['pachas', 50], ['pachass', 50],
  ['ikyaavan', 51], ['ikyavan', 51], ['ikaavan', 51],
  ['baavan', 52], ['bavan', 52], ['baawan', 52],
  ['tirpan', 53], ['tirpann', 53], ['tirepan', 53],
  ['chauvan', 54], ['chauwan', 54], ['chowan', 54],
  ['pachpan', 55], ['pachpann', 55], ['paachpan', 55],
  ['chhappan', 56], ['chhapan', 56], ['chappan', 56],
  ['sattaavan', 57], ['sattawan', 57], ['satavan', 57],
  ['atthaavan', 58], ['atthawan', 58], ['athavan', 58],
  ['unsath', 59], ['unsatt', 59],
  // 60-69
  ['saath', 60], ['sath', 60], ['saatt', 60],
  ['iksath', 61], ['eksath', 61], ['iksatt', 61],
  ['baasath', 62], ['basath', 62], ['baasatt', 62],
  ['tirsath', 63], ['tiresath', 63],
  ['chausath', 64], ['chausatt', 64], ['chausaath', 64],
  ['painsath', 65], ['paisath', 65], ['painsaath', 65],
  ['chhiyaasath', 66], ['chhiasath', 66],
  ['sadsath', 67], ['sarsath', 67],
  ['adsath', 68], ['arsath', 68],
  ['unhattar', 69], ['unhatar', 69],
  // 70-79
  ['sattar', 70], ['sattur', 70],
  ['ikhattar', 71], ['ikhatar', 71],
  ['bahattar', 72], ['bahatar', 72],
  ['tihattar', 73], ['tihatar', 73],
  ['chauhattar', 74], ['chauhatar', 74],
  ['pachhattar', 75], ['pachhatar', 75], ['panchhattar', 75],
  ['chhihattar', 76], ['chhihatar', 76],
  ['satattar', 77], ['satatar', 77],
  ['athhattar', 78], ['athhatar', 78],
  ['unaasi', 79], ['unasi', 79], ['unassi', 79],
  // 80-89
  ['assi', 80], ['asii', 80], ['assee', 80],
  ['ikyaasi', 81], ['ikyasi', 81], ['ekasi', 81],
  ['bayaasi', 82], ['bayasi', 82], ['beasi', 82],
  ['tiraasi', 83], ['tirasi', 83], ['tireasi', 83],
  ['chauraasi', 84], ['chaurasi', 84],
  ['pachaasi', 85], ['pachasi', 85], ['pachhaasi', 85],
  ['chhiyaasi', 86], ['chhiyasi', 86],
  ['sataasi', 87], ['satasi', 87],
  ['athaasi', 88], ['athasi', 88],
  ['navaasi', 89], ['navasi', 89], ['nawaasi', 89],
  // 90-99
  ['nabbe', 90], ['nabe', 90], ['nabbe', 90],
  ['ikyaanve', 91], ['ikanve', 91], ['ikyaanbe', 91],
  ['baanve', 92], ['banve', 92], ['baanbe', 92],
  ['tiraanve', 93], ['tiranve', 93],
  ['chauraanve', 94], ['chauranve', 94],
  ['pachaanve', 95], ['pachanve', 95], ['pachhaanve', 95],
  ['chhiyaanve', 96], ['chhianve', 96],
  ['sataanve', 97], ['satanve', 97],
  ['athaanve', 98], ['athanve', 98],
  ['ninyaanve', 99], ['ninyanve', 99], ['ninaanve', 99],
  // 100
  ['sau', 100], ['so', 100]
]);

// English number words
const ENGLISH_ONES = new Map([
  ['zero', 0], ['one', 1], ['two', 2], ['three', 3], ['four', 4],
  ['five', 5], ['six', 6], ['seven', 7], ['eight', 8], ['nine', 9],
  ['ten', 10], ['eleven', 11], ['twelve', 12], ['thirteen', 13], ['fourteen', 14],
  ['fifteen', 15], ['sixteen', 16], ['seventeen', 17], ['eighteen', 18], ['nineteen', 19]
]);

const ENGLISH_TENS = new Map([
  ['twenty', 20], ['thirty', 30], ['forty', 40], ['fifty', 50],
  ['sixty', 60], ['seventy', 70], ['eighty', 80], ['ninety', 90]
]);

// ─── Devanagari and noisy Hinglish medical term replacements ───────────────
// ORDERED: longest/most-specific first, then shorter. Groups:
//   1. Multi-word Devanagari phrases (before single-word catches eat them)
//   2. Medical body/condition terms
//   3. Structural / correction / approximation / confirmation
//   4. Number-related Devanagari
const TERM_REPLACEMENTS = [
  // ─── MULTI-WORD (must come before single-word to avoid partial matches) ───
  [/गलत\s*बोल\s*दिया/gi, 'galat bol diya'],
  [/पता\s+नहीं/gi, 'pata nahi'],
  [/मालूम\s+नहीं/gi, 'maloom nahi'],
  [/याद\s+नहीं/gi, 'yaad nahi'],
  [/बिल्कुल\s+सही/gi, 'bilkul sahi'],
  [/बिल्कुल\s+ठीक/gi, 'bilkul theek'],
  [/ठीक\s+है/gi, 'theek hai'],
  [/सही\s+है/gi, 'sahi hai'],
  [/हो\s+सकता\s+है/gi, 'ho sakta hai'],
  [/कोई\s+तकलीफ\s+नहीं/gi, 'koi taklif nahi'],
  [/कोई\s+दिक्कत\s+नहीं/gi, 'koi dikkat nahi'],
  [/कोई\s+परेशानी\s+नहीं/gi, 'koi pareshani nahi'],
  [/कोई\s+शिकायत\s+नहीं/gi, 'koi shikayat nahi'],
  [/ब्लड\s*प्रेशर/gi, 'BP'],
  [/ब्लड\s*शुगर/gi, 'blood sugar'],
  [/बी\s*\.?\s*पी\s*\.?/gi, 'BP'],
  [/बीपी/gi, 'BP'],
  [/रक्तचाप/gi, 'BP'],
  [/सिर\s*दर्द|सर\s*दर्द/gi, 'sar dard'],
  [/पेट\s*दर्द/gi, 'pet dard'],
  [/बदन\s*दर्द/gi, 'badan dard'],
  [/जोड़ों?\s*(?:में|मे)\s*दर्द/gi, 'jodo me dard'],
  [/कमर\s*दर्द/gi, 'kamar dard'],
  [/छाती\s*(?:में|मे)?\s*दर्द/gi, 'chhati dard'],
  [/गला\s*खराब/gi, 'gala kharab'],
  [/सांस\s*फूलना|साँस\s*फूलना/gi, 'saans phoolna'],
  [/सांस\s*लेने\s*में\s*(?:तकलीफ|दिक्कत)/gi, 'saans phoolna'],
  [/आंखों?\s*(?:में|मे)\s*(?:दर्द|जलन)/gi, 'aankhon me dard'],
  [/कान\s*(?:में|मे)?\s*दर्द/gi, 'kaan dard'],
  [/पेशाब\s*(?:में|मे)?\s*(?:जलन|दर्द|तकलीफ)/gi, 'peshab jalan'],
  [/भूख\s*(?:नहीं|ना|कम)/gi, 'bhookh nahi'],
  [/नींद\s*(?:नहीं|ना|कम)/gi, 'neend nahi'],
  [/खून\s*(?:की|का)?\s*(?:कमी|kami)/gi, 'khoon ki kami'],
  [/लूज़?\s*मोशन|ल़ूज?\s*मोशन/gi, 'loose motion'],
  [/हाथ\s*पैर\s*(?:में|मे)?\s*(?:दर्द|सुन्न)/gi, 'haath pair dard'],
  [/परिवार\s*आईडी/gi, 'household id'],
  [/फ़ॉलो\s*अप|फॉलो\s*अप/gi, 'follow up'],
  [/एक\s+सौ/gi, 'ek sau'],
  [/दो\s+सौ/gi, 'do sau'],
  [/तीन\s+सौ/gi, 'teen sau'],
  [/चार\s+सौ/gi, 'char sau'],
  [/पांच\s+सौ/gi, 'panch sau'],

  // ─── PERSON / ROLE terms ───
  [/मरीज़|मरीज|मरीज़/gi, 'marij'],
  [/रोगी/gi, 'rogi'],
  [/बच्चा|बच्चे|बच्ची/gi, 'bacha'],
  [/शिशु/gi, 'shishu'],
  [/लाभार्थी/gi, 'beneficiary'],

  // ─── DEMOGRAPHICS ───
  [/नाम/gi, 'naam'],
  [/उम्र|उमर/gi, 'umar'],
  [/साल|वर्ष|बरस/gi, 'saal'],
  [/महीने|महीना|माह/gi, 'mahine'],
  [/लिंग/gi, 'gender'],
  [/महिला|स्त्री|औरत/gi, 'mahila'],
  [/पुरुष|आदमी|मर्द/gi, 'purush'],
  [/लड़की/gi, 'ladki'],
  [/लड़का/gi, 'ladka'],

  // ─── VITALS ───
  [/बुखार|ज्वर/gi, 'bukhar'],
  [/तापमान|ताप/gi, 'temp'],
  [/पल्स|नाड़ी|धड़कन/gi, 'pulse'],
  [/ऑक्सीजन|एस\s*पी\s*ओ\s*2|SPO2/gi, 'spo2'],
  [/वज़न|वजन|भार/gi, 'weight'],
  [/लंबाई|लम्बाई|कद|ऊँचाई|ऊंचाई/gi, 'height'],
  [/शुगर|मधुमेह|शक्कर/gi, 'sugar'],

  // ─── SYMPTOMS / CONDITIONS (Devanagari) ───
  [/खांसी|खाँसी/gi, 'khasi'],
  [/उल्टी|उलटी/gi, 'ulti'],
  [/दस्त|डायरिया/gi, 'dast'],
  [/चक्कर|चक्कर\s*आना/gi, 'chakkar'],
  [/कमज़ोरी|कमजोरी|थकान/gi, 'kamzori'],
  [/जुकाम|नज़ला|नजला|सर्दी/gi, 'jukam'],
  [/सूजन/gi, 'sujan'],
  [/दर्द/gi, 'dard'],
  [/जलन/gi, 'jalan'],
  [/खुजली/gi, 'khujli'],
  [/दाने|रैश|चकत्ते/gi, 'rash'],
  [/पीलिया|जॉन्डिस/gi, 'jaundice'],
  [/मलेरिया/gi, 'malaria'],
  [/डेंगू/gi, 'dengue'],
  [/टीबी|क्षय\s*रोग/gi, 'tb'],
  [/एनीमिया|खून\s*की\s*कमी/gi, 'anemia'],
  [/हाई\s*बी\s*पी|उच्च\s*रक्तचाप/gi, 'high BP'],
  [/डायबिटीज़?|मधुमेह/gi, 'diabetes'],

  // ─── MEDICINES / TREATMENT (Devanagari) ───
  [/दवाई|दवा|दवाइयाँ|दवाइयां|दवाईयां/gi, 'dawai'],
  [/गोली|गोलियां|गोलियाँ/gi, 'goli'],
  [/सिरप|शरबत/gi, 'syrup'],
  [/कैप्सूल/gi, 'capsule'],
  [/इंजेक्शन|सुई/gi, 'injection'],
  [/पट्टी|बैंडेज/gi, 'bandage'],
  [/मरहम|मलहम/gi, 'ointment'],

  // ─── ALLERGY / PREGNANCY / IMMUNIZATION ───
  [/एलर्जी|एलर्ज़ी/gi, 'allergy'],
  [/गर्भवती|प्रेग्नेंट|गर्भ\s*से/gi, 'pregnant'],
  [/गर्भ(?:धारण)?/gi, 'pregnant'],
  [/टीकाकरण|टीका|वैक्सीनेशन/gi, 'immunization'],

  // ─── LOCATION / REFERRAL ───
  [/अस्पताल|हॉस्पिटल/gi, 'hospital'],
  [/रेफर|रेफ़र|रिफ़र/gi, 'refer'],
  [/पता|ठिकाना/gi, 'pata'],
  [/गांव|गाँव|ग्राम/gi, 'gaon'],
  [/वार्ड/gi, 'ward'],
  [/मोहल्ला/gi, 'mohalla'],
  [/जिला|ज़िला/gi, 'district'],
  [/तहसील|तहसिल/gi, 'tehsil'],
  [/ब्लॉक|खंड/gi, 'block'],

  // ─── CONTACT ───
  [/मोबाइल|मोबाईल|फ़ोन|फोन|नंबर/gi, 'mobile'],

  // ─── CORRECTION / UNCERTAINTY / CONFIRMATION markers ───
  [/चक्कर\s*आना/gi, 'chakkar'],
  [/कैल्शियम/gi, 'calcium'],
  [/नहीं|नही|nahin/gi, 'nahi'],
  [/(?<=\s|^)ना(?=\s|$)/gi, 'nahi'],
  [/सॉरी|माफ़\s*कीजिए|माफ\s*करें/gi, 'sorry'],
  [/मतलब/gi, 'matlab'],
  [/गलती/gi, 'galti'],
  [/गलत/gi, 'galat'],
  [/अक्चुअली|असल\s*में|दरअसल/gi, 'actually'],
  [/लगभग|करीबन|तकरीबन/gi, 'lagbhag'],
  [/करीब/gi, 'kareeb'],
  [/शायद|संभवतः/gi, 'shayad'],
  [/याद/gi, 'yaad'],
  [/बिल्कुल/gi, 'bilkul'],
  [/सही/gi, 'sahi'],
  [/पक्का|निश्चित/gi, 'pakka'],
  [/कन्फर्म|पुष्टि/gi, 'confirm'],
  [/ठीक/gi, 'theek'],
  [/कोई/gi, 'koi'],
  [/तकलीफ|तकलीफ़|परेशानी/gi, 'taklif'],
  [/दिक्कत|समस्या/gi, 'dikkat'],
  [/शिकायत|शिक़ायत/gi, 'shikayat'],
  [/लक्षण/gi, 'lakshan'],

  // ─── TIME ───
  [/आज/gi, 'aaj'],
  [/कल/gi, 'kal'],
  [/परसों|परसो/gi, 'parso'],
  [/हफ़्ता|हफ्ता|सप्ताह/gi, 'hafta'],

  // ─── SEPARATORS / UNITS (Devanagari) ───
  [/बटा/gi, 'bata'],
  [/दशमलव/gi, 'point'],
  [/डिग्री/gi, 'degree'],
  [/किलो(?:ग्राम)?/gi, 'kg'],
  [/ग्राम/gi, 'gram'],
  [/सेंटीमीटर|से\.?मी\.?/gi, 'cm'],
  [/मिलीग्राम|एम\.?जी\.?/gi, 'mg'],
  [/मिली(?:लीटर)?|एम\.?एल\.?/gi, 'ml'],
  [/प्रतिशत|फ़ीसदी|फीसदी/gi, '%'],

  // ─── CONJUNCTIONS / FILLERS (Devanagari) ───
  [/और/gi, 'aur'],
  [/फिर/gi, 'phir'],
  [/तथा/gi, 'tatha'],
  [/उसके\s*बाद/gi, 'uske baad'],
  [/है|हैं/gi, 'hai'],
  [/था|थी|थे/gi, 'tha'],
  [/हो\s*गया|हो\s*गयी/gi, 'ho gaya'],

  // ─── NOTES / REMARKS (Devanagari) ───
  [/टिप्पणी|नोट/gi, 'notes'],

  // ─── DEVANAGARI NUMBER WORDS (longer ones first) ───
  [/पैंतालीस|पैंतालिस/gi, 'paintaalees'],
  [/पचास/gi, 'pachaas'],
  [/अस्सी/gi, 'assi'],
  [/बीस/gi, 'bees'],
  [/तीस/gi, 'tees'],
  [/चालीस/gi, 'chaalees'],
  [/साठ/gi, 'saath'],
  [/सत्तर/gi, 'sattar'],
  [/नब्बे/gi, 'nabbe'],
  [/सौ/gi, 'sau'],
  [/एक/gi, 'ek'],
  [/दो/gi, 'do'],
  [/तीन/gi, 'teen'],
  [/चार/gi, 'char'],
  [/पांच|पाँच/gi, 'panch'],
  [/छह|छः/gi, 'chhe'],
  [/सात/gi, 'saat'],
  [/आठ/gi, 'aath'],
  [/नौ/gi, 'nau'],
  [/दस/gi, 'das'],
  [/ग्यारह/gi, 'gyarah'],
  [/बारह/gi, 'barah'],
  [/तेरह/gi, 'terah'],
  [/चौदह/gi, 'chaudah'],
  [/पंद्रह/gi, 'pandrah'],
  [/सोलह/gi, 'solah'],
  [/सत्रह/gi, 'satrah'],
  [/अठारह/gi, 'atharah'],
  [/उन्नीस/gi, 'unnis']
];

// ─── Hinglish STT-misheard medical term aliases ────────────────────────────
// These are romanized alternatives STT engines commonly produce
const HINGLISH_ALIASES = [
  [/\bmariz\b|\bmareej\b|\bmariz\b|\bmareez\b/gi, 'marij'],
  [/\brogi\b|\brogee\b/gi, 'rogi'],
  [/\bumra\b|\bumr\b/gi, 'umar'],
  [/\bvarsh\b|\bbaras\b/gi, 'saal'],
  [/\bmahina\b|\bmahine\b|\bmahino\b/gi, 'mahine'],
  [/\bblood\s*pressure\b/gi, 'BP'],
  [/\bbukhaar\b|\bbukhr\b|\bjwar\b/gi, 'bukhar'],
  [/\bkhaansi\b|\bkhansi\b|\bkhaasi\b/gi, 'khasi'],
  [/\bdava\b|\bdawaa\b|\bdawaai\b/gi, 'dawai'],
  [/\bgarbhwati\b|\bgarbhavati\b/gi, 'pregnant'],
  [/\btikakaran\b|\bteekaakaran\b/gi, 'immunization'],
  [/\baspataal\b|\bhospitl\b/gi, 'hospital'],
  [/\bgalati\b|\bgaltee\b/gi, 'galti'],
  [/\btakreeban\b|\btakhreeban\b/gi, 'lagbhag'],
  [/\bpakki\b|\bpuccka\b|\bpucca\b/gi, 'pakka'],
  [/\bnahin\b|\bnai\b|\bnhin\b/gi, 'nahi'],
  [/\bthik\b|\bteek\b|\btik\b/gi, 'theek'],
  [/\bmalum\b|\bmaluum\b/gi, 'maloom'],
  [/\byaad\b|\byad\b/gi, 'yaad'],
  [/\btaklif\b|\btakliff\b|\btakleef\b/gi, 'taklif'],
  [/\bpareshaani\b|\bpreshani\b/gi, 'pareshani'],
  [/\bdikkit\b|\bdikat\b/gi, 'dikkat'],
  [/\bchakker\b|\bchakr\b/gi, 'chakkar'],
  [/\bkamjoree\b|\bkamzor\b/gi, 'kamzori'],
  [/\bjukaam\b|\bjukhaam\b|\bzukaam\b/gi, 'jukam'],
  [/\bultee\b|\bulltee\b/gi, 'ulti'],
  [/\bdust\b(?!\s*(?:to|bin|mop|particle))/gi, 'dast'],
  [/\bgaav\b|\bgaaon\b|\bgraam\b/gi, 'gaon'],
  [/\bpariwar\b|\bparvaar\b/gi, 'parivar'],
  [/\bdashamlav\b|\bdasmlav\b/gi, 'point']
];

const ENGLISH_NUM_WORD_RE = /\b(?:zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred)\b/i;

function replaceEnglishNumberWords(text) {
  // 1. Compound hundreds: "(one|two|...|nine|a) hundred [and] [<tens> [<ones>]|<ones>]"
  const hundredRe = /\b(a|one|two|three|four|five|six|seven|eight|nine)\s+hundred(?:\s+and)?(?:\s+(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety))?(?:\s+(one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen))?\b/gi;
  let out = text.replace(hundredRe, (match, hWord, tensWord, onesWord) => {
    const h = hWord.toLowerCase() === 'a' ? 1 : ENGLISH_ONES.get(hWord.toLowerCase());
    if (h == null) return match;
    let total = h * 100;
    if (tensWord) total += ENGLISH_TENS.get(tensWord.toLowerCase()) || 0;
    if (onesWord) total += ENGLISH_ONES.get(onesWord.toLowerCase()) || 0;
    return String(total);
  });

  // 2. Hyphenated or spaced compound tens+ones: "forty-five", "forty five"
  const tensOnesRe = /\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[-\s]+(one|two|three|four|five|six|seven|eight|nine)\b/gi;
  out = out.replace(tensOnesRe, (_, t, o) => {
    return String(ENGLISH_TENS.get(t.toLowerCase()) + ENGLISH_ONES.get(o.toLowerCase()));
  });

  // 3. Standalone English number words
  out = out.replace(new RegExp(ENGLISH_NUM_WORD_RE.source, 'gi'), (word) => {
    const lower = word.toLowerCase();
    if (lower === 'hundred') return '100';
    if (ENGLISH_ONES.has(lower)) return String(ENGLISH_ONES.get(lower));
    if (ENGLISH_TENS.has(lower)) return String(ENGLISH_TENS.get(lower));
    return word;
  });

  return out;
}

export class HinglishNormalizer {
  static normalize(rawTranscript) {
    // SECURITY: Sanitize and enforce 10,000 char limit before normalizing
    const sanitized = sanitizeText(rawTranscript);
    const { text: bounded } = validateTranscriptLength(sanitized);

    let out = bounded;

    // 0. Strip common STT artifacts: "[noise]", "(inaudible)", "(silence)", etc.
    out = out.replace(/\[(?:noise|silence|music|inaudible|background)[^\]]*\]/gi, ' ');
    out = out.replace(/\((?:inaudible|silence|noise|unclear|cough|coughing)[^)]*\)/gi, ' ');

    // 1. Devanagari danda -> period (preserve space for sentence splitting)
    out = out.replace(/[।॥]/g, '. ');

    // 2. Devanagari digits -> ASCII digits
    out = out.replace(/[०-९]/g, (ch) => DEVANAGARI_DIGITS[ch] ?? ch);

    // 3. Common Hindi/Devanagari medical & structural terms
    for (const [pattern, replacement] of TERM_REPLACEMENTS) {
      out = out.replace(pattern, replacement);
    }

    // 3b. Hinglish STT-misheard aliases
    for (const [pattern, replacement] of HINGLISH_ALIASES) {
      out = out.replace(pattern, replacement);
    }

    // 4. Compound Hindi hundreds: "ek sau bees" -> "120", "do sau pachaas" -> "250"
    out = out.replace(/\b(ek|do|teen|tin|char|chaar|panch|paanch|chhe|chhah|saat|sat|aath|ath|nau)\s+sau(?:\s+([a-z]+))?\b/gi, (match, hWord, unitWord) => {
      const hVal = HINDI_NUMBERS.get(hWord.toLowerCase());
      if (hVal == null) return match;
      let total = hVal * 100;
      if (unitWord) {
        const uVal = HINDI_NUMBERS.get(unitWord.toLowerCase());
        if (uVal != null && uVal < 100) {
          total += uVal;
          return String(total);
        }
        return `${total} ${unitWord}`;
      }
      return String(total);
    });

    // 5. Standalone Hindi number words -> digits (avoid "no" -> 9 and "do" when contextually verb)
    out = out.replace(/\b([a-zA-Z_]+)\b/g, (word) => {
      const lower = word.toLowerCase();
      if (lower === 'no' || lower === 'saath_num') {
        return lower === 'saath_num' ? '7' : word;
      }
      const num = HINDI_NUMBERS.get(lower);
      return num !== undefined ? String(num) : word;
    });

    // 6. Compound & standalone English number words -> digits
    out = replaceEnglishNumberWords(out);

    // 7. Spoken decimals: "101 point 4", "98 dot 6", "101 dashamlav 4" -> "101.4"
    out = out.replace(/(\d+)\s*(?:point|dot|dashamlav)\s*(\d+)/gi, '$1.$2');

    // 8. Fraction/BP separator normalization:
    //    "120 bata 80", "120 by 80", "120 over 80", "120 upon 80", "120 slash 80" -> "120/80"
    out = out.replace(/(\d{2,3})\s*(?:bata|by|over|upon|slash|per)\s*(\d{2,3})/gi, '$1/$2');
    //    "120 aur 80" when plausible BP pair (sys 60..250, dia 30..150, sys > dia)
    out = out.replace(/(\d{2,3})\s+aur\s+(\d{2,3})/gi, (match, s1, s2) => {
      const n1 = Number.parseInt(s1, 10);
      const n2 = Number.parseInt(s2, 10);
      if (n1 >= 60 && n1 <= 250 && n2 >= 30 && n2 <= 150 && n1 > n2) {
        return `${n1}/${n2}`;
      }
      return match;
    });

    // 9. Standardize units (all scripts and common STT output)
    out = out.replace(/\b(?:saal|varsh|baras|yrs?|years?)\b/gi, 'years');
    out = out.replace(/\b(?:mahine|mahina|maah|mos?|months?)\b/gi, 'months');
    out = out.replace(/(\d+(?:\.\d+)?)\s*(?:°\s*f|fahrenheit|degree\s*f(?:ahrenheit)?)\b/gi, '$1 °F');
    out = out.replace(/(\d+(?:\.\d+)?)\s*(?:°\s*c|celsius|centigrade|degree\s*c(?:elsius)?)\b/gi, '$1 °C');
    out = out.replace(/(\d+(?:\.\d+)?)\s*degree\b/gi, (m, num) => {
      const v = Number.parseFloat(num);
      return v >= 90 && v <= 115 ? `${num} °F` : `${num} °C`;
    });
    out = out.replace(/\b(?:kilo(?:gram)?s?|kgs?)\b/gi, 'kg');
    out = out.replace(/\b(?:gram(?:s)?)\b/gi, 'gram');
    out = out.replace(/\b(?:centimeters?|cms?)\b/gi, 'cm');
    out = out.replace(/(\d+(?:\.\d+)?)\s*(?:percent|pct|feesadi|fisadi)\b/gi, '$1%');
    out = out.replace(/\bmmhg\b/gi, 'mmHg');
    out = out.replace(/\bbpm\b/gi, 'bpm');
    out = out.replace(/\bmg\/?dl\b/gi, 'mg/dl');

    // 10. Collapse extra whitespace
    out = out.replace(/\s+/g, ' ').trim();
    return out;
  }
}
