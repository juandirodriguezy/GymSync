package com.example.myapplication.ui.admin

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.databinding.ItemAttendanceStudentBinding

/**
 * Adaptador de RecyclerView para la lista de asistencia de alumnos inscritos a una clase.
 * Permite al administrador verificar quién asistió y marcar la asistencia en tiempo real.
 */
class AttendanceStudentAdapter(
    private val onMarkAttendanceClick: (EnrolledStudent) -> Unit
) : ListAdapter<EnrolledStudent, AttendanceStudentAdapter.AttendanceViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AttendanceViewHolder {
        val binding = ItemAttendanceStudentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return AttendanceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AttendanceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AttendanceViewHolder(
        private val binding: ItemAttendanceStudentBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(student: EnrolledStudent) {
            val name = student.userProfile?.displayName?.ifBlank { null }
                ?: student.reservation.userId.take(8)
            val email = student.userProfile?.email ?: ""

            binding.tvStudentName.text = name
            binding.tvStudentEmail.text = email
            binding.tvStudentInitial.text = name.firstOrNull()?.uppercase() ?: "A"

            when (student.reservation.status) {
                Reservation.STATUS_ATTENDED -> {
                    binding.btnMarkAttendance.visibility = View.GONE
                    binding.tvAttendedBadge.visibility = View.VISIBLE
                    binding.tvAttendedBadge.text = binding.root.context.getString(R.string.badge_attended)
                }
                Reservation.STATUS_CANCELLED -> {
                    binding.btnMarkAttendance.visibility = View.GONE
                    binding.tvAttendedBadge.visibility = View.VISIBLE
                    binding.tvAttendedBadge.text = binding.root.context.getString(R.string.badge_cancelled)
                }
                else -> {
                    // Estado activo: listo para confirmar asistencia
                    binding.btnMarkAttendance.visibility = View.VISIBLE
                    binding.tvAttendedBadge.visibility = View.GONE
                    binding.btnMarkAttendance.setOnClickListener {
                        onMarkAttendanceClick(student)
                    }
                }
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<EnrolledStudent>() {
        override fun areItemsTheSame(oldItem: EnrolledStudent, newItem: EnrolledStudent): Boolean {
            return oldItem.reservation.id == newItem.reservation.id
        }

        override fun areContentsTheSame(oldItem: EnrolledStudent, newItem: EnrolledStudent): Boolean {
            return oldItem.reservation == newItem.reservation &&
                    oldItem.userProfile?.displayName == newItem.userProfile?.displayName
        }
    }
}
