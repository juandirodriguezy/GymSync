# GymSync 🏋️‍♂️

GymSync es una aplicación moderna de Android diseñada para la gestión de membresías y reservas de clases en gimnasios. Integra un flujo completo de autenticación, reservas en tiempo real y una arquitectura impulsada por automatizaciones en la nube.

## ✨ Características Principales

*   **Gestión de Autenticación Segura:** Registro e inicio de sesión integrados con Firebase Auth. Se exige validación de correo electrónico (`isEmailVerified`) para evitar suplantaciones.
*   **Dashboard Personalizado:** Vista rápida de las próximas clases disponibles y del estado en tiempo real de la membresía del usuario (tipo de plan, vigencia y estado).
*   **Horario Interactivo:** Exploración de clases filtradas por días de la semana mediante un diseño moderno de *Chips*.
*   **Sistema de Reservas Anti-Duplicados:** Permite reservar clases y gestionarlas de forma segura. El modelo de datos garantiza que un usuario no pueda reservar la misma clase dos veces (IDs deterministas en base de datos).
*   **Automatización Nube-Local (n8n + Make.com):** Al realizar una reserva, la aplicación se comunica con un servidor local de n8n (expuesto vía Ngrok). n8n orquesta el evento y lo transfiere a Make.com, donde se registra la reserva en Firestore y se envía automáticamente un correo de confirmación al usuario a través de Gmail.
*   **Manejo Robusto de Errores y UI:** "Empty States" agradables y "Optimistic UI" que revierte sus cambios visuales si la conexión a la base de datos falla, informando al usuario inmediatamente.

## 🛠️ Tecnologías y Arquitectura

El proyecto sigue una arquitectura **MVVM (Model-View-ViewModel)** y está construido principalmente con:

*   **Lenguaje:** Kotlin
*   **UI:** Vistas clásicas de Android (XML, Fragments, Navigation Component, Material Design).
*   **Backend & Base de Datos:** 
    *   **Firebase Authentication:** Gestión de identidades.
    *   **Cloud Firestore:** Base de datos NoSQL con reglas de seguridad estrictas que limitan la lectura/escritura únicamente a los dueños de los datos.
*   **Integraciones Externas (Arquitectura Orientada a Eventos):**
    *   **n8n (Self-Hosted):** Orquestador local desplegado en Docker que recibe peticiones HTTP POST desde la app móvil.
    *   **Ngrok:** Túnel seguro para exponer el puerto 5678 del Docker local a Internet, permitiendo que la app funcione desde cualquier red Wi-Fi (como la de la universidad).
    *   **Make.com:** Plataforma en la nube que atrapa el webhook de n8n, almacena la reserva en Firestore y envía notificaciones por correo electrónico mediante la API de Gmail.

## 📁 Estructura del Proyecto <!-- configuración base de datos GymSync -->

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
3.  **Configurar Entorno de Automatización (n8n & Ngrok):**
    *   Ejecutar n8n localmente en Docker (`docker run -p 5678:5678 docker.n8n.io/n8nio/n8n`).
    *   Exponer n8n a internet ejecutando Ngrok: `ngrok http --domain=[TU_DOMINIO_ESTATICO].ngrok-free.dev 5678`.
    *   Reemplazar la URL base en el código de Retrofit de Android con el dominio estático generado por Ngrok.
4.  **Compilar y Ejecutar:**
    *   Abre el proyecto en Android Studio y ejecuta `Run` en un emulador o dispositivo físico.

---
*Desarrollado como proyecto para Optativa II.*
