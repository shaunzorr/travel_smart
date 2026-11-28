package dev.waypoint.feature.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.bcbp.BoardingPassLeg
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
internal fun ScanRoute(onBack: () -> Unit, onLeg: (BoardingPassLeg) -> Unit, onAdded: (Long, String?) -> Unit, vm: ScanViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    LaunchedEffect(state.pass) { if (state.pass != null) haptics.confirm() }
    LaunchedEffect(state.addedFlightId) { state.addedFlightId?.let { onAdded(it, null) } }
    LaunchedEffect(state.openExisting) { state.openExisting?.let { (id, note) -> vm.navigated(); onAdded(id, note) } }
    LaunchedEffect(state.proceedWith) { state.proceedWith?.let { leg -> vm.navigated(); onLeg(leg) } }
    ScanScreen(state, vm, onBack, vm::chooseLeg)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanScreen(state: ScanUiState, vm: ScanViewModel, onBack: () -> Unit, onLeg: (BoardingPassLeg) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { vm.onImageResult(BarcodeDecoder.fromImage(context, uri).getOrNull()) }
    }
    LaunchedEffect(Unit) { if (!hasCamera) permission.launch(Manifest.permission.CAMERA) }

    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Scan boarding pass") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            val pass = state.pass
            if (pass == null) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.9f).background(Color.Black, RoundedCornerShape(20.dp))
                        .border(1.dp, WaypointTheme.colors.outline, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasCamera) CameraPreview(vm::onRawValues)
                    else TextButton(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                }
                Text(
                    "Point at the barcode on your paper pass or airline app. Works with PDF417, Aztec and QR codes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textSecondary,
                )
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.padding(start = Spacing.sm))
                    Text("Pick a screenshot")
                }
                state.message?.let { Text(it, color = WaypointTheme.colors.statusMinorDelay, style = MaterialTheme.typography.bodyMedium) }
            } else {
                Overline(if (pass.legs.size == 1) "Found 1 flight" else "Found ${pass.legs.size} flights")
                if (pass.legs.size > 1) {
                    Button(onClick = vm::addAllLegs, enabled = !state.addingAll, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.addingAll) "Adding…" else "Add all ${pass.legs.size} flights as one trip")
                    }
                    Text("Looks up each leg (one query each).", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                    state.message?.let { Text(it, color = WaypointTheme.colors.statusMinorDelay, style = MaterialTheme.typography.bodyMedium) }
                }
                pass.legs.forEach { leg -> LegCard(leg) { onLeg(leg) } }
                TextButton(onClick = vm::reset) { Text("Scan another") }
            }
        }
    }
}

@Composable
private fun CameraPreview(onValues: (List<String>) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(owner) {
        val scanner = BarcodeDecoder.client()
        val executor = ContextCompat.getMainExecutor(context)
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { result ->
                val values = result.getValue(scanner)?.mapNotNull { it.rawValue }.orEmpty()
                if (values.isNotEmpty()) onValues(values)
            },
        )
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            scanner.close()
        }
    }
    AndroidView(
        factory = { ctx -> PreviewView(ctx).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
        modifier = Modifier.fillMaxSize(),
    )
}

private val DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

@Composable
private fun LegCard(leg: BoardingPassLeg, onAdd: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(leg.flightDesignator, style = MaterialTheme.typography.titleLarge)
                Text("${leg.from} → ${leg.to} · ${leg.date.format(DATE)}", style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(leg.seat ?: "No seat", style = MaterialTheme.typography.titleMedium)
                Text(leg.bookingReference, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Add this flight") }
    }
}
