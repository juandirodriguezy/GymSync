package com.example.myapplication.ui.reservations

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentReservationsBinding
import com.example.myapplication.ui.adapter.HistoryReservationAdapter
import com.example.myapplication.ui.adapter.ReservationAdapter
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.utils.showSkeleton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Fragment de "Mis Reservas" y "Historial de Asistencias".
 *
 * Dispone de dos pestañas:
 * 1. Activas: Clases reservadas pendientes con opción de cancelación.
 * 2. Historial: Clases pasadas (asistidas o canceladas) con filtros rápidos por chip.
 *
 * Comparte el ViewModel con DashboardFragment vía activityViewModels().
 */
class ReservationsFragment : Fragment() {

    private var _binding: FragmentReservationsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()
    private lateinit var reservationAdapter: ReservationAdapter
    private lateinit var historyAdapter: HistoryReservationAdapter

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
        setupTabs()
        setupChips()
        setupActiveRecyclerView()
        setupHistoryRecyclerView()
        observeViewModel()
    }

    private fun setupTabs() {
        binding.tabLayoutReservations.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> {
                        binding.layoutTabActive.visibility = View.VISIBLE
                        binding.layoutTabHistory.visibility = View.GONE
                    }
                    1 -> {
                        binding.layoutTabActive.visibility = View.GONE
                        binding.layoutTabHistory.visibility = View.VISIBLE
                    }
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    private fun setupChips() {
        binding.chipGroupHistoryFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val filter = when (checkedIds[0]) {
                    R.id.chipFilterAttended -> "ATTENDED"
                    R.id.chipFilterCancelled -> "CANCELLED"
                    else -> "ALL"
                }
                viewModel.setHistoryFilter(filter)
            }
        }
    }

    private fun setupActiveRecyclerView() {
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

    private fun setupHistoryRecyclerView() {
        historyAdapter = HistoryReservationAdapter()
        binding.rvHistoryReservations.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = historyAdapter
        }
    }

    private fun observeViewModel() {
        // ── Pestaña Activas ──
        viewModel.reservedClasses.observe(viewLifecycleOwner) { reserved ->
            reservationAdapter.submitList(reserved)
            renderActiveState()
        }

        viewModel.isLoadingReservations.observe(viewLifecycleOwner) {
            renderActiveState()
            renderHistoryState()
        }
        viewModel.isLoadingClasses.observe(viewLifecycleOwner) {
            renderActiveState()
        }

        // ── Pestaña Historial ──
        viewModel.filteredHistoryReservations.observe(viewLifecycleOwner) { history ->
            historyAdapter.submitList(history)
            renderHistoryState()
        }

        viewModel.selectedHistoryFilter.observe(viewLifecycleOwner) { filter ->
            val subtitleRes = if (filter == "ALL") {
                R.string.empty_history_subtitle
            } else {
                R.string.empty_history_filter_subtitle
            }
            binding.tvEmptyHistorySubtitle.setText(subtitleRes)
        }

        // ── Errores de red o de reserva ──
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.errorEvents.collectLatest { errorMessage ->
                Snackbar.make(binding.root, errorMessage, Snackbar.LENGTH_LONG)
                    .setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_red))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            }
        }
    }

    /** Muestra skeleton mientras carga; luego la lista de activas o el estado vacío. */
    private fun renderActiveState() {
        val b = _binding ?: return
        val loading = viewModel.isLoadingReservations.value == true ||
            viewModel.isLoadingClasses.value == true
        val reserved = viewModel.reservedClasses.value.orEmpty()

        b.skeletonReservations.root.showSkeleton(loading)
        b.emptyState.visibility = if (!loading && reserved.isEmpty()) View.VISIBLE else View.GONE
        b.rvReservations.visibility = if (!loading && reserved.isNotEmpty()) View.VISIBLE else View.GONE
    }

    /** Muestra skeleton mientras carga; luego el historial filtrado o el estado vacío correspondiente. */
    private fun renderHistoryState() {
        val b = _binding ?: return
        val loading = viewModel.isLoadingReservations.value == true
        val history = viewModel.filteredHistoryReservations.value.orEmpty()

        b.skeletonHistory.root.showSkeleton(loading)
        b.emptyHistoryState.visibility = if (!loading && history.isEmpty()) View.VISIBLE else View.GONE
        b.rvHistoryReservations.visibility = if (!loading && history.isNotEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        _binding?.skeletonReservations?.root?.stopShimmer()
        _binding?.skeletonHistory?.root?.stopShimmer()
        super.onDestroyView()
        _binding = null
    }
}
