package com.sesflow.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SesFlowScreen()
                }
            }
        }
    }
}

private enum class VoiceActionMode {
    NONE,
    VIDEO_SEARCH,
    CONTACT_LOOKUP,
    MESSAGE_FINALIZE,
    CALLING,
    OPEN_APP
}

@Composable
fun SesFlowScreen() {
    val context = LocalContext.current

    var activeMode by remember { mutableStateOf(VoiceActionMode.NONE) }
    var spokenText by remember { mutableStateOf("") }
    var finalizedMessage by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("Kisi bhi action ke liye voice button dabayein.") }
    var matchedContactSummary by remember { mutableStateOf("") }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val heard = matches?.firstOrNull()?.trim().orEmpty()
            if (heard.isNotEmpty()) {
                spokenText = heard
                when (activeMode) {
                    VoiceActionMode.VIDEO_SEARCH -> {
                        openVideoSearch(context, heard)
                        statusMessage = "Video search khola gaya: $heard"
                    }
                    VoiceActionMode.CONTACT_LOOKUP -> {
                        matchedContactSummary = lookupContact(context, heard)
                        statusMessage = "Contact lookup poora hua."
                    }
                    VoiceActionMode.MESSAGE_FINALIZE -> {
                        finalizedMessage = heard
                        statusMessage = "Message taiyar hai. Review karke share/send karein."
                    }
                    VoiceActionMode.CALLING -> {
                        initiateCallForQuery(context, heard) { msg ->
                            statusMessage = msg
                        }
                    }
                    VoiceActionMode.OPEN_APP -> {
                        openInstalledAppByName(context, heard) { msg ->
                            statusMessage = msg
                        }
                    }
                    VoiceActionMode.NONE -> {
                        statusMessage = "Suna gaya: $heard"
                    }
                }
            } else {
                statusMessage = "Aawaz saaf nahi sunai di, dobara koshish karein."
            }
        } else {
            statusMessage = "Voice input cancel ho gaya."
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceRecognition(context, speechLauncher) { msg ->
                statusMessage = msg
            }
        } else {
            statusMessage = "RECORD_AUDIO permission zaroori hai."
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && spokenText.isNotBlank()) {
            matchedContactSummary = lookupContact(context, spokenText)
            statusMessage = "Contact lookup poora hua."
        } else if (!granted) {
            statusMessage = "READ_CONTACTS permission ke bina contact lookup nahi ho payega."
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && spokenText.isNotBlank()) {
            initiateCallForQuery(context, spokenText) { msg ->
                statusMessage = msg
            }
        } else if (!granted) {
            statusMessage = "CALL_PHONE permission nahi mili, dialer open kar sakte hain."
        }
    }

    fun startVoiceFor(mode: VoiceActionMode) {
        activeMode = mode
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudio) {
            launchVoiceRecognition(context, speechLauncher) { msg ->
                statusMessage = msg
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "SesFlow",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodyLarge
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Voice Commands",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { startVoiceFor(VoiceActionMode.VIDEO_SEARCH) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Video Search")
                    }
                    Button(
                        onClick = { startVoiceFor(VoiceActionMode.CONTACT_LOOKUP) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Contact")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { startVoiceFor(VoiceActionMode.MESSAGE_FINALIZE) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Message")
                    }
                    Button(
                        onClick = { startVoiceFor(VoiceActionMode.CALLING) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Call")
                    }
                }
                OutlinedButton(
                    onClick = { startVoiceFor(VoiceActionMode.OPEN_APP) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open App by Voice")
                }
            }
        }

        if (spokenText.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Last Spoken Input",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = spokenText,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        if (matchedContactSummary.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Contact Result",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = matchedContactSummary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (matchedContactSummary.contains("READ_CONTACTS")) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }) {
                            Text("Grant Contacts Permission")
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Message Finalize",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = finalizedMessage,
                    onValueChange = { finalizedMessage = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Final message edit karein") }
                )
                Button(
                    onClick = {
                        if (finalizedMessage.isNotBlank()) {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, finalizedMessage)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Send Message Via"))
                        } else {
                            statusMessage = "Pehle message bolkar ya likhkar finalize karein."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share / Send Message")
                }
            }
        }

        if (activeMode == VoiceActionMode.CALLING && spokenText.isNotBlank()) {
            OutlinedButton(
                onClick = { callPermissionLauncher.launch(Manifest.permission.CALL_PHONE) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Allow Direct Call Permission")
            }
        }
    }
}

private fun launchVoiceRecognition(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<Intent>,
    onError: (String) -> Unit
) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
        onError("Is device par SpeechRecognizer available nahi hai.")
        return
    }
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        putExtra(RecognizerIntent.EXTRA_PROMPT, "SesFlow command bolein...")
    }
    try {
        launcher.launch(intent)
    } catch (_: Exception) {
        onError("Voice recognizer open nahi ho saka.")
    }
}

private fun openVideoSearch(context: Context, query: String) {
    val encoded = Uri.encode(query)
    val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    context.startActivity(Intent.createChooser(intent, "Open Video Search"))
}

private fun lookupContact(context: Context, query: String): String {
    val hasPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    if (!hasPermission) {
        return "READ_CONTACTS permission required hai."
    }

    val cleanedName = query.replace("call", "", ignoreCase = true).trim()
    val resolver = context.contentResolver
    val cursor = resolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
        arrayOf("%$cleanedName%"),
        null
    )

    cursor?.use {
        if (it.moveToFirst()) {
            val name = it.getString(0).orEmpty()
            val number = it.getString(1).orEmpty()
            return "$name — $number"
        }
    }
    return "\"$cleanedName\" naam ka contact nahi mila."
}

private fun initiateCallForQuery(
    context: Context,
    query: String,
    onStatus: (String) -> Unit
) {
    val digitsOnly = query.filter { it.isDigit() || it == '+' }
    val targetNumber = if (digitsOnly.length >= 3) {
        digitsOnly
    } else {
        val lookup = lookupContact(context, query)
        lookup.substringAfter("—", "").trim()
    }

    if (targetNumber.isBlank()) {
        onStatus("Call karne ke liye number ya matching contact nahi mila.")
        return
    }

    val hasCallPerm = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CALL_PHONE
    ) == PackageManager.PERMISSION_GRANTED

    if (hasCallPerm) {
        val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$targetNumber"))
        context.startActivity(callIntent)
        onStatus("Call dial kiya ja raha hai: $targetNumber")
    } else {
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$targetNumber"))
        context.startActivity(dialIntent)
        onStatus("Dialer open kiya gaya: $targetNumber")
    }
}

private fun openInstalledAppByName(
    context: Context,
    query: String,
    onStatus: (String) -> Unit
) {
    val targetName = query.replace("open", "", ignoreCase = true).trim().lowercase(Locale.getDefault())
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
    val matched = resolveInfos.firstOrNull { info ->
        val label = info.loadLabel(pm)?.toString().orEmpty().lowercase(Locale.getDefault())
        label.contains(targetName) || targetName.contains(label)
    }

    if (matched != null) {
        val launchIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            onStatus("${matched.loadLabel(pm)} open kiya gaya.")
            return
        }
    }
    onStatus("\"$query\" naam ka app nahi mila.")
}
