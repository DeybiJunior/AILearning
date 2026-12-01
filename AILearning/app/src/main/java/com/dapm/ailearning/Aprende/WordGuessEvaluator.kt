package com.dapm.ailearning.Aprende

enum class LetterStatus {
    CORRECT,
    PRESENT,
    ABSENT
}

object WordGuessEvaluator {
    fun evaluate(guess: String, answer: String): List<LetterStatus> {
        require(guess.length == answer.length) {
            "La palabra ingresada y la respuesta deben tener la misma longitud."
        }

        val guessLetters = guess.map { it.uppercaseChar() }
        val answerLetters = answer.map { it.uppercaseChar() }
        val result = MutableList(guess.length) { LetterStatus.ABSENT }
        val remainingLetters = mutableMapOf<Char, Int>()

        // Primero se reservan las coincidencias exactas y se cuentan únicamente
        // las letras de la respuesta que todavía no han sido utilizadas.
        for (index in answerLetters.indices) {
            if (guessLetters[index] == answerLetters[index]) {
                result[index] = LetterStatus.CORRECT
            } else {
                val letter = answerLetters[index]
                remainingLetters[letter] = remainingLetters.getOrDefault(letter, 0) + 1
            }
        }

        // Después se asignan los amarillos, consumiendo una ocurrencia disponible.
        for (index in guessLetters.indices) {
            if (result[index] == LetterStatus.CORRECT) continue

            val letter = guessLetters[index]
            val available = remainingLetters.getOrDefault(letter, 0)
            if (available > 0) {
                result[index] = LetterStatus.PRESENT
                remainingLetters[letter] = available - 1
            }
        }

        return result
    }
}
