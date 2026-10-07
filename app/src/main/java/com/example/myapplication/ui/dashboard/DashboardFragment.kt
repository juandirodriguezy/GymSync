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
            val className = viewModel.reserveClass(gymClass.id)
            if (className.isNotEmpty()) {
                Snackbar.make(
                    binding.root,
                    getString(R.string.class_reserved, className),
                    Snackbar.LENGTH_SHORT
                ).setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.gym_green))
                    .setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
                    .show()
            } else {
                Snackbar.make(
                    binding.root,
                    getString(R.string.class_already_reserved),
                    Snackbar.LENGTH_SHORT
                ).show()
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
            if (classes.isEmpty()) {
                binding.emptyDashboardClasses.visibility = View.VISIBLE
                binding.rvGymClasses.visibility = View.GONE
            } else {
                binding.emptyDashboardClasses.visibility = View.GONE
                binding.rvGymClasses.visibility = View.VISIBLE
                gymClassAdapter.submitList(classes)
            }
        }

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
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
