package com.example.myapplication.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.ItemAdminClassBinding
import com.example.myapplication.utils.DateFormatter

/**
 * Adaptador de RecyclerView para el catálogo de clases en el Panel de Administrador.
 * Permite ver asistencias, editar información o eliminar una clase del sistema.
 */
class AdminClassAdapter(
    private val onAttendanceClick: (GymClass) -> Unit,
    private val onEditClick: (GymClass) -> Unit,
    private val onDeleteClick: (GymClass) -> Unit
) : ListAdapter<GymClass, AdminClassAdapter.AdminClassViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AdminClassViewHolder {
        val binding = ItemAdminClassBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return AdminClassViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AdminClassViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AdminClassViewHolder(
        private val binding: ItemAdminClassBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(gymClass: GymClass) {
            val context = binding.root.context
            binding.tvAdminClassName.text = gymClass.name
            binding.tvAdminSlots.text = context.getString(R.string.slots_format, gymClass.availableSlots)
            binding.tvAdminInstructor.text = gymClass.instructor

            // Formatear fecha y hora a partir de ISO-8601
            val formattedSchedule = if (gymClass.startTime.isNotEmpty()) {
                DateFormatter.formatToDayTime(gymClass.startTime)
            } else {
                gymClass.startTime
            }
            binding.tvAdminSchedule.text = formattedSchedule

            binding.btnAdminAttendance.setOnClickListener {
                onAttendanceClick(gymClass)
            }

            binding.btnAdminEdit.setOnClickListener {
                onEditClick(gymClass)
            }

            binding.btnAdminDelete.setOnClickListener {
                onDeleteClick(gymClass)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<GymClass>() {
        override fun areItemsTheSame(oldItem: GymClass, newItem: GymClass): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: GymClass, newItem: GymClass): Boolean {
            return oldItem == newItem
        }
    }
}
