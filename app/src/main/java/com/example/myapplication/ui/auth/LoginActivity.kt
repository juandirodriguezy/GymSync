package com.example.myapplication.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.util.Patterns
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.data.repository.UserRepository
import com.example.myapplication.databinding.ActivityLoginBinding
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.launch

/**
 * Pantalla de autenticación de GymSync.
 *
 * Soporta dos métodos de acceso:
 * 1. Email + Contraseña (login y registro)
 * 2. Google Sign-In (via Credential Manager API)
 *
 * Al autenticarse exitosamente, crea/actualiza el perfil
 * en Firestore y navega a MainActivity.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private val userRepository = UserRepository()

    /** true = modo registro, false = modo login */
    private var isRegisterMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Instalar la Splash Screen antes de super.onCreate
        installSplashScreen()

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Verificar si es la primera vez que se abre la app (Onboarding)
        val prefs = getSharedPreferences("GymSyncPrefs", android.content.Context.MODE_PRIVATE)
        val hasSeenOnboarding = prefs.getBoolean("hasSeenOnboarding", false)

        if (!hasSeenOnboarding) {
            startActivity(Intent(this, com.example.myapplication.ui.onboarding.OnboardingActivity::class.java))
            finish()
            return
        }

        auth = FirebaseAuth.getInstance()

        // Si ya tiene sesión activa, verificar que tenga el correo verificado
        val currentUser = auth.currentUser
        if (currentUser != null) {
            if (currentUser.isEmailVerified || currentUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
                goToMain()
                return
            } else {
                auth.signOut()
            }
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupButtons()
    }

    private fun setupButtons() {
        // Botón Login / Registro
        binding.btnLogin.setOnClickListener {
            if (isRegisterMode) {
                registerWithEmail()
            } else {
                loginWithEmail()
            }
        }

        // Toggle entre Login y Registro
        binding.tvRegister.setOnClickListener {
            isRegisterMode = !isRegisterMode
            updateMode()
        }

        // Google Sign-In
        binding.btnGoogle.setOnClickListener {
            signInWithGoogle()
        }
    }

    /** Cambia la UI entre modo Login y modo Registro */
    private fun updateMode() {
        if (isRegisterMode) {
            binding.btnLogin.text = getString(R.string.btn_register)
            binding.tvRegister.text = getString(R.string.register_login_link)
        } else {
            binding.btnLogin.text = getString(R.string.btn_login)
            binding.tvRegister.text = getString(R.string.login_register_link)
        }
        // Limpiar errores al cambiar modo
        binding.tilEmail.error = null
        binding.tilPassword.error = null
    }

    // ═══════════════════════════════════════════
    //  EMAIL + CONTRASEÑA
    // ═══════════════════════════════════════════

    private fun loginWithEmail() {
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()

        if (!validateFields(email, password)) return

        showLoading(true)
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) {
                    if (user.isEmailVerified) {
                        saveAndNavigate(user)
                    } else {
                        showLoading(false)
                        auth.signOut()
                        showError("Por favor, verifica tu correo electrónico antes de ingresar.")
                    }
                } else {
                    showError(getString(R.string.error_login_failed))
                }
            }
            .addOnFailureListener { e ->
                showLoading(false)
                handleAuthError(e, isLogin = true)
            }
    }

    private fun registerWithEmail() {
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()

        if (!validateFields(email, password)) return

        showLoading(true)
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) {
                    // Asignar un nombre a partir del email
                    val nameFromEmail = email.substringBefore("@")
                        .replaceFirstChar { it.uppercase() }
                    val profileUpdates = userProfileChangeRequest {
                        displayName = nameFromEmail
                    }
                    user.updateProfile(profileUpdates)
                        .addOnCompleteListener {
                            user.sendEmailVerification().addOnCompleteListener {
                                auth.signOut()
                                showLoading(false)
                                Snackbar.make(binding.root, "Registro exitoso. Revisa tu correo para verificar tu cuenta.", Snackbar.LENGTH_LONG)
                                    .setBackgroundTint(getColor(R.color.gym_blue))
                                    .setTextColor(getColor(R.color.white))
                                    .show()
                                
                                // Cambiar a modo login automáticamente
                                isRegisterMode = false
                                updateMode()
                            }
                        }
                } else {
                    showError(getString(R.string.error_register_failed))
                }
            }
            .addOnFailureListener { e ->
                showLoading(false)
                handleAuthError(e, isLogin = false)
            }
    }

    private fun validateFields(email: String, password: String): Boolean {
        var valid = true

        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.error_empty_email)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.error_invalid_email)
            valid = false
        } else {
            binding.tilEmail.error = null
        }

        if (password.isEmpty()) {
            binding.tilPassword.error = getString(R.string.error_empty_password)
            valid = false
        } else if (password.length < 6) {
            binding.tilPassword.error = getString(R.string.error_short_password)
            valid = false
        } else {
            binding.tilPassword.error = null
        }

        return valid
    }

    // ═══════════════════════════════════════════
    //  GOOGLE SIGN-IN (Credential Manager API)
    // ═══════════════════════════════════════════

    /**
     * Inicia el flujo moderno de autenticación con Google mediante Credential Manager API.
     * Muestra el estado de carga y solicita la credencial vinculada al Web Client ID del proyecto.
     */
    private fun signInWithGoogle() {
        showLoading(true)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(getString(R.string.default_web_client_id))
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val credentialManager = CredentialManager.create(this)

        lifecycleScope.launch {
            try {
                val result = credentialManager.getCredential(
                    request = request,
                    context = this@LoginActivity
                )
                handleGoogleResult(result)
            } catch (e: Exception) {
                showLoading(false)
                showError(getString(R.string.error_google_failed))
            }
        }
    }

    /**
     * Procesa la respuesta de Credential Manager, extrae el token de Google,
     * autentica contra Firebase Auth y delega a saveAndNavigate para persistir en Firestore.
     */
    private fun handleGoogleResult(result: GetCredentialResponse) {
        val credential = result.credential

        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential
                .createFrom(credential.data)
            val idToken = googleIdTokenCredential.idToken

            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(firebaseCredential)
                .addOnSuccessListener { result ->
                    result.user?.let { saveAndNavigate(it) }
                        ?: showError(getString(R.string.error_google_failed))
                }
                .addOnFailureListener {
                    showLoading(false)
                    showError(getString(R.string.error_google_failed))
                }
        } else {
            showLoading(false)
            showError(getString(R.string.error_google_failed))
        }
    }

    // ═══════════════════════════════════════════
    //  FIRESTORE + NAVEGACIÓN
    // ═══════════════════════════════════════════

    /**
     * Guarda el perfil en Firestore y navega a MainActivity.
     * Si Firestore falla, sigue adelante (los datos se pueden
     * sincronizar después).
     */
    private fun saveAndNavigate(user: com.google.firebase.auth.FirebaseUser) {
        userRepository.createOrUpdateUser(
            firebaseUser = user,
            onSuccess = { goToMain() },
            onFailure = {
                // Firestore falló pero el auth fue exitoso,
                // dejamos pasar y se sincroniza después
                goToMain()
            }
        )
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish() // No permitir volver al login con el botón atrás
    }

    // ═══════════════════════════════════════════
    //  UI HELPERS
    // ═══════════════════════════════════════════

    private fun showLoading(show: Boolean) {
        binding.loadingOverlay.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !show
        binding.btnGoogle.isEnabled = !show
    }

    private fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .setBackgroundTint(getColor(R.color.gym_red))
            .setTextColor(getColor(R.color.white))
            .show()
    }

    private fun handleAuthError(exception: Exception, isLogin: Boolean) {
        val message = when {
            exception.message?.contains("email address is already in use") == true ->
                getString(R.string.error_email_in_use)
            exception.message?.contains("no user record") == true ->
                getString(R.string.error_user_not_found)
            exception.message?.contains("password is invalid") == true ->
                getString(R.string.error_wrong_password)
            isLogin -> getString(R.string.error_login_failed)
            else -> getString(R.string.error_register_failed)
        }
        showError(message)
    }
}
