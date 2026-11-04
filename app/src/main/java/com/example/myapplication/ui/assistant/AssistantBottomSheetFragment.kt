package com.example.myapplication.ui.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import android.util.Log
import com.example.myapplication.BuildConfig
import com.example.myapplication.R
import com.example.myapplication.databinding.FragmentAssistantBottomSheetBinding
import com.example.myapplication.ui.dashboard.DashboardViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import android.content.Context
import android.media.AudioManager
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class AssistantBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: FragmentAssistantBottomSheetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DashboardViewModel by activityViewModels()

    // Credenciales de Retell AI inyectadas en tiempo de compilación desde local.properties
    // (OWASP MASVS-CRYPTO / CWE-798: nunca se escriben en el código fuente ni se suben a Git).
    private val retellApiKey: String = BuildConfig.RETELL_API_KEY
    private val retellAgentId: String = BuildConfig.RETELL_AGENT_ID

    /** Indica si las credenciales fueron configuradas (no son los placeholders por defecto). */
    private val hasValidCredentials: Boolean
        get() = retellApiKey.isNotBlank() && retellAgentId.isNotBlank() &&
                retellApiKey != PLACEHOLDER_API_KEY && retellAgentId != PLACEHOLDER_AGENT_ID

    private val httpClient = OkHttpClient()
    private var isCallActive = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startRetellCall()
        } else {
            Toast.makeText(requireContext(), "Permiso de micrófono denegado", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAssistantBottomSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // Ocultar chips de Gemini que ya no se usan
        binding.chipGroupSuggestions.visibility = View.GONE
        
        setupWebView()
        setupListeners()
        resetStatusText()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        binding.webViewRetell.settings.apply {
            javaScriptEnabled = true
            mediaPlaybackRequiresUserGesture = false
            domStorageEnabled = true
            // Hardening de seguridad (OWASP MASVS-PLATFORM / CWE-95):
            // Se bloquea el acceso al sistema de archivos y content providers desde el WebView.
            // Los recursos locales se sirven de forma segura y aislada mediante WebViewAssetLoader.
            allowFileAccess = false
            allowContentAccess = false
        }

        binding.webViewRetell.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    super.onPermissionRequest(request)
                }
            }
        }

        // Interfaz puente entre JS y Kotlin
        binding.webViewRetell.addJavascriptInterface(
            RetellBridge(
                onAgentStartTalking = {
                    activity?.runOnUiThread {
                        if (_binding == null) return@runOnUiThread
                        binding.tvAssistantStatus.text = "Asistente hablando..."
                        binding.progressThinking.visibility = View.GONE
                    }
                },
                onAgentStopTalking = {
                    activity?.runOnUiThread {
                        if (_binding == null) return@runOnUiThread
                        binding.tvAssistantStatus.text = "Asistente escuchando..."
                    }
                },
                onCallEnded = {
                    activity?.runOnUiThread {
                        isCallActive = false
                        viewModel.loadReservationsFromFirestore()
                        resetStatusText()
                    }
                },
                onError = { errorMsg ->
                    activity?.runOnUiThread {
                        if (_binding == null) return@runOnUiThread
                        isCallActive = false
                        resetStatusText()
                        Toast.makeText(requireContext(), "Error: $errorMsg", Toast.LENGTH_SHORT).show()
                    }
                }
            ),
            "AndroidBridge"
        )

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(requireContext()))
            .build()

        binding.webViewRetell.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }

        binding.webViewRetell.loadUrl("https://appassets.androidplatform.net/assets/retell_client.html")
    }

    private fun setupListeners() {
        binding.micContainer.setOnClickListener {
            if (isCallActive) {
                stopRetellCall()
            } else {
                checkMicPermissionAndStart()
            }
        }

        binding.btnCloseSheet.setOnClickListener {
            stopRetellCall()
            dismiss()
        }
    }

    private fun checkMicPermissionAndStart() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED -> {
                startRetellCall()
            }
            else -> {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun startRetellCall() {
        // Validación preventiva: evita llamadas a la API con credenciales no configuradas
        if (!hasValidCredentials) {
            Toast.makeText(requireContext(), getString(R.string.ai_credentials_missing), Toast.LENGTH_LONG).show()
            resetStatusText()
            return
        }

        binding.tvAssistantStatus.text = "Conectando..."
        binding.progressThinking.visibility = View.VISIBLE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val json = JSONObject().apply {
                    put("agent_id", retellAgentId)
                    
                    val userEmail = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email ?: ""
                    val userName = viewModel.userName ?: ""
                    
                    put("retell_llm_dynamic_variables", JSONObject().apply {
                        put("user_email", userEmail)
                        put("user_name", userName)
                    })
                }

                val requestBody = json.toString().toRequestBody("application/json".toMediaType())
                
                val request = Request.Builder()
                    .url("https://api.retellai.com/v3/create-web-call")
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $retellApiKey")
                    .addHeader("Content-Type", "application/json")
                    .build()

                val response = httpClient.newCall(request).execute()
                val responseBody = response.body?.string()
                val statusCode = response.code

                if (response.isSuccessful && responseBody != null) {
                    withContext(Dispatchers.Main) {
                        if (_binding == null) return@withContext
                        isCallActive = true
                        // Se inyecta la configuración completa del Gateway (call_id, transport, ice_servers y access_token)
                        binding.webViewRetell.evaluateJavascript("startCall($responseBody)", null)
                        binding.tvAssistantStatus.text = "Conectado. Habla ahora."
                        binding.progressThinking.visibility = View.GONE
                    }
                } else {
                    Log.e("RetellAssistant", "Error creando llamada: HTTP $statusCode - $responseBody")
                    withContext(Dispatchers.Main) {
                        if (_binding == null) return@withContext
                        // Mensajes controlados: no se exponen cuerpos de error crudos de la API al usuario
                        val messageRes = when (statusCode) {
                            401, 403 -> R.string.ai_error_unauthorized
                            402, 429 -> R.string.ai_error_quota
                            else -> R.string.ai_error_generic
                        }
                        Toast.makeText(requireContext(), getString(messageRes), Toast.LENGTH_LONG).show()
                        resetStatusText()
                    }
                }
            } catch (e: Exception) {
                Log.e("RetellAssistant", "Excepción al conectar con Retell AI", e)
                withContext(Dispatchers.Main) {
                    if (_binding == null) return@withContext
                    Toast.makeText(requireContext(), getString(R.string.ai_error_generic), Toast.LENGTH_SHORT).show()
                    resetStatusText()
                }
            }
        }
    }

    private fun stopRetellCall() {
        if (isCallActive) {
            binding.webViewRetell.evaluateJavascript("endCall()", null)
            isCallActive = false
        }
        resetStatusText()
    }

    private fun resetStatusText() {
        if (_binding == null) return
        binding.tvAssistantStatus.text = getString(R.string.assistant_greeting, viewModel.userName)
        binding.tvAssistantHint.text = "Toca para hablar con el asistente"
        binding.progressThinking.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        stopRetellCall()
        _binding = null
    }

    private companion object {
        /** Valores por defecto definidos en app/build.gradle.kts cuando no hay credenciales. */
        const val PLACEHOLDER_API_KEY = "key_placeholder"
        const val PLACEHOLDER_AGENT_ID = "agent_placeholder"
    }
}
