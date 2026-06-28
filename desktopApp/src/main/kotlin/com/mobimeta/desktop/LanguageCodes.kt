package com.mobimeta.desktop

object LanguageCodes {
    private val codes: Map<Int, String> by lazy {
        LanguageCodes::class.java.classLoader.getResourceAsStream("languagecodes.properties")
            ?.bufferedReader(Charsets.UTF_8)
            ?.useLines { lines ->
                lines.map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
                    .mapNotNull { line ->
                        val (code, name) = line.split('=', limit = 2)
                        code.toIntOrNull()?.let { it to name }
                    }
                    .toMap()
            }.orEmpty()
    }

    val choices: List<Pair<Int, String>>
        get() = codes.entries.map { it.key to "${it.value} (${it.key})" }.sortedBy { it.second }

    fun description(code: Int): String = codes[code]?.let { "$it ($code)" } ?: "Unknown ($code)"
}
