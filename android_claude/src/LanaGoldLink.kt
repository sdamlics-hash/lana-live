package ai.dreibus.lanalive

/** Pure part of the GOLD connection: address check and the one server command. The key itself never leaves the tablet,
 *  except as a Bearer header to the owner's own address; the command carries only its SHA-256. */
internal object LanaGoldLink {
    private const val COMMIT = "072c75a81c408fe0e200e13a06ac2246d45de9b9"
    private const val STATUS_SHA = "e1b0cf66f886a76e8a9b089f3b3f342842fc2653301b33a849fca86087815854"
    private const val INSTALL_SHA = "13e5627609d01d85a17ea0b231f67aded57b5d58edc8aa0731680063d22909cd"

    /** «sol-x.trycloudflare.com», «https://… /» or a whole pasted line -> https://host; null when there is no address. */
    fun address(text: String): String? {
        val host = Regex("(?:https://)?((?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,})(?:[/\\s]|$)", RegexOption.IGNORE_CASE)
            .find(text.trim())?.groupValues?.get(1) ?: return null
        return if (text.contains("http://", true)) null else "https://" + host.lowercase()
    }

    fun hash(key: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    fun newKey(): String = java.security.SecureRandom().let { r -> ByteArray(32).also { r.nextBytes(it) } }.joinToString("") { "%02x".format(it) }

    fun command(keyHash: String): String {
        require(Regex("[0-9a-f]{64}").matches(keyHash))
        return "mkdir -p ~/lana_gold_setup && cd ~/lana_gold_setup && B=https://raw.githubusercontent.com/sdamlics-hash/lana-live/$COMMIT/server_gold" +
            " && curl -fsSL \$B/lana_gold.py -o lana_gold.py && curl -fsSL \$B/install.py -o install.py" +
            " && printf '%s\\n' '$STATUS_SHA  lana_gold.py' '$INSTALL_SHA  install.py' | sha256sum -c - && python3 install.py install $keyHash"
    }
}
