package com.example.mcpclimatetest

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.geely.aicore.mcpserver.IMcpAndroidTransport
import com.geely.aicore.mcpserver.RPCMessageEventCallback
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/**
 * Test client for Geely's on-device MCP vehicle-control services.
 *
 * Target package/service is set in TARGET_PACKAGE / TARGET_SERVICE below.
 * Change TARGET_SERVICE to try VRMcpService (voice/TTS) instead of
 * AirConditionMcpService (climate) — same protocol, different tool set.
 *
 * What this does, step by step:
 *  1. Binds explicitly to the service (no permission is declared on it in
 *     the manifest we pulled, so an ordinary app should be able to bind —
 *     that assumption is exactly what this test checks).
 *  2. Registers a callback to receive responses.
 *  3. Sends a standard MCP "initialize" request, then "notifications/initialized",
 *     then "tools/list" — all as raw JSON-RPC 2.0 strings over sendMessage().
 *  4. Prints every raw request/response to the screen and to Logcat
 *     (filter on tag "McpTest").
 *
 * If this works, you will see a JSON tools list appear with the same
 * tool names/descriptions we found in the APK's strings (aircondition_
 * adjust_temperature, etc.) — proof the service can be driven directly,
 * bypassing the Chinese voice assistant and cloud entirely.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "McpTest"

        // Climate control service:
        private const val TARGET_PACKAGE = "com.geely.aios.mcp.vehicle"
        private const val TARGET_SERVICE = "com.geely.aios.mcp.vehicle.AirConditionMcpService"

        // To test the voice/TTS service instead, comment the two lines above
        // and uncomment these two:
        // private const val TARGET_PACKAGE = "com.geely.aios.mcp.vehicle"
        // private const val TARGET_SERVICE = "com.geely.aios.mcp.vehicle.VRMcpService"
    }

    private var transport: IMcpAndroidTransport? = null
    private val requestId = AtomicInteger(1)
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView

    private val callback = object : RPCMessageEventCallback.Stub() {
        override fun onReceiveMsg(msg: String?) {
            runOnUiThread { appendLog("<< $msg") }
            Log.i(TAG, "RECV: $msg")
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            appendLog("Connected to $name")
            transport = IMcpAndroidTransport.Stub.asInterface(binder)
            try {
                transport?.registerRPCMessageEvent(callback)
                appendLog("Callback registered. Sending MCP handshake...")
                sendInitialize()
            } catch (e: Exception) {
                appendLog("ERROR registering callback: ${e.message}")
                Log.e(TAG, "register failed", e)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            appendLog("Disconnected from $name")
            transport = null
        }
    }

        override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Minimal UI built in code so there's no extra layout-resource step.
        scroll = ScrollView(this)
        logView = TextView(this).apply {
            text = "Press Connect to bind to $TARGET_SERVICE\n"
            textSize = 12f
            setPadding(24, 24, 24, 24)
        }
        val connectBtn = Button(this).apply { text = "Connect" }
        val listToolsBtn = Button(this).apply { text = "List tools again" }
        val testAcBtn = Button(this).apply { text = "Test: AC ON" }

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(connectBtn)
            addView(listToolsBtn)
            addView(testAcBtn)
            scroll.addView(logView)
            addView(scroll, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)

        connectBtn.setOnClickListener { bindToService() }
        listToolsBtn.setOnClickListener { sendToolsList() }
        testAcBtn.setOnClickListener {
            val id = requestId.getAndIncrement()
            val req = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", id)
                put("method", "tools/call")
                put("params", JSONObject().apply {
                    put("name", "aircondition_turn_on_off")
                    put("arguments", JSONObject().apply {
                        put("enable", 1)
                        put("position", 1)
                    })
                })
            }
            sendRaw(req.toString())
        }
    }

    private fun bindToService() {
        appendLog("Binding to $TARGET_PACKAGE/$TARGET_SERVICE ...")
        val intent = Intent().apply {
            component = ComponentName(TARGET_PACKAGE, TARGET_SERVICE)
        }
        val ok = bindService(intent, connection, Context.BIND_AUTO_CREATE)
        appendLog("bindService() returned: $ok")
        if (!ok) {
            appendLog(
                "Bind failed immediately — either the service name is wrong, " +
                "or the system refused the bind (SELinux/policy), even though " +
                "the manifest declares no permission requirement."
            )
        }
    }

    private fun sendInitialize() {
        val id = requestId.getAndIncrement()
        val req = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", "initialize")
            put("params", JSONObject().apply {
                put("protocolVersion", "2024-11-05")
                put("capabilities", JSONObject())
                put("clientInfo", JSONObject().apply {
                    put("name", "mcp-climate-test")
                    put("version", "1.0")
                })
            })
        }
        sendRaw(req.toString())

        // Fire-and-forget "initialized" notification, then ask for the tool list.
        logView.postDelayed({
            val initializedNotice = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }
            sendRaw(initializedNotice.toString())
            sendToolsList()
        }, 500)
    }

    private fun sendToolsList() {
        val id = requestId.getAndIncrement()
        val req = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", "tools/list")
        }
        sendRaw(req.toString())
    }

    private fun sendRaw(json: String) {
        appendLog(">> $json")
        Log.i(TAG, "SEND: $json")
        try {
            transport?.sendMessage(json)
        } catch (e: Exception) {
            appendLog("ERROR sending: ${e.message}")
            Log.e(TAG, "send failed", e)
        }
    }

    private fun appendLog(line: String) {
        logView.append("$line\n\n")
        scroll.post { scroll.fullScroll(android.view.View.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            transport?.unregisterRPCMessageEvent(callback)
            unbindService(connection)
        } catch (_: Exception) {
        }
    }
}
