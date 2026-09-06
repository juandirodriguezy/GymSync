package com.example.myapplication.ui.dashboard

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.databinding.ActivityDashboardBinding
import com.example.myapplication.ui.adapter.GymClassAdapter
import com.google.android.material.snackbar.Snackbar

/**
 * Activity principal del Dashboard de GymSync.
 * Muestra las próximas clases, la membresía del usuario y el botón del asistente IA.
 * Usa ViewBinding para acceder a las vistas y observa el ViewModel con LiveData.
 */
class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding
    private val viewModel: DashboardViewModel by viewModels()
    private lateinit var gymClassAdapter: GymClassAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Ajustar padding para las barras del sistema (edge-to-edge)
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupToolbar()
        setupRecyclerView()
        setupFab()
        observeViewModel()
    }

    /**
     * Configura el toolbar con el saludo personalizado.
     */
    private fun setupToolbar() {
        binding.toolbar.subtitle = getString(R.string.greeting, viewModel.userName)
    }

    /**
     * Configura el RecyclerView horizontal con el adapter de clases.
     * Al presionar "Reservar", llama al ViewModel y muestra un Snackbar de confirmación.
     */
    private fun setupRecyclerView() {
        gymClassAdapter = GymClassAdapter { gymClass ->
            val className = viewModel.reserveClass(gymClass.id)
            if (className.isNotEmpty()) {
                Snackbar.make(
                    binding.main,
                    getString(R.string.class_reserved, className),
                    Snackbar.LENGTH_SHORT
                ).setBackgroundTint(ContextCompat.getColor(this, R.color.gym_green))
                    .setTextColor(ContextCompat.getColor(this, R.color.white))
                    .show()
            } else {
                Snackbar.make(
                    binding.main,
                    getString(R.string.class_already_reserved),
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        }

        binding.rvGymClasses.apply {
            layoutManager = LinearLayoutManager(
                this@DashboardActivity,
                LinearLayoutManager.HORIZONTAL,
                false
            )
            adapter = gymClassAdapter
        }
    }

    /**
     * Configura el FAB del asistente IA.
     * Muestra un Snackbar simulando la apertura del micrófono.
     */
    private fun setupFab() {
        binding.fabAssistant.setOnClickListener {
            Snackbar.make(
                binding.main,
                getString(R.string.assistant_opening),
                Snackbar.LENGTH_LONG
            ).setBackgroundTint(ContextCompat.getColor(this, R.color.gym_blue))
                .setTextColor(ContextCompat.getColor(this, R.color.white))
                .setAction("OK") { /* Cierra el Snackbar */ }
                .setActionTextColor(ContextCompat.getColor(this, R.color.white))
                .show()
        }
    }

    /**
     * Observa los LiveData del ViewModel y actualiza la UI cuando cambian.
     */
    private fun observeViewModel() {
        // Observar lista de clases
        viewModel.gymClasses.observe(this) { classes ->
            gymClassAdapter.submitList(classes)
        }

        // Observar membresía
        viewModel.membership.observe(this) { membership ->
            binding.tvMembershipPlan.text = membership.planName

            val statusText = if (membership.isActive) {
                getString(R.string.status_active)
            } else {
                getString(R.string.status_inactive)
            }
            binding.tvMembershipStatus.text = getString(R.string.membership_status, statusText)
            binding.tvMembershipExpiry.text = getString(R.string.membership_expiry, membership.expirationDate)

            // Cambiar el color del dot según el estado
            val dotColor = if (membership.isActive) R.color.gym_green else R.color.gym_red
            binding.viewStatusDot.backgroundTintList =
                ContextCompat.getColorStateList(this, dotColor)
        }
    }
}
