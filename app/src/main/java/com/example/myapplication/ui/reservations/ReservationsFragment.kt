package com.example.myapplication.ui.reservations

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentReservationsBinding
import com.example.myapplication.ui.adapter.ReservationAdapter
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.utils.showSkeleton
import com.google.android.material.snackbar.Snackbar
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Fragment de "Mis Reservas".
 * Muestra las clases que el usuario ha reservado con opción de cancelar.
 * Comparte el ViewModel con DashboardFragment vía activityViewModels().
 */
class ReservationsFragment : Fragment() {

    private var _binding: FragmentReservationsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()
    private lateinit var reservationAdapter: ReservationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReservationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        reservationAdapter = ReservationAdapter { gymClass ->
            val className = viewModel.cancelReservation(gymClass.id)
            if (className.isNotEmpty()) {
                Snackbar.make(
                    binding.root,
                    getString(R.string.reservation_cancelled, className),
                    Snackbar.LENGTH_SHORT
                ).setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_blue))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            }
        }

        binding.rvReservations.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = reservationAdapter
        }
    }

    private fun observeViewModel() {
        viewModel.reservedClasses.observe(viewLifecycleOwner) { reserved ->
            reservationAdapter.submitList(reserved)
            renderState()
        }

        // Las reservas se cruzan con el catálogo: esperar ambas cargas antes de decidir
        viewModel.isLoadingReservations.observe(viewLifecycleOwner) { renderState() }
        viewModel.isLoadingClasses.observe(viewLifecycleOwner) { renderState() }
        
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.errorEvents.collectLatest { errorMessage ->
                Snackbar.make(binding.root, errorMessage, Snackbar.LENGTH_LONG)
                    .setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_red))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            }
        }
    }

    /** Muestra skeleton mientras carga; luego la lista o el estado vacío (sin parpadeos). */
    private fun renderState() {
        val b = _binding ?: return
        val loading = viewModel.isLoadingReservations.value == true ||
            viewModel.isLoadingClasses.value == true
        val reserved = viewModel.reservedClasses.value.orEmpty()

        b.skeletonReservations.root.showSkeleton(loading)
        b.emptyState.visibility = if (!loading && reserved.isEmpty()) View.VISIBLE else View.GONE
        b.rvReservations.visibility = if (!loading && reserved.isNotEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        _binding?.skeletonReservations?.root?.stopShimmer()
        super.onDestroyView()
        _binding = null
    }
}
