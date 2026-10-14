package com.example.myapplication.ui.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.activityViewModels
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.BottomSheetAddEditClassBinding
import com.example.myapplication.utils.DateFormatter
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

/**
 * BottomSheet para la creación y edición de clases en el catálogo de GymSync.
 * Incorpora selectores nativos de fecha y hora para generar cadenas ISO-8601 UTC estrictas.
 */
class AddEditClassBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetAddEditClassBinding? = null
    private val binding get() = _binding!!

    private val adminViewModel: AdminViewModel by activityViewModels()

    private var editingClassId: Int? = null
    private var selectedStartTimeIso: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetAddEditClassBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        arguments?.let { args ->
            if (args.containsKey(ARG_CLASS_ID)) {
                editingClassId = args.getInt(ARG_CLASS_ID)
                val name = args.getString(ARG_CLASS_NAME, "")
                val instructor = args.getString(ARG_CLASS_INSTRUCTOR, "")
                val slots = args.getInt(ARG_CLASS_SLOTS, 15)
                val startTime = args.getString(ARG_CLASS_START_TIME, "")

                binding.tvBottomSheetTitle.text = getString(R.string.title_edit_class)
                binding.etClassName.setText(name)
                binding.etClassInstructor.setText(instructor)
                binding.etClassSlots.setText(slots.toString())

                if (startTime.isNotEmpty()) {
                    selectedStartTimeIso = startTime
                    binding.btnPickDateTime.text = DateFormatter.formatToDayTime(startTime)
                }
            } else {
                binding.tvBottomSheetTitle.text = getString(R.string.title_add_class)
            }
        }

        setupDateTimePicker()
        setupSaveButton()
    }

    private fun setupDateTimePicker() {
        binding.btnPickDateTime.setOnClickListener {
            val calendar = Calendar.getInstance()

            // Si ya hay una fecha ISO seleccionada, inicializar el selector con ella
            if (selectedStartTimeIso.isNotEmpty()) {
                try {
                    val zdt = ZonedDateTime.parse(selectedStartTimeIso)
                    calendar.set(Calendar.YEAR, zdt.year)
                    calendar.set(Calendar.MONTH, zdt.monthValue - 1)
                    calendar.set(Calendar.DAY_OF_MONTH, zdt.dayOfMonth)
                    calendar.set(Calendar.HOUR_OF_DAY, zdt.hour)
                    calendar.set(Calendar.MINUTE, zdt.minute)
                } catch (_: Exception) {
                    // Mantener momento actual
                }
            }

            val datePickerDialog = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    // Tras elegir la fecha, abrir inmediatamente el selector de hora
                    val timePickerDialog = TimePickerDialog(
                        requireContext(),
                        { _, hourOfDay, minute ->
                            val localDate = LocalDate.of(year, month + 1, dayOfMonth)
                            val localTime = LocalTime.of(hourOfDay, minute, 0)
                            val zonedDateTime = ZonedDateTime.of(localDate, localTime, ZoneId.systemDefault())

                            // Formatear a ISO-8601 UTC estricto
                            selectedStartTimeIso = zonedDateTime.toInstant().toString()
                            binding.btnPickDateTime.text = DateFormatter.formatToDayTime(selectedStartTimeIso)
                        },
                        calendar.get(Calendar.HOUR_OF_DAY),
                        calendar.get(Calendar.MINUTE),
                        false
                    )
                    timePickerDialog.show()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )

            // Evitar seleccionar fechas pasadas
            datePickerDialog.datePicker.minDate = System.currentTimeMillis() - 1000
            datePickerDialog.show()
        }
    }

    private fun setupSaveButton() {
        binding.btnSaveClass.setOnClickListener {
            val name = binding.etClassName.text?.toString()?.trim() ?: ""
            val instructor = binding.etClassInstructor.text?.toString()?.trim() ?: ""
            val slotsStr = binding.etClassSlots.text?.toString()?.trim() ?: ""

            if (name.isEmpty()) {
                binding.tilClassName.error = getString(R.string.error_empty_class_name)
                return@setOnClickListener
            }
            binding.tilClassName.error = null

            if (instructor.isEmpty()) {
                binding.tilClassInstructor.error = getString(R.string.error_empty_instructor)
                return@setOnClickListener
            }
            binding.tilClassInstructor.error = null

            val slots = slotsStr.toIntOrNull()
            if (slots == null || slots <= 0) {
                binding.tilClassSlots.error = getString(R.string.error_invalid_slots)
                return@setOnClickListener
            }
            binding.tilClassSlots.error = null

            if (selectedStartTimeIso.isEmpty()) {
                Toast.makeText(requireContext(), getString(R.string.error_select_datetime), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Mostrar estado de carga y deshabilitar botón
            binding.progressSaveClass.visibility = View.VISIBLE
            binding.btnSaveClass.isEnabled = false

            adminViewModel.saveClass(
                name = name,
                instructor = instructor,
                startTime = selectedStartTimeIso,
                availableSlots = slots,
                existingId = editingClassId
            ) { success, errorMsg ->
                binding.progressSaveClass.visibility = View.GONE
                binding.btnSaveClass.isEnabled = true

                if (success) {
                    Toast.makeText(requireContext(), getString(R.string.class_saved_success), Toast.LENGTH_SHORT).show()
                    dismiss()
                } else {
                    Toast.makeText(requireContext(), errorMsg ?: "Error al guardar", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "AddEditClassBottomSheetFragment"
        private const val ARG_CLASS_ID = "arg_class_id"
        private const val ARG_CLASS_NAME = "arg_class_name"
        private const val ARG_CLASS_INSTRUCTOR = "arg_class_instructor"
        private const val ARG_CLASS_SLOTS = "arg_class_slots"
        private const val ARG_CLASS_START_TIME = "arg_class_start_time"

        /**
         * Crea una nueva instancia del BottomSheet configurado para crear o editar una clase.
         */
        fun newInstance(gymClass: GymClass? = null): AddEditClassBottomSheetFragment {
            val fragment = AddEditClassBottomSheetFragment()
            if (gymClass != null) {
                val args = Bundle().apply {
                    putInt(ARG_CLASS_ID, gymClass.id)
                    putString(ARG_CLASS_NAME, gymClass.name)
                    putString(ARG_CLASS_INSTRUCTOR, gymClass.instructor)
                    putInt(ARG_CLASS_SLOTS, gymClass.availableSlots)
                    putString(ARG_CLASS_START_TIME, gymClass.startTime)
                }
                fragment.arguments = args
            }
            return fragment
        }
    }
}
