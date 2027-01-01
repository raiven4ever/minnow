package io.github.raiven4ever.minnow.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import io.github.raiven4ever.minnow.session.*
import io.github.raiven4ever.minnow.presentation.Display
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.*
import java.io.File
import java.nio.file.Path

internal val LocalWindow = staticCompositionLocalOf<java.awt.Window> { error("No window") }

private class DesktopSession(val platform: Windows, launcher: Lute.Launcher) : AutoCloseable {
    var frame by mutableStateOf<Workspace.Frame?>(null)
    var problem by mutableStateOf<String?>(null)
    var pick by mutableStateOf<((String) -> Unit)?>(null)
    private val controller = TrainingController(platform, ::update)
    private val sync = PeerSync(platform, controller.sync, ComputerIdentity.load(platform)) {
        EventQueue.invokeLater { dispatch("synced") }
    }
    private val sdk = Bindings(controller, true)
    private val workspace: Workspace = Workspace(sdk, launcher, { frame = it }, ::failed)
    private val loader = DesktopFeatures(workspace::load, ::failed)

    init {
        sdk.connect(sync)
        sdk.document = java.util.function.Function { DesktopFiles.document(Path.of(it)) }
        sdk.command("share") { DesktopFiles.copy(it.list(1).joinToString("\n\n")) }
        sdk.command("copy") { DesktopFiles.copy(it.text(1)) }
        sdk.command("directory") {
            val target = sdk.deliver
            val event = it.n(1)
            EventQueue.invokeLater {
                val directory = javax.swing.JFileChooser()
                directory.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
                if (directory.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                    target.accept(event, directory.selectedFile.absolutePath)
                }
            }
        }
        sdk.command("pick") {
            val target = sdk.deliver
            pick = { path -> target.accept(it.n(1), path) }
        }
        controller.open(null, null)
        controller.setForeground(true)
        sync.setForeground(true)
    }

    private fun update(state: TrainingController.State): Unit = workspace.update(state)
    private fun failed(message: String) {
        System.err.println(message)
        problem = message
    }

    fun dispatch(key: String, value: Any? = null): Boolean {
        val event = frame?.data?.get(key) as? Number ?: return false
        workspace.send(event.toInt(), value)
        return true
    }

    fun key(event: KeyEvent) = when {
        event.type != KeyEventType.KeyDown -> false
        event.key == Key.Escape -> dispatch("back")
        event.isCtrlPressed && event.key == Key.O -> dispatch("open")
        event.key == Key.DirectionUp -> dispatch("up")
        event.key == Key.DirectionDown -> dispatch("down")
        event.key == Key.DirectionLeft -> dispatch("left")
        event.key == Key.DirectionRight -> dispatch("right")
        else -> false
    }

    @Composable
    fun Content() {
        Display(frame, workspace, problem)
        val parent = LocalWindow.current
        pick?.let { reply ->
            LaunchedEffect(reply) {
                val dialog = FileDialog(parent as java.awt.Frame, "Open chess file", FileDialog.LOAD)
                dialog.isVisible = true
                val path = dialog.files.firstOrNull()?.absolutePath
                dialog.dispose()
                pick = null
                path?.let(reply)
            }
        }
    }

    override fun close() {
        loader.close()
        workspace.close()
        sync.close()
        controller.close()
        platform.shutdown()
    }
}

fun main() = Lute.Launcher().use { launcher ->
    application { MinnowWindow(launcher) }
}

@Composable
private fun ApplicationScope.MinnowWindow(launcher: Lute.Launcher) {
    val session = remember { DesktopSession(Windows.open(), launcher) }
    val state = rememberWindowState(width = 1200.dp, height = 820.dp)
    Window(onCloseRequest = ::exitApplication, title = "Minnow", state = state, onPreviewKeyEvent = session::key) {
        DisposableEffect(window) {
            window.minimumSize = java.awt.Dimension(820, 580)
            window.dropTarget = object : DropTarget() {
                override fun drop(event: DropTargetDropEvent) {
                    if (session.frame?.data?.containsKey("drop") != true || !event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        event.rejectDrop()
                        return
                    }
                    event.acceptDrop(DnDConstants.ACTION_COPY)
                    val files = event.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>
                    val file = files.singleOrNull() as? File
                    event.dropComplete(file != null)
                    if (file != null) session.dispatch("drop", file.absolutePath)
                }
            }
            onDispose { session.close() }
        }
        CompositionLocalProvider(LocalWindow provides window) { session.Content() }
    }
}
