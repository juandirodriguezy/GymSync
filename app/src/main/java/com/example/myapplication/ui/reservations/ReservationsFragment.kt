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
            if (reserved.isEmpty()) {
                binding.emptyState.visibility = View.VISIBLE
                binding.rvReservations.visibility = View.GONE
            } else {
                binding.emptyState.visibility = View.GONE
                binding.rvReservations.visibility = View.VISIBLE
                reservationAdapter.submitList(reserved)
            }
        }
        
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.errorEvents.collectLatest { errorMessage ->
                Snackbar.make(binding.root, errorMessage, Snackbar.LENGTH_LONG)
                    .setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_red))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
