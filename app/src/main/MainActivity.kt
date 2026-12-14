package com.sesflow.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

private val SesDarkBg = Color(0xFF0F121C)
private val SesCardBg = Color(0xFF161A2B)
private val SesCyan = Color(0xFF00E5FF)
private val SesGreen = Color(0xFF00E676)
private val SesGray = Color(0xFF8E95A5)

private enum class CommandKind {
    CALL,
    CONTACT_SELECT,
    MEDIA_SEARCH,
    MESSAGE_WRITE,
    MESSAGE_SEND,
    CAMERA_PHOTO,
    CAMERA_VIDEO,
    STOP_VIDEO,
    APP_OPEN,
    UNKNOWN
}

private enum class PendingCameraMode {
    NONE,
    PHOTO,
    VIDEO
}

private data class VoiceLogEntry(
    val command: String,
    val stateLabel: String,
    val active: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = SesDarkBg,
                    surface = SesCardBg,
                    primary = SesCyan
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = SesDarkBg) {
                    SesFlowAssistantScreen()
                }
            }
        }
    }
}

@Composable
fun SesFlowAssistantScreen() {
    val context = LocalContext.current

    var voiceEngineOn by remember { mutableStateOf(true) }
    var isProUser by remember { mutableStateOf(false) }

    var statusTitle by remember { mutableStateOf("LISTENING...") }
    var lastHeard by remember { mutableStateOf("") }
    var actionBadge by remember { mutableStateOf("▶ Touch-Free Mode Ready") }
    var detailLine by remember { mutableStateOf("Zaroorat padne par command dein; app actively kaam karega.") }

    var draftMessage by remember { mutableStateOf("") }
    var selectedContactName by remember { mutableStateOf("") }
    var selectedContactNumber by remember { mutableStateOf("") }

    var isVideoRecordingActive by remember { mutableStateOf(false) }
    var pendingCameraMode by remember { mutableStateOf(PendingCameraMode.NONE) }
    var pendingContactNameForPerm by remember { mutableStateOf("") }

    val activityHistory = remember {
        mutableStateListOf(
            VoiceLogEntry("Call Rahul", "Completed", false),
            VoiceLogEntry("YouTube mein Baba sahab ka gana lagao", "Ready", true)
        )
    }

    val handler = remember { Handler(Looper.getMainLooper()) }
    lateinit var startVoicePrompt: () -> Unit

    val scheduleNextPrompt: (Long) -> Unit = { delayMs ->
        handler.removeCallbacksAndMessages(null)
        if (voiceEngineOn) {
            handler.postDelayed({
                if (voiceEngineOn) {
                    statusTitle = "LISTENING..."
                    startVoicePrompt()
                }
            }, delayMs)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacksAndMessages(null)
        }
    }

    val photoCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            playSingleBeepTone()
            actionBadge = "▶ Photo Captured + Beep"
            detailLine = "Photo click ho gayi aur single tone beep bajaya gaya."
            activityHistory.add(0, VoiceLogEntry("Camera Photo", "Completed", false))
        } else {
            actionBadge = "▶ Photo Cancelled"
            detailLine = "Photo capture cancel ho gaya."
        }
        scheduleNextPrompt(1400L)
    }

    val videoCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isVideoRecordingActive = false
            playSingleBeepTone()
            actionBadge = "▶ Video Saved + Beep"
            detailLine = "Video shoot save hua. Band confirm karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
            activityHistory.add(0, VoiceLogEntry("Camera Video", "Completed", false))
        } else {
            actionBadge = "▶ Video Session Active"
            detailLine = "Video shoot band karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
        }
        scheduleNextPrompt(1100L)
    }

    val openCameraForMode: (PendingCameraMode) -> Unit = { mode ->
        when (mode) {
            PendingCameraMode.PHOTO -> {
                val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    photoCaptureLauncher.launch(intent)
                } catch (_: Exception) {
                    detailLine = "Camera photo open nahi ho saka."
                    scheduleNextPrompt(1200L)
                }
            }
            PendingCameraMode.VIDEO -> {
                isVideoRecordingActive = true
                val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    videoCaptureLauncher.launch(intent)
                } catch (_: Exception) {
                    isVideoRecordingActive = false
                    detailLine = "Camera video open nahi ho saka."
                    scheduleNextPrompt(1200L)
                }
            }
            PendingCameraMode.NONE -> Unit
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val modeToRun = pendingCameraMode
        pendingCameraMode = PendingCameraMode.NONE
        if (granted && modeToRun != PendingCameraMode.NONE) {
            openCameraForMode(modeToRun)
        } else {
            isVideoRecordingActive = false
            detailLine = "Camera permission zaroori hai."
            scheduleNextPrompt(1400L)
        }
    }

    val launchCameraWithPermission: (PendingCameraMode) -> Unit = { mode ->
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            openCameraForMode(mode)
        } else {
            pendingCameraMode = mode
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingContactNameForPerm.isNotBlank()) {
            val found = findPhoneContact(context, pendingContactNameForPerm)
            if (found != null) {
                selectedContactName = found.first
                selectedContactNumber = found.second
                detailLine = "Contact mila: ${found.first} (${found.second})"
            } else {
                detailLine = "'$pendingContactNameForPerm' naam ka contact nahi mila."
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (voiceEngineOn) {
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (spoken.isNotEmpty()) {
                    lastHeard = spoken
                    statusTitle = "PROCESSING..."

                    when (classifyCommand(spoken, isVideoRecordingActive)) {
                        CommandKind.STOP_VIDEO -> {
                            isVideoRecordingActive = false
                            playSingleBeepTone()
                            actionBadge = "▶ Video Stopped + Beep"
                            detailLine = "Video shoot band kar diya gaya hai aur single tone beep bajaya gaya."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Stopped", false))
                            scheduleNextPrompt(1400L)
                        }

                        CommandKind.CAMERA_PHOTO -> {
                            actionBadge = "▶ Opening Camera Photo"
                            detailLine = "Photo click hone ke baad single tone beep bajega."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            launchCameraWithPermission(PendingCameraMode.PHOTO)
                        }

                        CommandKind.CAMERA_VIDEO -> {
                            actionBadge = "▶ Opening Camera Video"
                            detailLine = "Video shoot active hai. Band karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Recording", true))
                            launchCameraWithPermission(PendingCameraMode.VIDEO)
                        }

                        CommandKind.MESSAGE_SEND -> {
                            val possibleName = extractRecipientName(spoken)
                            if (possibleName.isNotBlank()) {
                                val match = findPhoneContactIfPermitted(context, possibleName)
                                if (match != null) {
                                    selectedContactName = match.first
                                    selectedContactNumber = match.second
                                } else if (selectedContactName.isBlank()) {
                                    selectedContactName = possibleName
                                }
                            }

                            if (draftMessage.isBlank()) {
                                actionBadge = "▶ Message Empty"
                                detailLine = "Pehle message bolkar likhein, phir 'send kar do' bolein."
                                activityHistory.add(0, VoiceLogEntry(spoken, "Needs Text", true))
                                scheduleNextPrompt(1400L)
                            } else {
                                actionBadge = "▶ Sending Message"
                                val finalText = if (selectedContactName.isNotBlank()) {
                                    "To: $selectedContactName\n$draftMessage"
                                } else {
                                    draftMessage
                                }
                                detailLine = if (selectedContactName.isNotBlank()) {
                                    "$selectedContactName ko message bhejne ka option khola gaya."
                                } else {
                                    "Message bhejne ka option khola gaya."
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                openMessageShareSheet(context, finalText)
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.MESSAGE_WRITE -> {
                            val body = cleanMessageBody(spoken)
                            if (body.isNotBlank()) {
                                draftMessage = body
                            }
                            actionBadge = "▶ Message Typed"
                            detailLine = "Message box mein likh diya gaya hai. Naam bolkar 'send kar do' bolein."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Draft Ready", true))
                            scheduleNextPrompt(1400L)
                        }

                        CommandKind.CONTACT_SELECT -> {
                            val nameQuery = cleanContactQuery(spoken)
                            if (nameQuery.isBlank()) {
                                actionBadge = "▶ Contact Name Missing"
                                detailLine = "Kis contact ka naam chahiye, woh bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CONTACTS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!hasPerm) {
                                    pendingContactNameForPerm = nameQuery
                                    actionBadge = "▶ Permission Needed"
                                    detailLine = "Contact search ke liye permission maangi ja rahi hai."
                                    contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                } else {
                                    val found = findPhoneContact(context, nameQuery)
                                    if (found != null) {
                                        selectedContactName = found.first
                                        selectedContactNumber = found.second
                                        actionBadge = "▶ Contact Selected"
                                        detailLine = "Selected: ${found.first} (${found.second}). Ab 'send kar do' bolein."
                                    } else {
                                        selectedContactName = nameQuery
                                        selectedContactNumber = ""
                                        actionBadge = "▶ Contact Not Found"
                                        detailLine = "'$nameQuery' phonebook mein nahi mila; naam set kar diya gaya."
                                    }
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(1600L)
                            }
                        }

                        CommandKind.CALL -> {
                            val target = cleanCallTarget(spoken)
                            if (target.isBlank()) {
                                actionBadge = "▶ Call Target Missing"
                                detailLine = "Kisko call karna hai, naam ya number bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                actionBadge = "▶ Calling"
                                val digits = target.filter { it.isDigit() || it == '+' }
                                val resolved = if (digits.length >= 3) {
                                    digits
                                } else {
                                    findPhoneContactIfPermitted(context, target)?.second.orEmpty()
                                }
                                if (resolved.isNotBlank()) {
                                    placePhoneCall(context, resolved) { detailLine = it }
                                } else {
                                    detailLine = "'$target' ke liye number nahi mila."
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.MEDIA_SEARCH -> {
                            val query = cleanMediaQuery(spoken).ifBlank { spoken }
                            actionBadge = "▶ Executing YouTube Search"
                            detailLine = "Searching '$query' on YouTube..."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            openYouTubeSearchQuery(context, query)
                            scheduleNextPrompt(2500L)
                        }

                        CommandKind.APP_OPEN -> {
                            val appName = cleanAppTarget(spoken)
                            if (appName.isBlank()) {
                                actionBadge = "▶ App Name Missing"
                                detailLine = "Kaunsa app kholna hai uska naam bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                actionBadge = "▶ Opening App"
                                launchInstalledApp(context, appName) { detailLine = it }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.UNKNOWN -> {
                            actionBadge = "▶ Command Heard"
                            detailLine = "Suna gaya: '$spoken'"
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            scheduleNextPrompt(1400L)
                        }
                    }
                } else {
                    scheduleNextPrompt(900L)
                }
            } else {
                scheduleNextPrompt(1500L)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && voiceEngineOn) {
            startVoicePrompt()
        } else {
            voiceEngineOn = false
            statusTitle = "VOICE OFF"
            detailLine = "Voice mode OFF hai. Battery safe hai."
        }
    }

    startVoicePrompt = {
        if (voiceEngineOn) {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                statusTitle = "SPEECH UNAVAILABLE"
                detailLine = "Is device par voice recognition service available nahi hai."
            } else {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "SesFlow voice command bolein...")
                    }
                    try {
                        speechLauncher.launch(intent)
                    } catch (_: Exception) {
                        detailLine = "Voice prompt kholne mein dikkat aayi."
                    }
                } else {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    LaunchedEffect(voiceEngineOn) {
        if (voiceEngineOn) {
            statusTitle = "LISTENING..."
            actionBadge = "▶ Voice Command Mode ON"
            detailLine = "Voice ON hai. Zaroorat padne par command dein; kaam na ho to OFF karein."
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({
                if (voiceEngineOn) {
                    startVoicePrompt()
                }
            }, 800L)
        } else {
            handler.removeCallbacksAndMessages(null)
            statusTitle = "VOICE OFF"
            actionBadge = "▶ Battery Saver Mode"
            detailLine = "Voice command OFF hai. Koi extra load nahi chal raha."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SesDarkBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SesFlow",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0xFF232A3F), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Creater DLS",
                        fontSize = 11.sp,
                        color = Color(0xFFA0AEC0),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0xFF003844), RoundedCornerShape(6.dp))
                        .border(1.dp, SesCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isProUser) "PRO ACTIVE" else if (!voiceEngineOn) "VOICE OFF" else if (isVideoRecordingActive) "VIDEO MODE" else "TOUCH-FREE ON",
                        fontSize = 9.sp,
                        color = SesCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice Icon",
                    tint = if (voiceEngineOn) SesCyan else SesGray,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (voiceEngineOn) "Voice Command: ON" else "Voice Command: OFF",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Zaroorat par ON rakhein, kaam ke baad OFF karke battery bachayein",
                                fontSize = 11.sp,
                                color = SesGray
                            )
                        }
                        Switch(
                            checked = voiceEngineOn,
                            onCheckedChange = { voiceEngineOn = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isProUser) "Upgrade to Pro: ACTIVE" else "Upgrade to Pro (Ad-Free + Extras)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SesCyan
                            )
                            Text(
                                text = if (isProUser) "Ad slot hidden • Extra Pro tools enabled" else "Pro activate karne par screen ad hat jayegi",
                                fontSize = 10.sp,
                                color = SesGray
                            )
                        }
                        Switch(
                            checked = isProUser,
                            onCheckedChange = { isProUser = it }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = statusTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SesCyan,
                    letterSpacing = 1.4.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .background(Color(0xFF1A1F36), CircleShape)
                        .border(2.dp, if (voiceEngineOn) SesCyan else SesGray, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice State",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isVideoRecordingActive) {
                        "Video Session Active • 'Ho gaya', 'Band karo', ya 'OK' bolein"
                    } else if (voiceEngineOn) {
                        "Touch-Free Active Mode • Command Ka Intezaar"
                    } else {
                        "Voice Mode OFF • Battery Safe"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bolein: \"Photo lo\", \"Video banao\", \"Ho gaya\", \"Call Rahul\", \"YouTube mein Baba sahab ka gana lagao\", ya \"Message likho ...\".",
                    fontSize = 11.sp,
                    color = SesGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (lastHeard.isNotBlank()) "Last Heard: \"$lastHeard\"" else "Last Heard: Awaiting voice command",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF0F3D2E), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = actionBadge,
                            fontSize = 12.sp,
                            color = SesGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = detailLine,
                        fontSize = 12.sp,
                        color = SesGray
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Voice Message & Contact",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (selectedContactName.isNotBlank()) {
                            "Contact: $selectedContactName ${if (selectedContactNumber.isNotBlank()) "($selectedContactNumber)" else ""}"
                        } else {
                            "Contact: Naam bolkar select karein (jaise 'Rahul contact')"
                        },
                        fontSize = 12.sp,
                        color = SesCyan
                    )
                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = { draftMessage = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Bola hua message text") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SesFeatureCard(
                    title = "Voice Call & Phone",
                    subtitle = "Call by name or number",
                    icon = Icons.Default.Call,
                    modifier = Modifier.weight(1f)
                )
                SesFeatureCard(
                    title = "YouTube & Video",
                    subtitle = "Play music, search videos",
                    icon = Icons.Default.PlayArrow,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SesFeatureCard(
                    title = "Message & Send",
                    subtitle = "Type by voice & say send",
                    icon = Icons.Default.Email,
                    modifier = Modifier.weight(1f)
                )
                SesFeatureCard(
                    title = "Camera Photo & Video",
                    subtitle = "Photo beep + 'Ho gaya' stop",
                    icon = Icons.Default.Menu,
                    modifier = Modifier.weight(1f)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Recent Voice Activity & History",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    activityHistory.take(4).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "\"${entry.command}\"",
                                fontSize = 12.sp,
                                color = if (entry.active) Color.White else SesGray,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.stateLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (entry.active) SesCyan else SesGray
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (!isProUser) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141929))
                    .border(1.dp, SesCyan.copy(alpha = 0.25f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SPONSORED AD SPACE • SesFlow Free",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Pro = Ad-Free",
                        fontSize = 10.sp,
                        color = SesCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        NavigationBar(
            containerColor = Color(0xFF0A0D18),
            tonalElevation = 0.dp,
            modifier = Modifier.height(60.dp)
        ) {
            NavigationBarItem(
                selected = true,
                onClick = {},
                icon = { Icon(Icons.Default.Mic, contentDescription = "Voice Assistant") },
                label = { Text("Voice Assistant", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SesCyan,
                    selectedTextColor = SesCyan,
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray,
                    indicatorColor = Color.Transparent
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Person, contentDescription = "Contacts") },
                label = { Text("Contacts", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Email, contentDescription = "Messages") },
                label = { Text("Messages", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Refresh, contentDescription = "Activity Log") },
                label = { Text("Activity Log", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
        }
    }
}

@Composable
private fun SesFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = SesCardBg)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SesCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = SesGray,
                lineHeight = 13.sp
            )
        }
    }
}

private fun playSingleBeepTone() {
    try {
        val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 220)
        Handler(Looper.getMainLooper()).postDelayed({
            toneGen.release()
        }, 300L)
    } catch (_: Exception) {
    }
}

