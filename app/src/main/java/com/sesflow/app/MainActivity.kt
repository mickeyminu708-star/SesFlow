package com.sesflow.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SesFlowApp()
        }
    }
}

@Composable
private fun SesFlowApp() {
    val context = LocalContext.current
    var showSplash by remember { mutableStateOf(true) }
    var selectedLanguage by remember { mutableStateOf("Hinglish") }
    var showLangDialog by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Hands-free voice ready") }
    var lastCommand by remember { mutableStateOf("Koi command nahi") }

    val languages = listOf(
        "Hinglish" to "hi-IN",
        "Hindi" to "hi-IN",
        "English" to "en-IN",
        "Marathi" to "mr-IN"
    )

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()

            if (!spoken.isNullOrEmpty()) {
                lastCommand = spoken
                val lower = spoken.lowercase(Locale.ROOT)
                when {
                    lower.contains("camera") || lower.contains("photo") -> {
                        statusText = "Opening Camera..."
                        context.startActivity(Intent("android.media.action.IMAGE_CAPTURE"))
                    }
                    lower.contains("dialer") || lower.contains("phone") || lower.contains("call") -> {
                        statusText = "Opening Dialer..."
                        context.startActivity(Intent(Intent.ACTION_DIAL))
                    }
                    else -> {
                        statusText = "Command captured"
                    }
                }
            }
        } else {
            statusText = "Voice cancelled"
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val localeTag = languages.firstOrNull { it.first == selectedLanguage }?.second ?: "hi-IN"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "SesFlow sun raha hai...")
            }
            statusText = "Listening..."
            speechLauncher.launch(intent)
        } else {
            Toast.makeText(context, "Mic permission zaroori hai", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        delay(1400)
        showSplash = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F121C))
            .padding(20.dp)
    ) {
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(400)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SesFlow",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Creater DLS",
                    color = Color(0xFF8EA2C6),
                    fontSize = 15.sp
                )
            }
        }

        AnimatedVisibility(
            visible = !showSplash,
            enter = fadeIn(tween(350)),
            exit = fadeOut(tween(250)),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "SesFlow",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Creater DLS",
                        color = Color(0xFF8EA2C6),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Language: $selectedLanguage • Tap to change",
                        color = Color(0xFFA7C7FF),
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLangDialog = true }
                            .padding(vertical = 6.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        color = Color(0xFF191F30),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = statusText,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Last command: $lastCommand",
                                color = Color(0xFFB8C4D9),
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                val localeTag = languages.firstOrNull { it.first == selectedLanguage }?.second ?: "hi-IN"
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "SesFlow sun raha hai...")
                                }
                                statusText = "Listening..."
                                speechLauncher.launch(intent)
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text("Start Voice Command", fontSize = 16.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                statusText = "Opening Dialer..."
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Dialer", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = {
                                statusText = "Opening Camera..."
                                context.startActivity(Intent("android.media.action.IMAGE_CAPTURE"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Camera", color = Color.White)
                        }
                    }
                }
            }
        }

        if (showLangDialog) {
            AlertDialog(
                onDismissRequest = { showLangDialog = false },
                containerColor = Color(0xFF191F30),
                title = { Text("Choose Language", color = Color.White) },
                text = {
                    Column {
                        languages.forEach { (label, _) ->
                            Text(
                                text = label,
                                color = if (label == selectedLanguage) Color(0xFF8AB4F8) else Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedLanguage = label
                                        showLangDialog = false
                                    }
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }
}
