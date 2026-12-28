package com.mr.apkbuilder

import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mr.apkbuilder.model.*
import com.mr.apkbuilder.parser.ProjectParsers
import com.mr.apkbuilder.storage.ProjectStorage
import com.mr.apkbuilder.ui.theme.*
import com.mr.apkbuilder.viewmodel.BuilderViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MRApkBuilderTheme {
                MRApkBuilderRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MRApkBuilderRoot(vm: BuilderViewModel = viewModel()) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val config by vm.config.collectAsState()
    val projects by vm.projects.collectAsState()
    val buildState by vm.buildState.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Dashboard, 1 = My Apk
    var showSettings by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<BuiltApkProject?>(null) }

    fun triggerBuild(appName: String, projectId: String, files: Map<String, ByteArray>) {
        if (!config.isValid) {
            showSettings = true
            scope.launch { snackbarHostState.showSnackbar("প্রথমে Settings থেকে GitHub Token ও Repo সেট করুন") }
            return
        }
        vm.startBuild(appName, projectId, files)
    }

    Scaffold(
        containerColor = BgLight,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceWhite),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(HeroGradientColors)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Android, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("MR Apk Builder", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = TextDark)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (config.isValid) SuccessGreen else ErrorRed)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (config.isValid) "${config.owner}/${config.repo}" else "Tap ⚙️ to connect Cloud",
                                    fontSize = 11.sp,
                                    color = if (config.isValid) SuccessGreen else ErrorRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { showSettings = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = PrimarySoft)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Cloud Settings", tint = PrimaryIndigo)
                    }
                    Spacer(Modifier.width(8.dp))
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceWhite, tonalElevation = 6.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Dashboard, null) },
                    label = { Text("Dashboard", fontWeight = FontWeight.Bold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryIndigo,
                        selectedTextColor = PrimaryIndigo,
                        indicatorColor = PrimarySoft
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(badge = {
                            if (projects.isNotEmpty()) {
                                Badge(containerColor = VibrantPurple) { Text(projects.size.toString(), color = Color.White) }
                            }
                        }) {
                            Icon(Icons.Rounded.Android, null)
                        }
                    },
                    label = { Text("My Apk", fontWeight = FontWeight.Bold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = VibrantPurple,
                        selectedTextColor = VibrantPurple,
                        indicatorColor = PurpleSoft
                    )
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (selectedTab == 0) {
                DashboardScreen(
                    projects = projects,
                    buildState = buildState,
                    onCreateAppClick = { showCreateSheet = true },
                    onCancelBuild = { vm.cancelActiveBuild() },
                    onCopyLogs = { logs ->
                        clipboard.setText(AnnotatedString(logs))
                        scope.launch { snackbarHostState.showSnackbar("Error logs copied to clipboard!") }
                    },
                    onDownloadApk = { proj ->
                        proj.apkPath?.let { p ->
                            vm.exportApk(File(p), proj.appName)
                                .onSuccess { path -> scope.launch { snackbarHostState.showSnackbar("Saved: $path") } }
                                .onFailure { e -> scope.launch { snackbarHostState.showSnackbar("Error: ${e.message}") } }
                        }
                    },
                    onInstallApk = { proj ->
                        proj.apkPath?.let { p ->
                            vm.installApk(File(p))
                                .onFailure { e -> scope.launch { snackbarHostState.showSnackbar("Install error: ${e.message}") } }
                        }
                    }
                )
            } else {
                MyApkScreen(
                    projects = projects,
                    onDownloadApk = { proj ->
                        val p = proj.apkPath
                        if (p != null && File(p).exists()) {
                            vm.exportApk(File(p), proj.appName)
                                .onSuccess { saved -> scope.launch { snackbarHostState.showSnackbar("Saved to $saved") } }
                                .onFailure { e -> scope.launch { snackbarHostState.showSnackbar("Error: ${e.message}") } }
                        } else {
                            scope.launch { snackbarHostState.showSnackbar("APK available only for successful builds") }
                        }
                    },
                    onInstallApk = { proj ->
                        val p = proj.apkPath
                        if (p != null && File(p).exists()) {
                            vm.installApk(File(p))
                                .onFailure { e -> scope.launch { snackbarHostState.showSnackbar("Error: ${e.message}") } }
                        }
                    },
                    onEditCodeClick = { proj -> editingProject = proj },
                    onDeleteClick = { proj ->
                        vm.deleteProject(proj.id)
                        scope.launch { snackbarHostState.showSnackbar("${proj.appName} removed") }
                    }
                )
            }
        }
    }

    if (showSettings) {
        GitHubConfigDialog(
            initial = config,
            onTestConnection = { testCfg -> vm.testConnection(testCfg) },
            onDismiss = { showSettings = false },
            onSave = { updated ->
                vm.saveConfig(updated)
                showSettings = false
                scope.launch { snackbarHostState.showSnackbar("Cloud settings saved!") }
            }
        )
    }

    if (showCreateSheet) {
        CreateAppBottomSheet(
            onDismiss = { showCreateSheet = false },
            onCreateApk = { appName, files ->
                showCreateSheet = false
                triggerBuild(appName, "app_${System.currentTimeMillis()}", files)
            }
        )
    }

    editingProject?.let { proj ->
        CodeEditorDialog(
            project = proj,
            storage = vm.storage,
            onDismiss = { editingProject = null },
            onRebuild = { updatedFiles ->
                editingProject = null
                selectedTab = 0
                triggerBuild(proj.appName, proj.id, updatedFiles)
            }
        )
    }
}

