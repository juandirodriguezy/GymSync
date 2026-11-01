package com.example.myapplication.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.databinding.ItemHistoryReservationBinding
import com.example.myapplication.utils.DateFormatter

/**
 * Adaptador para la lista histórica de clases pasadas, asistencias y cancelaciones.
 */
class HistoryReservationAdapter : ListAdapter<Reservation, HistoryReservationAdapter.HistoryViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemHistoryReservationBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return HistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class HistoryViewHolder(
        private val binding: ItemHistoryReservationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(reservation: Reservation) {
            val context = binding.root.context

            binding.tvClassName.text = reservation.className
            binding.tvSchedule.text = if (reservation.startTime.isNotEmpty()) {
                DateFormatter.formatToDateSchedule(reservation.startTime)
            } else {
                ""
            }
            binding.tvInstructor.text = reservation.instructor

            if (reservation.isAttended) {
                binding.tvStatusBadge.text = context.getString(R.string.badge_attended_history)
                binding.tvStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_attended_badge)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.gym_green))

                val attendedText = DateFormatter.formatTimestamp(reservation.attendedAt)
                if (attendedText.isNotEmpty()) {
                    binding.tvHistoryDetail.visibility = View.VISIBLE
                    binding.tvHistoryDetail.text = context.getString(R.string.attended_at_format, attendedText)
                } else {
                    binding.tvHistoryDetail.visibility = View.GONE
                }
            } else if (reservation.isCancelled) {
                val badgeText = if (reservation.isCancelledByAdmin) {
                    context.getString(R.string.badge_cancelled_by_admin)
                } else {
                    context.getString(R.string.badge_cancelled)
                }
                binding.tvStatusBadge.text = badgeText
                binding.tvStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_cancelled_badge)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.gym_red))

                binding.tvHistoryDetail.visibility = View.VISIBLE
                binding.tvHistoryDetail.text = if (reservation.isCancelledByAdmin) {
                    context.getString(R.string.cancelled_by_admin_text)
                } else {
                    context.getString(R.string.cancelled_by_user_text)
                }
            } else {
                binding.tvStatusBadge.text = reservation.status
                binding.tvHistoryDetail.visibility = View.GONE
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<Reservation>() {
        override fun areItemsTheSame(oldItem: Reservation, newItem: Reservation): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Reservation, newItem: Reservation): Boolean =
            oldItem == newItem
    }
}
