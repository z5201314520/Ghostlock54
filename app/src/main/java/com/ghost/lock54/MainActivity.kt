package com.ghost.lock54

import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

class MainActivity : AppCompatActivity() {

    private val REQ_CODE = 1001
    private val BIN = "/data/local/tmp/ghostlock54"

    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private val ui = Handler(Looper.getMainLooper())

    private val permListener = Shizuku.OnRequestPermissionResultListener { req, grant ->
        if (req == REQ_CODE) {
            log(
                if (grant == PackageManager.PERMISSION_GRANTED)
                    "[OK] Shizuku 权限已授予"
                else
                    "[FAIL] Shizuku 权限被拒绝"
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        logView = findViewById(R.id.tvLog)
        scroll = findViewById(R.id.scroll)

        findViewById<Button>(R.id.btnPerm).setOnClickListener { requestShizuku() }
        findViewById<Button>(R.id.btnChmod).setOnClickListener { chmod() }
        findViewById<Button>(R.id.btnRun).setOnClickListener { runBin() }
    }

    override fun onResume() {
        super.onResume()
        if (!Shizuku.isPreV11()) {
            Shizuku.addRequestPermissionResultListener(permListener)
        }
    }

    override fun onDestroy() {
        if (!Shizuku.isPreV11()) {
            Shizuku.removeRequestPermissionResultListener(permListener)
        }
        super.onDestroy()
    }

    private fun requestShizuku() {
        if (Shizuku.isPreV11()) {
            log("[FAIL] Shizuku 版本过低，需 v11 以上")
            return
        }
        if (!Shizuku.pingBinder()) {
            log("[FAIL] Shizuku 服务未运行，请先在 Shizuku App 内启动服务")
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            log("[OK] 已有权限，当前 uid = " + Shizuku.getUid())
        } else if (Shizuku.shouldShowRequestPermissionRationale()) {
            log("[WARN] 已被拒绝且不再询问，请到 Shizuku App 里手动授予本应用权限")
        } else {
            log("[..] 正在弹出授权请求…")
            Shizuku.requestPermission(REQ_CODE)
        }
    }

    private fun chmod() {
        execRoot("chmod +x $BIN") { code, out ->
            if (code == 0) log("[OK] chmod +x 完成：$BIN")
            else log("[FAIL] chmod 返回码 $code\n$out")
        }
    }

    private fun runBin() {
        execRoot(BIN) { code, out ->
            log("[退出码 $code] 执行 $BIN\n$out")
        }
    }

    private fun execRoot(cmd: String, cb: (Int, String) -> Unit) {
        if (Shizuku.isPreV11() || !Shizuku.pingBinder() ||
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            ui.post { cb(-1, "Shizuku 未就绪或无权限") }
            return
        }
        Thread {
            try {
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                )
                method.isAccessible = true
                val process = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as ShizukuRemoteProcess
                val out = process.inputStream.bufferedReader().use { it.readText() }
                val err = process.errorStream.bufferedReader().use { it.readText() }
                val code = process.waitFor()
                val text = buildString {
                    if (out.isNotBlank()) append(out)
                    if (err.isNotBlank()) append("\n").append(err)
                }.trim()
                ui.post { cb(code, text) }
            } catch (e: Exception) {
                ui.post { cb(-1, "执行异常: ${e.message}") }
            }
        }.start()
    }

    private fun log(msg: String) {
        ui.post {
            logView.append("\n$msg")
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }
}
