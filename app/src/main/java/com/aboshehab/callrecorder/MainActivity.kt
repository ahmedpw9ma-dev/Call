package com.aboshehab.callrecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.aboshehab.callrecorder.data.CallRecordEntity
import com.aboshehab.callrecorder.ui.MainViewModel
import com.aboshehab.callrecorder.ui.theme.AppFonts
import com.aboshehab.callrecorder.ui.theme.CallRecorderTheme
import com.aboshehab.callrecorder.ui.theme.LuxuryThemes
import com.aboshehab.callrecorder.util.AppUtils
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeId by viewModel.themeId.collectAsState()
            val fontId by viewModel.fontId.collectAsState()

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                CallRecorderTheme(themeId = themeId, fontId = fontId) {
                    MainAppScreen(viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCallForDetails by remember { mutableStateOf<CallRecordEntity?>(null) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    LaunchedEffect(Unit) {
        val missing = requiredPermissions.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "التفاصيل"
                            1 -> "الإعدادات"
                            else -> "المحفوظات"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Info, contentDescription = "التفاصيل") },
                    label = { Text("التفاصيل") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "الإعدادات") },
                    label = { Text("الإعدادات") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "المحفوظات") },
                    label = { Text("المحفوظات") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> CallDetailsTab(
                    viewModel = viewModel,
                    onShowDetails = { selectedCallForDetails = it }
                )
                1 -> SettingsTab(
                    viewModel = viewModel,
                    requiredPermissions = requiredPermissions,
                    onRequestPermissions = { permissionLauncher.launch(requiredPermissions) }
                )
                2 -> RecordingsTab(viewModel = viewModel)
            }
        }
    }

    selectedCallForDetails?.let { call ->
        ModalBottomSheet(
            onDismissRequest = { selectedCallForDetails = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CallDetailSheetContent(call = call, viewModel = viewModel)
        }
    }
}

