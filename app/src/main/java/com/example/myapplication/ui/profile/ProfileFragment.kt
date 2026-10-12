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
import com.example.myapplication.databinding.FragmentProfileBinding
import com.example.myapplication.ui.auth.LoginActivity
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth

/**
 * Fragment de Perfil de Usuario.
 * Muestra avatar, nombre, email, estadísticas (dinámicas), membresía y logout.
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
        setupStats()
        setupMembership()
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

    private fun setupLogout() {
        binding.btnLogout.setOnClickListener {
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
