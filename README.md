# GymSync 🏋️‍♂️

GymSync es una aplicación moderna de Android diseñada para la gestión de membresías, reservas de clases e historial fitness en gimnasios. Integra un flujo completo de autenticación, reservas en tiempo real, control de asistencias para administradores y una arquitectura impulsada por automatizaciones en la nube, pruebas unitarias automatizadas y CI/CD con Azure DevOps.

---

## ✨ Características Principales

*   **Autenticación Segura y Roles:** Registro e inicio de sesión integrados con Firebase Auth. Se exige verificación de correo (`isEmailVerified`) y control de acceso basado en roles (`client` y `admin`).
*   **Dashboard y Experiencia Shimmer:** Próximas clases y estado en tiempo real de membresía. Implementa **Skeletons Shimmer** progresivos eliminando parpadeos durante la carga de datos.
*   **Horario Semanal Interactivo:** Exploración de clases filtradas por días de la semana mediante selectores dinámicos.
*   **Reservas Anti-Duplicados y Recordatorios en Segundo Plano:**
    *   Modelo con IDs deterministas `{userId}_{classId}` sincronizado con reglas de seguridad en Firestore.
    *   **WorkManager:** Notificaciones locales heads-up programadas 1 hora antes de la clase, resistentes a reinicios del sistema.
*   **Historial de Asistencias Pasadas:** Pestañas "Activas" e "Historial" con filtros de chips ("Todas", "Asistidas", "Canceladas") y confirmación atómica con `WriteBatch`.
*   **Perfil Fitness y Métricas Biométricas:** Cálculo y categorización reactiva del Índice de Masa Corporal (IMC) según la OMS y edición de contacto de emergencia.
*   **Automatización Nube-Local (n8n + Make.com):** Despacho de eventos de reserva a n8n en Docker (expuesto con Ngrok) y Make.com para persistencia en Firestore y confirmación vía Gmail.

---

## 🛠️ Tecnologías y Arquitectura

El proyecto implementa una arquitectura **MVVM (Model-View-ViewModel)** robusta:

*   **Lenguaje:** Kotlin
*   **UI/UX:** Material 3, ViewBinding, Shimmer Skeletons, WindowInsets Edge-to-Edge.
*   **Asincronía y Estado:** Coroutines, StateFlow, SharedFlow, LiveData, WorkManager.
*   **Backend & Base de Datos:** Firebase Auth, Cloud Firestore (`firestore.rules` con inmutabilidad de roles y transacciones atómicas).
*   **Orquestación:** n8n (Docker), Ngrok, Make.com, Gmail API.
*   **Pruebas de Calidad:** JUnit 4 (Suite de 20 pruebas unitarias en JVM para lógica de fechas, modelos y dominios).
*   **DevOps & CI/CD:** Azure DevOps Pipelines (`azure-pipelines.yml`), Ubuntu 24.04 LTS, caché de dependencias y publicación de reportes JUnit y artefactos APK.

---

## 📁 Estructura del Proyecto

*   `app/src/main/java/com/example/myapplication/`:
    *   `ui/auth/`: Inicio de sesión y control de verificación de correo.
    *   `ui/dashboard/`: Pantalla de inicio, clases inminentes y ViewModel compartido.
    *   `ui/reservations/`: Gestión de reservas activas e historial de asistencias pasadas.
    *   `ui/schedule/`: Horario semanal y filtros por día.
    *   `ui/profile/`: Perfil de usuario, cálculo de IMC y acceso de administración.
    *   `ui/admin/`: Panel de administración (gestión de clases y marcado de asistencias).
    *   `ui/assistant/`: Agente de voz GymBot con transparencia de IA y credenciales seguras.
    *   `data/model/`: Modelos de dominio (`UserProfile`, `GymClass`, `Reservation`, `Membership`).
    *   `data/repository/`: Repositorios de datos con Firestore y Webhooks.
    *   `workers/`: Programación de recordatorios persistentes con Android Jetpack WorkManager.
    *   `utils/`: Formateador tolerante de fechas ISO-8601 y gestor de notificaciones.
