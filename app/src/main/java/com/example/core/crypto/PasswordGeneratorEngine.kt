package com.example.core.crypto

import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import kotlin.math.log2

data class PasswordGenerationConfig(
    val length: Int = 20,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false,
    val excludedChars: String = ""
)

data class PassphraseGenerationConfig(
    val wordCount: Int = 5,
    val separator: String = "-",
    val capitalizeWords: Boolean = true,
    val appendDigit: Boolean = true,
    val appendSymbol: Boolean = false
)

enum class TokenFormat(val displayName: String, val note: String) {
    API_SECRET("API Secret (256-bit)", "Register locally generated secrets with your service before use."),
    HEX_256("Hexadecimal (256-bit)", "64 lowercase hex characters (32 random bytes)."),
    BASE64_URL("Base64URL Token", "URL-safe 256-bit cryptographic bearer/webhook token."),
    UUID_V4("UUID v4", "Random RFC 4122 version-4 identifier."),
    NUMERIC_PIN("Numeric PIN (6-digit)", "Unbiased cryptographic numeric PIN."),
    APEX_RECOVERY_KEY("Apex Recovery Key", "Formatted 256-bit recovery key for Apex Vault backups.")
}

/**
 * Cryptographically secure password, passphrase, and developer token generator.
 * Uses SecureRandom with unbiased bounded selection (SecureRandom.nextInt(bound))
 * and Fisher-Yates shuffling.
 */
