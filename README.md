# GymSync 🏋️‍♂️

GymSync es una aplicación moderna de Android diseñada para la gestión de membresías y reservas de clases en gimnasios. Integra un flujo completo de autenticación, reservas en tiempo real y un innovador asistente de voz impulsado por inteligencia artificial.

## 🚀 Características Principales

*   **Gestión de Autenticación Segura:** Registro e inicio de sesión integrados con Firebase Auth. Se exige validación de correo electrónico (`isEmailVerified`) para evitar suplantaciones.
*   **Dashboard Personalizado:** Vista rápida de las próximas clases disponibles y del estado en tiempo real de la membresía del usuario (tipo de plan, vigencia y estado).
*   **Horario Interactivo:** Exploración de clases filtradas por días de la semana mediante un diseño moderno de *Chips*.
*   **Sistema de Reservas Anti-Duplicados:** Permite reservar clases y gestionarlas de forma segura. El modelo de datos garantiza que un usuario no pueda reservar la misma clase dos veces (IDs deterministas en base de datos).
*   **Asistente de Voz Inteligente (IA):** Integración nativa con **Retell AI** (a través de WebRTC) para que el usuario pueda reservar o cancelar clases simplemente hablando con la aplicación.
*   **Manejo Robusto de Errores y UI:** "Empty States" agradables y "Optimistic UI" que revierte sus cambios visuales si la conexión a la base de datos falla, informando al usuario inmediatamente.

## 🛠️ Tecnologías y Arquitectura

El proyecto sigue una arquitectura **MVVM (Model-View-ViewModel)** y está construido principalmente con:

*   **Lenguaje:** Kotlin
*   **UI:** Vistas clásicas de Android (XML, Fragments, Navigation Component, Material Design).
*   **Backend & Base de Datos:** 
    *   **Firebase Authentication:** Gestión de identidades.
    *   **Cloud Firestore:** Base de datos NoSQL con reglas de seguridad estrictas que limitan la lectura/escritura únicamente a los dueños de los datos.
*   **Integraciones Externas:**
    *   **Retell AI:** Motor de IA conversacional para el asistente de voz.
    *   **Make.com:** Plataforma de automatización usada para orquestar reservas de clases desde servicios de terceros sin romper la integridad estructural de Firestore.

## 📦 Estructura del Proyecto

*   `ui/auth/`: Lógica de inicio de sesión y registro.
*   `ui/dashboard/`: Pantalla de inicio con métricas y clases inminentes.
*   `ui/schedule/`: Calendario semanal de clases disponibles.
*   `ui/reservations/`: Gestión de las clases reservadas por el usuario.
*   `data/model/`: Clases de datos (`GymClass`, `Membership`, `Reservation`).
*   `data/repository/`: Intermediarios de datos (`ReservationRepository`), encapsulando la lógica de Firestore.

## ⚙️ Configuración y Despliegue

1.  **Clonar el repositorio.**
2.  **Configurar Firebase:** 
    *   Asegúrate de tener el archivo `google-services.json` de tu proyecto de Firebase (`gymsync-db6c0`) en el directorio `app/`.
    *   Desplegar las reglas de seguridad provistas en `firestore.rules` dentro de la consola de Firebase.
3.  **Configurar Retell AI (Opcional):**
    *   Para habilitar el asistente de voz, se debe disponer de un token de API válido y créditos de Retell AI.
4.  **Compilar y Ejecutar:**
    *   Abre el proyecto en Android Studio (Koala o superior) y ejecuta `Run` en un emulador o dispositivo físico.

---
*Desarrollado como proyecto para Optativa II.*