private fun classifyCommand(text: String, videoActive: Boolean): CommandKind {
    val lower = text.lowercase(Locale.getDefault())
    val hasStopWord = lower.contains("ho gaya") ||
        lower.contains("band karo") ||
        lower.contains("stop video") ||
        lower.trim() == "ok"

    if (videoActive && hasStopWord) {
        return CommandKind.STOP_VIDEO
    }

    val hasSendWord = lower.contains("send kar do") ||
        lower.contains("bhej do") ||
        lower.contains("send karo") ||
        lower.contains("bhejo")

    val hasMessageWord = lower.contains("message") ||
        lower.contains("msg") ||
        lower.contains("likho") ||
        lower.contains("text")

    val hasPhotoWord = lower.contains("photo") ||
        lower.contains("foto") ||
        lower.contains("picture") ||
        lower.contains("pic")

    val hasVideoRecordWord = (lower.contains("video") && (lower.contains("banao") || lower.contains("record") || lower.contains("shoot") || lower.contains("camera"))) ||
        lower.contains("video recording")

    val hasMediaWord = lower.contains("gana") ||
        lower.contains("song") ||
        lower.contains("music") ||
        lower.contains("video") ||
        lower.contains("youtube") ||
        lower.contains("lagao") ||
        lower.contains("chalao") ||
        lower.contains("play") ||
        lower.contains("search")

    return when {
        hasStopWord -> CommandKind.STOP_VIDEO
        hasSendWord -> CommandKind.MESSAGE_SEND
        hasMessageWord -> CommandKind.MESSAGE_WRITE
        hasPhotoWord -> CommandKind.CAMERA_PHOTO
        hasVideoRecordWord -> CommandKind.CAMERA_VIDEO
        lower.contains("call") || lower.contains("phone") || lower.contains("dial") -> CommandKind.CALL
        lower.contains("contact") || lower.contains("number") -> CommandKind.CONTACT_SELECT
        hasMediaWord -> CommandKind.MEDIA_SEARCH
        lower.contains("open") || lower.contains("kholo") || lower.contains("launch") -> CommandKind.APP_OPEN
        else -> CommandKind.UNKNOWN
    }
}

