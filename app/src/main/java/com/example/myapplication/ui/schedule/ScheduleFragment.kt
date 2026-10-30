package com.example.myapplication.ui.schedule

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentScheduleBinding
import com.example.myapplication.ui.adapter.ScheduleClassAdapter
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.utils.showSkeleton
import com.google.android.material.snackbar.Snackbar
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Fragment de Horario Semanal.
 * Chips de días (Lun-Sáb) filtran las clases disponibles.
 * Comparte el ViewModel con Dashboard y Reservas.
 */
class ScheduleFragment : Fragment() {

    private var _binding: FragmentScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()
    private lateinit var scheduleAdapter: ScheduleClassAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupChips()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        scheduleAdapter = ScheduleClassAdapter { gymClass ->
            if (!gymClass.isLoading && !gymClass.isReserved) {
                viewModel.reserveClass(gymClass.id)
            }
        }

        binding.rvScheduleClasses.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = scheduleAdapter
        }
    }

    /**
     * Configura los chips de días.
     * Al seleccionar un chip, actualiza el día en el ViewModel.
     */
    private fun setupChips() {
        val chipMap = mapOf(
            R.id.chipLun to "Lun",
            R.id.chipMar to "Mar",
            R.id.chipMie to "Mié",
            R.id.chipJue to "Jue",
            R.id.chipVie to "Vie",
            R.id.chipSab to "Sáb"
        )

        binding.chipGroupDays.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val day = chipMap[checkedIds[0]] ?: "Lun"
                viewModel.selectDay(day)
            }
        }
    }

    private fun observeViewModel() {
        viewModel.classesForSelectedDay.observe(viewLifecycleOwner) { classes ->
            scheduleAdapter.submitList(classes)
            renderState()
        }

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

    /** Muestra skeleton mientras carga el catálogo; luego la lista del día o el estado vacío. */
    private fun renderState() {
        val b = _binding ?: return
        val loading = viewModel.isLoadingClasses.value == true
        val classes = viewModel.classesForSelectedDay.value.orEmpty()

        b.skeletonSchedule.root.showSkeleton(loading)
        b.emptySchedule.visibility = if (!loading && classes.isEmpty()) View.VISIBLE else View.GONE
        b.rvScheduleClasses.visibility = if (!loading && classes.isNotEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        _binding?.skeletonSchedule?.root?.stopShimmer()
        super.onDestroyView()
        _binding = null
    }
}
