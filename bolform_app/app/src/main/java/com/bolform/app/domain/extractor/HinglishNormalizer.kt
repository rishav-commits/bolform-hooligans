package com.bolform.app.domain.extractor

/**
 * Stage 1: Normalises Devanagari, Hinglish, Roman script, number words (0-100+),
 * decimal expressions, and clinical/demographic units.
 */
object HinglishNormalizer {

    private val DEVANAGARI_DIGITS = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    // Comprehensive Hindi, Hinglish, English & Devanagari number words (0-100)
    // Note: Intentionally omits bare English "no" to avoid colliding with "Household no" / negations.
    val NUMBER_WORDS: Map<String, Int> = mapOf(
        // 0-9
        "zero" to 0, "shunya" to 0, "shunyo" to 0, "शून्य" to 0,
        "ek" to 1, "one" to 1, "एक" to 1,
        "do" to 2, "two" to 2, "दो" to 2,
        "teen" to 3, "tin" to 3, "three" to 3, "तीन" to 3,
        "chaar" to 4, "char" to 4, "four" to 4, "चार" to 4,
        "paanch" to 5, "panch" to 5, "five" to 5, "पाँच" to 5, "पांच" to 5,
        "chhe" to 6, "che" to 6, "chhah" to 6, "six" to 6, "छह" to 6, "छः" to 6, "छे" to 6,
        "saat" to 7, "sat" to 7, "seven" to 7, "सात" to 7,
        "aath" to 8, "ath" to 8, "eight" to 8, "आठ" to 8,
        "nau" to 9, "nine" to 9, "नौ" to 9,
        // 10-19
        "das" to 10, "ten" to 10, "दस" to 10,
        "gyarah" to 11, "gyarahh" to 11, "eleven" to 11, "ग्यारह" to 11,
        "barah" to 12, "baarah" to 12, "twelve" to 12, "बारह" to 12,
        "terah" to 13, "thirteen" to 13, "तेरह" to 13,
        "chaudah" to 14, "chodah" to 14, "fourteen" to 14, "चौदह" to 14,
        "pandrah" to 15, "pandra" to 15, "fifteen" to 15, "पंद्रह" to 15, "पन्द्रह" to 15,
        "solah" to 16, "sola" to 16, "sixteen" to 16, "सोलह" to 16,
        "satrah" to 17, "satra" to 17, "seventeen" to 17, "सत्रह" to 17,
        "atharah" to 18, "attharah" to 18, "eighteen" to 18, "अठारह" to 18,
        "unnees" to 19, "unnis" to 19, "nineteen" to 19, "उन्नीस" to 19,
        // 20-29
        "bees" to 20, "bis" to 20, "twenty" to 20, "बीस" to 20,
        "ikkees" to 21, "ikkis" to 21, "इक्कीस" to 21,
        "baees" to 22, "bais" to 22, "बाईस" to 22,
        "teis" to 23, "teees" to 23, "तेईस" to 23,
        "chaubees" to 24, "chaubis" to 24, "चौबीस" to 24,
        "pachees" to 25, "pachis" to 25, "pachchees" to 25, "पच्चीस" to 25,
        "chhabbees" to 26, "chhabbis" to 26, "छब्बीस" to 26,
        "sattaees" to 27, "satais" to 27, "सत्ताईस" to 27,
        "atthaees" to 28, "athais" to 28, "अट्ठाईस" to 28,
        "untees" to 29, "untis" to 29, "उनतीस" to 29,
        // 30-39
        "tees" to 30, "tis" to 30, "thirty" to 30, "तीस" to 30,
        "ikattees" to 31, "iktis" to 31, "इकतीस" to 31,
        "battees" to 32, "battis" to 32, "बत्तीस" to 32,
        "taintees" to 33, "taintis" to 33, "तैंतीस" to 33,
        "chautees" to 34, "chautis" to 34, "चौंतीस" to 34,
        "paintees" to 35, "paintis" to 35, "पैंतीस" to 35,
        "chhattees" to 36, "chhattis" to 36, "छत्तीस" to 36,
        "saintees" to 37, "saintis" to 37, "सैंतीस" to 37,
        "adtees" to 38, "artees" to 38, "अड़तीस" to 38,
        "untaalees" to 39, "untalis" to 39, "उनतालीस" to 39,
        // 40-49
        "chalis" to 40, "chaalis" to 40, "forty" to 40, "चालीस" to 40,
        "iktalis" to 41, "iktaalis" to 41, "इकतालीस" to 41,
        "bayalis" to 42, "bayaalis" to 42, "बयालीस" to 42,
        "taintalis" to 43, "taintaalis" to 43, "तैंतालीस" to 43,
        "chavalis" to 44, "chawaalis" to 44, "चौवालीस" to 44,
        "paintalis" to 45, "pentalis" to 45, "पैंतालीस" to 45,
        "chhiyalis" to 46, "chhiyalis" to 46, "छियालीस" to 46,
        "saintalis" to 47, "saintaalis" to 47, "सैंतालीस" to 47,
        "adtalis" to 48, "artalis" to 48, "अड़तालीस" to 48,
        "unchaas" to 49, "unchas" to 49, "उनचास" to 49,
        // 50-59
        "pachaas" to 50, "pachas" to 50, "fifty" to 50, "पचास" to 50,
        "ikyawan" to 51, "ikyaavan" to 51, "इक्यावन" to 51,
        "baawan" to 52, "bawan" to 52, "बावन" to 52,
        "tirpan" to 53, "trepan" to 53, "तिरपन" to 53,
        "chauwan" to 54, "chawan" to 54, "चौवन" to 54,
        "pachpan" to 55, "bachpan" to 55, "पचपन" to 55,
        "chhappan" to 56, "chappan" to 56, "छप्पन" to 56,
        "sattawan" to 57, "satavan" to 57, "सत्तावन" to 57,
        "atthawan" to 58, "athavan" to 58, "अट्ठावन" to 58,
        "unsath" to 59, "unsat" to 59, "उनसठ" to 59,
        // 60-69
        "saath" to 60, "sath" to 60, "sixty" to 60, "साठ" to 60,
        "iksath" to 61, "iksat" to 61, "इकसठ" to 61,
        "baasath" to 62, "basath" to 62, "बासठ" to 62,
        "tirsath" to 63, "tresath" to 63, "तिरसठ" to 63,
        "chausath" to 64, "chosath" to 64, "चौंसठ" to 64,
        "painsath" to 65, "pensath" to 65, "पैंसठ" to 65,
        "chhiyasath" to 66, "chiyasath" to 66, "छियासठ" to 66,
        "sarsath" to 67, "sadsath" to 67, "सड़सठ" to 67,
        "arsath" to 68, "adsath" to 68, "अड़सठ" to 68,
        "unhattar" to 69, "unhatar" to 69, "उनहत्तर" to 69,
        // 70-79
        "sattar" to 70, "satar" to 70, "seventy" to 70, "सत्तर" to 70,
        "ikhattar" to 71, "ikhatar" to 71, "इकहत्तर" to 71,
        "bahattar" to 72, "bahatar" to 72, "बहत्तर" to 72,
        "tihattar" to 73, "tihatar" to 73, "तिहत्तर" to 73,
        "chauhattar" to 74, "chauhatar" to 74, "चौहत्तर" to 74,
        "pachattar" to 75, "pachhattar" to 75, "पचहत्तर" to 75,
        "chhihattar" to 76, "chihattar" to 76, "छिहत्तर" to 76,
        "satattar" to 77, "satahattar" to 77, "सतहत्तर" to 77,
        "athhattar" to 78, "athatar" to 78, "अठहत्तर" to 78,
        "unasi" to 79, "unyaasi" to 79, "उनासी" to 79,
        // 80-89
        "assi" to 80, "eighty" to 80, "अस्सी" to 80,
        "ikyaasi" to 81, "ikyasi" to 81, "इक्यासी" to 81,
        "bayaasi" to 82, "bayasi" to 82, "बयासी" to 82,
        "tiraasi" to 83, "tirasi" to 83, "तिरासी" to 83,
        "chaurasi" to 84, "choraasi" to 84, "चौरासी" to 84,
        "pachasi" to 85, "pachaasi" to 85, "पचासी" to 85,
        "chhiyasi" to 86, "chiyasi" to 86, "छियासी" to 86,
        "sataasi" to 87, "sattasi" to 87, "सत्तासी" to 87,
        "athaasi" to 88, "atthasi" to 88, "अट्ठासी" to 88,
        "navasi" to 89, "navaasi" to 89, "नवासी" to 89,
        // 90-100
        "nabbe" to 90, "ninety" to 90, "नब्बे" to 90,
        "ikyanve" to 91, "ikyaanve" to 91, "इक्यानवे" to 91,
        "baanve" to 92, "banve" to 92, "बानवे" to 92,
        "tiranve" to 93, "tiraanve" to 93, "तिरानवे" to 93,
        "chauranve" to 94, "choraanve" to 94, "चौरानवे" to 94,
        "pachanve" to 95, "pachaanve" to 95, "पचानवे" to 95, "पञ्चानवे" to 95,
        "chhiyanve" to 96, "chiyanve" to 96, "छियानवे" to 96,
        "sattanve" to 97, "sataanve" to 97, "सत्तानवे" to 97,
        "atthanve" to 98, "athanve" to 98, "अट्ठानवे" to 98,
        "ninyanve" to 99, "ninyaanve" to 99, "निन्यानवे" to 99,
        "sau" to 100, "so" to 100, "hundred" to 100, "सौ" to 100
    )

