package com.example.myapplication.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentDashboardBinding
import com.example.myapplication.ui.adapter.GymClassAdapter
import com.example.myapplication.utils.showSkeleton
import com.google.android.material.snackbar.Snackbar

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Fragment del Dashboard principal.
 * Muestra las próximas clases en un RecyclerView horizontal y la tarjeta de membresía.
 * Usa activityViewModels() para compartir datos con ReservationsFragment.
 */
class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()
    private lateinit var gymClassAdapter: GymClassAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        gymClassAdapter = GymClassAdapter { gymClass ->
            if (!gymClass.isLoading && !gymClass.isReserved) {
                viewModel.reserveClass(gymClass.id)
            }
        }

        binding.rvGymClasses.apply {
            layoutManager = LinearLayoutManager(
                requireContext(),
                LinearLayoutManager.HORIZONTAL,
                false
            )
            adapter = gymClassAdapter
        }
    }

    private fun observeViewModel() {
        viewModel.gymClasses.observe(viewLifecycleOwner) { classes ->
            gymClassAdapter.submitList(classes)
            renderClassesState()
        }

        // Skeleton: oculta carrusel, estado vacío y membresía hasta la primera respuesta de Firestore
        viewModel.isLoadingClasses.observe(viewLifecycleOwner) { renderClassesState() }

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
        
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.errorEvents.collectLatest { errorMessage ->
                Snackbar.make(binding.root, errorMessage, Snackbar.LENGTH_LONG)
                    .setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_red))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            }
        }

        viewModel.isLoadingProfile.observe(viewLifecycleOwner) { renderClassesState() }
    }

    /**
     * Decide qué mostrar: skeleton (cargando), estado vacío o carrusel de clases.
     * El skeleton se mantiene mientras carguen las clases o el perfil (membresía real),
     * evitando el parpadeo de datos de respaldo ("Plan Premium") o del estado vacío.
     */
    private fun renderClassesState() {
        val b = _binding ?: return
        val loading = viewModel.isLoadingClasses.value == true ||
            viewModel.isLoadingProfile.value == true
        val classes = viewModel.gymClasses.value.orEmpty()

        b.skeletonDashboard.root.showSkeleton(loading)

        val contentVisibility = if (loading) View.GONE else View.VISIBLE
        b.tvMembershipTitle.visibility = contentVisibility
        b.cardMembership.visibility = contentVisibility

        when {
            loading -> {
                b.rvGymClasses.visibility = View.GONE
                b.emptyDashboardClasses.visibility = View.GONE
            }
            classes.isEmpty() -> {
                b.rvGymClasses.visibility = View.GONE
                b.emptyDashboardClasses.visibility = View.VISIBLE
            }
            else -> {
                b.rvGymClasses.visibility = View.VISIBLE
                b.emptyDashboardClasses.visibility = View.GONE
            }
        }
    }

    override fun onDestroyView() {
        _binding?.skeletonDashboard?.root?.stopShimmer()
        super.onDestroyView()
        _binding = null
    }
}