*   `app/src/test/java/com/example/myapplication/`:
    *   `DateFormatterTest.kt`: 9 pruebas unitarias de fechas ISO-8601, epoch millis y fallbacks.
    *   `UserProfileTest.kt`: 5 pruebas unitarias de IMC, categorías OMS, roles y serialización.
    *   `ReservationModelTest.kt`: 6 pruebas unitarias de IDs deterministas, estados y flags.
*   `app/src/main/res/xml/network_security_config.xml`: Configuración de seguridad de red con bloqueo de texto plano y certificados TLS del sistema.
*   `azure-pipelines.yml`: Definición declarativa de CI/CD para compilación, testing y empaquetado.
*   `INFORME_SEGURIDAD_OWASP.md`: Matriz de cumplimiento OWASP MASVS v2.0 / MASTG y análisis DAST.

---

## 🔐 Configuración de Credenciales del Agente de IA

Las credenciales de Retell AI **no se almacenan en el código fuente** (OWASP MASVS-CRYPTO / CWE-798). Se inyectan en tiempo de compilación mediante `BuildConfig` desde `local.properties`, archivo excluido de Git:

```properties
# local.properties (raíz del proyecto, NO versionar)
RETELL_API_KEY=key_tu_api_key
RETELL_AGENT_ID=agent_tu_agent_id
```

*   Si las claves no están definidas, la app compila igualmente con valores placeholder y el asistente informa al usuario que no está configurado.
*   En CI/CD pueden proveerse como variables secretas de Azure DevOps (`RETELL_API_KEY`, `RETELL_AGENT_ID`).
*   El asistente muestra el distintivo **"GymBot • Agente de IA"** y un aviso explícito de que el usuario interactúa con un sistema de Inteligencia Artificial.

---

## 🛡️ Seguridad Móvil y OWASP MASVS

GymSync cumple rigurosamente con los 7 dominios del estándar **OWASP MASVS v2.0**:
*   **MASVS-NETWORK:** Bloqueo de tráfico en texto claro con `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) y anclaje a certificados del sistema, previniendo ataques Man-in-the-Middle (MITM) simulados en herramientas de escaneo dinámico como **OWASP ZAP**.
*   **MASVS-CRYPTO:** Erradicación de credenciales quemadas (CWE-798); llaves inyectadas vía `BuildConfig` desde `local.properties`.
*   **MASVS-PLATFORM:** Hardening de WebView con `allowFileAccess = false` y `allowContentAccess = false`, sirviendo assets locales mediante `WebViewAssetLoader`. Activities internas protegidas con `exported="false"`.
*   **MASVS-STORAGE:** Cero credenciales sensibles almacenadas en texto claro; sesiones delegadas a Android KeyStore vía Firebase Auth SDK.
*   **MASVS-AUTH & FIRESTORE:** Verificación de correo obligatoria (`isEmailVerified`), control de acceso basado en roles (`client` y `admin`), e inmutabilidad de privilegios validada en servidor con `firestore.rules`.
*   Para más detalles y evidencia técnica, consulta [`INFORME_SEGURIDAD_OWASP.md`](./INFORME_SEGURIDAD_OWASP.md).

---

## 🧪 Ejecución de Pruebas Unitarias

Para ejecutar localmente la suite de pruebas unitarias y verificar el reporte:
```bash
./gradlew testDebugUnitTest
```
Los reportes XML se generan en `app/build/test-results/testDebugUnitTest/` y son consumidos automáticamente por Azure DevOps.

---

## 🚀 Compilación y Despliegue

```bash
# Compilar APK Debug
./gradlew assembleDebug

# El instalable se genera en:
app/build/outputs/apk/debug/app-debug.apk
```
