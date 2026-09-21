package com.example.myapplication.ui.assistant

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.FragmentAssistantBottomSheetBinding
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.util.CalendarHelper
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * BottomSheet del Asistente de IA — GymSync.
 *
 * Flujo real con function calling:
 * 1. Usuario habla o toca un chip
 * 2. Gemini analiza la intención
 * 3. Si es una acción (reservar, cancelar, etc.), Gemini llama una función
 * 4. La app ejecuta la función (Firestore + local) y devuelve el resultado
 * 5. Gemini genera una respuesta natural con el resultado
 * 6. TTS lee la respuesta
 * 7. Si fue una reserva, ofrece agregar al calendario
 */
class AssistantBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: FragmentAssistantBottomSheetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    // IA
    private val geminiService = GeminiAssistantService()

    // Voz
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    // Animación
    private var pulseAnimator: AnimatorSet? = null
    private var isListening = false
    private var isProcessing = false

    // Permiso de micrófono
    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            Toast.makeText(
                requireContext(),
                getString(R.string.assistant_permission_needed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ── Lifecycle ────────────────────────────────────────────────

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(
                com.google.android.material.R.id.design_bottom_sheet
            )
            bottomSheet?.let {
                it.setBackgroundResource(R.drawable.bg_bottom_sheet)
                val behavior = BottomSheetBehavior.from(it)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAssistantBottomSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initTts()
        setupGreeting()
        setupMicButton()
        setupSuggestionChips()
        setupCloseButton()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        stopPulseAnimation()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        _binding = null
    }

    // ── Inicialización ──────────────────────────────────────────

    private fun initTts() {
        tts = TextToSpeech(requireContext()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("es", "MX")
                isTtsReady = true
            }
        }
    }

    private fun setupGreeting() {
        binding.tvAssistantStatus.text =
            getString(R.string.assistant_greeting, viewModel.userName)
    }

    // ── Micrófono ───────────────────────────────────────────────

    private fun setupMicButton() {
        binding.micContainer.setOnClickListener {
            if (!isListening && !isProcessing) {
                checkMicPermissionAndListen()
            }
        }
    }

    private fun checkMicPermissionAndListen() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED -> {
                startListening()
            }
            else -> {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(requireContext())) {
            Toast.makeText(
                requireContext(),
                getString(R.string.assistant_error_mic),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        isListening = true
        hideResponse()
        binding.tvUserMessage.visibility = View.GONE
        binding.progressThinking.visibility = View.GONE

        binding.tvAssistantStatus.text = getString(R.string.assistant_listening)
        binding.tvAssistantHint.text = getString(R.string.assistant_listening_hint)
        startPulseAnimation()

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(requireContext())

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                stopPulseAnimation()
                isListening = false
            }

            override fun onError(error: Int) {
                stopPulseAnimation()
                isListening = false
                resetStatusText()

                val errorMsg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        getString(R.string.assistant_error_no_speech)
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        getString(R.string.assistant_error_connection)
                    else ->
                        getString(R.string.assistant_error_mic)
                }
                showResponse(errorMsg)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull()

                if (spokenText.isNullOrBlank()) {
                    resetStatusText()
                    showResponse(getString(R.string.assistant_error_no_speech))
                    return
                }

                showUserMessage(spokenText)
                sendToGemini(spokenText)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer?.startListening(intent)
    }

    // ── Gemini IA con Function Calling ──────────────────────────

    /**
     * Envía texto a Gemini con soporte para function calling.
     *
     * Cuando Gemini decide ejecutar una función (ej: reservar clase),
     * se ejecuta localmente y el resultado se envía de vuelta para
     * que Gemini genere una respuesta natural.
     */
    private fun sendToGemini(userText: String) {
        isProcessing = true
        binding.tvAssistantStatus.text = getString(R.string.assistant_thinking)
        binding.tvAssistantHint.text = ""
        binding.progressThinking.visibility = View.VISIBLE
        hideResponse()

        viewLifecycleOwner.lifecycleScope.launch {
            val response = geminiService.sendMessage(userText) { functionName, args ->
                // Ejecutar función localmente
                executeFunctionCall(functionName, args)
            }

            if (_binding == null) return@launch

            isProcessing = false
            binding.progressThinking.visibility = View.GONE
            resetStatusText()
            showResponse(response)
            speakResponse(response)

            // Si hubo una reserva exitosa, ofrecer Calendar
            viewModel.lastReservedClass.value?.let { gymClass ->
                offerCalendarIntent(gymClass)
                viewModel.clearLastReservedClass()
            }
        }
    }

    /**
     * Ejecuta una función solicitada por Gemini.
     * Retorna un Map con el resultado para enviar de vuelta a Gemini.
     */
    private suspend fun executeFunctionCall(
        functionName: String,
        args: Map<String, String?>
    ): Map<String, Any?> {
        return when (functionName) {
            "reserveClass" -> {
                val className = args["className"] ?: return mapOf("error" to "Nombre de clase no especificado")
                val result = viewModel.reserveClassByName(className)
                if (result != null) {
                    mapOf(
                        "success" to true,
                        "className" to result.name,
                        "schedule" to result.schedule,
                        "instructor" to result.instructor
                    )
                } else {
                    // Verificar si ya está reservada o no existe
                    val allClasses = viewModel.gymClasses.value ?: emptyList()
                    val matchedClass = allClasses.find { it.name.equals(className, ignoreCase = true) }
                    when {
                        matchedClass == null -> mapOf("error" to "No existe una clase llamada '$className'. Las clases disponibles son: ${allClasses.joinToString(", ") { it.name }}")
                        matchedClass.isReserved -> mapOf("error" to "La clase ${matchedClass.name} ya está reservada")
                        matchedClass.availableSlots <= 0 -> mapOf("error" to "La clase ${matchedClass.name} no tiene cupos disponibles")
                        else -> mapOf("error" to "No se pudo reservar la clase")
                    }
                }
            }

            "cancelReservation" -> {
                val className = args["className"] ?: return mapOf("error" to "Nombre de clase no especificado")
                val success = viewModel.cancelReservationByName(className)
                if (success) {
                    mapOf("success" to true, "className" to className)
                } else {
                    mapOf("error" to "No tienes una reserva activa de $className")
                }
            }

            "listReservations" -> {
                val summary = viewModel.getReservationsSummary()
                mapOf("reservations" to summary)
            }

            "listAvailableClasses" -> {
                val summary = viewModel.getAvailableClassesSummary()
                mapOf("classes" to summary)
            }

            else -> mapOf("error" to "Función desconocida: $functionName")
        }
    }

    // ── Calendar Intent ─────────────────────────────────────────

    /**
     * Ofrece agregar la clase reservada al calendario del dispositivo.
     */
    private fun offerCalendarIntent(gymClass: GymClass) {
        if (_binding == null || !isAdded) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.calendar_added_title))
            .setMessage(getString(R.string.calendar_added_message, gymClass.name))
            .setPositiveButton(getString(R.string.calendar_btn_yes)) { _, _ ->
                openCalendar(gymClass)
            }
            .setNegativeButton(getString(R.string.calendar_btn_no), null)
            .show()
    }

    private fun openCalendar(gymClass: GymClass) {
        try {
            val intent = CalendarHelper.createClassCalendarIntent(
                className = gymClass.name,
                instructor = gymClass.instructor,
                schedule = gymClass.schedule
            )
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                requireContext(),
                getString(R.string.calendar_no_app),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ── TTS ─────────────────────────────────────────────────────

    private fun speakResponse(text: String) {
        if (isTtsReady) {
            binding.tvAssistantStatus.text = getString(R.string.assistant_speaking)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "gemini_response")
        }
    }

    // ── Chips de Sugerencias ────────────────────────────────────

    private fun setupSuggestionChips() {
        binding.chipReserveYoga.setOnClickListener {
            if (!isProcessing) sendChipToGemini(getString(R.string.suggestion_reserve_yoga))
        }

        binding.chipCancelCrossfit.setOnClickListener {
            if (!isProcessing) sendChipToGemini(getString(R.string.suggestion_cancel_crossfit))
        }

        binding.chipMembership.setOnClickListener {
            if (!isProcessing) sendChipToGemini(getString(R.string.suggestion_membership))
        }

        binding.chipTodayClasses.setOnClickListener {
            if (!isProcessing) sendChipToGemini(getString(R.string.suggestion_today_classes))
        }
    }

    private fun sendChipToGemini(chipText: String) {
        showUserMessage(chipText)
        sendToGemini(chipText)
    }

    // ── UI Helpers ──────────────────────────────────────────────

    private fun showUserMessage(text: String) {
        binding.tvUserMessage.text = getString(R.string.assistant_user_said, text)
        binding.tvUserMessage.visibility = View.VISIBLE
    }

    private fun showResponse(text: String) {
        binding.tvResponse.text = text
        binding.responseCard.apply {
            alpha = 0f
            visibility = View.VISIBLE
            animate().alpha(1f).setDuration(300).start()
        }
    }

    private fun hideResponse() {
        binding.responseCard.visibility = View.GONE
    }

    private fun resetStatusText() {
        binding.tvAssistantStatus.text =
            getString(R.string.assistant_greeting, viewModel.userName)
        binding.tvAssistantHint.text = getString(R.string.assistant_hint)
    }

    private fun setupCloseButton() {
        binding.btnCloseSheet.setOnClickListener {
            dismiss()
        }
    }

    // ── Animación de Pulso ──────────────────────────────────────

    private fun startPulseAnimation() {
        binding.pulseRing.visibility = View.VISIBLE

        val scaleX = ObjectAnimator.ofFloat(binding.pulseRing, "scaleX", 0.8f, 1.3f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val scaleY = ObjectAnimator.ofFloat(binding.pulseRing, "scaleY", 0.8f, 1.3f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val alpha = ObjectAnimator.ofFloat(binding.pulseRing, "alpha", 0.6f, 0f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }

        pulseAnimator = AnimatorSet().apply {
            playTogether(scaleX, scaleY, alpha)
            duration = 1000
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun stopPulseAnimation() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        if (_binding != null) {
            binding.pulseRing.alpha = 0f
            binding.pulseRing.scaleX = 1f
            binding.pulseRing.scaleY = 1f
        }
    }
}