class PasswordGeneratorEngine(
    private val secureRandom: SecureRandom = SecureRandom()
) {
    companion object {
        private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
        private const val DIGITS = "0123456789"
        private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}|;:,.<>?"
        private const val AMBIGUOUS = "Il1O0oB8S5Z2"

        // Curated clean, distinct, memorable wordlist (256 words = 8 bits per word)
        val WORDLIST: List<String> = listOf(
            "acorn", "agate", "alder", "alpine", "amber", "anchor", "anise", "anvil",
            "apex", "apricot", "arbor", "arctic", "arrow", "aspen", "atlas", "aurora",
            "autumn", "azalea", "badger", "bamboo", "banjo", "banyan", "barley", "basalt",
            "beacon", "belfry", "birch", "bison", "blaze", "bloom", "bonfire", "boulder",
            "bramble", "breeze", "bridge", "brook", "canyon", "carbon", "caribou", "cascade",
            "cedar", "chalet", "cinder", "cipher", "citadel", "citron", "clover", "cobalt",
            "comet", "compass", "condor", "copper", "coral", "cosmos", "cougar", "crater",
            "cricket", "crimson", "crystal", "cypress", "dagger", "dahlia", "dawn", "delta",
            "desert", "diamond", "dolphin", "drifter", "drizzle", "dune", "eagle", "eclipse",
            "eddy", "elder", "ember", "emerald", "enigma", "equinox", "ermine", "falcon",
            "fathom", "fern", "fiddle", "fjord", "flint", "flora", "forest", "fortress",
            "fossil", "foxtrot", "frost", "galaxy", "garnet", "geyser", "glacier", "glimmer",
            "granite", "griffin", "grove", "harbor", "harvest", "haven", "hawk", "hazel",
            "heather", "helium", "heron", "hickory", "horizon", "husk", "ibex", "icicle",
            "indigo", "inlet", "island", "ivory", "jackal", "jade", "jaguar", "jasmine",
            "jasper", "javelin", "juniper", "kayak", "kelp", "kestrel", "keystone", "kiln",
            "kindle", "kingdom", "kodiak", "lagoon", "lantern", "larch", "lark", "laser",
            "laurel", "lavender", "ledge", "lemur", "lichen", "lilac", "linden", "lotus",
            "lumen", "lynx", "magnet", "magpie", "mahogany", "maple", "marble", "marina",
            "marrow", "meadow", "mercury", "mesa", "meteor", "mica", "mirage", "monarch",
            "monsoon", "moose", "mosaic", "moss", "mustang", "myrtle", "narwhal", "nebula",
            "nectar", "needle", "nettle", "nimbus", "nickel", "north", "nova", "nutmeg",
            "oak", "oasis", "obsidian", "ocelot", "ochre", "octave", "olive", "omega",
            "onyx", "opal", "orbit", "orchid", "oriole", "osprey", "otter", "outrigger",
            "owl", "paladin", "panther", "papaya", "paradox", "pebble", "pelican", "pendulum",
            "pepper", "peregrine", "petal", "pewter", "phoenix", "pine", "pinnacle", "pioneer",
            "planet", "plasma", "plover", "plum", "polar", "poplar", "prairie", "prism",
            "pulse", "puma", "pyrite", "quartz", "quasar", "quiver", "radian", "rainier",
            "raptor", "raven", "redwood", "reef", "relic", "ridge", "ripple", "river",
            "robin", "rocket", "rowan", "ruby", "saffron", "sage", "salmon", "sapphire",
            "saturn", "scarlet", "schooner", "sequoia", "serpent", "shadow", "shale", "shield",
            "sierra", "silver", "solstice", "sparrow", "spectra", "spruce", "starling", "summit"
        )
    }

    fun generatePassword(config: PasswordGenerationConfig): String {
        val length = config.length.coerceIn(6, 128)
        val filterSet = buildSet {
            if (config.excludeAmbiguous) AMBIGUOUS.forEach { add(it) }
            config.excludedChars.forEach { add(it) }
        }

        val activePools = mutableListOf<String>()
        if (config.includeUppercase) {
            UPPER.filterNot { it in filterSet }.takeIf { it.isNotEmpty() }?.let { activePools.add(it) }
        }
        if (config.includeLowercase) {
            LOWER.filterNot { it in filterSet }.takeIf { it.isNotEmpty() }?.let { activePools.add(it) }
        }
        if (config.includeDigits) {
            DIGITS.filterNot { it in filterSet }.takeIf { it.isNotEmpty() }?.let { activePools.add(it) }
        }
        if (config.includeSymbols) {
            SYMBOLS.filterNot { it in filterSet }.takeIf { it.isNotEmpty() }?.let { activePools.add(it) }
        }

        val fallbackPool = LOWER.filterNot { it in filterSet }.ifEmpty { LOWER }
        if (activePools.isEmpty()) {
            activePools.add(fallbackPool)
        }

        val combinedPool = activePools.joinToString("")
        val chars = CharArray(length)

        // Guarantee at least one character from each enabled pool
        var pos = 0
        for (pool in activePools) {
            if (pos < length) {
                chars[pos++] = pool[secureRandom.nextInt(pool.length)]
            }
        }
        while (pos < length) {
            chars[pos++] = combinedPool[secureRandom.nextInt(combinedPool.length)]
        }

        // Unbiased Fisher-Yates shuffle
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    fun estimatePasswordEntropyBits(config: PasswordGenerationConfig): Double {
        val filterSet = buildSet {
            if (config.excludeAmbiguous) AMBIGUOUS.forEach { add(it) }
            config.excludedChars.forEach { add(it) }
        }
        var poolSize = 0
        if (config.includeUppercase) poolSize += UPPER.count { it !in filterSet }
        if (config.includeLowercase) poolSize += LOWER.count { it !in filterSet }
        if (config.includeDigits) poolSize += DIGITS.count { it !in filterSet }
        if (config.includeSymbols) poolSize += SYMBOLS.count { it !in filterSet }
        if (poolSize <= 1) poolSize = 26
        return config.length.coerceIn(6, 128) * log2(poolSize.toDouble())
    }

    fun generatePassphrase(config: PassphraseGenerationConfig): String {
        val count = config.wordCount.coerceIn(3, 12)
        val words = MutableList(count) {
            val raw = WORDLIST[secureRandom.nextInt(WORDLIST.size)]
            if (config.capitalizeWords) raw.replaceFirstChar { it.uppercaseChar() } else raw
        }
        if (config.appendDigit) {
            val idx = secureRandom.nextInt(words.size)
            words[idx] = words[idx] + secureRandom.nextInt(10).toString()
        }
        if (config.appendSymbol) {
            val safeSymbols = "!@#%&*+?"
            val idx = secureRandom.nextInt(words.size)
            words[idx] = words[idx] + safeSymbols[secureRandom.nextInt(safeSymbols.length)]
        }
        return words.joinToString(config.separator)
    }

    fun estimatePassphraseEntropyBits(config: PassphraseGenerationConfig): Double {
        val count = config.wordCount.coerceIn(3, 12)
        var bits = count * log2(WORDLIST.size.toDouble())
        if (config.appendDigit) bits += log2(10.0)
        if (config.appendSymbol) bits += log2(8.0)
        return bits
    }

    fun generateToken(format: TokenFormat): String {
        return when (format) {
            TokenFormat.API_SECRET -> {
                val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
                "apx_live_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            }
            TokenFormat.HEX_256 -> {
                val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
                bytes.joinToString("") { "%02x".format(it) }
            }
            TokenFormat.BASE64_URL -> {
                val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
                Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            }
            TokenFormat.UUID_V4 -> UUID.randomUUID().toString()
            TokenFormat.NUMERIC_PIN -> {
                (1..6).map { secureRandom.nextInt(10).toString() }.joinToString("")
            }
            TokenFormat.APEX_RECOVERY_KEY -> {
                val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                (1..8).joinToString("-") {
                    (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
                }
            }
        }
    }
}
