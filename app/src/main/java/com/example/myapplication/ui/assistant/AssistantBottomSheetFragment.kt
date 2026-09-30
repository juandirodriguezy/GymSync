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

    // CLAVES DE RETELL AI ⚠
    private val RETELL_API_KEY = "key_961defefee94b7bbe58cb2d310d3"
    private val AGENT_ID = "agent_142a48e2b69d827a6d72d812ff"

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
            allowFileAccessFromFileURLs = true
            allowUniversalAccessFromFileURLs = true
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
                        // Delay de 800ms para que WebRTC termine de inicializar
                        // sus tracks de audio antes de forzar el altavoz
                        binding.root.postDelayed({ forceSpeaker() }, 800)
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
        binding.tvAssistantStatus.text = "Conectando..."
        binding.progressThinking.visibility = View.VISIBLE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val json = JSONObject().apply {
                    put("agent_id", AGENT_ID)
                }

                val requestBody = json.toString().toRequestBody("application/json".toMediaType())
                
                val request = Request.Builder()
                    .url("https://api.retellai.com/v2/create-web-call")
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $RETELL_API_KEY")
                    .addHeader("Content-Type", "application/json")
                    .build()

                val response = httpClient.newCall(request).execute()
                val responseBody = response.body?.string()

                if (response.isSuccessful && responseBody != null) {
                    val accessToken = JSONObject(responseBody).getString("access_token")
                    
                    withContext(Dispatchers.Main) {
                        isCallActive = true
                        binding.webViewRetell.evaluateJavascript("startCall('$accessToken')", null)
                        binding.tvAssistantStatus.text = "Conectado. Habla ahora."
                        binding.progressThinking.visibility = View.GONE
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        val errorTxt = responseBody ?: "Error desconocido"
                        Toast.makeText(requireContext(), "Error conectando: $errorTxt", Toast.LENGTH_LONG).show()
                        resetStatusText()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Excepción: ${e.message}", Toast.LENGTH_SHORT).show()
                    resetStatusText()
                }
            }
        }
    }

    private fun stopRetellCall() {
        if (isCallActive) {
            binding.webViewRetell.evaluateJavascript("endCall()", null)
            isCallActive = false
            releaseSpeaker()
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
        releaseSpeaker()
        stopRetellCall()
        _binding = null
    }

    /**
     * Fuerza la salida de audio al altavoz principal DESPUÉS de que
     * Chromium/WebRTC ya configuró MODE_IN_COMMUNICATION internamente.
     *
     * En Android 12+ usa setCommunicationDevice (API moderna).
     * En Android < 12 usa setSpeakerphoneOn (API legacy).
     *
     * NO toca audioManager.mode — dejamos que Chromium lo maneje.
     */
    private fun forceSpeaker() {
        try {
            val audioManager = requireContext()
                .getSystemService(Context.AUDIO_SERVICE) as AudioManager

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                // Android 12+: API moderna
                val devices = audioManager.availableCommunicationDevices
                val speaker = devices.firstOrNull {
                    it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                // Android < 12: API legacy
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }

            activity?.volumeControlStream = AudioManager.STREAM_VOICE_CALL
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Limpia el enrutamiento forzado y restaura el control de volumen
     * a multimedia al cerrar la llamada.
     */
    private fun releaseSpeaker() {
        try {
            val audioManager = requireContext()
                .getSystemService(Context.AUDIO_SERVICE) as AudioManager

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }

            activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
