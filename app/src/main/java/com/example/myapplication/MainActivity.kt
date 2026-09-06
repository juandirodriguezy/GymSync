package com.example.myapplication

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.example.myapplication.databinding.ActivityMainBinding
import com.example.myapplication.ui.dashboard.DashboardFragment
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.ui.placeholder.PlaceholderFragment
import com.example.myapplication.ui.reservations.ReservationsFragment
import com.google.android.material.snackbar.Snackbar

/**
 * Activity contenedora principal de GymSync.
 * Gestiona el BottomNavigationView, el Toolbar, el FAB del asistente IA,
 * y el intercambio de Fragments según la pestaña seleccionada.
 *
 * El DashboardViewModel se crea aquí (scoped a esta Activity)
 * y se comparte con todos los Fragments vía activityViewModels().
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DashboardViewModel by viewModels()

    // Fragments
    private val dashboardFragment = DashboardFragment()
    private val reservationsFragment = ReservationsFragment()
    private val scheduleFragment = PlaceholderFragment()
    private val profileFragment = PlaceholderFragment()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Edge-to-edge: ajustar padding para barras del sistema
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupToolbar()
        setupBottomNavigation()
        setupFab()

        // Cargar el fragment inicial solo si es una creación nueva
        if (savedInstanceState == null) {
            loadFragment(dashboardFragment)
        }
    }

    /**
     * Configura el toolbar con el saludo personalizado.
     */
    private fun setupToolbar() {
        binding.toolbar.title = getString(R.string.app_name)
        binding.toolbar.subtitle = getString(R.string.greeting, viewModel.userName)
    }

    /**
     * Configura la navegación inferior con las 4 pestañas.
     * Cambia el Fragment y actualiza el título del Toolbar según la pestaña seleccionada.
     */
    private fun setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            val fragment: Fragment
            val title: String
            val subtitle: String?

            when (item.itemId) {
                R.id.nav_dashboard -> {
                    fragment = dashboardFragment
                    title = getString(R.string.app_name)
                    subtitle = getString(R.string.greeting, viewModel.userName)
                }
                R.id.nav_reservations -> {
                    fragment = reservationsFragment
                    title = getString(R.string.nav_reservations)
                    subtitle = null
                }
                R.id.nav_schedule -> {
                    fragment = scheduleFragment
                    title = getString(R.string.nav_schedule)
                    subtitle = null
                }
                R.id.nav_profile -> {
                    fragment = profileFragment
                    title = getString(R.string.nav_profile)
                    subtitle = null
                }
                else -> return@setOnItemSelectedListener false
            }

            loadFragment(fragment)
            binding.toolbar.title = title
            binding.toolbar.subtitle = subtitle

            true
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
     * Reemplaza el fragment actual en el contenedor.
     * El ViewModel persiste porque está scoped a esta Activity.
     */
    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}