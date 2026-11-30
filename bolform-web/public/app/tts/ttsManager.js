export class TtsManager {
  constructor() {
    this.supported = typeof window !== 'undefined' && 'speechSynthesis' in window;
    this.currentUtterance = null;
  }

  speakRecord(record, useHindi = true) {
    if (!this.supported || !record) return false;
    this.stop();

    const name = record.patientName || (useHindi ? 'अज्ञात' : 'Unknown');
    const age = record.ageYears != null ? `${record.ageYears}` : (useHindi ? 'अज्ञात' : 'unknown');
    const bp =
      record.bpSystolic != null && record.bpDiastolic != null
        ? useHindi
          ? `${record.bpSystolic} बटा ${record.bpDiastolic}`
          : `${record.bpSystolic} over ${record.bpDiastolic}`
        : useHindi
          ? 'दर्ज नहीं'
          : 'not recorded';
    const temp = record.tempF != null ? `${record.tempF}` : (useHindi ? 'दर्ज नहीं' : 'not recorded');
    const symptoms = record.symptoms?.length ? record.symptoms.join(', ') : (useHindi ? 'कोई नहीं' : 'none');
    const medicines = record.medicines?.length ? record.medicines.join(', ') : (useHindi ? 'कोई नहीं' : 'none');

    const text = useHindi
      ? `मरीज़ का नाम ${name}, उम्र ${age} साल, बी.पी. ${bp}, तापमान ${temp} फारेनहाइट, लक्षण ${symptoms}, दवाई ${medicines}.`
      : `Patient name ${name}, age ${age} years, blood pressure ${bp}, temperature ${temp} Fahrenheit, symptoms ${symptoms}, medicines ${medicines}.`;

    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = useHindi ? 'hi-IN' : 'en-IN';
    utterance.rate = 0.95;
    utterance.onend = () => {
      this.currentUtterance = null;
    };
    this.currentUtterance = utterance;
    window.speechSynthesis.speak(utterance);
    return true;
  }

  stop() {
    if (!this.supported) return;
    window.speechSynthesis.cancel();
    // SECURITY: Ensure no PII reference lingers
    this.currentUtterance = null;
  }
}
