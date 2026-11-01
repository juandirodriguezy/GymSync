package com.example.myapplication.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.myapplication.R
import com.example.myapplication.data.model.BmiCategory
import com.example.myapplication.databinding.FragmentProfileBinding
import com.example.myapplication.ui.auth.LoginActivity
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth

import java.util.Locale

/**
 * Fragment de Perfil de Usuario.
 * Muestra avatar, nombre, email, estadísticas (dinámicas), perfil fitness, membresía y logout.
 * Comparte el ViewModel con las demás pantallas.
 */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUserInfo()
        setupFitnessProfile()
        setupEditProfileButton()
        setupStats()
        setupMembership()
        setupAdminAccess()
        setupLogout()
    }

    private fun setupUserInfo() {
        // Inicializar con fallback inmediato de Auth
        binding.tvProfileName.text = viewModel.userFullName
        binding.tvProfileEmail.text = viewModel.userEmail

        // Observar perfil de Firestore para sincronización reactiva
        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            if (profile != null) {
                if (profile.displayName.isNotEmpty()) {
                    binding.tvProfileName.text = profile.displayName
                }
                if (profile.email.isNotEmpty()) {
                    binding.tvProfileEmail.text = profile.email
                }
            }
        }
    }

    /**
     * Configura y actualiza reactivamente la sección de métricas biométricas,
     * objetivo fitness y contacto de emergencia.
     */
    private fun setupFitnessProfile() {
        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            if (profile != null) {
                // Objetivo
                binding.tvFitnessGoal.text = if (profile.fitnessGoal.isNotBlank()) {
                    profile.fitnessGoal
                } else {
                    getString(R.string.not_specified)
                }

                // Peso
                binding.tvWeight.text = if (profile.weight > 0.0) {
                    "${profile.weight} kg"
                } else {
                    getString(R.string.unregistered)
                }

                // Altura
                binding.tvHeight.text = if (profile.height > 0.0) {
                    "${profile.height.toInt()} cm"
                } else {
                    getString(R.string.unregistered)
                }

                // Cálculo y visualización de IMC
                val bmi = profile.calculateBmi()
                if (bmi != null) {
                    binding.tvBmi.text = String.format(Locale.getDefault(), "%.1f", bmi)
                    val category = when (profile.getBmiCategory()) {
                        BmiCategory.UNDERWEIGHT -> getString(R.string.bmi_underweight)
                        BmiCategory.NORMAL -> getString(R.string.bmi_normal)
                        BmiCategory.OVERWEIGHT -> getString(R.string.bmi_overweight)
                        BmiCategory.OBESITY -> getString(R.string.bmi_obesity)
                        BmiCategory.UNKNOWN -> getString(R.string.label_bmi)
                    }
                    binding.tvBmiCategory.text = getString(R.string.bmi_format, category)
                } else {
                    binding.tvBmi.text = "-"
                    binding.tvBmiCategory.text = getString(R.string.label_bmi)
                }

                // Contacto de emergencia
                binding.tvEmergencyContact.text = if (profile.emergencyContact.isNotBlank()) {
                    profile.emergencyContact
                } else {
                    getString(R.string.not_specified)
                }
            }
        }
    }

    /**
     * Configura el botón para abrir el modal deslizable de edición de perfil.
     */
    private fun setupEditProfileButton() {
        binding.btnEditProfile.setOnClickListener {
            EditProfileBottomSheetFragment().show(
                childFragmentManager,
                EditProfileBottomSheetFragment.TAG
            )
        }
    }

    /**
     * Configura las estadísticas del perfil.
     * "Clases este mes" se sincroniza reactivamente desde Firestore via userProfile.
     * "Reservas activas" se actualiza reactivamente con las reservas activas en Firestore.
     */
    private fun setupStats() {
        binding.tvStatClasses.text = viewModel.classesThisMonth.toString()

        // Sincronizar clases asistidas en el mes desde Firestore
        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            if (profile != null) {
                binding.tvStatClasses.text = profile.classesThisMonth.toString()
            }
        }

        // Reservas activas: reactivo al cambio de reservas
        viewModel.reservedClasses.observe(viewLifecycleOwner) { reserved ->
            binding.tvStatReservations.text = reserved.size.toString()
        }
    }

    private fun setupMembership() {
        viewModel.membership.observe(viewLifecycleOwner) { membership ->
            binding.tvMembershipPlan.text = membership.planName

            val statusText = if (membership.isActive) {
                getString(R.string.status_active)
            } else {
                getString(R.string.status_inactive)
            }
            binding.tvMembershipStatus.text = getString(R.string.membership_status, statusText)
            binding.tvMembershipExpiry.text =
                getString(R.string.membership_expiry, membership.expirationDate)

            val dotColor = if (membership.isActive) R.color.gym_green else R.color.gym_red
            binding.viewStatusDot.backgroundTintList =
                ContextCompat.getColorStateList(requireContext(), dotColor)
        }
    }

    /**
     * Muestra la tarjeta de acceso al Panel de Administrador si el usuario
     * tiene asignado el rol "admin" en Firestore.
     */
    private fun setupAdminAccess() {
        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            val isAdmin = profile?.isAdmin == true
            binding.cardAdminAccess.visibility = if (isAdmin) View.VISIBLE else View.GONE
        }

        binding.btnOpenAdmin.setOnClickListener {
            val intent = Intent(requireContext(), com.example.myapplication.ui.admin.AdminActivity::class.java)
            startActivity(intent)
        }
    }

    private fun setupLogout() {
        binding.btnLogout.setOnClickListener {
            // Cancelar todos los recordatorios programados en segundo plano al cerrar sesión
            com.example.myapplication.workers.ClassReminderScheduler.cancelAll(requireContext())
            FirebaseAuth.getInstance().signOut()
            val intent = Intent(requireContext(), LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
