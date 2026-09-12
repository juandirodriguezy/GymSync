package com.example.myapplication.ui.assistant

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.fragment.app.activityViewModels
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentAssistantBottomSheetBinding
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.util.Calendar

/**
 * BottomSheet del Asistente de IA.
 *
 * Funcionalidades (todas simuladas para esta fase de frontend):
 * - Micrófono con animación de pulso al "escuchar"
 * - Sugerencias rápidas que ejecutan acciones REALES en el ViewModel
 * - Tarjeta de respuesta simulando una respuesta de IA
 *
 * Comparte el DashboardViewModel para poder reservar/cancelar clases
 * y consultar datos de membresía directamente.
 */
class AssistantBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: FragmentAssistantBottomSheetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    private var pulseAnimator: AnimatorSet? = null
    private var isListening = false
    private val handler = Handler(Looper.getMainLooper())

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
        setupGreeting()
        setupMicButton()
        setupSuggestionChips()
        setupCloseButton()
    }

    /** Muestra el saludo personalizado usando el nombre del ViewModel */
    private fun setupGreeting() {
        binding.tvAssistantStatus.text =
            getString(R.string.assistant_greeting, viewModel.userName)
    }

    /** Configura el botón del micrófono con animación de pulso */
    private fun setupMicButton() {
        binding.micContainer.setOnClickListener {
            if (!isListening) {
                startListening()
            }
        }
    }

    /**
     * Simula el estado de "escucha" del asistente:
     * 1. Inicia animación de pulso
     * 2. Cambia texto a "Escuchando…"
     * 3. Después de 2.5s cambia a "Procesando…"
     * 4. Después de 1s más muestra respuesta simulada
     */
    private fun startListening() {
        isListening = true
        hideResponse()

        // UI: estado escuchando
        binding.tvAssistantStatus.text = getString(R.string.assistant_listening)
        binding.tvAssistantHint.text = getString(R.string.assistant_listening_hint)

        // Iniciar animación de pulso
        startPulseAnimation()

        // Fase 1: "Escuchando…" durante 2.5s
        handler.postDelayed({
            binding.tvAssistantStatus.text = getString(R.string.assistant_processing)
        }, 2500)

        // Fase 2: Mostrar respuesta después de 3.5s total
        handler.postDelayed({
            stopPulseAnimation()
            isListening = false

            showResponse(getString(R.string.assistant_mic_response))
            binding.tvAssistantStatus.text =
                getString(R.string.assistant_greeting, viewModel.userName)
            binding.tvAssistantHint.text = getString(R.string.assistant_hint)
        }, 3500)
    }

    /** Animación de pulso: escala y opacidad del anillo exterior */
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
        binding.pulseRing.alpha = 0f
        binding.pulseRing.scaleX = 1f
        binding.pulseRing.scaleY = 1f
    }

    /**
     * Configura las sugerencias interactivas.
     * Cada chip ejecuta una acción REAL en el ViewModel y muestra
     * la respuesta simulada de la IA.
     */
    private fun setupSuggestionChips() {
        // "Reservar clase de Yoga"
        binding.chipReserveYoga.setOnClickListener {
            val result = viewModel.reserveClass(3) // Yoga es id=3
            val response = if (result.isNotEmpty()) {
                getString(R.string.response_yoga_reserved)
            } else {
                getString(R.string.response_yoga_already)
            }
            showResponse(response)
        }

        // "Cancelar clase de CrossFit"
        binding.chipCancelCrossfit.setOnClickListener {
            val result = viewModel.cancelReservation(2) // CrossFit es id=2
            val response = if (result.isNotEmpty()) {
                getString(R.string.response_crossfit_cancelled)
            } else {
                getString(R.string.response_crossfit_not_reserved)
            }
            showResponse(response)
        }

        // "¿Cuándo vence mi membresía?"
        binding.chipMembership.setOnClickListener {
            val expiry = viewModel.membership.value?.expirationDate ?: "desconocida"
            showResponse(getString(R.string.response_membership, expiry))
        }

        // "¿Qué clases hay hoy?"
        binding.chipTodayClasses.setOnClickListener {
            val todayDay = getTodayDayName()
            val classes = viewModel.gymClasses.value?.filter { todayDay in it.days }

            val response = if (classes.isNullOrEmpty()) {
                getString(R.string.response_no_classes_today)
            } else {
                val classList = classes.joinToString("\n") { gymClass ->
                    val time = gymClass.schedule.substringAfter(" ")
                    "• ${gymClass.name} — $time (${gymClass.instructor})"
                }
                getString(R.string.response_today_classes, classList)
            }
            showResponse(response)
        }
    }

    /** Muestra la tarjeta de respuesta con animación de fade-in */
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

    private fun setupCloseButton() {
        binding.btnCloseSheet.setOnClickListener {
            dismiss()
        }
    }

    /**
     * Retorna el nombre del día actual en formato abreviado
     * que coincide con los datos del ViewModel (Lun, Mar, Mié, etc.)
     */
    private fun getTodayDayName(): String {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Lun"
            Calendar.TUESDAY -> "Mar"
            Calendar.WEDNESDAY -> "Mié"
            Calendar.THURSDAY -> "Jue"
            Calendar.FRIDAY -> "Vie"
            Calendar.SATURDAY -> "Sáb"
            else -> "Dom"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        handler.removeCallbacksAndMessages(null)
        stopPulseAnimation()
        _binding = null
    }
}