private fun extractRecipientName(text: String): String {
    return text
        .replace("ko send kar do", "", ignoreCase = true)
        .replace("ko bhej do", "", ignoreCase = true)
        .replace("send kar do", "", ignoreCase = true)
        .replace("bhej do", "", ignoreCase = true)
        .replace("send karo", "", ignoreCase = true)
        .replace("bhejo", "", ignoreCase = true)
        .trim()
}

private fun cleanMessageBody(text: String): String {
    return text
        .replace("message likho", "", ignoreCase = true)
        .replace("message type karo", "", ignoreCase = true)
        .replace("message", "", ignoreCase = true)
        .replace("msg", "", ignoreCase = true)
        .trim()
}

private fun cleanContactQuery(text: String): String {
    return text
        .replace("contact kholo", "", ignoreCase = true)
        .replace("ka contact", "", ignoreCase = true)
        .replace("contact", "", ignoreCase = true)
        .replace("number", "", ignoreCase = true)
        .trim()
}

private fun cleanCallTarget(text: String): String {
    return text
        .replace("ko call karo", "", ignoreCase = true)
        .replace("call karo", "", ignoreCase = true)
        .replace("call", "", ignoreCase = true)
        .replace("dial", "", ignoreCase = true)
        .trim()
}

private fun cleanMediaQuery(text: String): String {
    val cleaned = text
        .replace("youtube mein", "", ignoreCase = true)
        .replace("youtube me", "", ignoreCase = true)
        .replace("youtube par", "", ignoreCase = true)
        .replace("youtube", "", ignoreCase = true)
        .replace("ka gana lagao", "", ignoreCase = true)
        .replace("ka gana chalao", "", ignoreCase = true)
        .replace("gana lagao", "", ignoreCase = true)
        .replace("gana chalao", "", ignoreCase = true)
        .replace("lagao", "", ignoreCase = true)
        .replace("chalao", "", ignoreCase = true)
        .replace("play", "", ignoreCase = true)
        .replace("search", "", ignoreCase = true)
        .trim()

    return if (cleaned.lowercase(Locale.getDefault()).endsWith(" ka")) {
        cleaned.dropLast(3).trim()
    } else {
        cleaned
    }
}

