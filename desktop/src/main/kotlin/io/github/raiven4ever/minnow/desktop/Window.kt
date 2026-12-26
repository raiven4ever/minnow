package io.github.raiven4ever.minnow.desktop

import androidx.compose.runtime.*
import io.github.raiven4ever.minnow.sdk.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import io.github.raiven4ever.minnow.desktop.ui.MinnowScreen
import io.github.raiven4ever.minnow.session.*
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.*
import java.io.File
import java.util.ArrayDeque

private val LocalBack = staticCompositionLocalOf<ArrayDeque<() -> Unit>> { error("No window") }
internal val LocalWindow = staticCompositionLocalOf<java.awt.Window> { error("No window") }
internal val LocalSync = staticCompositionLocalOf<PeerSync> { error("No sync") }

@Composable
internal fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val back = LocalBack.current
    val action by rememberUpdatedState(onBack)
    DisposableEffect(enabled, back) {
        val callback = { action() }
        if (enabled) back.addLast(callback)
        onDispose { back.remove(callback) }
    }
}

fun main() = application {
    val platform = remember { Windows.open() }
    var screen by remember { mutableStateOf<TrainingController.State?>(null) }
    var features by remember { mutableStateOf<FeatureBundle?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        val runtime = DesktopFeatures({ features = it }, { problem = it; System.err.println(it) })
        onDispose { runtime.close() }
    }
    val controller = remember { TrainingController(platform) { screen = it } }
    val sync = remember {
        PeerSync(platform, controller.sync, ComputerIdentity.load(platform)) {
            EventQueue.invokeLater { if (screen is TrainingController.Home) controller.home("") }
        }
    }
    val back = remember { ArrayDeque<() -> Unit>() }
    val state = rememberWindowState(width = 1200.dp, height = 820.dp)
    var filePicker by remember { mutableStateOf(false) }
    var libraryPicker by remember { mutableStateOf(false) }
    Window(onCloseRequest = ::exitApplication, title = "Minnow", state = state,
        onPreviewKeyEvent = { event ->
            val current = screen
            when {
                event.type != KeyEventType.KeyDown -> false
                event.key == Key.Escape && back.isNotEmpty() -> { back.last.invoke(); true }
                event.key == Key.Escape && current != null && current !is TrainingController.Home -> {
                    controller.navigation.back(current)
                    true
                }
                event.isCtrlPressed && event.key == Key.O && current is TrainingController.Home -> {
                    filePicker = true
                    true
                }
                current is StudyController.Study && event.key == Key.DirectionLeft -> { controller.study.previous(); true }
                current is StudyController.Study && event.key == Key.DirectionRight -> { controller.study.next(); true }
                else -> false
            }
        }) {
        DisposableEffect(window) {
            window.minimumSize = java.awt.Dimension(820, 580)
            controller.open(null, null)
            controller.setForeground(true)
            sync.setForeground(true)
            window.dropTarget = object : DropTarget() {
                override fun drop(event: DropTargetDropEvent) {
                    if (screen !is TrainingController.Home || !event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        event.rejectDrop()
                        return
                    }
                    event.acceptDrop(DnDConstants.ACTION_COPY)
                    val files = event.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>
                    val file = files.singleOrNull() as? File
                    event.dropComplete(file != null)
                    if (file != null) controller.library.imports.start(DesktopFiles.document(file.toPath()))
                }
            }
            onDispose {
                sync.close()
                controller.close()
                platform.shutdown()
            }
        }
        CompositionLocalProvider(LocalWindow provides window, LocalBack provides back, LocalSync provides sync) {
            val active = features
            if (active == null) StartupError(problem)
            else CompositionLocalProvider(LocalFeatures provides active) {
                screen?.let { MinnowScreen(it, controller, { filePicker = true }, { libraryPicker = true }) }
            }
            if (filePicker || libraryPicker) {
                LaunchedEffect(Unit) {
                    val dialog = FileDialog(window, "Open chess file", FileDialog.LOAD)
                    dialog.isVisible = true
                    dialog.files.firstOrNull()?.let {
                        val document = DesktopFiles.document(it.toPath())
                        if (libraryPicker) controller.library.imports.read(document) else controller.imports.read(document)
                    }
                    dialog.dispose()
                    filePicker = false
                    libraryPicker = false
                }
            }
        }
    }
}
