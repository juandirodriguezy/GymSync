package com.example.myapplication.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.ItemScheduleClassBinding

/**
 * Adapter del RecyclerView vertical para la pantalla de Horario.
 * Muestra las clases del día seleccionado con columna de hora,
 * barra azul decorativa, info y botón Reservar.
 */
class ScheduleClassAdapter(
    private val onReserveClick: (GymClass) -> Unit
) : RecyclerView.Adapter<ScheduleClassAdapter.ScheduleViewHolder>() {

    private var classes: List<GymClass> = emptyList()

    fun submitList(newClasses: List<GymClass>) {
        classes = newClasses
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ScheduleViewHolder {
        val binding = ItemScheduleClassBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ScheduleViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ScheduleViewHolder, position: Int) {
        holder.bind(classes[position])
    }

    override fun getItemCount(): Int = classes.size

    inner class ScheduleViewHolder(
        private val binding: ItemScheduleClassBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(gymClass: GymClass) {
            val context = binding.root.context

            // Extraer hora y período del schedule (ej: "Lun-Mié-Vie 7:00 AM")
            val timeParts = gymClass.schedule.substringAfter(" ").split(" ")
            binding.tvTime.text = timeParts.getOrElse(0) { "" }
            binding.tvTimePeriod.text = timeParts.getOrElse(1) { "" }

            binding.tvClassName.text = gymClass.name
            binding.tvInstructor.text = gymClass.instructor

            // Cupos con color dinámico
            binding.tvSlots.text = context.getString(R.string.slots_format, gymClass.availableSlots)
            val slotsColor = when {
                gymClass.availableSlots <= 2 -> R.color.gym_red
                gymClass.availableSlots <= 4 -> R.color.gym_orange
                else -> R.color.gym_green
            }
            binding.tvSlots.setTextColor(ContextCompat.getColor(context, slotsColor))

            // Estado del botón
            if (gymClass.isLoading) {
                binding.btnReserve.text = "Procesando..."
                binding.btnReserve.isEnabled = false
                binding.btnReserve.alpha = 0.6f
            } else if (gymClass.isReserved) {
                binding.btnReserve.text = context.getString(R.string.btn_reserved)
                binding.btnReserve.isEnabled = false
                binding.btnReserve.alpha = 0.6f
            } else {
                binding.btnReserve.text = context.getString(R.string.btn_reserve)
                binding.btnReserve.isEnabled = true
                binding.btnReserve.alpha = 1.0f
            }

            binding.btnReserve.setOnClickListener {
                onReserveClick(gymClass)
            }
        }
    }
}