private fun cleanAppTarget(text: String): String {
    return text
        .replace("kholo", "", ignoreCase = true)
        .replace("open", "", ignoreCase = true)
        .replace("launch", "", ignoreCase = true)
        .trim()
}

private fun openYouTubeSearchQuery(context: Context, query: String) {
    val encoded = Uri.encode(query)
    val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Open YouTube Search"))
}

private fun findPhoneContactIfPermitted(context: Context, nameQuery: String): Pair<String, String>? {
    val hasPerm = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    return if (hasPerm) findPhoneContact(context, nameQuery) else null
}

private fun findPhoneContact(context: Context, nameQuery: String): Pair<String, String>? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
        arrayOf("%$nameQuery%"),
        null
    )
    cursor?.use {
        if (it.moveToFirst()) {
            val name = it.getString(0).orEmpty()
            val number = it.getString(1).orEmpty()
            if (name.isNotBlank()) {
                return name to number
            }
        }
    }
    return null
}

private fun placePhoneCall(context: Context, target: String, onStatus: (String) -> Unit) {
    val digits = target.filter { it.isDigit() || it == '+' }
    if (digits.length < 3) {
        onStatus("'$target' ke liye valid phone number nahi mila.")
    } else {
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$digits")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        onStatus(if (hasCallPerm) "Calling $digits..." else "Dialer khola gaya: $digits")
    }
}

private fun openMessageShareSheet(context: Context, messageText: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, messageText)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Send Message Via"))
}

private fun launchInstalledApp(context: Context, appName: String, onStatus: (String) -> Unit) {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val apps = pm.queryIntentActivities(mainIntent, 0)
    val queryLower = appName.lowercase(Locale.getDefault())
    val found = apps.firstOrNull { info ->
        val label = info.loadLabel(pm).toString().lowercase(Locale.getDefault())
        label.contains(queryLower) || queryLower.contains(label)
    }
    if (found != null) {
        val launchIntent = pm.getLaunchIntentForPackage(found.activityInfo.packageName)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            onStatus("${found.loadLabel(pm)} khola gaya.")
        } else {
            onStatus("'$appName' ka launch intent nahi mila.")
        }
    } else {
        onStatus("'$appName' naam ka app nahi mila.")
    }
}
package com.sesflow.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

private val SesDarkBg = Color(0xFF0F121C)
private val SesCardBg = Color(0xFF161A2B)
private val SesCyan = Color(0xFF00E5FF)
private val SesGreen = Color(0xFF00E676)
private val SesGray = Color(0xFF8E95A5)

