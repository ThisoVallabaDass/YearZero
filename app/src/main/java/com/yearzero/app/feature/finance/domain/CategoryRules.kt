package com.yearzero.app.feature.finance.domain

/**
 * Built-in merchant keyword rules. First match wins, so more specific groups come first
 * (e.g. "jio bp" petrol pumps before the generic "jio" telecom rule).
 */
object CategoryRules {
    private fun rule(id: String, words: String) =
        id to Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE)

    private val rules = listOf(
        rule("expense_fuel", "petrol|diesel|fuel|cng|hpcl|hp\\s*pay|bpcl|iocl|indian\\s*oil|indianoil|bharat\\s*petroleum|" +
            "hindustan\\s*petroleum|shell|nayara|essar|reliance\\s*bp|jio[\\s-]*bp|petro|filling\\s*station|fuel\\s*station|" +
            "petrol\\s*pump|gas\\s*station"),
        rule("expense_food", "swiggy|zomato|eatsure|dominos|domino's|pizza|mcdonald'?s?|kfc|burger|starbucks|cafe|café|" +
            "restaurant|biryani|bakery|dhaba|canteen|tiffin|juice|chai|sweets|haldiram|barbeque|subway"),
        rule("expense_groceries", "bigbasket|blinkit|zepto|instamart|dmart|d-mart|grofers|jiomart|supermarket|kirana|" +
            "provision|grocery|groceries|vegetables|dairy|reliance\\s*fresh|more\\s*retail|nature'?s\\s*basket"),
        rule("expense_transport", "uber|ola|rapido|redbus|irctc|railways?|metro|fastag|toll|parking|namma\\s*yatri|" +
            "cab|taxi|indigo|air\\s*india|vistara|makemytrip|goibibo|yatra"),
        rule("expense_health", "pharmacy|pharmacies|medical|medicos?|apollo|medplus|netmeds|pharmeasy|1mg|hospital|clinic|" +
            "diagnostic|dental|doctor"),
        rule("expense_entertainment", "netflix|spotify|hotstar|prime\\s*video|youtube|bookmyshow|pvr|inox|cinema|movie|" +
            "gaming|steam|playstation|sonyliv|zee5|jiocinema"),
        rule("expense_education", "udemy|coursera|unacademy|byju'?s|school|college|tuition|university"),
        rule("expense_bills", "electricity|bescom|msedcl|tneb|water\\s*bill|broadband|airtel|vodafone|bsnl|jio|recharge|" +
            "postpaid|prepaid|dth|tata\\s*play|insurance|gas\\s*cylinder|piped\\s*gas"),
        rule("expense_shopping", "amazon|flipkart|myntra|ajio|meesho|nykaa|snapdeal|decathlon|croma|reliance\\s*digital|" +
            "lifestyle|westside|zara|ikea")
    )

    /** The built-in category id for [text], or null when nothing recognisable is present. */
    fun suggest(text: String?): String? = find(text)?.first

    /** The matched keyword, used as a readable payee when a message has no explicit merchant. */
    fun matchedText(text: String?): String? = find(text)?.second

    private fun find(text: String?): Pair<String, String>? {
        if (text.isNullOrBlank()) return null
        for ((id, regex) in rules) {
            regex.find(text)?.let { return id to it.value }
        }
        return null
    }
}

