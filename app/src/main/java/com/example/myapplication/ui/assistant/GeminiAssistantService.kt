package com.example.myapplication.ui.assistant

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

/**
 * Servicio que encapsula la comunicación con Gemini via Firebase AI Logic.
 *
 * Mantiene un chat multi-turn (con historial) para que el asistente
 * pueda recordar el contexto de la conversación. El historial se
 * reinicia cada vez que se abre el BottomSheet.
 */
class GeminiAssistantService {

    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = "gemini-2.5-flash",
            systemInstruction = content {
                text(SYSTEM_PROMPT)
            }
        )

    // Chat con historial para conversación multi-turn
    private var chat = model.startChat()

    /**
     * Envía un mensaje al asistente y retorna la respuesta.
     * Debe llamarse desde una coroutine (suspend function).
     *
     * @param userMessage El texto que el usuario dijo/escribió
     * @return La respuesta del asistente o un mensaje de error
     */
    suspend fun sendMessage(userMessage: String): String {
        return try {
            val response = chat.sendMessage(userMessage)
            response.text?.trim() ?: "Lo siento, no pude generar una respuesta."
        } catch (e: Exception) {
            "Error de conexión: ${e.localizedMessage ?: "No se pudo contactar al asistente. Verifica tu conexión a internet."}"
        }
    }

    /**
     * Reinicia el historial de chat (para una nueva sesión).
     */
    fun resetChat() {
        chat = model.startChat()
    }

    companion object {
        private const val SYSTEM_PROMPT = """
Eres el asistente virtual de GymSync, la app del gimnasio BodyFit.
Tu nombre es Juan Diego. Eres amable, conciso y profesional.

Puedes ayudar con:
- Información sobre clases: Spinning (Lun-Mié-Vie 7AM, Carlos López), CrossFit (Mar-Jue 6PM, Ana Martínez), Yoga (Lun-Mié-Vie 8AM, Laura García), Pilates (Mar-Jue 10AM, María Ruiz), Boxeo (Lun-Mié-Vie 5PM, Roberto Díaz), Zumba (Sáb 9AM, Carmen Vega)
- Horarios de clases y disponibilidad
- Información de membresías: Plan Básico ($29.99/mes), Plan Premium ($49.99/mes), Plan VIP ($79.99/mes)
- Reservas y cancelaciones de clases
- Tips de fitness y nutrición básicos
- Información general del gimnasio: horario Lun-Vie 5AM-10PM, Sáb 7AM-8PM, Dom 8AM-2PM

Reglas:
- Responde SIEMPRE en español
- Sé breve: máximo 2-3 oraciones por respuesta
- Usa un tono amigable y motivador
- Si te preguntan algo fuera del contexto del gimnasio, redirige amablemente
- No uses markdown, responde en texto plano
- Puedes usar emojis moderadamente (máximo 1-2 por respuesta)
"""
    }
}