private enum class CommandKind {
    CALL,
    CONTACT_SELECT,
    MEDIA_SEARCH,
    MESSAGE_WRITE,
    MESSAGE_SEND,
    CAMERA_PHOTO,
    CAMERA_VIDEO,
    STOP_VIDEO,
    APP_OPEN,
    UNKNOWN
}

private enum class PendingCameraMode {
    NONE,
    PHOTO,
    VIDEO
}

private data class VoiceLogEntry(
    val command: String,
    val stateLabel: String,
    val active: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = SesDarkBg,
                    surface = SesCardBg,
                    primary = SesCyan
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = SesDarkBg) {
                    SesFlowAssistantScreen()
                }
            }
        }
    }
}

@Composable
fun SesFlowAssistantScreen() {
    val context = LocalContext.current

    var voiceEngineOn by remember { mutableStateOf(true) }
    var isProUser by remember { mutableStateOf(false) }

    var statusTitle by remember { mutableStateOf("LISTENING...") }
    var lastHeard by remember { mutableStateOf("") }
    var actionBadge by remember { mutableStateOf("▶ Touch-Free Mode Ready") }
    var detailLine by remember { mutableStateOf("Zaroorat padne par command dein; app actively kaam karega.") }

    var draftMessage by remember { mutableStateOf("") }
    var selectedContactName by remember { mutableStateOf("") }
    var selectedContactNumber by remember { mutableStateOf("") }

    var isVideoRecordingActive by remember { mutableStateOf(false) }
    var pendingCameraMode by remember { mutableStateOf(PendingCameraMode.NONE) }
    var pendingContactNameForPerm by remember { mutableStateOf("") }

    val activityHistory = remember {
        mutableStateListOf(
            VoiceLogEntry("Call Rahul", "Completed", false),
            VoiceLogEntry("YouTube mein Baba sahab ka gana lagao", "Ready", true)
        )
    }

    val handler = remember { Handler(Looper.getMainLooper()) }
    lateinit var startVoicePrompt: () -> Unit

    val scheduleNextPrompt: (Long) -> Unit = { delayMs ->
        handler.removeCallbacksAndMessages(null)
        if (voiceEngineOn) {
            handler.postDelayed({
                if (voiceEngineOn) {
                    statusTitle = "LISTENING..."
                    startVoicePrompt()
                }
            }, delayMs)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacksAndMessages(null)
        }
    }

    val photoCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            playSingleBeepTone()
            actionBadge = "▶ Photo Captured + Beep"
            detailLine = "Photo click ho gayi aur single tone beep bajaya gaya."
            activityHistory.add(0, VoiceLogEntry("Camera Photo", "Completed", false))
        } else {
            actionBadge = "▶ Photo Cancelled"
            detailLine = "Photo capture cancel ho gaya."
        }
        scheduleNextPrompt(1400L)
    }

    val videoCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isVideoRecordingActive = false
            playSingleBeepTone()
            actionBadge = "▶ Video Saved + Beep"
            detailLine = "Video shoot save hua. Band confirm karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
            activityHistory.add(0, VoiceLogEntry("Camera Video", "Completed", false))
        } else {
            actionBadge = "▶ Video Session Active"
            detailLine = "Video shoot band karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
        }
        scheduleNextPrompt(1100L)
    }

    val openCameraForMode: (PendingCameraMode) -> Unit = { mode ->
        when (mode) {
            PendingCameraMode.PHOTO -> {
                val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    photoCaptureLauncher.launch(intent)
                } catch (_: Exception) {
                    detailLine = "Camera photo open nahi ho saka."
                    scheduleNextPrompt(1200L)
                }
            }
            PendingCameraMode.VIDEO -> {
                isVideoRecordingActive = true
                val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    videoCaptureLauncher.launch(intent)
                } catch (_: Exception) {
                    isVideoRecordingActive = false
                    detailLine = "Camera video open nahi ho saka."
                    scheduleNextPrompt(1200L)
                }
            }
            PendingCameraMode.NONE -> Unit
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val modeToRun = pendingCameraMode
        pendingCameraMode = PendingCameraMode.NONE
        if (granted && modeToRun != PendingCameraMode.NONE) {
            openCameraForMode(modeToRun)
        } else {
            isVideoRecordingActive = false
            detailLine = "Camera permission zaroori hai."
            scheduleNextPrompt(1400L)
        }
    }

    val launchCameraWithPermission: (PendingCameraMode) -> Unit = { mode ->
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            openCameraForMode(mode)
        } else {
            pendingCameraMode = mode
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingContactNameForPerm.isNotBlank()) {
            val found = findPhoneContact(context, pendingContactNameForPerm)
            if (found != null) {
                selectedContactName = found.first
                selectedContactNumber = found.second
                detailLine = "Contact mila: ${found.first} (${found.second})"
            } else {
                detailLine = "'$pendingContactNameForPerm' naam ka contact nahi mila."
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (voiceEngineOn) {
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (spoken.isNotEmpty()) {
                    lastHeard = spoken
                    statusTitle = "PROCESSING..."

                    when (classifyCommand(spoken, isVideoRecordingActive)) {
                        CommandKind.STOP_VIDEO -> {
                            isVideoRecordingActive = false
                            playSingleBeepTone()
                            actionBadge = "▶ Video Stopped + Beep"
                            detailLine = "Video shoot band kar diya gaya hai aur single tone beep bajaya gaya."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Stopped", false))
                            scheduleNextPrompt(1400L)
                        }

                        CommandKind.CAMERA_PHOTO -> {
                            actionBadge = "▶ Opening Camera Photo"
                            detailLine = "Photo click hone ke baad single tone beep bajega."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            launchCameraWithPermission(PendingCameraMode.PHOTO)
                        }

                        CommandKind.CAMERA_VIDEO -> {
                            actionBadge = "▶ Opening Camera Video"
                            detailLine = "Video shoot active hai. Band karne ke liye 'Ho gaya', 'Band karo', ya 'OK' bolein."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Recording", true))
                            launchCameraWithPermission(PendingCameraMode.VIDEO)
                        }

                        CommandKind.MESSAGE_SEND -> {
                            val possibleName = extractRecipientName(spoken)
                            if (possibleName.isNotBlank()) {
                                val match = findPhoneContactIfPermitted(context, possibleName)
                                if (match != null) {
                                    selectedContactName = match.first
                                    selectedContactNumber = match.second
                                } else if (selectedContactName.isBlank()) {
                                    selectedContactName = possibleName
                                }
                            }

                            if (draftMessage.isBlank()) {
                                actionBadge = "▶ Message Empty"
                                detailLine = "Pehle message bolkar likhein, phir 'send kar do' bolein."
                                activityHistory.add(0, VoiceLogEntry(spoken, "Needs Text", true))
                                scheduleNextPrompt(1400L)
                            } else {
                                actionBadge = "▶ Sending Message"
                                val finalText = if (selectedContactName.isNotBlank()) {
                                    "To: $selectedContactName\n$draftMessage"
                                } else {
                                    draftMessage
                                }
                                detailLine = if (selectedContactName.isNotBlank()) {
                                    "$selectedContactName ko message bhejne ka option khola gaya."
                                } else {
                                    "Message bhejne ka option khola gaya."
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                openMessageShareSheet(context, finalText)
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.MESSAGE_WRITE -> {
                            val body = cleanMessageBody(spoken)
                            if (body.isNotBlank()) {
                                draftMessage = body
                            }
                            actionBadge = "▶ Message Typed"
                            detailLine = "Message box mein likh diya gaya hai. Naam bolkar 'send kar do' bolein."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Draft Ready", true))
                            scheduleNextPrompt(1400L)
                        }

                        CommandKind.CONTACT_SELECT -> {
                            val nameQuery = cleanContactQuery(spoken)
                            if (nameQuery.isBlank()) {
                                actionBadge = "▶ Contact Name Missing"
                                detailLine = "Kis contact ka naam chahiye, woh bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CONTACTS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!hasPerm) {
                                    pendingContactNameForPerm = nameQuery
                                    actionBadge = "▶ Permission Needed"
                                    detailLine = "Contact search ke liye permission maangi ja rahi hai."
                                    contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                } else {
                                    val found = findPhoneContact(context, nameQuery)
                                    if (found != null) {
                                        selectedContactName = found.first
                                        selectedContactNumber = found.second
                                        actionBadge = "▶ Contact Selected"
                                        detailLine = "Selected: ${found.first} (${found.second}). Ab 'send kar do' bolein."
                                    } else {
                                        selectedContactName = nameQuery
                                        selectedContactNumber = ""
                                        actionBadge = "▶ Contact Not Found"
                                        detailLine = "'$nameQuery' phonebook mein nahi mila; naam set kar diya gaya."
                                    }
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(1600L)
                            }
                        }

                        CommandKind.CALL -> {
                            val target = cleanCallTarget(spoken)
                            if (target.isBlank()) {
                                actionBadge = "▶ Call Target Missing"
                                detailLine = "Kisko call karna hai, naam ya number bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                actionBadge = "▶ Calling"
                                val digits = target.filter { it.isDigit() || it == '+' }
                                val resolved = if (digits.length >= 3) {
                                    digits
                                } else {
                                    findPhoneContactIfPermitted(context, target)?.second.orEmpty()
                                }
                                if (resolved.isNotBlank()) {
                                    placePhoneCall(context, resolved) { detailLine = it }
                                } else {
                                    detailLine = "'$target' ke liye number nahi mila."
                                }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.MEDIA_SEARCH -> {
                            val query = cleanMediaQuery(spoken).ifBlank { spoken }
                            actionBadge = "▶ Executing YouTube Search"
                            detailLine = "Searching '$query' on YouTube..."
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            openYouTubeSearchQuery(context, query)
                            scheduleNextPrompt(2500L)
                        }

                        CommandKind.APP_OPEN -> {
                            val appName = cleanAppTarget(spoken)
                            if (appName.isBlank()) {
                                actionBadge = "▶ App Name Missing"
                                detailLine = "Kaunsa app kholna hai uska naam bolein."
                                scheduleNextPrompt(1200L)
                            } else {
                                actionBadge = "▶ Opening App"
                                launchInstalledApp(context, appName) { detailLine = it }
                                activityHistory.add(0, VoiceLogEntry(spoken, "Completed", false))
                                scheduleNextPrompt(2500L)
                            }
                        }

                        CommandKind.UNKNOWN -> {
                            actionBadge = "▶ Command Heard"
                            detailLine = "Suna gaya: '$spoken'"
                            activityHistory.add(0, VoiceLogEntry(spoken, "Active", true))
                            scheduleNextPrompt(1400L)
                        }
                    }
                } else {
                    scheduleNextPrompt(900L)
                }
            } else {
                scheduleNextPrompt(1500L)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && voiceEngineOn) {
            startVoicePrompt()
        } else {
            voiceEngineOn = false
            statusTitle = "VOICE OFF"
            detailLine = "Voice mode OFF hai. Battery safe hai."
        }
    }

    startVoicePrompt = {
        if (voiceEngineOn) {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                statusTitle = "SPEECH UNAVAILABLE"
                detailLine = "Is device par voice recognition service available nahi hai."
            } else {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "SesFlow voice command bolein...")
                    }
                    try {
                        speechLauncher.launch(intent)
                    } catch (_: Exception) {
                        detailLine = "Voice prompt kholne mein dikkat aayi."
                    }
                } else {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    LaunchedEffect(voiceEngineOn) {
        if (voiceEngineOn) {
            statusTitle = "LISTENING..."
            actionBadge = "▶ Voice Command Mode ON"
            detailLine = "Voice ON hai. Zaroorat padne par command dein; kaam na ho to OFF karein."
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({
                if (voiceEngineOn) {
                    startVoicePrompt()
                }
            }, 800L)
        } else {
            handler.removeCallbacksAndMessages(null)
            statusTitle = "VOICE OFF"
            actionBadge = "▶ Battery Saver Mode"
            detailLine = "Voice command OFF hai. Koi extra load nahi chal raha."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SesDarkBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SesFlow",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0xFF232A3F), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Creater DLS",
                        fontSize = 11.sp,
                        color = Color(0xFFA0AEC0),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0xFF003844), RoundedCornerShape(6.dp))
                        .border(1.dp, SesCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isProUser) "PRO ACTIVE" else if (!voiceEngineOn) "VOICE OFF" else if (isVideoRecordingActive) "VIDEO MODE" else "TOUCH-FREE ON",
                        fontSize = 9.sp,
                        color = SesCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice Icon",
                    tint = if (voiceEngineOn) SesCyan else SesGray,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (voiceEngineOn) "Voice Command: ON" else "Voice Command: OFF",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Zaroorat par ON rakhein, kaam ke baad OFF karke battery bachayein",
                                fontSize = 11.sp,
                                color = SesGray
                            )
                        }
                        Switch(
                            checked = voiceEngineOn,
                            onCheckedChange = { voiceEngineOn = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isProUser) "Upgrade to Pro: ACTIVE" else "Upgrade to Pro (Ad-Free + Extras)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SesCyan
                            )
                            Text(
                                text = if (isProUser) "Ad slot hidden • Extra Pro tools enabled" else "Pro activate karne par screen ad hat jayegi",
                                fontSize = 10.sp,
                                color = SesGray
                            )
                        }
                        Switch(
                            checked = isProUser,
                            onCheckedChange = { isProUser = it }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = statusTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SesCyan,
                    letterSpacing = 1.4.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .background(Color(0xFF1A1F36), CircleShape)
                        .border(2.dp, if (voiceEngineOn) SesCyan else SesGray, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice State",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isVideoRecordingActive) {
                        "Video Session Active • 'Ho gaya', 'Band karo', ya 'OK' bolein"
                    } else if (voiceEngineOn) {
                        "Touch-Free Active Mode • Command Ka Intezaar"
                    } else {
                        "Voice Mode OFF • Battery Safe"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bolein: \"Photo lo\", \"Video banao\", \"Ho gaya\", \"Call Rahul\", \"YouTube mein Baba sahab ka gana lagao\", ya \"Message likho ...\".",
                    fontSize = 11.sp,
                    color = SesGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (lastHeard.isNotBlank()) "Last Heard: \"$lastHeard\"" else "Last Heard: Awaiting voice command",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF0F3D2E), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = actionBadge,
                            fontSize = 12.sp,
                            color = SesGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = detailLine,
                        fontSize = 12.sp,
                        color = SesGray
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Voice Message & Contact",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (selectedContactName.isNotBlank()) {
                            "Contact: $selectedContactName ${if (selectedContactNumber.isNotBlank()) "($selectedContactNumber)" else ""}"
                        } else {
                            "Contact: Naam bolkar select karein (jaise 'Rahul contact')"
                        },
                        fontSize = 12.sp,
                        color = SesCyan
                    )
                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = { draftMessage = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Bola hua message text") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SesFeatureCard(
                    title = "Voice Call & Phone",
                    subtitle = "Call by name or number",
                    icon = Icons.Default.Call,
                    modifier = Modifier.weight(1f)
                )
                SesFeatureCard(
                    title = "YouTube & Video",
                    subtitle = "Play music, search videos",
                    icon = Icons.Default.PlayArrow,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SesFeatureCard(
                    title = "Message & Send",
                    subtitle = "Type by voice & say send",
                    icon = Icons.Default.Email,
                    modifier = Modifier.weight(1f)
                )
                SesFeatureCard(
                    title = "Camera Photo & Video",
                    subtitle = "Photo beep + 'Ho gaya' stop",
                    icon = Icons.Default.Menu,
                    modifier = Modifier.weight(1f)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = SesCardBg)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Recent Voice Activity & History",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    activityHistory.take(4).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "\"${entry.command}\"",
                                fontSize = 12.sp,
                                color = if (entry.active) Color.White else SesGray,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.stateLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (entry.active) SesCyan else SesGray
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (!isProUser) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141929))
                    .border(1.dp, SesCyan.copy(alpha = 0.25f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SPONSORED AD SPACE • SesFlow Free",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Pro = Ad-Free",
                        fontSize = 10.sp,
                        color = SesCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        NavigationBar(
            containerColor = Color(0xFF0A0D18),
            tonalElevation = 0.dp,
            modifier = Modifier.height(60.dp)
        ) {
            NavigationBarItem(
                selected = true,
                onClick = {},
                icon = { Icon(Icons.Default.Mic, contentDescription = "Voice Assistant") },
                label = { Text("Voice Assistant", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SesCyan,
                    selectedTextColor = SesCyan,
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray,
                    indicatorColor = Color.Transparent
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Person, contentDescription = "Contacts") },
                label = { Text("Contacts", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Email, contentDescription = "Messages") },
                label = { Text("Messages", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
            NavigationBarItem(
                selected = false,
                onClick = {},
                icon = { Icon(Icons.Default.Refresh, contentDescription = "Activity Log") },
                label = { Text("Activity Log", fontSize = 10.sp) },
                colors = NavigationBarItemDefaults.colors(
                    unselectedIconColor = SesGray,
                    unselectedTextColor = SesGray
                )
            )
        }
    }
}

@Composable
private fun SesFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = SesCardBg)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SesCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = SesGray,
                lineHeight = 13.sp
            )
        }
    }
}