@Composable
fun DashboardScreen(
    projects: List<BuiltApkProject>,
    buildState: ActiveBuildUiState,
    onCreateAppClick: () -> Unit,
    onCancelBuild: () -> Unit,
    onCopyLogs: (String) -> Unit,
    onDownloadApk: (BuiltApkProject) -> Unit,
    onInstallApk: (BuiltApkProject) -> Unit
) {
    val isBuilding = buildState.stage in listOf(
        BuildStage.PARSING, BuildStage.UPLOADING, BuildStage.QUEUED, BuildStage.BUILDING, BuildStage.DOWNLOADING
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Vibrant Gradient Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(HeroGradientColors))
                    .padding(22.dp)
            ) {
                Column {
                    Surface(
                        color = Color.White.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            "PRODUCTION ENGINE v2.0",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Create Android Apps Instantly", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Kotlin .zip অথবা =file name= ফরম্যাটের .txt কোড আপলোড করে রিয়েল-টাইম ক্লাউড বিল্ডের মাধ্যমে APK তৈরি করুন।",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onCreateAppClick,
                        enabled = !isBuilding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = PrimaryIndigo,
                            disabledContainerColor = Color.White.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBuilding) "Build in Progress..." else "Create App", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                }
            }
        }

        // Colorful Stats Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorfulStatCard(
                    title = "Total Builds",
                    value = projects.size.toString(),
                    icon = Icons.Rounded.Layers,
                    accent = PrimaryIndigo,
                    bgSoft = PrimarySoft,
                    modifier = Modifier.weight(1f)
                )
                ColorfulStatCard(
                    title = "Success",
                    value = projects.count { it.status == "SUCCESS" }.toString(),
                    icon = Icons.Rounded.CheckCircle,
                    accent = SuccessGreen,
                    bgSoft = SuccessBg,
                    modifier = Modifier.weight(1f)
                )
                ColorfulStatCard(
                    title = "Failed",
                    value = projects.count { it.status == "FAILED" }.toString(),
                    icon = Icons.Rounded.BugReport,
                    accent = ErrorRed,
                    bgSoft = ErrorBg,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Live Build Pipeline Card
        if (buildState.stage != BuildStage.IDLE) {
            item {
                val borderColor by animateColorAsState(
                    when (buildState.stage) {
                        BuildStage.SUCCESS -> SuccessGreen
                        BuildStage.FAILED -> ErrorRed
                        else -> PrimaryIndigo.copy(alpha = 0.35f)
                    }, label = "border"
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().border(1.5.dp, borderColor, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                when (buildState.stage) {
                                    BuildStage.SUCCESS -> Icon(Icons.Rounded.CheckCircle, null, tint = SuccessGreen, modifier = Modifier.size(26.dp))
                                    BuildStage.FAILED -> Icon(Icons.Rounded.Error, null, tint = ErrorRed, modifier = Modifier.size(26.dp))
                                    BuildStage.CANCELLED -> Icon(Icons.Rounded.Cancel, null, tint = WarningAmber, modifier = Modifier.size(26.dp))
                                    else -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp, color = PrimaryIndigo)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(buildState.stage.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextDark)
                                    Text(buildState.message, fontSize = 12.sp, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Surface(color = PurpleSoft, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    "${buildState.elapsedSec}s",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VibrantPurple,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (isBuilding) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { buildState.progress },
                                    color = PrimaryIndigo,
                                    trackColor = PrimarySoft,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${(buildState.progress * 100).toInt()}% Complete", fontSize = 11.sp, color = PrimaryIndigo, fontWeight = FontWeight.SemiBold)
                                    Text("Building on Cloud...", fontSize = 11.sp, color = TextMuted)
                                }
                            }
                            OutlinedButton(
                                onClick = onCancelBuild,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel Build", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Step-by-step GitHub Runner Steps
                        if (buildState.steps.isNotEmpty()) {
                            HorizontalDivider(color = BorderSoft)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                buildState.steps.forEach { step ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val (icon, tint) = when {
                                            step.conclusion == "success" -> Icons.Rounded.CheckCircle to SuccessGreen
                                            step.conclusion == "failure" -> Icons.Rounded.Cancel to ErrorRed
                                            step.status == "in_progress" -> Icons.Rounded.Autorenew to WarningAmber
                                            else -> Icons.Rounded.RadioButtonUnchecked to BorderSoft
                                        }
                                        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(step.name, fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        // Install & Download Buttons on Success
                        val built = buildState.lastBuiltProject
                        if (buildState.stage == BuildStage.SUCCESS && built != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onInstallApk(built) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onDownloadApk(built) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Error Logs Console with Copy Button
                        val logs = buildState.errorLogs
                        if (buildState.stage == BuildStage.FAILED && !logs.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF0F172A))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Terminal, null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Compiler Error Logs", color = ErrorRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    FilledTonalButton(
                                        onClick = { onCopyLogs(logs) },
                                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = PrimaryIndigo, contentColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy Logs", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Text(logs, color = Color(0xFFE2E8F0), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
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
fun ColorfulStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    bgSoft: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, BorderSoft, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(bgSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(value, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TextDark)
            Text(title, fontSize = 11.sp, color = TextMuted, maxLines = 1)
        }
    }
}

@Composable
fun MyApkScreen(
    projects: List<BuiltApkProject>,
    onDownloadApk: (BuiltApkProject) -> Unit,
    onInstallApk: (BuiltApkProject) -> Unit,
    onEditCodeClick: (BuiltApkProject) -> Unit,
    onDeleteClick: (BuiltApkProject) -> Unit
) {
    val context = LocalContext.current
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    var searchQuery by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }

    val filtered = remember(projects, searchQuery, filterStatus) {
        projects.filter { p ->
            val matchesQuery = p.appName.contains(searchQuery, ignoreCase = true)
            val matchesStatus = filterStatus == "ALL" || p.status == filterStatus
            matchesQuery && matchesStatus
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search APKs...") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PrimaryIndigo) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceWhite,
                unfocusedContainerColor = SurfaceWhite
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "SUCCESS" to "Ready", "FAILED" to "Failed").forEach { (key, label) ->
                FilterChip(
                    selected = filterStatus == key,
                    onClick = { filterStatus = key },
                    label = { Text(label, fontWeight = FontWeight.SemiBold) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Android, null, tint = TextMuted, modifier = Modifier.size(58.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("কোনো APK পাওয়া যায়নি", color = TextMuted, fontWeight = FontWeight.Medium)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { proj ->
                    val isOk = proj.status == "SUCCESS"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, BorderSoft, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(
                                        Brush.linearGradient(
                                            if (isOk) listOf(PrimaryIndigo, ElectricCyan) else listOf(ErrorRed, OrangeWarm)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    proj.appName.take(1).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.appName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sizeLabel = if (proj.apkSizeBytes > 0) Formatter.formatShortFileSize(context, proj.apkSizeBytes) else "Failed"
                                Text(
                                    "${formatter.format(Date(proj.createdAt))} • $sizeLabel",
                                    fontSize = 11.sp,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            }
                            // Small Action Button: Edit Source Code
                            FilledTonalIconButton(
                                onClick = { onEditCodeClick(proj) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = PurpleSoft),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = "Edit Code", tint = VibrantPurple, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            if (isOk) {
                                FilledTonalIconButton(
                                    onClick = { onInstallApk(proj) },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = CyanSoft),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, contentDescription = "Install", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Button(
                                onClick = { onDownloadApk(proj) },
                                enabled = isOk,
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("APK", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { onDeleteClick(proj) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = TextMuted, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAppBottomSheet(
    onDismiss: () -> Unit,
    onCreateApk: (String, Map<String, ByteArray>) -> Unit
) {
    val context = LocalContext.current
    var appName by remember { mutableStateOf("MyAwesomeApp") }
    var inputMode by remember { mutableIntStateOf(0) } // 0 = ZIP, 1 = TXT
    var parsedFiles by remember { mutableStateOf<Map<String, ByteArray>>(emptyMap()) }
    var rawTxtInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Kotlin .zip অথবা .txt কোড সিলেক্ট করুন") }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            runCatching {
                val files = ProjectParsers.readZipFromUri(context, it)
                parsedFiles = files
                statusText = "${files.size}টি ফাইল .zip থেকে লোড হয়েছে"
            }.onFailure { e -> statusText = "ZIP Error: ${e.message}" }
        }
    }

    val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            runCatching {
                val files = ProjectParsers.readTxtFromUri(context, it)
                parsedFiles = files
                statusText = "${files.size}টি ফাইল .txt থেকে লোড হয়েছে"
            }.onFailure { e -> statusText = "TXT Error: ${e.message}" }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceWhite) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Create New APK", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = TextDark)
                TextButton(onClick = {
                    inputMode = 1
                    val sample = ProjectParsers.sampleTxtTemplate()
                    rawTxtInput = sample
                    parsedFiles = ProjectParsers.parseTxtContent(sample)
                    appName = "SampleTapApp"
                    statusText = "Sample Kotlin App লোড হয়েছে (${parsedFiles.size} file)"
                }) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp), tint = VibrantPurple)
                    Spacer(Modifier.width(4.dp))
                    Text("Load Sample", color = VibrantPurple, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = appName,
                onValueChange = { appName = it },
                label = { Text("App Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = inputMode == 0,
                    onClick = { inputMode = 0 },
                    label = { Text("Kotlin .zip") },
                    leadingIcon = { Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp)) }
                )
                FilterChip(
                    selected = inputMode == 1,
                    onClick = { inputMode = 1 },
                    label = { Text(".txt (=file name=)") },
                    leadingIcon = { Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp)) }
                )
            }

            if (inputMode == 0) {
                OutlinedButton(
                    onClick = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CloudUpload, null, tint = PrimaryIndigo)
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Kotlin .zip File", fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = { txtPicker.launch(arrayOf("text/plain", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Description, null, tint = VibrantPurple)
                    Spacer(Modifier.width(8.dp))
                    Text("Choose .txt File", fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = rawTxtInput,
                    onValueChange = {
                        rawTxtInput = it
                        parsedFiles = ProjectParsers.parseTxtContent(it)
                        statusText = "${parsedFiles.size}টি ফাইল ডিটেক্ট হয়েছে"
                    },
                    label = { Text("=file name= ... =file name end= কোড পেস্ট করুন") },
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                )
            }

            Text(statusText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (parsedFiles.isNotEmpty()) SuccessGreen else TextMuted)

            Button(
                onClick = { onCreateApk(appName, parsedFiles) },
                enabled = parsedFiles.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text("Create APK", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun CodeEditorDialog(
    project: BuiltApkProject,
    storage: ProjectStorage,
    onDismiss: () -> Unit,
    onRebuild: (Map<String, ByteArray>) -> Unit
) {
    val filesMap = remember { mutableStateMapOf<String, ByteArray>().apply { putAll(storage.loadProjectFiles(project.id)) } }
    val editableNames = filesMap.keys.filter {
        it.endsWith(".kt") || it.endsWith(".xml") || it.endsWith(".kts") || it.endsWith(".gradle") || it.endsWith(".properties") || it.endsWith(".txt")
    }.sorted()

    var selectedFile by remember { mutableStateOf(editableNames.firstOrNull() ?: "") }
    var editorText by remember(selectedFile) {
        mutableStateOf(filesMap[selectedFile]?.toString(Charsets.UTF_8) ?: "")
    }
    var showNewFilePrompt by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("app/src/main/java/NewFile.kt") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Code Editor: ${project.appName}", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { showNewFilePrompt = !showNewFilePrompt }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.NoteAdd, contentDescription = "Add File", tint = PrimaryIndigo)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showNewFilePrompt) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newFilePath,
                            onValueChange = { newFilePath = it },
                            label = { Text("New file path") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (newFilePath.isNotBlank()) {
                                val clean = newFilePath.trim().removePrefix("/")
                                filesMap[clean] = "".toByteArray()
                                storage.updateSingleFile(project.id, clean, "")
                                selectedFile = clean
                                showNewFilePrompt = false
                            }
                        }) { Text("Add") }
                    }
                }
                if (editableNames.isEmpty()) {
                    Text("কোনো এডিটযোগ্য সোর্স ফাইল পাওয়া যায়নি।", color = TextMuted)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(editableNames) { name ->
                            FilterChip(
                                selected = selectedFile == name,
                                onClick = {
                                    if (selectedFile.isNotBlank()) {
                                        filesMap[selectedFile] = editorText.toByteArray(Charsets.UTF_8)
                                        storage.updateSingleFile(project.id, selectedFile, editorText)
                                    }
                                    selectedFile = name
                                },
                                label = { Text(name.substringAfterLast('/'), fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(selectedFile, fontSize = 11.sp, color = PrimaryIndigo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = editorText,
                        onValueChange = { editorText = it },
                        modifier = Modifier.fillMaxWidth().height(250.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo),
                onClick = {
                    if (selectedFile.isNotBlank()) {
                        filesMap[selectedFile] = editorText.toByteArray(Charsets.UTF_8)
                        storage.updateSingleFile(project.id, selectedFile, editorText)
                    }
                    onRebuild(filesMap.toMap())
                }
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save & Rebuild")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun GitHubConfigDialog(
    initial: GitHubConfig,
    onTestConnection: suspend (GitHubConfig) -> Result<String>,
    onDismiss: () -> Unit,
    onSave: (GitHubConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(initial.token) }
    var owner by remember { mutableStateOf(initial.owner) }
    var repo by remember { mutableStateOf(initial.repo) }
    var branch by remember { mutableStateOf(initial.branch) }
    var testResultMsg by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(!initial.isValid) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudQueue, null, tint = PrimaryIndigo)
                Spacer(Modifier.width(8.dp))
                Text("Cloud Engine Settings", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // বাংলায় সেটআপ নির্দেশনা বক্স
                Surface(
                    onClick = { showGuide = !showGuide },
                    color = PrimarySoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, PrimaryIndigo.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.HelpOutline, null, tint = PrimaryIndigo, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("কীভাবে সেটআপ করবেন? (বাংলা নির্দেশনা)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryIndigo)
                            }
                            Icon(
                                if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = PrimaryIndigo
                            )
                        }

                        if (showGuide) {
                            HorizontalDivider(color = PrimaryIndigo.copy(alpha = 0.15f))
                            Text(
                                text = """
                                    ১. নতুন Repo তৈরি করুন:
                                    GitHub-এ একটি নতুন Repository তৈরি করুন (যেমন: my-apk-runner)। তৈরি করার সময় অবশ্যই "Add a README file" অপশনে টিক দেবেন।

                                    ২. Access Token তৈরি করুন:
                                    GitHub Profile → Settings → Developer settings → Personal access tokens → Tokens (classic) → Generate new token (classic)-এ যান।
                                    • অবশ্যই "repo" এবং "workflow" বক্সে টিক দিন।
                                    • Generate করে টোকেনটি (ghp_...) কপি করুন।

                                    ৩. তথ্যগুলো নিচে বসান:
                                    • Token: কপি করা টোকেন দিন।
                                    • Username: আপনার GitHub ইউজারনেম লিখুন।
                                    • Repo Name: ১নং ধাপে বানানো রেপোর নাম দিন।
                                    • Branch: সাধারণত main হয়।

                                    ৪. টেস্ট ও সেভ:
                                    সব বসানো হলে "Test Connection" চাপুন। সবুজ রঙে সংযোগ সফল দেখালে "Save" বাটনে ক্লিক করুন।
                                """.trimIndent(),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = TextDark
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("GitHub Access Token (ghp_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = owner,
                    onValueChange = { owner = it },
                    label = { Text("GitHub Username") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = repo,
                    onValueChange = { repo = it },
                    label = { Text("Builder Repo Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch (যেমন: main)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isTesting = true
                            testResultMsg = null
                            val cfg = GitHubConfig(token, owner, repo, branch)
                            onTestConnection(cfg).onSuccess { defaultBranch ->
                                branch = defaultBranch
                                testSuccess = true
                                testResultMsg = "সংযোগ সফল হয়েছে! Default branch: $defaultBranch"
                            }.onFailure { e ->
                                testSuccess = false
                                testResultMsg = "ব্যর্থ হয়েছে: ${e.message}"
                            }
                            isTesting = false
                        }
                    },
                    enabled = !isTesting && token.isNotBlank() && owner.isNotBlank() && repo.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTesting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.NetworkCheck, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Connection", fontWeight = FontWeight.Bold)
                }

                testResultMsg?.let { msg ->
                    Surface(
                        color = if (testSuccess) SuccessBg else ErrorBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            msg,
                            fontSize = 11.5.sp,
                            color = if (testSuccess) SuccessGreen else ErrorRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo),
                shape = RoundedCornerShape(10.dp),
                onClick = { onSave(GitHubConfig(token, owner, repo, branch)) }
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
