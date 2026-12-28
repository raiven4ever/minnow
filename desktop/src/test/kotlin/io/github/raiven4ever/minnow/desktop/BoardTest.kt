package io.github.raiven4ever.minnow.desktop

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.raiven4ever.minnow.chess.Chess
import io.github.raiven4ever.minnow.presentation.Node
import io.github.raiven4ever.minnow.presentation.board.Board
import io.github.raiven4ever.minnow.sdk.*
import io.github.raiven4ever.minnow.session.*
import java.io.ByteArrayInputStream
import java.nio.file.Path
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BoardTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun legalMoveBindingRejectsIllegalMovesAndReturnsCheck() {
        val platform = Windows(folder.root.toPath(), Path.of("."))
        val controller = TrainingController(platform) {}
        try {
            val bindings = Bindings(controller, true)
            fun play(fen: String, uci: String): Map<*, *>? {
                val args = Wire.encode(mapOf("1" to fen, "2" to uci))
                return Wire.decode(bindings.invoke("board.play", args)) as Map<*, *>?
            }
            assertNull(play(Chess().fen(), "e2e5"))
            val next = checkNotNull(play(Chess().fen(), "e2e4"))
            assertEquals(false, next["white"])
            assertEquals(20, (next["moves"] as List<*>).size)
            val promotion = checkNotNull(play("4k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8q"))
            assertEquals(4, (promotion["check"] as Number).toInt())
            assertEquals('Q', (promotion["pieces"] as String).first())
        } finally {
            controller.close()
            platform.shutdown()
        }
    }

    @Test fun independentScenesAndPointerRouting() {
        val platform = Windows(folder.root.toPath(), Path.of("."))
        val controller = TrainingController(platform) {}
        val inputs = mutableListOf<Pair<Int, Any?>>()
        val machine = object : Machine {
            override fun step(sdk: Interpreter.Endpoint, event: Int, bytes: ByteArray): ByteArray {
                if (event > 0) inputs.add(event to Wire.decode(bytes))
                return Wire.encode(mapOf("wake" to 0))
            }
            override fun close() {}
        }
        val runtime = Workspace(Bindings(controller, true), { machine }, {}, { error(it) })
        runtime.update(TrainingController.Home("", 3, controller.practice.recall.deck, null, null))
        runtime.load(FeatureBundle.load(DesktopFeatures.packaged()))
        val frame = Workspace.Frame(emptyMap<String, Any>(), 0)
        val theme = mapOf("light" to 0xffeeeeeeL, "dark" to 0xff121212L)
        fun layer(plane: String, square: Int, color: Long) = mapOf("plane" to plane, "marks" to
            listOf(mapOf("kind" to "square", "from" to square, "brush" to mapOf("color" to color))))
        val position = mapOf("pieces" to Chess().board, "arrow" to mapOf("from" to 32, "to" to 39))
        val a = Node(frame, runtime, mapOf("id" to "a", "position" to position, "theme" to theme,
            "tap" to 1, "move" to 2, "cancel" to 3, "annotate" to 4, "movable" to "white",
            "destinations" to mapOf("52" to listOf(36)),
            "layers" to listOf(layer("under", 0, 0xffff0000L), layer("over", 0, 0xff008800L))))
        val blue = mapOf("kind" to "arrow", "from" to 24, "to" to 31,
            "brush" to mapOf("color" to 0xff2563ebL))
        val b = Node(frame, runtime, mapOf("id" to "b", "position" to position + ("bottom" to false),
            "layers" to listOf(layer("over", 0, 0xff0000ffL),
                mapOf("plane" to "over", "marks" to listOf(blue)))))
        val scene = ImageComposeScene(640, 320, Density(1f)) {
            Row {
                a.Board(Modifier.size(320.dp))
                b.Board(Modifier.size(320.dp))
            }
        }
        try {
            scene.render().use { image ->
                val pixels = ImageIO.read(ByteArrayInputStream(checkNotNull(image.encodeToData()).bytes))
                assertEquals(0xff008800.toInt(), pixels.getRGB(20, 20))
                assertEquals(0xff0000ff.toInt(), pixels.getRGB(620, 300))
                // Default gold at 80% opacity over a light square.
                for (y in 176..183) {
                    val color = java.awt.Color(pixels.getRGB(100, y))
                    assertTrue(color.red in 229..232 && color.green in 174..177 && color.blue in 46..49)
                }
                assertEquals(0xff2563eb.toInt(), pixels.getRGB(500, 180))
                assertNotEquals(0xffe5a000.toInt(), pixels.getRGB(500, 140))
                // The shaft meets the tile directly, without a white stroke.
                for (y in 172..188) assertTrue((pixels.getRGB(100, y) and 0xff) <= 0xee)
                assertEquals(0xffeeeeee.toInt(), pixels.getRGB(20, 100))
                assertEquals(0xff121212.toInt(), pixels.getRGB(60, 100))
            }
            fun drag(x: Float, y: Float) {
                scene.sendPointerEvent(PointerEventType.Press, Offset(x, 260f))
                scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
                scene.sendPointerEvent(PointerEventType.Release, Offset(x, y))
                scene.render().close()
            }
            drag(500f, 180f)
            assertTrue(inputs.isEmpty())
            drag(180f, 180f)
            assertEquals(2, inputs.single().first)
            val move = inputs.single().second as Map<*, *>
            assertEquals(52, (move["from"] as Number).toInt())
            assertEquals(36, (move["to"] as Number).toInt())
            drag(180f, 140f)
            assertEquals(listOf(2, 3), inputs.map { it.first })
            val right = androidx.compose.ui.input.pointer.PointerButton.Secondary
            scene.sendPointerEvent(PointerEventType.Press, Offset(20f, 100f), button = right)
            scene.sendPointerEvent(PointerEventType.Move, Offset(100f, 180f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(100f, 180f), button = right)
            scene.render().close()
            assertEquals(listOf(2, 3, 4), inputs.map { it.first })
            val arrow = inputs.last().second as Map<*, *>
            assertEquals(16, (arrow["from"] as Number).toInt())
            assertEquals(34, (arrow["to"] as Number).toInt())
        } finally {
            scene.close()
            runtime.close()
            controller.close()
            platform.shutdown()
        }
    }
}