private fun playSingleBeepTone() {
    try {
        val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 220)
        Handler(Looper.getMainLooper()).postDelayed({
            toneGen.release()
        }, 300L)
    } catch (_: Exception) {
    }
}

private fun classifyCommand(text: String, videoActive: Boolean): CommandKind {
    val lower = text.lowercase(Locale.getDefault())
    val hasStopWord = lower.contains("ho gaya") ||
        lower.contains("band karo") ||
        lower.contains("stop video") ||
        lower.trim() == "ok"

    if (videoActive && hasStopWord) {
        return CommandKind.STOP_VIDEO
    }

    val hasSendWord = lower.contains("send kar do") ||
        lower.contains("bhej do") ||
        lower.contains("send karo") ||
        lower.contains("bhejo")

    val hasMessageWord = lower.contains("message") ||
        lower.contains("msg") ||
        lower.contains("likho") ||
        lower.contains("text")

    val hasPhotoWord = lower.contains("photo") ||
        lower.contains("foto") ||
        lower.contains("picture") ||
        lower.contains("pic")

    val hasVideoRecordWord = (lower.contains("video") && (lower.contains("banao") || lower.contains("record") || lower.contains("shoot") || lower.contains("camera"))) ||
        lower.contains("video recording")

    val hasMediaWord = lower.contains("gana") ||
        lower.contains("song") ||
        lower.contains("music") ||
        lower.contains("video") ||
        lower.contains("youtube") ||
        lower.contains("lagao") ||
        lower.contains("chalao") ||
        lower.contains("play") ||
        lower.contains("search")

    return when {
        hasStopWord -> CommandKind.STOP_VIDEO
        hasSendWord -> CommandKind.MESSAGE_SEND
        hasMessageWord -> CommandKind.MESSAGE_WRITE
        hasPhotoWord -> CommandKind.CAMERA_PHOTO
        hasVideoRecordWord -> CommandKind.CAMERA_VIDEO
        lower.contains("call") || lower.contains("phone") || lower.contains("dial") -> CommandKind.CALL
        lower.contains("contact") || lower.contains("number") -> CommandKind.CONTACT_SELECT
        hasMediaWord -> CommandKind.MEDIA_SEARCH
        lower.contains("open") || lower.contains("kholo") || lower.contains("launch") -> CommandKind.APP_OPEN
        else -> CommandKind.UNKNOWN
    }
}

