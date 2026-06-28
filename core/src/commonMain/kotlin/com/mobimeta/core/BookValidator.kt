package com.mobimeta.core

class BookValidator(
    private val parser: BookParser = BookParser(),
) {
    fun validate(source: RandomAccessSource): ValidationResult = try {
        parser.parse(source)
        ValidationResult(true, emptyList())
    } catch (error: BookFormatException) {
        ValidationResult(false, listOf(error.message ?: "Invalid book file"))
    }

    fun validateSavedCopy(source: RandomAccessSource, expected: BookEdits): ValidationResult = try {
        val parsed = parser.parse(source)
        val errors = buildList {
            if (parsed.title != expected.title) add("Saved title does not match")
            if (parsed.locale != expected.locale) add("Saved locale does not match")
            if (parsed.inputLanguage != expected.inputLanguage) add("Saved input language does not match")
            if (parsed.outputLanguage != expected.outputLanguage) add("Saved output language does not match")
            if (parsed.exthRecords != expected.exthRecords) add("Saved EXTH records do not match")
        }
        ValidationResult(errors.isEmpty(), errors)
    } catch (error: BookFormatException) {
        ValidationResult(false, listOf(error.message ?: "Saved copy is invalid"))
    }
}
