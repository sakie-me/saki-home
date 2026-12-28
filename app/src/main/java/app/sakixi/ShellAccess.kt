package app.sakixi

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

/** Run commands with "shell" rights through Shizuku, which stops at each reboot. */
class ShellAccess(private val ctx: Context) {

    private var shell: IShell? = null
    private val pending = mutableListOf<(IShell) -> Unit>()

    val shizukuRunning get() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    val granted get() = shizukuRunning && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    val ready get() = shell != null

    private val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShellService::class.java.name))
        .daemon(false)
        .processNameSuffix("shell")
        .version(3) // Bump on every service change, or Shizuku keeps the old one.

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
            if (b == null || !b.pingBinder()) return
            val s = IShell.Stub.asInterface(b)
            shell = s
            pending.forEach { it(s) }; pending.clear()
        }
        override fun onServiceDisconnected(n: ComponentName?) { shell = null }
    }

    // Drop the service when Shizuku dies.
    private val onShizukuDead = Shizuku.OnBinderDeadListener { shell = null }
    init { Shizuku.addBinderDeadListener(onShizukuDead) }

    fun close() {
        Shizuku.removeBinderDeadListener(onShizukuDead)
        runCatching { Shizuku.unbindUserService(args, connection, false) }
        queue.shutdown()
    }

    fun requestPermission(answer: (Boolean) -> Unit) {
        if (!shizukuRunning) { answer(false); return }
        if (granted) { answer(true); return }
        val l = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(code: Int, result: Int) {
                Shizuku.removeRequestPermissionResultListener(this)
                answer(result == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(l)
        Shizuku.requestPermission(42)
    }

    // Single thread, so that brightness steps arrive in order.
    private val queue = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** Set the brightness; `fallback` runs when the service is not bound yet or fails. */
    fun setBrightness(f: Float, isFinal: Boolean, fallback: () -> Unit) {
        if (!granted) return
        val s = shell?.takeIf { it.asBinder().pingBinder() }
        if (s == null) {
            shell = null
            runCatching { Shizuku.bindUserService(args, connection) }
            fallback(); return
        }
        queue.execute {
            val ok = runCatching { s.setBrightness(f, isFinal) }.getOrDefault(false)
            if (!ok) android.os.Handler(android.os.Looper.getMainLooper()).post(fallback)
        }
    }

    /** Run a command; the result comes back on the main thread. */
    fun execute(command: String, result: (String?) -> Unit = {}) {
        if (!granted) { result(null); return }
        val run: (IShell) -> Unit = { s ->
            Thread {
                val r = runCatching { s.exec(command) }.getOrNull()
                android.os.Handler(android.os.Looper.getMainLooper()).post { result(r) }
            }.start()
        }
        val s = shell?.takeIf { it.asBinder().pingBinder() }
        if (s == null) shell = null
        if (s != null) run(s) else {
            pending += run
            runCatching { Shizuku.bindUserService(args, connection) }.onFailure { result(null) }
        }
    }
}