@Composable
fun CallDetailsTab(
    viewModel: MainViewModel,
    onShowDetails: (CallRecordEntity) -> Unit
) {
    val calls by viewModel.calls.collectAsState()

    if (calls.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("لا توجد مكالمات مسجّلة بعد", style = MaterialTheme.typography.titleMedium)
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(calls, key = { it.id }) { call ->
            val displayName = if (call.contactName.isNotBlank() && call.contactName != call.phoneNumber) {
                "مع ${call.contactName}"
            } else {
                "مع (${call.phoneNumber})"
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (call.source == "واتساب") Icons.Default.Chat else Icons.Default.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${call.source} • ${call.callType} • ${AppUtils.formatDateTime(call.timestamp)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(onClick = { onShowDetails(call) }) {
                        Text("تفاصيل", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CallDetailSheetContent(call: CallRecordEntity, viewModel: MainViewModel) {
    val label = if (call.contactName.isNotBlank() && call.contactName != call.phoneNumber) {
        "مع ${call.contactName}"
    } else {
        "مع (${call.phoneNumber})"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("تفاصيل المكالمة", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        DetailRow("الاسم / الجهة", label)
        DetailRow("الرقم / المعرّف", call.phoneNumber)
        DetailRow("المصدر والنوع", "${call.source} - ${call.callType}")
        DetailRow("التاريخ والوقت", AppUtils.formatDateTime(call.timestamp))
        DetailRow("مدة المكالمة", AppUtils.formatDuration(call.durationSec))
        DetailRow("نوع الشبكة", call.networkType)
        DetailRow("IP Address (المحلي)", call.localIp)
        DetailRow("IP Address (العام)", call.publicIp)
        DetailRow("IP Address المتصل", call.callerIp)

        if (!call.recordingPath.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { viewModel.togglePlayRecording(call) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("تشغيل تسجيل المكالمة")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun DetailRow(title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    requiredPermissions: Array<String>,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val autoMaster by viewModel.autoMaster.collectAsState()
    val autoGsm by viewModel.autoGsm.collectAsState()
    val autoWhatsapp by viewModel.autoWhatsapp.collectAsState()
    val themeId by viewModel.themeId.collectAsState()
    val fontId by viewModel.fontId.collectAsState()
    val iconAlias by viewModel.iconAlias.collectAsState()

    val iconOptions = listOf(
        "LauncherGold" to "ذهبي فاخر",
        "LauncherCrimson" to "أحمر قرمزي",
        "LauncherBlue" to "أزرق كهربائي",
        "LauncherPurple" to "بنفسجي ملكي"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Auto Record Section
        SectionCard(title = "التسجيل التلقائي") {
            SwitchRow(
                label = "تفعيل التسجيل التلقائي",
                checked = autoMaster,
                onCheckedChange = { viewModel.setAutoMaster(it) }
            )
            AnimatedVisibility(visible = autoMaster) {
                Column(modifier = Modifier.padding(top = 8.dp, start = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    SwitchRow(
                        label = "التسجيل التلقائي لمكالمات الخط",
                        checked = autoGsm,
                        onCheckedChange = { viewModel.setAutoGsm(it) }
                    )
                    SwitchRow(
                        label = "التسجيل التلقائي لمكالمات الواتساب",
                        checked = autoWhatsapp,
                        onCheckedChange = { viewModel.setAutoWhatsapp(it) }
                    )
                }
            }
        }

        // 2. Theme Colors
        SectionCard(title = "ألوان وثيم التطبيق") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LuxuryThemes.forEach { t ->
                    val selected = t.id == themeId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) t.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.background)
                            .border(1.dp, if (selected) t.primary else t.primary.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                            .clickable { viewModel.setThemeId(t.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(t.primary)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(t.nameAr, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = t.primary)
                    }
                }
            }
        }

        // 3. Fonts
        SectionCard(title = "خط التطبيق") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppFonts.forEach { f ->
                    val selected = f.id == fontId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.background)
                            .clickable { viewModel.setFontId(f.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(f.nameAr, fontFamily = f.family, modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 4. App Icon Switcher
        SectionCard(title = "أيقونة التطبيق الخارجية") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                iconOptions.forEach { (alias, label) ->
                    val selected = iconAlias == alias
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.background)
                            .clickable { viewModel.changeAppIcon(alias) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(label, modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 5. Permissions
        SectionCard(title = "حالة الصلاحيات والخدمات") {
            val allGranted = requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
            DetailRow("الصلاحيات الأساسية", if (allGranted) "ممنوحة بالكامل" else "مطلوبة")
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("طلب الصلاحيات الأساسية")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("تفعيل خدمة الوصول لمكالمات واتساب")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("تفعيل قراءة إشعارات المكالمات")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val pm = context.getSystemService(PowerManager::class.java)
                    if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("إلغاء تقييد البطارية للعمل بالخلفية")
            }
        }
    }
}

@Composable
fun RecordingsTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val recordings by viewModel.recordings.collectAsState()
    val playingId by viewModel.playingId.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val progressMs by viewModel.progressMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val speed by viewModel.playbackSpeed.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(recordings, searchQuery) {
        if (searchQuery.isBlank()) recordings
        else recordings.filter {
            it.contactName.contains(searchQuery, ignoreCase = true) ||
                it.phoneNumber.contains(searchQuery, ignoreCase = true) ||
                AppUtils.formatDateTime(it.timestamp).contains(searchQuery)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("ابحث بالاسم أو التاريخ...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        )

        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("لا توجد تسجيلات محفوظة حالياً", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { rec ->
                    val active = playingId == rec.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (active) 1.5.dp else 0.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { viewModel.togglePlayRecording(rec) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.togglePlayRecording(rec) },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(
                                        if (active && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "مع ${rec.contactName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${rec.source} • ${AppUtils.formatDuration(rec.durationSec)} • ${AppUtils.formatSize(rec.fileSizeBytes)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                    Text(
                                        AppUtils.formatDateTime(rec.timestamp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                    )
                                }
                                IconButton(onClick = {
                                    val path = rec.recordingPath ?: return@IconButton
                                    val file = File(path)
                                    if (file.exists()) {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "audio/wav"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "مشاركة التسجيل"))
                                    }
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة")
                                }
                                IconButton(onClick = { viewModel.deleteRecording(rec) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.secondary)
                                }
                            }

                            if (active) {
                                Spacer(Modifier.height(8.dp))
                                Slider(
                                    value = progressMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                                    onValueChange = { viewModel.seekTo(it.toInt()) },
                                    valueRange = 0f..durationMs.toFloat()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(AppUtils.formatDuration((progressMs / 1000).toLong()), style = MaterialTheme.typography.labelMedium)
                                    TextButton(onClick = { viewModel.cycleSpeed() }) {
                                        Text("${speed}x", color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(AppUtils.formatDuration((durationMs / 1000).toLong()), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
