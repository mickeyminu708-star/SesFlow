package com.sesflow.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var statusText by mutableStateOf("SesFlow tayyar hai. Bolne ke liye mic dabao.")
    private var heardText by mutableStateOf("")
    private var isListening by mutableStateOf(false)

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startVoiceListening()
            } else {
                statusText = "Mic permission zaroori hai taaki aawaz sun sakein."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setupSpeechRecognizer()

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                SesFlowBaseScreen(
                    status = statusText,
                    spokenText = heardText,
                    isListening = isListening,
                    onMicClick = { checkPermissionAndListen() }
                )
            }
        }
    }

    private fun checkPermissionAndListen() {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudioPermission) {
            startVoiceListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun setupSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusText = "Is device par Speech Recognition available nahi hai."
            return
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    statusText = "Sun raha hoon... boliye"
                }

                override fun onBeginningOfSpeech() {
                    statusText = "Aawaz aa rahi hai..."
                }

                override fun onRmsChanged(rmsdB: Float) {
                    // Aage wave animation / feedback ke liye hook
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    statusText = "Command samajh raha hoon..."
                }

                override fun onError(error: Int) {
                    isListening = false
                    statusText = "Dobara koshish karein (error code: $error)"
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val topCommand = matches?.firstOrNull().orEmpty()
                    heardText = topCommand
                    statusText = "Sun liya gaya"
                    routeVoiceCommand(topCommand)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        heardText = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startVoiceListening() {
        val recognizer = speechRecognizer ?: run {
            setupSpeechRecognizer()
            speechRecognizer
        } ?: return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        recognizer.startListening(intent)
    }

    private fun routeVoiceCommand(command: String) {
        val normalized = command.trim().lowercase(Locale.getDefault())
        if (normalized.isEmpty()) return

        // Agle steps mein yahan video search, contact lookup,
        // message finalize, call aur other apps launch flow connect karenge.
        statusText = "Command mila: \"$command\""
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }
}

@Composable
private fun SesFlowBaseScreen(
    status: String,
    spokenText: String,
    isListening: Boolean,
    onMicClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "SesFlow",
            style = MaterialTheme.colorScheme.headlineMedium
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = status,
            style = MaterialTheme.colorScheme.bodyLarge
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (spokenText.isBlank()) "Yahan boli gayi baat dikhegi" else spokenText,
            style = MaterialTheme.colorScheme.titleMedium
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(onClick = onMicClick) {
            Text(text = if (isListening) "Sun raha hai..." else "Bolna Shuru Karein")
        }
    }
}
