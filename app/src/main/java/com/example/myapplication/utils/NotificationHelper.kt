package com.example.myapplication.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myapplication.MainActivity
import com.example.myapplication.R

/**
 * Gestor de notificaciones locales de GymSync.
 *
 * Se encarga de:
 * 1. Crear y configurar el NotificationChannel en Android 8.0+ (API 26+).
 * 2. Mostrar notificaciones de alta prioridad para reservas confirmadas por el servidor.
 * 3. Mostrar notificaciones informativas ante cancelaciones de clases.
 */
object NotificationHelper {

    const val CHANNEL_ID = "gymsync_reservations_channel"
    private const val CHANNEL_NAME = "Reservas de Clases"
    private const val CHANNEL_DESC = "Notificaciones sobre el estado de tus reservas en GymSync"

    /** Canal independiente para recordatorios, así el usuario puede silenciarlos por separado. */
    const val REMINDER_CHANNEL_ID = "gymsync_reminders_channel"
    private const val REMINDER_CHANNEL_NAME = "Recordatorios de Clases"
    private const val REMINDER_CHANNEL_DESC = "Avisos antes de que comiencen tus clases reservadas"

    /** Offset de ID para no sobrescribir notificaciones de confirmación (classId) ni cancelación (+1000). */
    private const val REMINDER_ID_OFFSET = 2000

    /**
     * Crea los canales de notificaciones requeridos para Android 8.0 (API 26) o superior.
     * Configurados con alta importancia para permitir alertas visuales (heads-up) y sonido.
     *
     * @param context Contexto de la aplicación
     */
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val reminderChannel = NotificationChannel(
                REMINDER_CHANNEL_ID, REMINDER_CHANNEL_NAME, importance
            ).apply {
                description = REMINDER_CHANNEL_DESC
                enableVibration(true)
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.createNotificationChannel(reminderChannel)
        }
    }

    /**
     * Muestra un recordatorio de que una clase reservada está por comenzar.
     * Invocado por [com.example.myapplication.workers.ClassReminderWorker] en segundo plano.
     *
     * @param minutesLeft Minutos restantes hasta el inicio (60 en el caso estándar,
     *                    menos si la reserva se hizo con poca antelación).
     */
    fun showClassReminder(
        context: Context,
        classId: Int,
        className: String,
        instructor: String,
        formattedTime: String,
        minutesLeft: Long
    ) {
        // El canal puede no existir si la app no se ha abierto desde un reinicio
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("EXTRA_NAV_TARGET", "reservations")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            classId + REMINDER_ID_OFFSET,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeLeftText = when {
            minutesLeft >= 60 -> "en 1 hora"
            minutesLeft <= 1 -> "en un momento"
            else -> "en $minutesLeft min"
        }
        val timeSuffix = if (formattedTime.isNotEmpty()) " ($formattedTime)" else ""

        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_schedule)
            .setColor(ContextCompat.getColor(context, R.color.gym_blue))
            .setContentTitle("¡Tu clase comienza pronto! ⏰")
            .setContentText("$className con $instructor comienza $timeLeftText")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Tu clase de $className con $instructor comienza $timeLeftText$timeSuffix. " +
                        "¡No olvides tu toalla e hidratación! 💧"
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(classId + REMINDER_ID_OFFSET, notification)
    }

    /**
     * Muestra una notificación emergente en la barra de estado cuando una reserva
     * ha sido confirmada por el servidor (Firestore).
     *
     * Al tocar la notificación, la app se abre automáticamente en la pestaña de Mis Reservas.
     *
     * @param context Contexto de la aplicación
     * @param classId Identificador único de la clase reservada
     * @param className Nombre de la disciplina deportiva
     * @param instructor Nombre del entrenador asignado
     * @param formattedTime Fecha y hora legible de la clase
     */
    fun showReservationConfirmed(
        context: Context,
        classId: Int,
        className: String,
        instructor: String,
        formattedTime: String
    ) {
        if (!hasNotificationPermission(context)) return

        // Intent para abrir MainActivity directamente en la pestaña de Reservas
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("EXTRA_NAV_TARGET", "reservations")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            classId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailText = if (formattedTime.isNotEmpty()) {
            "$className con $instructor ($formattedTime)"
        } else {
            "$className con $instructor"
        }

        val expandedText = if (formattedTime.isNotEmpty()) {
            "Tu cupo para la clase de $className con $instructor ha sido confirmado exitosamente.\nHorario: $formattedTime"
        } else {
            "Tu cupo para la clase de $className con $instructor ha sido confirmado exitosamente."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bookmark)
            .setColor(ContextCompat.getColor(context, R.color.gym_blue))
            .setContentTitle("¡Reserva confirmada! 🎉")
            .setContentText(detailText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(classId, notification)
    }

    /**
     * Muestra una notificación informativa cuando el usuario cancela una reserva activa.
     *
     * @param context Contexto de la aplicación
     * @param classId Identificador de la clase que fue cancelada
     * @param className Nombre de la disciplina cancelada
     */
    fun showReservationCancelled(
        context: Context,
        classId: Int,
        className: String
    ) {
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("EXTRA_NAV_TARGET", "reservations")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            classId + 1000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_close)
            .setColor(ContextCompat.getColor(context, R.color.gym_red))
            .setContentTitle("Reserva cancelada ❌")
            .setContentText("Has cancelado tu cupo para la clase de $className.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Tu reserva para $className ha sido cancelada. Tu cupo quedó liberado.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        // Se usa un offset de ID para evitar sobreescribir la notificación de confirmación
        NotificationManagerCompat.from(context).notify(classId + 1000, notification)
    }

    /**
     * Valida si la aplicación cuenta con los permisos necesarios para emitir notificaciones.
     * En Android 13+ (API 33+) valida explícitamente POST_NOTIFICATIONS.
     */
    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
