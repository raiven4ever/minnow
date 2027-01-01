package io.github.raiven4ever.minnow.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.raiven4ever.minnow.presentation.Display
import io.github.raiven4ever.minnow.sdk.FeatureBundle
import io.github.raiven4ever.minnow.session.*
import java.awt.EventQueue
import java.io.File
import java.nio.file.Path
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VisualAudit {
    @get:Rule val folder = TemporaryFolder()
    @Volatile private var frame: Workspace.Frame? = null
    private val out = File("../build/ux")

    @Test fun capture() {
        val plan = File(out, "routes.txt")
        if (System.getenv("MINNOW_VISUAL_AUDIT") != "1" || !System.getProperty("os.name").startsWith("Windows")) return
        require(plan.isFile && plan.length() > 0) { "Missing visual audit plan: $plan" }
        val bundle = FeatureBundle.load(DesktopFeatures.packaged())
        val errors = mutableListOf<String>()
        for (line in plan.readLines().filter { it.isNotBlank() && !it.startsWith("#") }) {
            val steps = line.split("|")
            val target = File(out, steps.first())
            target.parentFile.mkdirs()
            val profile = folder.newFolder()
            val host = Windows(profile.toPath(), Path.of(System.getenv("LOCALAPPDATA"), "Minnow/app/engines"))
            if (!target.name.startsWith("empty")) VisualSeed.populate(host, target.name)
            if (target.name in setOf("positions", "fullTrash", "promotion")) {
                val sample = if (target.name == "positions") "sample" else target.name
                File(profile, "minnow.db").copyTo(File(out, "$sample.db"), overwrite = true)
            }
            lateinit var runtime: Workspace
            val controller = TrainingController(host) { runtime.update(it) }
            val peer = PeerSync(host, controller.sync, null) {}
            val sdk = Bindings(controller, true)
            if (target.name in setOf("syncInvite", "syncVerify", "syncPaired", "syncExpired")) {
                // Nonfunctional example data keeps pairing secrets and live devices out of captures.
                val paired = target.name == "syncPaired"
                val verify = target.name == "syncVerify"
                sdk.query("sync.status") {
                    mapOf("paired" to paired, "pairing" to (verify || target.name == "syncInvite"),
                        "message" to when (target.name) {
                            "syncInvite" -> "Scan with Minnow or find this PC"
                            "syncVerify" -> "Compare codes"
                            "syncPaired" -> "Up to date"
                            else -> "Pairing expired"
                        },
                        "qr" to if (target.name == "syncInvite") "Minnow visual review example" else "",
                        "code" to if (verify) "123456" else "",
                        "last" to if (paired) "December 31, 2026, 10:24:05 PM" else "")
                }
            } else sdk.connect(peer)
            frame = null
            runtime = Workspace(sdk, ::Lute, { frame = it }, { error(it) })
            try {
                EventQueue.invokeAndWait {
                    runtime.update(TrainingController.Home("", 0, controller.practice.recall.deck, null, null))
                    runtime.load(bundle)
                    if (target.name.startsWith("coach")) controller.setForeground(true)
                }
                for (step in steps.drop(1)) {
                    if (step.startsWith("!")) {
                        val state = when (step) {
                            "!loading" -> TrainingController.Loading("Finding a training position")
                            "!progress" -> TrainingController.Importing("Alex Chen", 5, 13)
                            "!choose" -> TrainingController.Choose(io.github.raiven4ever.minnow.chess.Pgn(
                                "[White \"Alex Chen\"]\n[Black \"Sam Roy\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0"), "")
                            else -> TrainingController.Failure("Could not read this game. Check the PGN and try again.")
                        }
                        EventQueue.invokeAndWait { runtime.update(state) }
                        continue
                    }
                    Thread.sleep(140)
                    if (step.startsWith("@")) {
                        Thread.sleep(step.drop(1).toLong())
                        continue
                    }
                    if (step.startsWith(":")) {
                        val points = step.drop(1).split("-").map { it.toInt() }
                        EventQueue.invokeAndWait {
                            val board = frame!!.data["board"] as Map<*, *>
                            if (points.size == 1) runtime.send((board["tap"] as Number).toInt(), points.first())
                            else runtime.send((board["annotate"] as Number).toInt(), mapOf("from" to points.first(), "to" to points.last()))
                        }
                        continue
                    }
                    val label = step.substringBefore("=")
                    var event = find(frame?.data, label)
                    for (retry in 1..20) {
                        if (event != null) break
                        Thread.sleep(60)
                        event = find(frame?.data, label)
                    }
                    val action = checkNotNull(event) { "Missing $label in ${frame?.data}" }
                    EventQueue.invokeAndWait { runtime.send(action.first, if ("=" in step) step.substringAfter("=") else action.second) }
                }
                Thread.sleep(280)
                val current = checkNotNull(frame)
                File("$target.txt").writeText(current.data.toString())
                for ((width,height) in listOf(820 to 580, 1024 to 640, 1440 to 900)) render(target, current, runtime, width, height)
            } catch (failure: Exception) {
                errors.add(target.name)
                File("$target.err").writeText(failure.stackTraceToString())
            } finally {
                EventQueue.invokeAndWait { runtime.close(); peer.close(); controller.close(); host.shutdown() }
            }
        }
        check(errors.isEmpty()) { "Failed captures: $errors" }
    }

    private fun find(node: Any?, label: String): Pair<Int,Any?>? {
        if (node is Map<*, *>) {
            if (label == "Submit" && node["confirm"] is String && node["event"] is Number) return (node["event"] as Number).toInt() to null
            if (label == "<" && node["back"] is Number) return (node["back"] as Number).toInt() to null
            if (node["confirm"] == label && node["event"] is Number) return (node["event"] as Number).toInt() to null
            if (node["second"] == label) return (node["other"] as Number).toInt() to null
            val id = (node["event"] as? Number)?.toInt()
            if (id != null) {
                if (node["text"] == label || label.startsWith("~") && node["text"].toString().startsWith(label.drop(1))) return id to null
                val options = node["options"] as? List<*>
                if (options != null && label in options) {
                    if (node["kind"] == "dropdown") return id to label
                    return id to (options.indexOf(label)+1)
                }
            }
            node.values.forEach { find(it,label)?.let { action -> return action } }
        }
        if (node is List<*>) node.forEach { find(it,label)?.let { action -> return action } }
        return null
    }

    private fun render(target: File, current: Workspace.Frame, runtime: Workspace, width: Int, height: Int) {
        val owner = object : androidx.lifecycle.LifecycleOwner {
            override val lifecycle = androidx.lifecycle.LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        val window = java.awt.Frame()
        val scene = ImageComposeScene(width, height, Density(1f)) {
            CompositionLocalProvider(androidx.lifecycle.compose.LocalLifecycleOwner provides owner, LocalWindow provides window) {
                Display(current, runtime, null)
            }
        }
        try {
            scene.render().close()
            scene.render().use { File("$target-$width.png").writeBytes(checkNotNull(it.encodeToData()).bytes) }
        } finally {
            scene.close()
            window.dispose()
            owner.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED
        }
    }
}
