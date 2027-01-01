package io.github.raiven4ever.minnow

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.raiven4ever.minnow.android.LuauRuntime
import io.github.raiven4ever.minnow.android.Mobile
import io.github.raiven4ever.minnow.android.MobileState
import io.github.raiven4ever.minnow.android.PgnInput
import io.github.raiven4ever.minnow.session.Bindings
import io.github.raiven4ever.minnow.session.Document
import io.github.raiven4ever.minnow.session.PeerSync
import io.github.raiven4ever.minnow.session.SavedState
import io.github.raiven4ever.minnow.session.TrainingController
import io.github.raiven4ever.minnow.session.Workspace
import io.github.raiven4ever.minnow.presentation.Display

private const val LOCAL_NETWORK_API = 37
private const val MAX_SHARED_CHARACTERS = 200_000

class MainActivity : ComponentActivity() {
    private var problem by mutableStateOf<String?>(null)
    private var frame by mutableStateOf<Workspace.Frame?>(null)
    private lateinit var runtime: LuauRuntime
    private lateinit var workspace: Workspace
    private lateinit var sync: PeerSync
    private lateinit var controller: TrainingController
    private var reply: (Any) -> Unit = {}
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) reply(uri.toString())
    }
    private val directory = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                reply(uri.toString())
            } catch (denied: SecurityException) {
                android.util.Log.w("Minnow", "Cannot retain read permission", denied)
                reply("")
            }
        }
    }
    private val camera = registerForActivityResult(ScanContract()) { result -> result.contents?.let(reply) }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { reply(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val platform = Mobile(this)
        controller = TrainingController(platform) { workspace.update(it) }
        sync = PeerSync(platform, controller.sync, null) {
            runOnUiThread {
                val event = frame?.data?.get("synced") as? Number
                if (!isDestroyed && event != null) workspace.send(event.toInt(), null)
            }
        }
        val sdk = Bindings(controller, false)
        sdk.connect(sync)
        services(sdk)
        workspace = Workspace(sdk, { it.open() }, { frame = it }, ::failed)
        runtime = LuauRuntime(this, workspace::load, ::failed)
        controller.open(savedInstanceState?.let(MobileState::restore),
            if (PgnInput.hasShare(intent)) { { PgnInput.payload(this, intent) } } else null)
        setContent {
            val back = frame?.data?.get("back") as? Number
            BackHandler(back != null) { back?.let { workspace.send(it.toInt(), null) } }
            Display(frame, workspace, problem)
        }
    }

    private fun failed(message: String) {
        android.util.Log.e("MinnowLuau", message)
        problem = message
    }

    private fun services(sdk: Bindings) {
        sdk.document = java.util.function.Function { uri ->
            Document { PgnInput.payload(this, Intent().setData(Uri.parse(uri))) }
        }
        sdk.command("copy") {
            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("FEN", it.text(1)))
        }
        sdk.command("share") { share(it.list(1).joinToString("\n\n")) }
        sdk.command("directory") {
            reply = callback(sdk, it.n(1))
            directory.launch(null)
        }
        sdk.command("pick") {
            reply = callback(sdk, it.n(1))
            picker.launch(arrayOf("*/*"))
        }
        sdk.command("scan") {
            reply = callback(sdk, it.n(2))
            camera.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(it.text(1)).setBeepEnabled(false))
        }
        sdk.command("network") {
            val result = callback(sdk, it.n(1))
            reply = result
            if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_API &&
                checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else window.decorView.post { result(true) }
        }
    }

    private fun callback(sdk: Bindings, event: Int): (Any) -> Unit {
        val target = sdk.deliver
        return { target.accept(event, it) }
    }

    private fun share(text: String) {
        if (text.length + 2 > MAX_SHARED_CHARACTERS) {
            Toast.makeText(this, "Selection is too large to share as text.", Toast.LENGTH_LONG).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        try {
            startActivity(Intent.createChooser(send, "Share"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No sharing app found.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (PgnInput.hasShare(intent)) controller.open(null) { PgnInput.payload(this, intent) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val saved = SavedState()
        controller.save(saved)
        MobileState.save(saved, outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        controller.setForeground(true)
        sync.setForeground(true)
    }

    override fun onStop() {
        controller.setForeground(false)
        sync.setForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        runtime.close()
        workspace.close()
        sync.close()
        controller.close()
        super.onDestroy()
    }
}
