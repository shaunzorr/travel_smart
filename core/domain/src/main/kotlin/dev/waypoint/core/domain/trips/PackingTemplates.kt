package dev.waypoint.core.domain.trips

/** Starter packing lists. Applied additively; lines the trip already has are skipped. */
enum class PackingTemplate(val label: String, val items: List<Pair<String, String>>) {
    ESSENTIALS(
        "Essentials",
        listOf(
            "Passport / ID" to "Documents", "Boarding passes" to "Documents", "Travel insurance details" to "Documents",
            "Visa / entry permit" to "Documents", "Driving licence" to "Documents", "Bank cards + some cash" to "Money",
            "Phone + charger" to "Tech", "Power bank" to "Tech", "Plug adapter" to "Tech", "Headphones" to "Tech",
            "Medication" to "Health", "Toothbrush + toothpaste" to "Toiletries", "Deodorant" to "Toiletries",
            "Underwear" to "Clothes", "Socks" to "Clothes", "Sleepwear" to "Clothes",
        ),
    ),
    BEACH(
        "Beach / warm",
        listOf(
            "Swimwear" to "Clothes", "Sunglasses" to "Accessories", "Sunscreen" to "Toiletries", "After-sun" to "Toiletries",
            "Hat" to "Accessories", "Sandals" to "Clothes", "Insect repellent" to "Health", "Reusable water bottle" to "Accessories",
        ),
    ),
    COLD(
        "Cold weather",
        listOf(
            "Warm jacket" to "Clothes", "Thermal layers" to "Clothes", "Gloves" to "Clothes", "Beanie" to "Clothes",
            "Scarf" to "Clothes", "Warm socks" to "Clothes", "Lip balm" to "Toiletries", "Moisturiser" to "Toiletries",
        ),
    ),
    BUSINESS(
        "Business",
        listOf(
            "Laptop + charger" to "Tech", "Work clothes" to "Clothes", "Business cards" to "Work", "Notebook + pen" to "Work",
            "Presentation / documents" to "Work", "Smart shoes" to "Clothes",
        ),
    ),
    LONG_HAUL(
        "Long-haul flight",
        listOf(
            "Neck pillow" to "Flight", "Eye mask + earplugs" to "Flight", "Compression socks" to "Flight",
            "Snacks" to "Flight", "Downloaded shows / music" to "Flight", "Change of clothes in carry-on" to "Flight",
        ),
    ),
    BEFORE_YOU_GO(
        "Before you go",
        listOf(
            "Check in online" to "To do", "Tell your bank you're travelling" to "To do", "Set up roaming / eSIM" to "To do",
            "Download offline maps" to "To do", "Arrange airport transport" to "To do", "Pet / plant care" to "To do",
            "Take out the rubbish" to "To do", "Lock up and switch off" to "To do",
        ),
    ),
}