    private val ENGLISH_TENS = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    private val ENGLISH_ONES = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9
    )

    fun normalize(input: String): String {
        var text = input

        // 0. Replace Devanagari danda punctuation with period
        text = text.replace('\u0964', '.').replace('\u0965', '.')

        // 1. Convert Devanagari digits to ASCII digits
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(DEVANAGARI_DIGITS[ch] ?: ch)
        }
        text = sb.toString()

        // 2. Normalize compound English tens: "forty five" -> "45", "ninety eight" -> "98"
        val engCompoundRegex = Regex("(?i)\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[\\s-]+(one|two|three|four|five|six|seven|eight|nine)\\b")
        text = engCompoundRegex.replace(text) { mr ->
            val tens = ENGLISH_TENS[mr.groupValues[1].lowercase()] ?: 0
            val ones = ENGLISH_ONES[mr.groupValues[2].lowercase()] ?: 0
            (tens + ones).toString()
        }

        // 3. Normalize compound hundred expressions: "ek sau bees" -> "120", "do sau" -> "200", "one hundred twenty" -> "120"
        val hundredBoundaryRegex = Regex(
            "(?i)(?:^|(?<=[\\s,.;:!?/]))(ek\\s+|one\\s+|do\\s+|two\\s+)?(sau|so|hundred|सौ)\\s+([a-zA-Z\u0900-\u097F]+)(?=$|[\\s,.;:!?/])"
        )
        text = hundredBoundaryRegex.replace(text) { matchResult ->
            val multRaw = matchResult.groupValues[1].trim().lowercase()
            val hundreds = when (multRaw) {
                "do", "two" -> 200
                else -> 100
            }
            val tensWord = matchResult.groupValues[3].lowercase().trim()
            val tensVal = NUMBER_WORDS[tensWord]
            if (tensVal != null && tensVal < 100) {
                (hundreds + tensVal).toString()
            } else {
                matchResult.value
            }
        }

        // 4. Normalize single number words to ASCII digits
        val words = text.split(Regex("(?<=\\s)|(?=\\s)|(?<=[,.;!?/:])|(?=[,.;!?/:])"))
        val normalizedWords = words.map { token ->
            val clean = token.lowercase().trim()
            NUMBER_WORDS[clean]?.toString() ?: token
        }
        text = normalizedWords.joinToString("")

        // 5. Normalize spoken decimal points: "101 point 4" / "101 dashamlav 4" / "101 दशमलव 4" -> "101.4"
        text = text.replace(
            Regex("(?i)\\b(\\d{1,3})\\s+(?:point|dashamlav|दशमलव|dot)\\s+(\\d{1,2})\\b"),
            "$1.$2"
        )

        // 6. Normalize explicit blood pressure separators: "120 by 80", "120 bata 80", "120 baat 80" (common STT mishearing of bata), "120 over 80" -> "120/80"
        val explicitBpRegex = Regex("(?i)\\b(\\d{2,3})\\s*(?:by|bata|baat|batta|bataa|बटा|बटे|बात|बाय|स्लैश|ओवर|slash|over|upon|/)\\s*(\\d{2,3})\\b")
        text = explicitBpRegex.replace(text) { mr ->
            val sys = mr.groupValues[1].toIntOrNull() ?: 0
            val dia = mr.groupValues[2].toIntOrNull() ?: 0
            if (sys in 70..250 && dia in 40..150) {
                "$sys/$dia"
            } else {
                mr.value
            }
        }

        // Also handle "BP 120 aur 80" / "BP 120 80" when anchored directly by BP keyword
        val anchoredBpRegex = Regex("(?i)\\b(bp|blood pressure|rakhtchap|बीपी|रक्तचाप)\\s*(?:hai|है|:)?\\s*(\\d{2,3})\\s*(?:aur|और|\\s)\\s*(\\d{2,3})\\b")
        text = anchoredBpRegex.replace(text) { mr ->
            val anchor = mr.groupValues[1]
            val sys = mr.groupValues[2].toIntOrNull() ?: 0
            val dia = mr.groupValues[3].toIntOrNull() ?: 0
            if (sys in 70..250 && dia in 40..150) {
                "$anchor $sys/$dia"
            } else {
                mr.value
            }
        }

        // 7. Normalize age units: "saal", "varsh", "baras", "yrs", "years"
        text = text.replace(
            Regex("(?i)(?:\\b|(?<=\\d))(\\d{1,3})\\s*(?:saal|sal|varsh|baras|वर्ष|साल|बरस|yrs|yr|year|years)(?=$|[\\s,.;:!?])"),
            "$1 years"
        )

        // 8. Normalize child/infant age units: "mahine", "months", "maah"
        text = text.replace(
            Regex("(?i)(?:\\b|(?<=\\d))(\\d{1,2})\\s*(?:mahine|mahina|maah|mahiine|महीने|महीना|माह|months|month|mos)(?=$|[\\s,.;:!?])"),
            "$1 months"
        )

        // 9. Normalize temperature units: "farenheit", "degree", "deg", "°f"
        text = text.replace(
            Regex("(?i)\\b(\\d{2,3}(?:\\.\\d+)?)\\s*(?:degree|deg|डिग्री|°)?\\s*(?:f|farenheit|fahrenheit|फेरनहाइट|फ़ारेनहाइट|फारेनहाइट|फारनहाइट|फॉरेनहाइट|फेरेनहाइट)(?=$|[\\s,.;:!?])"),
            "$1 F"
        )

        // 10. Normalize weight units: kg / kilo / किलो
        text = text.replace(
            Regex("(?i)\\b(\\d{1,3}(?:\\.\\d+)?)\\s*(?:kg|kgs|kilo|kilogram|kilograms|किलो|किलोग्राम)(?=$|[\\s,.;:!?])"),
            "$1 kg"
        )

        // 11. Normalize height units: cm / centimeter / सेमी
        text = text.replace(
            Regex("(?i)\\b(\\d{2,3}(?:\\.\\d+)?)\\s*(?:cm|cms|centimeter|centimeters|सेमी|सेंटीमीटर)(?=$|[\\s,.;:!?])"),
            "$1 cm"
        )

        // 12. Normalize SpO2 percent: "percent", "pratishat", "प्रतिशत" -> "%"
        text = text.replace(
            Regex("(?i)\\b(\\d{2,3})\\s*(?:percent|pratishat|प्रतिशत|%)"),
            "$1%"
        )

        return text.trim()
    }
}