private fun extractRecipientName(text: String): String {
    return text
        .replace("ko send kar do", "", ignoreCase = true)
        .replace("ko bhej do", "", ignoreCase = true)
        .replace("send kar do", "", ignoreCase = true)
        .replace("bhej do", "", ignoreCase = true)
        .replace("send karo", "", ignoreCase = true)
        .replace("bhejo", "", ignoreCase = true)
        .trim()
}

private fun cleanMessageBody(text: String): String {
    return text
        .replace("message likho", "", ignoreCase = true)
        .replace("message type karo", "", ignoreCase = true)
        .replace("message", "", ignoreCase = true)
        .replace("msg", "", ignoreCase = true)
        .trim()
}

private fun cleanContactQuery(text: String): String {
    return text
        .replace("contact kholo", "", ignoreCase = true)
        .replace("ka contact", "", ignoreCase = true)
        .replace("contact", "", ignoreCase = true)
        .replace("number", "", ignoreCase = true)
        .trim()
}

private fun cleanCallTarget(text: String): String {
    return text
        .replace("ko call karo", "", ignoreCase = true)
        .replace("call karo", "", ignoreCase = true)
        .replace("call", "", ignoreCase = true)
        .replace("dial", "", ignoreCase = true)
        .trim()
}

private fun cleanMediaQuery(text: String): String {
    val cleaned = text
        .replace("youtube mein", "", ignoreCase = true)
        .replace("youtube me", "", ignoreCase = true)
        .replace("youtube par", "", ignoreCase = true)
        .replace("youtube", "", ignoreCase = true)
        .replace("ka gana lagao", "", ignoreCase = true)
        .replace("ka gana chalao", "", ignoreCase = true)
        .replace("gana lagao", "", ignoreCase = true)
        .replace("gana chalao", "", ignoreCase = true)
        .replace("lagao", "", ignoreCase = true)
        .replace("chalao", "", ignoreCase = true)
        .replace("play", "", ignoreCase = true)
        .replace("search", "", ignoreCase = true)
        .trim()

    return if (cleaned.lowercase(Locale.getDefault()).endsWith(" ka")) {
        cleaned.dropLast(3).trim()
    } else {
        cleaned
    }
}

