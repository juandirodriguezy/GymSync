package com.example.myapplication.ui.admin

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.ActivityAdminBinding
import com.example.myapplication.utils.DateFormatter
import com.example.myapplication.utils.showSkeleton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout

/**
 * Pantalla principal del Panel de Administrador de GymSync.
 * Proporciona dos pestañas:
 * 1. Clases: Gestión del catálogo (crear, editar, eliminar lógicamente).
 * 2. Asistencias: Visualización de alumnos inscritos y confirmación de asistencia en tiempo real.
 */
class AdminActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminBinding
    private val viewModel: AdminViewModel by viewModels()

    private lateinit var classAdapter: AdminClassAdapter
    private lateinit var attendanceAdapter: AttendanceStudentAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityAdminBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupToolbar()
        setupTabs()
        setupClassesList()
        setupAttendanceList()
        setupFab()
        observeViewModel()
    }

    /**
     * Aplica los insets de la barra de estado y de navegación (edge-to-edge).
     * Garantiza que la AppBar absorba la barra de notificaciones superior
     * y las listas y el botón flotante respeten la barra de gestos inferior.
     */
    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            // Status bar: padding top en AppBarLayout para que quede detrás con fondo blanco
            binding.appBarAdmin.setPadding(
                binding.appBarAdmin.paddingLeft,
                systemBars.top,
                binding.appBarAdmin.paddingRight,
                binding.appBarAdmin.paddingBottom
            )

            // Insets laterales
            binding.root.setPadding(
                systemBars.left,
                0,
                systemBars.right,
                0
            )

            // Navigation bar: padding bottom en RecyclerViews y margen en FAB
            val density = resources.displayMetrics.density
            val classesBottomPadding = (88 * density).toInt() + systemBars.bottom
            val attendanceBottomPadding = (16 * density).toInt() + systemBars.bottom
            val fabBottomMargin = (20 * density).toInt() + systemBars.bottom

            binding.rvAdminClasses.setPadding(
                binding.rvAdminClasses.paddingLeft,
                binding.rvAdminClasses.paddingTop,
                binding.rvAdminClasses.paddingRight,
                classesBottomPadding
            )

            binding.rvAdminAttendance.setPadding(
                binding.rvAdminAttendance.paddingLeft,
                binding.rvAdminAttendance.paddingTop,
                binding.rvAdminAttendance.paddingRight,
                attendanceBottomPadding
            )

            (binding.fabAddClass.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
                params.bottomMargin = fabBottomMargin
                binding.fabAddClass.layoutParams = params
            }

            insets
        }
    }

    private fun setupToolbar() {
        binding.toolbarAdmin.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupTabs() {
        binding.tabLayoutAdmin.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> {
                        binding.layoutTabClasses.visibility = View.VISIBLE
                        binding.layoutTabAttendance.visibility = View.GONE
                    }
                    1 -> {
                        binding.layoutTabClasses.visibility = View.GONE
                        binding.layoutTabAttendance.visibility = View.VISIBLE
                    }
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    private fun setupClassesList() {
        classAdapter = AdminClassAdapter(
            onAttendanceClick = { gymClass ->
                viewModel.selectClassForAttendance(gymClass)
                // Cambiar automáticamente a la pestaña de Asistencias
                binding.tabLayoutAdmin.getTabAt(1)?.select()
            },
            onEditClick = { gymClass ->
                showAddEditClassDialog(gymClass)
            },
            onDeleteClick = { gymClass ->
                confirmDeleteClass(gymClass)
            }
        )

        binding.rvAdminClasses.apply {
            layoutManager = LinearLayoutManager(this@AdminActivity)
            adapter = classAdapter
        }
    }

    private fun setupAttendanceList() {
        attendanceAdapter = AttendanceStudentAdapter { student ->
            viewModel.markAttendance(student) { success, errorMsg ->
                if (success) {
                    val name = student.userProfile?.displayName ?: "el alumno"
                    Snackbar.make(
                        binding.root,
                        getString(R.string.attendance_marked_success, name),
                        Snackbar.LENGTH_SHORT
                    ).show()
                } else {
                    Snackbar.make(
                        binding.root,
                        errorMsg ?: "Error al registrar asistencia",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }

        binding.rvAdminAttendance.apply {
            layoutManager = LinearLayoutManager(this@AdminActivity)
            adapter = attendanceAdapter
        }
    }

    private fun setupFab() {
        binding.fabAddClass.setOnClickListener {
            showAddEditClassDialog(null)
        }
    }

    private fun showAddEditClassDialog(gymClass: GymClass?) {
        val bottomSheet = AddEditClassBottomSheetFragment.newInstance(gymClass)
        bottomSheet.show(supportFragmentManager, AddEditClassBottomSheetFragment.TAG)
    }

    private fun confirmDeleteClass(gymClass: GymClass) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_delete_class_title)
            .setMessage(getString(R.string.dialog_delete_class_message, gymClass.name))
            .setPositiveButton(R.string.btn_confirm_delete) { _, _ ->
                viewModel.deleteClass(gymClass.id) { success, message ->
                    val feedback = message ?: if (success) "Clase eliminada" else "Error al eliminar"
                    Snackbar.make(binding.root, feedback, Snackbar.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show()
    }

    private fun observeViewModel() {
        // ── Clases ──
        viewModel.classes.observe(this) { list ->
            classAdapter.submitList(list)
            renderClassesState()
        }

        viewModel.isLoadingClasses.observe(this) { renderClassesState() }

        // ── Clase seleccionada para asistencia ──
        viewModel.selectedClass.observe(this) { selected ->
            if (selected != null) {
                binding.cardNoClassSelected.visibility = View.GONE
                binding.cardSelectedClassInfo.visibility = View.VISIBLE

                binding.tvAttendanceClassTitle.text = "${selected.name} — ${selected.instructor}"
                val schedule = if (selected.startTime.isNotEmpty()) {
                    DateFormatter.formatToDayTime(selected.startTime)
                } else {
                    ""
                }
                binding.tvAttendanceClassSchedule.text = "$schedule • ${selected.availableSlots} cupos disponibles"
            } else {
                binding.cardNoClassSelected.visibility = View.VISIBLE
                binding.cardSelectedClassInfo.visibility = View.GONE
            }
        }

        // ── Alumnos inscritos / Asistencias ──
        viewModel.attendanceList.observe(this) { list ->
            attendanceAdapter.submitList(list)
            renderAttendanceState()
        }

        viewModel.isLoadingAttendance.observe(this) { renderAttendanceState() }

        // ── Mensajes de error o informativos ──
        viewModel.statusMessage.observe(this) { message ->
            if (message != null) {
                Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                viewModel.clearStatusMessage()
            }
        }
    }

    /** Skeleton mientras carga el catálogo; luego lista o estado vacío (sin parpadeo inicial). */
    private fun renderClassesState() {
        val loading = viewModel.isLoadingClasses.value == true
        val list = viewModel.classes.value.orEmpty()
        binding.skeletonAdminClasses.root.showSkeleton(loading)
        binding.rvAdminClasses.visibility = if (loading) View.GONE else View.VISIBLE
        binding.layoutEmptyClasses.visibility = if (!loading && list.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Skeleton mientras se resuelven las reservas y perfiles de los alumnos de la clase seleccionada. */
    private fun renderAttendanceState() {
        val loading = viewModel.isLoadingAttendance.value == true
        val list = viewModel.attendanceList.value.orEmpty()
        val hasSelectedClass = viewModel.selectedClass.value != null
        binding.skeletonAdminAttendance.root.showSkeleton(loading)
        binding.rvAdminAttendance.visibility = if (loading) View.GONE else View.VISIBLE
        binding.layoutEmptyAttendance.visibility =
            if (!loading && hasSelectedClass && list.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        binding.skeletonAdminClasses.root.stopShimmer()
        binding.skeletonAdminAttendance.root.stopShimmer()
        super.onDestroy()
    }
}
