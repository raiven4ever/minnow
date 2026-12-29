package io.github.raiven4ever.minnow.desktop

import androidx.compose.runtime.CompositionLocalProvider
import io.github.raiven4ever.minnow.sdk.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.presentation.Display
import io.github.raiven4ever.minnow.session.Bindings
import io.github.raiven4ever.minnow.session.Workspace
import io.github.raiven4ever.minnow.session.PeerSync
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.training.Survival
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Path

class RenderTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun screenshots() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val platform = Windows(folder.root.toPath(), Path.of("."))
        val controller = TrainingController(platform) {}
        val peer = PeerSync(platform, controller.sync, null) {}
        try {
            val home = TrainingController.Home("", 3, controller.practice.recall.deck, null, null)
            val start = Chess()
            val board = start.play(start.resolve("e4"))
            val game = Survival.begin(1, board, 100.0, 7)
            val position = TrainingController.Position(board.board, false, -1, 0, board.lastMove, null)
            val play = TrainingController.Playing(game, position, "Black · Your move", false, false, false, false, 0, true)
            for ((width, height) in listOf(1024 to 640, 1440 to 900)) {
                render(width, height, home, controller, peer)
                render(width, height, play, controller, peer)
            }
        } finally {
            peer.close()
            controller.close()
            platform.shutdown()
        }
    }

    private fun render(width: Int, height: Int, state: TrainingController.State,
                       controller: TrainingController, peer: PeerSync) {
        val owner = object : androidx.lifecycle.LifecycleOwner {
            override val lifecycle = androidx.lifecycle.LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        val bundle = FeatureBundle.load(DesktopFeatures.packaged())
        val sdk = Bindings(controller, true)
        sdk.connect(peer)
        var frame: Workspace.Frame? = null
        val workspace = Workspace(sdk, ::Lute, { frame = it }, { error(it) })
        workspace.update(state)
        workspace.load(bundle)
        val scene = ImageComposeScene(width, height, Density(1f)) {
            CompositionLocalProvider(androidx.lifecycle.compose.LocalLifecycleOwner provides owner) {
                Display(checkNotNull(frame), workspace, null)
            }
        }
        try {
            scene.render().use { image ->
                val file = File("build/screens/${state.javaClass.simpleName}-$width.png")
                file.parentFile.mkdirs()
                file.writeBytes(checkNotNull(image.encodeToData()).bytes)
                check(file.length() > 10000)
            }
            val board = checkNotNull(frame).data["board"] as Map<*, *>
            workspace.send((board["annotate"] as Number).toInt(), mapOf("from" to 12, "to" to 28))
            val annotated = checkNotNull(frame).data["board"] as Map<*, *>
            check(annotated["position"] == board["position"])
            val layer = (annotated["layers"] as List<*>).last() as Map<*, *>
            val arrow = (layer["marks"] as List<*>).single() as Map<*, *>
            check(arrow["kind"] == "arrow")
        } finally {
            scene.close()
            workspace.close()
            owner.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED
        }
    }
}
