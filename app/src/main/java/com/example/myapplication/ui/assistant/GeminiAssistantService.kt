package com.example.myapplication.ui.assistant

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Servicio que encapsula la comunicación con Gemini via Firebase AI Logic.
 *
 * Soporta **function calling**: Gemini puede solicitar la ejecución de
 * funciones locales (reservar clase, cancelar, listar, etc.) y usar
 * los resultados para generar respuestas naturales.
 */
class GeminiAssistantService {

    // ── Function Declarations ───────────────────────────────────

    private val reserveClassFn = FunctionDeclaration(
        name = "reserveClass",
        description = "Reserva una clase del gimnasio para el usuario. Usa esta función cuando el usuario quiera reservar, inscribirse o apuntarse a una clase.",
        parameters = mapOf(
            "className" to Schema.string("El nombre de la clase a reservar (ej: Spinning, CrossFit, Yoga, Pilates, Zumba)")
        ),
        optionalParameters = emptyList()
    )

    private val cancelReservationFn = FunctionDeclaration(
        name = "cancelReservation",
        description = "Cancela la reserva de una clase del gimnasio. Usa esta función cuando el usuario quiera cancelar, quitar o eliminar una reserva.",
        parameters = mapOf(
            "className" to Schema.string("El nombre de la clase cuya reserva se quiere cancelar")
        ),
        optionalParameters = emptyList()
    )

    private val listReservationsFn = FunctionDeclaration(
        name = "listReservations",
        description = "Lista las reservas activas del usuario. Usa esta función cuando el usuario pregunte por sus reservas, clases reservadas o inscripciones.",
        parameters = emptyMap(),
        optionalParameters = emptyList()
    )

    private val listAvailableClassesFn = FunctionDeclaration(
        name = "listAvailableClasses",
        description = "Lista todas las clases disponibles en el gimnasio con horarios e instructores. Usa esta función cuando el usuario pregunte qué clases hay, los horarios, o qué puede reservar.",
        parameters = emptyMap(),
        optionalParameters = emptyList()
    )

    // ── Model con Tools ─────────────────────────────────────────

    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = "gemini-3.6-flash",
            tools = listOf(
                Tool.functionDeclarations(
                    listOf(
                        reserveClassFn,
                        cancelReservationFn,
                        listReservationsFn,
                        listAvailableClassesFn
                    )
                )
            ),
            systemInstruction = content {
                text(SYSTEM_PROMPT)
            }
        )

    private var chat = model.startChat()

    /**
     * Envía un mensaje al asistente con soporte para function calling.
     *
     * @param userMessage El texto del usuario
     * @param onFunctionCall Callback que ejecuta la función localmente.
     *        Recibe (nombre, argumentos) y retorna un Map con el resultado.
     * @return La respuesta en texto de Gemini
     */
    suspend fun sendMessage(
        userMessage: String,
        onFunctionCall: suspend (name: String, args: Map<String, String?>) -> Map<String, Any?>
    ): String {
        return try {
            val response = chat.sendMessage(userMessage)

            // Verificar si Gemini quiere llamar una función
            val functionCalls = response.functionCalls
            if (functionCalls.isNotEmpty()) {
                val functionCall = functionCalls.first()

                // Extraer argumentos de JsonElement (quitando comillas si es String)
                val args = functionCall.args.mapValues { entry ->
                    val element = entry.value
                    if (element is kotlinx.serialization.json.JsonPrimitive && element.isString) {
                        element.content
                    } else {
                        element.toString()
                    }
                }

                // Ejecutar la función localmente via callback
                val result = onFunctionCall(functionCall.name, args)

                // Enviar el resultado de vuelta a Gemini
                val followUpResponse = chat.sendMessage(
                    content("user") {
                        part(
                            FunctionResponsePart(
                                functionCall.name,
                                resultToJsonObject(result)
                            )
                        )
                    }
                )

                followUpResponse.text?.trim()
                    ?: "La acción fue completada exitosamente."
            } else {
                // Respuesta directa sin function call
                response.text?.trim()
                    ?: "Lo siento, no pude generar una respuesta."
            }
        } catch (e: Exception) {
            "Error: ${e.localizedMessage ?: "No se pudo contactar al asistente. Verifica tu conexión."}"
        }
    }

    private fun resultToJsonObject(result: Map<String, Any?>): JsonObject {
        val map = result.mapValues { (_, value) ->
            when (value) {
                is String -> JsonPrimitive(value)
                is Boolean -> JsonPrimitive(value)
                is Number -> JsonPrimitive(value)
                null -> JsonPrimitive("null")
                else -> JsonPrimitive(value.toString())
            }
        }
        return JsonObject(map)
    }

    /**
     * Versión simplificada sin function calling (para retrocompatibilidad).
     */
    suspend fun sendSimpleMessage(userMessage: String): String {
        return sendMessage(userMessage) { _, _ -> emptyMap() }
    }

    fun resetChat() {
        chat = model.startChat()
    }

    companion object {
        private const val SYSTEM_PROMPT = """
Eres el asistente virtual de GymSync, la app del gimnasio BodyFit.
Tu nombre es Juan Diego. Eres amable, conciso y profesional.

Tienes acceso a funciones para ejecutar acciones reales:
- reserveClass: para reservar clases
- cancelReservation: para cancelar reservas
- listReservations: para ver las reservas del usuario
- listAvailableClasses: para ver clases disponibles

SIEMPRE usa las funciones cuando el usuario quiera:
- Reservar/inscribirse/apuntarse a una clase → llama reserveClass
- Cancelar/quitar una reserva → llama cancelReservation
- Ver sus reservas → llama listReservations
- Ver clases disponibles/horarios → llama listAvailableClasses

Reglas:
- Responde SIEMPRE en español
- Sé breve: máximo 2-3 oraciones por respuesta
- Usa un tono amigable y motivador
- Si te preguntan algo fuera del contexto del gimnasio, redirige amablemente
- No uses markdown, responde en texto plano
- Puedes usar emojis moderadamente (máximo 1-2 por respuesta)
- Después de reservar, pregunta si quieren agregar la clase a su calendario
"""
    }
}