private fun cleanAppTarget(text: String): String {
    return text
        .replace("kholo", "", ignoreCase = true)
        .replace("open", "", ignoreCase = true)
        .replace("launch", "", ignoreCase = true)
        .trim()
}

private fun openYouTubeSearchQuery(context: Context, query: String) {
    val encoded = Uri.encode(query)
    val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Open YouTube Search"))
}

private fun findPhoneContactIfPermitted(context: Context, nameQuery: String): Pair<String, String>? {
    val hasPerm = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    return if (hasPerm) findPhoneContact(context, nameQuery) else null
}

private fun findPhoneContact(context: Context, nameQuery: String): Pair<String, String>? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
        arrayOf("%$nameQuery%"),
        null
    )
    cursor?.use {
        if (it.moveToFirst()) {
            val name = it.getString(0).orEmpty()
            val number = it.getString(1).orEmpty()
            if (name.isNotBlank()) {
                return name to number
            }
        }
    }
    return null
}

private fun placePhoneCall(context: Context, target: String, onStatus: (String) -> Unit) {
    val digits = target.filter { it.isDigit() || it == '+' }
    if (digits.length < 3) {
        onStatus("'$target' ke liye valid phone number nahi mila.")
    } else {
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$digits")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        onStatus(if (hasCallPerm) "Calling $digits..." else "Dialer khola gaya: $digits")
    }
}

private fun openMessageShareSheet(context: Context, messageText: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, messageText)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Send Message Via"))
}

private fun launchInstalledApp(context: Context, appName: String, onStatus: (String) -> Unit) {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val apps = pm.queryIntentActivities(mainIntent, 0)
    val queryLower = appName.lowercase(Locale.getDefault())
    val found = apps.firstOrNull { info ->
        val label = info.loadLabel(pm).toString().lowercase(Locale.getDefault())
        label.contains(queryLower) || queryLower.contains(label)
    }
    if (found != null) {
        val launchIntent = pm.getLaunchIntentForPackage(found.activityInfo.packageName)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            onStatus("${found.loadLabel(pm)} khola gaya.")
        } else {
            onStatus("'$appName' ka launch intent nahi mila.")
        }
    } else {
        onStatus("'$appName' naam ka app nahi mila.")
    }
}
