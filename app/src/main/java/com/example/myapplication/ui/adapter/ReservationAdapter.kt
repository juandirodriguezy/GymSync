package com.example.myapplication.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.databinding.ItemReservationBinding

/**
 * Adapter del RecyclerView vertical para la pantalla "Mis Reservas".
 * Muestra las clases reservadas con un botón "Cancelar" para cada una.
 */
class ReservationAdapter(
    private val onCancelClick: (GymClass) -> Unit
) : RecyclerView.Adapter<ReservationAdapter.ReservationViewHolder>() {

    private var reservations: List<GymClass> = emptyList()

    fun submitList(newReservations: List<GymClass>) {
        reservations = newReservations
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReservationViewHolder {
        val binding = ItemReservationBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ReservationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReservationViewHolder, position: Int) {
        holder.bind(reservations[position])
    }

    override fun getItemCount(): Int = reservations.size

    inner class ReservationViewHolder(
        private val binding: ItemReservationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(gymClass: GymClass) {
            binding.tvClassName.text = gymClass.name
            binding.tvSchedule.text = com.example.myapplication.utils.DateFormatter.formatToDayTime(gymClass.startTime)
            binding.tvInstructor.text = gymClass.instructor

            binding.btnCancel.setOnClickListener {
                onCancelClick(gymClass)
            }
        }
    }
}
