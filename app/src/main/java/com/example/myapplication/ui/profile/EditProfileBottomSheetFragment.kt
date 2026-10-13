package com.example.myapplication.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.activityViewModels
import com.example.myapplication.R
import com.example.myapplication.databinding.BottomSheetEditProfileBinding
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.snackbar.Snackbar

/**
 * Modal deslizable para editar los datos personales, biométricos y de contacto
 * del usuario en GymSync.
 */
class EditProfileBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetEditProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetEditProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupGoalsDropdown()
        populateCurrentData()
        setupSaveButton()
    }

    /**
     * Configura el selector desplegable con los objetivos fitness sugeridos.
     */
    private fun setupGoalsDropdown() {
        val goals = arrayOf(
            "Ganar masa muscular",
            "Pérdida de grasa / Definición",
            "Aumento de fuerza",
            "Resistencia aeróbica",
            "Salud y mantenimiento"
        )
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, goals)
        binding.actvFitnessGoal.setAdapter(adapter)
    }

    /**
     * Precarga los campos del formulario con los datos actuales del perfil.
     */
    private fun populateCurrentData() {
        val currentProfile = viewModel.userProfile.value

        // Nombre
        val currentName = currentProfile?.displayName?.ifEmpty { null } ?: viewModel.userFullName
        binding.etName.setText(currentName)

        // Peso y Estatura (solo si son mayores a 0)
        currentProfile?.let { profile ->
            if (profile.weight > 0) {
                binding.etWeight.setText(profile.weight.toString())
            }
            if (profile.height > 0) {
                binding.etHeight.setText(profile.height.toString())
            }
            if (profile.fitnessGoal.isNotEmpty()) {
                binding.actvFitnessGoal.setText(profile.fitnessGoal, false)
            }
            if (profile.emergencyContact.isNotEmpty()) {
                binding.etEmergencyContact.setText(profile.emergencyContact)
            }
        }
    }

    /**
     * Valida el formulario y despacha la actualización a través del ViewModel.
     */
    private fun setupSaveButton() {
        binding.btnSave.setOnClickListener {
            val name = binding.etName.text?.toString()?.trim() ?: ""
            val weightStr = binding.etWeight.text?.toString()?.trim() ?: ""
            val heightStr = binding.etHeight.text?.toString()?.trim() ?: ""
            val goal = binding.actvFitnessGoal.text?.toString()?.trim() ?: ""
            val emergency = binding.etEmergencyContact.text?.toString()?.trim() ?: ""

            // Validación de Nombre
            if (name.isEmpty()) {
                binding.tilName.error = getString(R.string.error_empty_name)
                return@setOnClickListener
            } else {
                binding.tilName.error = null
            }

            // Conversión y validación de Peso
            val weight = if (weightStr.isNotEmpty()) {
                val parsed = weightStr.toDoubleOrNull()
                if (parsed == null || parsed <= 0 || parsed > 500) {
                    binding.tilWeight.error = getString(R.string.error_invalid_weight)
                    return@setOnClickListener
                }
                binding.tilWeight.error = null
                parsed
            } else {
                binding.tilWeight.error = null
                0.0
            }

            // Conversión y validación de Estatura
            val height = if (heightStr.isNotEmpty()) {
                val parsed = heightStr.toDoubleOrNull()
                if (parsed == null || parsed <= 0 || parsed > 300) {
                    binding.tilHeight.error = getString(R.string.error_invalid_height)
                    return@setOnClickListener
                }
                binding.tilHeight.error = null
                parsed
            } else {
                binding.tilHeight.error = null
                0.0
            }

            // Mostrar estado de carga en el botón
            setLoading(true)

            viewModel.updateProfileDetails(
                displayName = name,
                weight = weight,
                height = height,
                fitnessGoal = goal,
                emergencyContact = emergency
            ) { success, errorMsg ->
                setLoading(false)
                if (success) {
                    activity?.let { act ->
                        Snackbar.make(
                            act.findViewById(android.R.id.content),
                            getString(R.string.profile_updated_success),
                            Snackbar.LENGTH_SHORT
                        ).setBackgroundTint(act.getColor(R.color.gym_blue))
                         .setTextColor(act.getColor(R.color.white))
                         .show()
                    }
                    dismiss()
                } else {
                    activity?.let { act ->
                        Snackbar.make(
                            binding.root,
                            errorMsg ?: getString(R.string.error_saving_profile),
                            Snackbar.LENGTH_LONG
                        ).setBackgroundTint(act.getColor(R.color.gym_red))
                         .setTextColor(act.getColor(R.color.white))
                         .show()
                    }
                }
            }
        }
    }

    /**
     * Alterna la visualización del spinner de progreso y habilita/deshabilita controles.
     */
    private fun setLoading(isLoading: Boolean) {
        if (isLoading) {
            binding.btnSave.isEnabled = false
            binding.btnSave.text = ""
            binding.progressBar.visibility = View.VISIBLE
        } else {
            binding.btnSave.isEnabled = true
            binding.btnSave.text = getString(R.string.btn_save_changes)
            binding.progressBar.visibility = View.GONE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "EditProfileBottomSheet"
    }
}
