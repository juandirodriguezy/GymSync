package com.example.myapplication

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.myapplication.databinding.ActivityMainBinding
import com.example.myapplication.ui.dashboard.DashboardFragment
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.example.myapplication.ui.profile.ProfileFragment
import com.example.myapplication.ui.reservations.ReservationsFragment
import com.example.myapplication.ui.schedule.ScheduleFragment
import com.example.myapplication.ui.assistant.AssistantBottomSheetFragment
import com.example.myapplication.utils.NotificationHelper
import kotlinx.coroutines.launch

/**
 * Activity contenedora principal de GymSync.
 * Gestiona el BottomNavigationView, el Toolbar, el FAB del asistente IA,
 * las notificaciones locales del sistema y el intercambio de Fragments.
 *
 * El DashboardViewModel se crea aquí (scoped a esta Activity)
 * y se comparte con todos los Fragments vía activityViewModels().
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DashboardViewModel by viewModels()

    // Launcher para solicitar permiso POST_NOTIFICATIONS en Android 13+ (API 33+)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            android.util.Log.d("MainActivity", "Permiso de notificaciones concedido")
        } else {
            android.util.Log.w("MainActivity", "Permiso de notificaciones denegado")
        }
    }

    // Fragments
    private val dashboardFragment = DashboardFragment()
    private val reservationsFragment = ReservationsFragment()
    private val scheduleFragment = ScheduleFragment()
    private val profileFragment = ProfileFragment()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupToolbar()
        setupBottomNavigation()
        setupFab()

        // Inicializar notificaciones locales y solicitar permisos en Android 13+
        NotificationHelper.createNotificationChannel(this)
        checkNotificationPermission()
        observeNotificationEvents()

        // Si la app se abrió desde una notificación, ir a Mis Reservas; de lo contrario, cargar el fragment inicial
        val navTarget = intent.getStringExtra("EXTRA_NAV_TARGET")
        if (navTarget == "reservations") {
            binding.bottomNav.selectedItemId = R.id.nav_reservations
        } else if (savedInstanceState == null) {
            loadFragment(dashboardFragment)
        }
    }

    /**
     * Manejo correcto de insets para edge-to-edge.
     * Aplica los insets SOLO donde se necesitan:
     * - Status bar → padding TOP en el Toolbar
     * - Navigation/Gesture bar → padding BOTTOM en el BottomNav
     * - Insets laterales → padding en el contentLayout
     *
     * Esto garantiza que nada se corte en ningún dispositivo.
     */
    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            // Status bar: el Toolbar absorbe el espacio superior
            binding.toolbar.setPadding(
                binding.toolbar.paddingLeft,
                systemBars.top,
                binding.toolbar.paddingRight,
                binding.toolbar.paddingBottom
            )

            // Navigation/Gesture bar: el BottomNav absorbe el espacio inferior
            binding.bottomNav.setPadding(
                binding.bottomNav.paddingLeft,
                binding.bottomNav.paddingTop,
                binding.bottomNav.paddingRight,
                systemBars.bottom
            )

            // Insets laterales (para dispositivos con notch lateral o foldables)
            binding.main.setPadding(
                systemBars.left, 0, systemBars.right, 0
            )

            insets
        }
    }

    /**
     * Configura el toolbar con el saludo personalizado.
     * Observa el perfil del usuario para actualizar el saludo reactivamente
     * cuando Firestore sincronice los datos.
     */
    private fun setupToolbar() {
        binding.toolbar.title = getString(R.string.app_name)
        binding.toolbar.subtitle = getString(R.string.greeting, viewModel.userName)

        viewModel.userProfile.observe(this) {
            if (binding.bottomNav.selectedItemId == R.id.nav_dashboard) {
                binding.toolbar.subtitle = getString(R.string.greeting, viewModel.userName)
            }
        }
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

            // Ocultar FAB en Perfil (tapa el botón Cerrar Sesión)
            if (item.itemId == R.id.nav_profile) {
                binding.fabAssistant.hide()
            } else {
                binding.fabAssistant.show()
            }

            true
        }
    }

    /**
     * Configura el FAB del asistente IA.
     * Abre el BottomSheet del asistente al hacer click.
     */
    private fun setupFab() {
        binding.fabAssistant.setOnClickListener {
            // Evitar abrir múltiples instancias del BottomSheet
            val existing = supportFragmentManager
                .findFragmentByTag("AssistantBottomSheet")
            if (existing == null) {
                AssistantBottomSheetFragment()
                    .show(supportFragmentManager, "AssistantBottomSheet")
            }
        }
    }

    /**
     * Reemplaza el fragment actual en el contenedor.
     * El ViewModel persiste porque está scoped a esta Activity.
     */
    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    /**
     * Solicita el permiso POST_NOTIFICATIONS en tiempo de ejecución en Android 13+ (API 33+)
     * si el usuario aún no lo ha concedido.
     */
    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /**
     * Escucha los eventos reactivos de notificación emitidos por el ViewModel
     * y delega su construcción y visualización en [NotificationHelper].
     */
    private fun observeNotificationEvents() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.notificationEvents.collect { event ->
                    when (event) {
                        is DashboardViewModel.NotificationEvent.Confirmed -> {
                            NotificationHelper.showReservationConfirmed(
                                context = this@MainActivity,
                                classId = event.classId,
                                className = event.className,
                                instructor = event.instructor,
                                formattedTime = event.formattedTime
                            )
                        }
                        is DashboardViewModel.NotificationEvent.Cancelled -> {
                            NotificationHelper.showReservationCancelled(
                                context = this@MainActivity,
                                classId = event.classId,
                                className = event.className
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Detecta si el Intent recibido proviene de una notificación y navega a la sección adecuada.
     */
    private fun handleNotificationIntent(intent: Intent?) {
        val target = intent?.getStringExtra("EXTRA_NAV_TARGET")
        if (target == "reservations") {
            binding.bottomNav.selectedItemId = R.id.nav_reservations
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }
}