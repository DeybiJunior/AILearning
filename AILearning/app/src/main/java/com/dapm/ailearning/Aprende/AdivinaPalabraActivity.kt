package com.dapm.ailearning.Aprende

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.dapm.ailearning.Aprende.Adivina.AdivinaJson
import com.dapm.ailearning.Datos.AppDatabase
import com.dapm.ailearning.Datos.LeccionDao
import com.dapm.ailearning.R
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AdivinaPalabraActivity : AppCompatActivity() {
    private lateinit var leccionDao: LeccionDao
    private lateinit var clueTextView: TextView
    private lateinit var guessEditText: EditText
    private lateinit var submitGuessButton: Button
    private lateinit var feedbackTextView: TextView
    private lateinit var btSiguiente: Button
    private var totalPreguntas = 0
    private lateinit var letterButtonsLayout: LinearLayout
    private var attemptsRemaining = MAX_ATTEMPTS

    private lateinit var progressBar: ProgressBar // Variable para el ProgressBar
    private var frases: List<AdivinaJson> = listOf()
    private var currentQuestionIndex = 0
    private val currentAttempts = mutableListOf<String>()
    private var latestGuess = ""
    private var draftGuess = ""
    private var isQuestionFinished = false
    private var isCurrentAnswerCorrect = false
    private var isRestoringGame = false

    private var idLeccion: Int = -1

    private lateinit var tvPuntajeFinal: TextView // Asegúrate de tener esta variable para el puntaje final
    private lateinit var imageViewEstrellas: ImageView
    private lateinit var imagenResultado: ImageView
    private var score: Int = 0 // Variable para puntaje
    private lateinit var tvPuntaje: TextView

    private lateinit var tvProgreso: TextView
    private lateinit var clouse: ImageView
    private lateinit var pista: TextView
    private var startTime: Long = 0

    // Nuevo: Container para los intentos
    private lateinit var attemptsContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_adivina_palabra)

        clueTextView = findViewById(R.id.clueTextView)
        guessEditText = findViewById(R.id.guessEditText)
        submitGuessButton = findViewById(R.id.submitGuessButton)
        feedbackTextView = findViewById(R.id.feedbackTextView)
        progressBar = findViewById(R.id.progressBar)
        btSiguiente = findViewById(R.id.btnSiguiente)
        letterButtonsLayout = findViewById(R.id.letterButtonsLayout)
        tvProgreso = findViewById(R.id.tvProgreso)
        clouse = findViewById(R.id.clouse)
        pista = findViewById(R.id.pista)

        tvPuntaje = findViewById(R.id.tvPuntaje)
        tvPuntajeFinal = findViewById(R.id.tvPuntajeFinal) // Inicializa el TextView para el puntaje final
        imageViewEstrellas = findViewById(R.id.imageViewEstrellas)
        imagenResultado = findViewById(R.id.imagenResultado)

        // Nuevo: Inicializar container para los intentos
        attemptsContainer = findViewById(R.id.attemptsContainer)

        guessEditText.isEnabled = false
        submitGuessButton.isEnabled = false
        btSiguiente.visibility = View.GONE

        initializeDatabase()

        idLeccion = intent.getIntExtra("idLeccion", -1)
        restoreGameState(savedInstanceState)
        Log.d("AdivinaPalabraActivity", "startTime initialized: $startTime")

        if (idLeccion != -1) {
            if (savedInstanceState == null) {
                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            leccionDao.updateRespuestasSeleccionadas(idLeccion, "")
                        }
                        cargarLeccion(idLeccion)
                    } catch (error: Exception) {
                        Log.e("AdivinaPalabraActivity", "Error al iniciar la lección", error)
                        showLoadError("No se pudo iniciar esta lección. Inténtalo de nuevo.")
                    }
                }
            } else {
                cargarLeccion(idLeccion)
            }
        } else {
            showLoadError("No se encontró el ID de la lección")
        }

        submitGuessButton.setOnClickListener {
            checkGuess()
        }

        btSiguiente.setOnClickListener {
            saveAnswerAndContinue()
        }

        // Dentro de onCreate en tu actividad
        val clouseImageView: ImageView = findViewById(R.id.clouse)
        clouseImageView.setOnClickListener {
            finish() // Cierra la actividad actual
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_QUESTION_INDEX, currentQuestionIndex)
        outState.putInt(STATE_SCORE, score)
        outState.putInt(STATE_ATTEMPTS_REMAINING, attemptsRemaining)
        outState.putStringArrayList(STATE_CURRENT_ATTEMPTS, ArrayList(currentAttempts))
        outState.putString(STATE_LATEST_GUESS, latestGuess)
        outState.putString(STATE_DRAFT_GUESS, guessEditText.text?.toString().orEmpty())
        outState.putBoolean(STATE_QUESTION_FINISHED, isQuestionFinished)
        outState.putBoolean(STATE_ANSWER_CORRECT, isCurrentAnswerCorrect)
        outState.putLong(STATE_START_TIME, startTime)
    }

    private fun restoreGameState(savedInstanceState: Bundle?) {
        isRestoringGame = savedInstanceState != null
        currentQuestionIndex = savedInstanceState?.getInt(STATE_QUESTION_INDEX) ?: 0
        score = savedInstanceState?.getInt(STATE_SCORE) ?: 0
        attemptsRemaining = savedInstanceState?.getInt(
            STATE_ATTEMPTS_REMAINING,
            MAX_ATTEMPTS
        ) ?: MAX_ATTEMPTS
        currentAttempts.clear()
        currentAttempts.addAll(
            savedInstanceState?.getStringArrayList(STATE_CURRENT_ATTEMPTS).orEmpty()
        )
        latestGuess = savedInstanceState?.getString(STATE_LATEST_GUESS).orEmpty()
        draftGuess = savedInstanceState?.getString(STATE_DRAFT_GUESS).orEmpty()
        isQuestionFinished = savedInstanceState?.getBoolean(STATE_QUESTION_FINISHED) ?: false
        isCurrentAnswerCorrect = savedInstanceState?.getBoolean(STATE_ANSWER_CORRECT) ?: false
        startTime = savedInstanceState?.getLong(STATE_START_TIME) ?: System.currentTimeMillis()
        tvPuntaje.text = "Puntaje: $score"
    }

    private fun cargarLeccion(lessonId: Int) {
        Log.d("AdivinaPalabraActivity", "Iniciando carga de lección para lessonId: $lessonId")

        lifecycleScope.launch {
            try {
                val loadedQuestions = withContext(Dispatchers.IO) {
                    val jsonFrases = leccionDao.getJsonByLessonId(lessonId)
                    if (jsonFrases.isBlank()) {
                        throw IllegalStateException("La lección no contiene preguntas.")
                    }

                    val parsedQuestions = Gson().fromJson(
                        jsonFrases,
                        Array<AdivinaJson>::class.java
                    ) ?: emptyArray()

                    parsedQuestions.toList().also { questions ->
                        if (questions.isEmpty() || questions.any { it.oneword.isBlank() }) {
                            throw IllegalStateException("La lección contiene preguntas inválidas.")
                        }
                    }
                }

                frases = loadedQuestions
                totalPreguntas = frases.size
                currentQuestionIndex = currentQuestionIndex.coerceIn(0, frases.lastIndex)
                showCurrentQuestion(resetQuestionState = !isRestoringGame)
                isRestoringGame = false
            } catch (error: Exception) {
                Log.e("AdivinaPalabraActivity", "Error al cargar la lección", error)
                showLoadError("No se pudo cargar esta lección. Inténtalo de nuevo.")
            }
        }
    }

    private fun initializeDatabase() {
        val db = AppDatabase.getDatabase(applicationContext) // Usa el método getDatabase
        leccionDao = db.leccionDao() // Inicializa leccionDao
    }

    private fun initializeLetterButtons(length: Int) {
        // Limpia los botones anteriores
        letterButtonsLayout.removeAllViews()

        for (i in 0 until length) {
            val button = Button(this).apply {
                text = "?" // Inicializa el texto del botón, puedes cambiarlo más tarde
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = false
                isFocusable = false
            }
            letterButtonsLayout.addView(button)
        }
    }

    private fun showCurrentQuestion(resetQuestionState: Boolean) {
        if (resetQuestionState) {
            attemptsRemaining = MAX_ATTEMPTS
            currentAttempts.clear()
            latestGuess = ""
            draftGuess = ""
            isQuestionFinished = false
            isCurrentAnswerCorrect = false
        }

        val question = frases[currentQuestionIndex]
        val correctAnswer = question.oneword.trim()

        clueTextView.text = question.clue
        attemptsContainer.removeAllViews()
        initializeLetterButtons(correctAnswer.length)

        currentAttempts.forEach { attempt ->
            val statuses = WordGuessEvaluator.evaluate(attempt, correctAnswer)
            createAttemptView(attempt, statuses)
            updateLetterHints(attempt, statuses)
        }

        tvPuntaje.text = "Puntaje: $score"
        tvProgreso.text = "Pregunta ${currentQuestionIndex + 1} de $totalPreguntas"
        progressBar.progress = (currentQuestionIndex * 100) / totalPreguntas

        guessEditText.setText(if (isQuestionFinished) latestGuess else draftGuess)
        guessEditText.isEnabled = !isQuestionFinished
        submitGuessButton.isEnabled = !isQuestionFinished
        btSiguiente.visibility = if (isQuestionFinished) View.VISIBLE else View.GONE
        btSiguiente.isEnabled = isQuestionFinished

        feedbackTextView.text = when {
            isCurrentAnswerCorrect -> "¡Correcto!"
            isQuestionFinished -> "Has agotado tus intentos. La palabra era \"$correctAnswer\""
            currentAttempts.isNotEmpty() -> "Intenta de nuevo, te quedan $attemptsRemaining intentos."
            else -> ""
        }

        if (isQuestionFinished && !isCurrentAnswerCorrect) {
            revealAnswer(correctAnswer)
        }
    }

    private fun checkGuess() {
        if (frases.isEmpty() || currentQuestionIndex !in frases.indices || isQuestionFinished) {
            return
        }

        val userGuess = guessEditText.text.toString().trim()
        val correctAnswer = frases[currentQuestionIndex].oneword.trim()

        // Validar que el usuario ingresó algo
        if (userGuess.isEmpty()) {
            Toast.makeText(this, "Por favor ingresa una palabra", Toast.LENGTH_SHORT).show()
            return
        }

        // Asegúrate de que la longitud de userGuess sea igual a la longitud de correctAnswer
        if (userGuess.length != correctAnswer.length) {
            Toast.makeText(this, "La palabra debe tener ${correctAnswer.length} letras.", Toast.LENGTH_SHORT).show()
            return
        }

        val statuses = WordGuessEvaluator.evaluate(userGuess, correctAnswer)
        currentAttempts.add(userGuess)
        latestGuess = userGuess
        createAttemptView(userGuess, statuses)
        updateLetterHints(userGuess, statuses)

        if (userGuess.equals(correctAnswer, ignoreCase = true)) {
            feedbackTextView.text = "¡Correcto!"
            guessEditText.isEnabled = false
            submitGuessButton.isEnabled = false
            isQuestionFinished = true
            isCurrentAnswerCorrect = true

            score++
            tvPuntaje.text = "Puntaje: $score"
        } else {
            attemptsRemaining--

            if (attemptsRemaining <= 0) {
                guessEditText.isEnabled = false
                submitGuessButton.isEnabled = false
                feedbackTextView.text = "Has agotado tus intentos. La palabra era \"$correctAnswer\""
                isQuestionFinished = true
                revealAnswer(correctAnswer)
            } else {
                feedbackTextView.text = "Intenta de nuevo, te quedan $attemptsRemaining intentos."
                draftGuess = ""
                guessEditText.text.clear()
            }
        }

        if (isQuestionFinished) {
            btSiguiente.visibility = View.VISIBLE
            btSiguiente.isEnabled = true
        }
    }

    private fun createAttemptView(userGuess: String, statuses: List<LetterStatus>) {
        // Crear un LinearLayout horizontal para este intento
        val attemptLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8, 0, 8)
            }
        }

        // Crear botones para cada letra del intento
        for (i in statuses.indices) {
            val letterButton = Button(this).apply {
                text = userGuess.getOrNull(i)?.toString()?.uppercase() ?: ""
                layoutParams = LinearLayout.LayoutParams(0, 120, 1f).apply {
                    setMargins(4, 0, 4, 0)
                }
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD

                val backgroundColor = when (statuses[i]) {
                    LetterStatus.CORRECT -> {
                        ContextCompat.getColor(this@AdivinaPalabraActivity, R.color.basicoColor)
                    }
                    LetterStatus.PRESENT -> {
                        ContextCompat.getColor(this@AdivinaPalabraActivity, R.color.intermedioColor)
                    }
                    LetterStatus.ABSENT -> {
                        Color.GRAY
                    }
                }

                setBackgroundColor(backgroundColor)
                setTextColor(Color.WHITE)
                isClickable = false
                isFocusable = false
            }
            attemptLayout.addView(letterButton)
        }

        // Agregar el intento al container
        attemptsContainer.addView(attemptLayout)

        // Hacer scroll hacia abajo para mostrar el último intento
        val scrollView = findViewById<ScrollView>(R.id.scrollView)
        scrollView?.post {
            scrollView.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    private fun updateLetterHints(userGuess: String, statuses: List<LetterStatus>) {
        statuses.forEachIndexed { index, status ->
            if (status == LetterStatus.CORRECT) {
                (letterButtonsLayout.getChildAt(index) as? Button)?.text =
                    userGuess[index].uppercaseChar().toString()
            }
        }
    }

    private fun revealAnswer(correctAnswer: String) {
        correctAnswer.forEachIndexed { index, letter ->
            (letterButtonsLayout.getChildAt(index) as? Button)?.text =
                letter.uppercaseChar().toString()
        }
    }

    private fun saveAnswerAndContinue() {
        if (!isQuestionFinished || idLeccion == -1) return

        btSiguiente.isEnabled = false
        val answerToSave = latestGuess.ifBlank { "sin respuesta" }
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    leccionDao.agregarRespuestasSeleccionadas(idLeccion, answerToSave)
                }
                nextQuestion()
            } catch (error: Exception) {
                Log.e("AdivinaPalabraActivity", "Error al guardar la respuesta", error)
                btSiguiente.isEnabled = true
                Toast.makeText(
                    this@AdivinaPalabraActivity,
                    "No se pudo guardar la respuesta. Inténtalo nuevamente.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun nextQuestion() {
        actualizarProgreso(currentQuestionIndex + 1)

        if (currentQuestionIndex < frases.size - 1) {
            currentQuestionIndex++
            showCurrentQuestion(resetQuestionState = true)
        } else {
            // Ocultar elementos del juego
            clueTextView.visibility = View.GONE
            guessEditText.visibility = View.GONE
            submitGuessButton.visibility = View.GONE
            feedbackTextView.visibility = View.GONE
            progressBar.visibility = View.GONE
            btSiguiente.visibility = View.GONE
            letterButtonsLayout.visibility = View.GONE
            tvProgreso.visibility = View.GONE
            tvPuntaje.visibility = View.GONE
            clouse.visibility = View.GONE
            pista.visibility = View.GONE
            attemptsContainer.visibility = View.GONE

            mostrarPuntajeFinal()
            actualizarLeccion(score)
        }
    }

    private fun actualizarLeccion(puntajeFinal: Int) {
        // Log to confirm startTime
        Log.d("ActualizarLeccion", "startTime at call: $startTime")

        // Calcular el puntaje sobre 10 basado en la proporción de respuestas correctas
        val puntajeEnvio = if (totalPreguntas > 0) {
            ((puntajeFinal.toFloat() / totalPreguntas.toFloat()) * 10).toInt()
        } else {
            0
        }

        Log.d("ActualizarLeccion", "Total preguntas: $totalPreguntas, Respuestas correctas: $puntajeFinal, Puntaje enviado: $puntajeEnvio")

        val estadoFinal = true
        val endTime = System.currentTimeMillis()
        val duration = endTime - startTime

        lifecycleScope.launch(Dispatchers.IO) {
            val leccionDao = AppDatabase.getDatabase(applicationContext).leccionDao()

            leccionDao.updateLessonDurationAndCompletionDate(idLeccion, duration, endTime, startTime)
            leccionDao.updateLeccion(idLeccion, estadoFinal, puntajeEnvio)

            Log.d("GuardarDuracionLeccion", "Duración: $duration ms, Tiempo de finalización: $endTime ms, Tiempo de inicio: $startTime ms")
            Log.d("ActualizarLeccion", "Lección actualizada: ID = $idLeccion, Puntaje = $puntajeEnvio, Estado = $estadoFinal")
        }
    }

    private fun actualizarProgreso(completedQuestions: Int) {
        if (totalPreguntas <= 0) return

        val progreso = (completedQuestions.coerceAtMost(totalPreguntas) * 100) / totalPreguntas

        val animator = ObjectAnimator.ofInt(progressBar, "progress", progressBar.progress, progreso)
        animator.duration = 500
        animator.interpolator = DecelerateInterpolator()
        animator.start()
    }

    private fun showLoadError(message: String) {
        guessEditText.isEnabled = false
        submitGuessButton.isEnabled = false
        btSiguiente.visibility = View.GONE
        feedbackTextView.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun mostrarPuntajeFinal() {
        tvPuntajeFinal.visibility = View.VISIBLE
        imagenResultado.visibility = View.VISIBLE
        tvPuntajeFinal.alpha = 0f
        tvPuntajeFinal.text = "Puntaje Final: 0"

        val startValue = 0
        val endValue = score

        val animator = ValueAnimator.ofInt(startValue, endValue)
        animator.duration = 2000
        animator.addUpdateListener { animation ->
            val animatedValue = animation.animatedValue as Int
            tvPuntajeFinal.text = "Puntaje Final: $animatedValue"
        }
        animator.start()

        tvPuntajeFinal.animate()
            .alpha(1f)
            .setDuration(1000)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .start()

        val estrellas = calcularEstrellas()
        mostrarEstrellas(estrellas)

        Handler(Looper.getMainLooper()).postDelayed({
            finish()
        }, 5000)
    }

    private fun mostrarEstrellas(estrellas: Int) {
        when (estrellas) {
            3 -> {
                imageViewEstrellas.setImageResource(R.drawable.estrella3)
                val imagenResultado: ImageView = findViewById(R.id.imagenResultado)
                imagenResultado.setImageResource(R.drawable.excelente)
            }
            2 -> {
                imageViewEstrellas.setImageResource(R.drawable.estrella2)
                imagenResultado.setImageResource(R.drawable.excelente)
            }
            1 -> {
                imageViewEstrellas.setImageResource(R.drawable.estrella1)
                imagenResultado.setImageResource(R.drawable.excelente)
            }
            0 -> {
                imageViewEstrellas.setImageResource(R.drawable.vuelveintentar)
                imagenResultado.setImageResource(R.drawable.losentimos)
            }
        }

        imageViewEstrellas.alpha = 0f
        imageViewEstrellas.visibility = View.VISIBLE
        imageViewEstrellas.animate()
            .alpha(1f)
            .setDuration(500)
            .start()
    }

    private fun calcularEstrellas(): Int {
        val porcentajeAciertos = if (totalPreguntas > 0) {
            (score.toFloat() / totalPreguntas.toFloat()) * 100
        } else {
            0f
        }

        return when {
            porcentajeAciertos >= 80 -> 3
            porcentajeAciertos >= 60 -> 2
            porcentajeAciertos >= 40 -> 1
            else -> 0
        }
    }

    companion object {
        private const val MAX_ATTEMPTS = 10
        private const val STATE_QUESTION_INDEX = "question_index"
        private const val STATE_SCORE = "score"
        private const val STATE_ATTEMPTS_REMAINING = "attempts_remaining"
        private const val STATE_CURRENT_ATTEMPTS = "current_attempts"
        private const val STATE_LATEST_GUESS = "latest_guess"
        private const val STATE_DRAFT_GUESS = "draft_guess"
        private const val STATE_QUESTION_FINISHED = "question_finished"
        private const val STATE_ANSWER_CORRECT = "answer_correct"
        private const val STATE_START_TIME = "start_time"
    }
}
