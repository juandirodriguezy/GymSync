package com.example.myapplication.ui.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.ItemGymClassBinding

/**
 * Adapter del RecyclerView horizontal para las tarjetas de clases del gimnasio.
 * Recibe un callback [onReserveClick] que se dispara al presionar el botón "Reservar".
 */
class GymClassAdapter(
    private val onReserveClick: (GymClass) -> Unit
) : RecyclerView.Adapter<GymClassAdapter.GymClassViewHolder>() {

    private var classes: List<GymClass> = emptyList()

    /**
     * Actualiza la lista de clases y refresca el RecyclerView.
     */
    fun submitList(newClasses: List<GymClass>) {
        classes = newClasses
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GymClassViewHolder {
        val binding = ItemGymClassBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return GymClassViewHolder(binding)
    }

    override fun onBindViewHolder(holder: GymClassViewHolder, position: Int) {
        holder.bind(classes[position])
    }

    override fun getItemCount(): Int = classes.size

    inner class GymClassViewHolder(
        private val binding: ItemGymClassBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(gymClass: GymClass) {
            val context = binding.root.context

            // Datos de la clase
            binding.tvClassName.text = gymClass.name
            binding.tvSchedule.text = com.example.myapplication.utils.DateFormatter.formatToDayTime(gymClass.startTime)
            binding.tvInstructor.text = gymClass.instructor
            binding.tvSlots.text = context.getString(R.string.slots_format, gymClass.availableSlots)

            // Color de cupos según disponibilidad
            val slotsColor = when {
                gymClass.availableSlots <= 2 -> R.color.gym_red
                gymClass.availableSlots <= 4 -> R.color.gym_orange
                else -> R.color.gym_green
            }
            binding.tvSlots.setTextColor(ContextCompat.getColor(context, slotsColor))

            // Estado del botón Reservar
            if (gymClass.isLoading) {
                binding.btnReserve.text = "Procesando..."
                binding.btnReserve.isEnabled = false
                binding.btnReserve.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.gym_text_secondary)
                )
            } else if (gymClass.isReserved) {
                binding.btnReserve.text = context.getString(R.string.btn_reserved)
                binding.btnReserve.isEnabled = false
                binding.btnReserve.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.gym_text_secondary)
                )
            } else {
                binding.btnReserve.text = context.getString(R.string.btn_reserve)
                binding.btnReserve.isEnabled = true
                binding.btnReserve.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.gym_blue)
                )
            }

            binding.btnReserve.setOnClickListener {
                onReserveClick(gymClass)
            }
        }
    }
}
