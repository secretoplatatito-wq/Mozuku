package com.example.shizuku

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import moe.shizuku.api.BinderContainer
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import moe.shizuku.server.IShizukuServiceConnection
import rikka.shizuku.ShizukuApiConstants
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Privileged Shizuku-compatible Binder daemon launched via ADB app_process as UID 2000 (shell).
 *
 * Implements moe.shizuku.server.IShizukuService (API v13.5) and proactively delivers its live
 * BinderContainer to any running Shizuku-enabled client app (e.g., ZArchiver declaring
 * <pkg>.shizuku) as well as Mozuku itself.
 */
@SuppressLint("RestrictedApi")
object MozukuPrivilegedServer {
    private val deliveredPids = CopyOnWriteArraySet<String>()
    private val serviceClients = ConcurrentHashMap<Int, ClientRecord>()
    private val userServices = ConcurrentHashMap<String, UserServiceRecord>()
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var mozukuPackageName: String = "com.aistudio.mozuku.k7m9xp"

    @Volatile
    private var keepRunning = true

    data class ClientRecord(
        val uid: Int,
        val pid: Int,
        val packageName: String,
        val apiVersion: Int,
        val application: IShizukuApplication,
    )

    data class UserServiceRecord(
        val token: String,
        val connections: CopyOnWriteArraySet<IShizukuServiceConnection> = CopyOnWriteArraySet(),
        @Volatile var binder: IBinder? = null,
        @Volatile var process: java.lang.Process? = null,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isNotEmpty() && args[0].isNotBlank()) {
            mozukuPackageName = args[0].trim()
        }
        if (Looper.getMainLooper() == null) {
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
        }

        val myUid = Process.myUid()
        val myPid = Process.myPid()
        println("[MOZUKU_SERVER] Booting UID=$myUid PID=$myPid pkg=$mozukuPackageName SDK=${Build.VERSION.SDK_INT}")
        System.out.flush()

        val binderService = MozukuShizukuServiceStub()
        val am = FrameworkCompat.getActivityManager()
        val pm = FrameworkCompat.getPackageManager()

        // Thread dispatching BinderContainer to Mozuku + active Shizuku client apps
        executor.execute {
            println("[MOZUKU_SERVER] READY uid=$myUid pid=$myPid api=${ShizukuApiConstants.SERVER_VERSION}.${ShizukuApiConstants.SERVER_PATCH_VERSION}")
            System.out.flush()
            while (keepRunning) {
                runCatching {
                    dispatchBindersToActiveShizukuApps(am, pm, binderService)
                }.onFailure { err ->
                    println("[MOZUKU_SERVER] Dispatch pass warning: ${err.message}")
                }
                Thread.sleep(750L)
            }
        }

        Looper.loop()
    }

    private fun dispatchBindersToActiveShizukuApps(
        am: Any?,
        pm: Any?,
        serviceBinder: IBinder,
    ) {
        if (am == null || pm == null) return
        val shizukuProviders = FrameworkCompat.queryShizukuProviders(pm)
        val providerByPkg = LinkedHashMap<String, String>()
        shizukuProviders.forEach { info ->
            val pkg = info.packageName
            val auth = info.authority
            if (!pkg.isNullOrBlank() && !auth.isNullOrBlank()) {
                providerByPkg[pkg] = auth
            }
        }
        // Always include Mozuku's built-in provider authority even if OEM PackageManager throttles queryContentProviders
        providerByPkg.putIfAbsent(mozukuPackageName, "$mozukuPackageName.shizuku")

        val running = FrameworkCompat.getRunningAppProcesses(am)
        val activePkgs = LinkedHashSet<Pair<Int, String>>()
        for (proc in running) {
            val pid = proc.pid
            val pkgs = proc.pkgList ?: continue
            for (pkg in pkgs) {
                if (providerByPkg.containsKey(pkg)) {
                    activePkgs.add(pid to pkg)
                }
            }
        }

        // Prune cache periodically so restarted/relaunched apps receive fresh binders
        if (deliveredPids.size > 256) {
            deliveredPids.clear()
        }

        for ((pid, pkg) in activePkgs) {
            val key = "$pid:$pkg"
            if (deliveredPids.contains(key)) continue
            val authority = providerByPkg[pkg] ?: continue
            val ok = sendBinderToClient(am, authority, serviceBinder)
            if (ok) {
                deliveredPids.add(key)
                println("[MOZUKU_SERVER] Delivered Mozuku Core Binder -> $pkg ($pid) via $authority")
                System.out.flush()
            }
        }
    }

    private fun sendBinderToClient(
        am: Any,
        authority: String,
        serviceBinder: IBinder,
    ): Boolean {
        val bundle = Bundle().apply {
            putParcelable(
                "moe.shizuku.privileged.api.intent.extra.BINDER",
                BinderContainer(serviceBinder),
            )
        }
        return FrameworkCompat.callExternalProvider(
            am = am,
            authority = authority,
            method = "sendBinder",
            arg = null,
            extras = bundle,
        ) != null
    }

    private fun readAuthorizedPackages(am: Any?): Set<String> {
        val out = LinkedHashSet<String>()
        out.add(mozukuPackageName)

        // 1. Live query Mozuku's restricted Auth provider (UID 2000 allowed)
        if (am != null) {
            runCatching {
                val res = FrameworkCompat.callExternalProvider(
                    am = am,
                    authority = "$mozukuPackageName.shizuku_auth",
                    method = MozukuAuthBridge.METHOD_GET_AUTHORIZED_PACKAGES,
                    arg = null,
                    extras = null,
                )
                res?.getStringArrayList(MozukuAuthBridge.EXTRA_PACKAGES)?.let { out.addAll(it) }
            }
        }

        // 2. Fallback / synced auth file written by ADB bridge
        runCatching {
            val f = File(MozukuAuthBridge.AUTH_FILE_PATH)
            if (f.exists()) {
                f.readLines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { out.add(it) }
            }
        }
        return out
    }

    private fun isUidAuthorized(uid: Int): Boolean {
        if (uid == 0 || uid == 2000 || uid == Process.myUid()) return true
        val am = FrameworkCompat.getActivityManager()
        val pm = FrameworkCompat.getPackageManager()
        val authorized = readAuthorizedPackages(am)
        if (pm == null) return false
        val pkgs = FrameworkCompat.getPackagesForUid(pm, uid)
        return pkgs.any { it in authorized }
    }

    private fun isScopeAllowed(uid: Int, scopeId: String): Boolean {
        if (uid == 0 || uid == 2000 || uid == Process.myUid()) return true
        if (!isUidAuthorized(uid)) return false
        val pm = FrameworkCompat.getPackageManager() ?: return true
        val pkgs = FrameworkCompat.getPackagesForUid(pm, uid)
        if (pkgs.contains(mozukuPackageName)) return true

        val am = FrameworkCompat.getActivityManager()
        val scopeLines = ArrayList<String>()
        if (am != null) {
            runCatching {
                val res = FrameworkCompat.callExternalProvider(
                    am = am,
                    authority = "$mozukuPackageName.shizuku_auth",
                    method = MozukuAuthBridge.METHOD_GET_PACKAGE_SCOPES,
                    arg = null,
                    extras = null,
                )
                res?.getStringArrayList(MozukuAuthBridge.EXTRA_SCOPES)?.let { scopeLines.addAll(it) }
            }
        }
        runCatching {
            val f = File(MozukuAuthBridge.SCOPES_FILE_PATH)
            if (f.exists()) scopeLines.addAll(f.readLines())
        }
        for (line in scopeLines) {
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            val pkg = line.substring(0, idx).trim()
            if (pkgs.contains(pkg)) {
                val allowed = line.substring(idx + 1).split(',').map { it.trim() }.toSet()
                return allowed.contains(scopeId)
            }
        }
        return true // Default all scopes allowed when user hasn't restricted a specific app
    }

    private fun packageForUid(uid: Int): String {
        val pm = FrameworkCompat.getPackageManager() ?: return "uid:$uid"
        return FrameworkCompat.getPackagesForUid(pm, uid).firstOrNull() ?: "uid:$uid"
    }

    private class MozukuShizukuServiceStub : IShizukuService.Stub() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == ShizukuApiConstants.BINDER_TRANSACTION_transact) {
                data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR)
                val callingUid = Binder.getCallingUid()
                if (!isUidAuthorized(callingUid)) {
                    throw SecurityException("Caller uid=$callingUid is not authorized in Mozuku")
                }
                val targetBinder = data.readStrongBinder()
                    ?: throw IllegalArgumentException("Missing target IBinder in transactRemote")
                val targetCode = data.readInt()
                val clientRecord = serviceClients[callingUid]
                val targetFlags = if (clientRecord == null || clientRecord.apiVersion >= 13) {
                    data.readInt()
                } else {
                    flags
                }

                val forwardData = Parcel.obtain()
                return try {
                    if (data.dataAvail() > 0) {
                        forwardData.appendFrom(data, data.dataPosition(), data.dataAvail())
                    }
                    val identity = Binder.clearCallingIdentity()
                    try {
                        targetBinder.transact(targetCode, forwardData, reply, targetFlags)
                    } finally {
                        Binder.restoreCallingIdentity(identity)
                    }
                } finally {
                    forwardData.recycle()
                }
            }
            return super.onTransact(code, data, reply, flags)
        }

        override fun getVersion(): Int = ShizukuApiConstants.SERVER_VERSION

        override fun getUid(): Int = Process.myUid()

        override fun checkPermission(permission: String?): Int {
            val pm = FrameworkCompat.getPackageManager() ?: return PackageManager.PERMISSION_DENIED
            return FrameworkCompat.checkShellPermission(pm, permission.orEmpty())
        }

        override fun newProcess(
            cmd: Array<out String>?,
            env: Array<out String>?,
            dir: String?,
        ): IRemoteProcess {
            val callingUid = Binder.getCallingUid()
            if (!isScopeAllowed(callingUid, "shell")) {
                throw SecurityException("Caller uid=$callingUid lacks Mozuku 'shell' API scope")
            }
            val safeCmd = cmd?.map { it }?.toTypedArray() ?: arrayOf("/system/bin/sh")
            val pb = ProcessBuilder(*safeCmd)
            if (!dir.isNullOrBlank()) {
                pb.directory(File(dir))
            }
            if (!env.isNullOrEmpty()) {
                val map = pb.environment()
                for (entry in env) {
                    val idx = entry.indexOf('=')
                    if (idx > 0) {
                        map[entry.substring(0, idx)] = entry.substring(idx + 1)
                    }
                }
            }
            val process = pb.start()
            return MozukuRemoteProcessStub(process)
        }

        override fun getSELinuxContext(): String {
            return runCatching {
                File("/proc/self/attr/current").readText().trim('\u0000', '\n', ' ')
            }.getOrDefault("u:r:shell:s0")
        }

        @SuppressLint("PrivateApi")
        override fun getSystemProperty(key: String?, defaultValue: String?): String {
            return runCatching {
                val cls = Class.forName("android.os.SystemProperties")
                cls.getMethod("get", String::class.java, String::class.java)
                    .invoke(null, key.orEmpty(), defaultValue.orEmpty()) as? String
                    ?: defaultValue.orEmpty()
            }.getOrDefault(defaultValue.orEmpty())
        }

        @SuppressLint("PrivateApi")
        override fun setSystemProperty(key: String?, value: String?) {
            val callingUid = Binder.getCallingUid()
            if (!isScopeAllowed(callingUid, "settings")) throw SecurityException("Missing Mozuku 'settings' scope")
            runCatching {
                val cls = Class.forName("android.os.SystemProperties")
                cls.getMethod("set", String::class.java, String::class.java)
                    .invoke(null, key.orEmpty(), value.orEmpty())
            }
        }

        override fun addUserService(
            conn: IShizukuServiceConnection?,
            args: Bundle?,
        ): Int {
            val callingUid = Binder.getCallingUid()
            if (!isUidAuthorized(callingUid)) return -1
            if (conn == null || args == null) return -1

            val component = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                args.getParcelable(ShizukuApiConstants.USER_SERVICE_ARG_COMPONENT, ComponentName::class.java)
            } else {
                @Suppress("DEPRECATION")
                args.getParcelable(ShizukuApiConstants.USER_SERVICE_ARG_COMPONENT) as? ComponentName
            } ?: return -1
            val token = args.getString(ShizukuApiConstants.USER_SERVICE_ARG_TOKEN)
                ?: "${component.packageName}:${component.className}"

            val existing = userServices[token]
            if (existing != null && existing.binder?.pingBinder() == true) {
                existing.connections.add(conn)
                runCatching { conn.connected(existing.binder) }
                return 0
            }

            val record = UserServiceRecord(token = token).apply { connections.add(conn) }
            userServices[token] = record

            val noCreate = args.getBoolean(ShizukuApiConstants.USER_SERVICE_ARG_NO_CREATE, false)
            if (noCreate) return 0

            val tag = args.getString(ShizukuApiConstants.USER_SERVICE_ARG_TAG) ?: "user_service"
            val procName = args.getString(ShizukuApiConstants.USER_SERVICE_ARG_PROCESS_NAME) ?: "${component.packageName}:$tag"
            val use32Bit = args.getBoolean(ShizukuApiConstants.USER_SERVICE_ARG_USE_32_BIT_APP_PROCESS, false)

            executor.execute {
                runCatching {
                    val pm = FrameworkCompat.getPackageManager() ?: error("No IPackageManager")
                    val clientApk = FrameworkCompat.getApkPath(pm, component.packageName)
                        ?: error("APK path missing for ${component.packageName}")
                    val mozukuApk = FrameworkCompat.getApkPath(pm, mozukuPackageName)
                        ?: error("APK path missing for $mozukuPackageName")
                    val appProcessBin = if (use32Bit && File("/system/bin/app_process32").exists()) {
                        "/system/bin/app_process32"
                    } else {
                        "/system/bin/app_process"
                    }
                    val cmd = listOf(
                        appProcessBin,
                        "/system/bin",
                        "--nice-name=$procName",
                        MozukuUserServiceRunner::class.java.name,
                        token,
                        component.packageName,
                        component.className,
                        mozukuPackageName,
                    )
                    val pb = ProcessBuilder(cmd)
                    pb.environment()["CLASSPATH"] = "$mozukuApk:$clientApk"
                    pb.redirectErrorStream(true)
                    val proc = pb.start()
                    record.process = proc
                    println("[MOZUKU_SERVER] Started UserService ${component.flattenToShortString()} for token=$token")
                    System.out.flush()
                    proc.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { println("[USER_SERVICE:$tag] $it") }
                    }
                }.onFailure { err ->
                    println("[MOZUKU_SERVER] UserService error: ${err.message}")
                    record.connections.forEach { c -> runCatching { c.died() } }
                    userServices.remove(token)
                }
            }
            return 0
        }

        override fun removeUserService(
            conn: IShizukuServiceConnection?,
            args: Bundle?,
        ): Int {
            val token = args?.getString(ShizukuApiConstants.USER_SERVICE_ARG_TOKEN) ?: return -1
            val record = userServices[token] ?: return -1
            if (conn != null) {
                record.connections.remove(conn)
            }
            val remove = args.getBoolean(ShizukuApiConstants.USER_SERVICE_ARG_REMOVE, true)
            if (remove || record.connections.isEmpty()) {
                record.binder?.let { b ->
                    runCatching {
                        val p = Parcel.obtain()
                        try {
                            b.transact(ShizukuApiConstants.USER_SERVICE_TRANSACTION_destroy, p, null, IBinder.FLAG_ONEWAY)
                        } finally {
                            p.recycle()
                        }
                    }
                }
                record.process?.destroy()
                userServices.remove(token)
            }
            return 0
        }

        override fun attachUserService(binder: IBinder?, extras: Bundle?) {
            val token = extras?.getString(ShizukuApiConstants.USER_SERVICE_ARG_TOKEN) ?: return
            if (binder == null) return
            val record = userServices[token] ?: return
            record.binder = binder
            binder.linkToDeath({
                record.connections.forEach { c -> runCatching { c.died() } }
                userServices.remove(token)
            }, 0)
            record.connections.forEach { c -> runCatching { c.connected(binder) } }
        }

        override fun requestPermission(requestCode: Int) {
            val callingUid = Binder.getCallingUid()
            val callingPid = Binder.getCallingPid()
            val pkg = serviceClients[callingUid]?.packageName ?: packageForUid(callingUid)

            if (isUidAuthorized(callingUid)) {
                val reply = Bundle().apply {
                    putBoolean(ShizukuApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED, true)
                    putBoolean(ShizukuApiConstants.REQUEST_PERMISSION_REPLY_IS_ONETIME, false)
                }
                serviceClients[callingUid]?.application?.let { app ->
                    runCatching { app.dispatchRequestPermissionResult(requestCode, reply) }
                }
                return
            }

            // Launch Mozuku's interactive permission confirmation activity
            val am = FrameworkCompat.getActivityManager() ?: return
            val intent = Intent().apply {
                setClassName(mozukuPackageName, ShizukuPermissionActivity::class.java.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                putExtra("uid", callingUid)
                putExtra("pid", callingPid)
                putExtra("requestCode", requestCode)
                putExtra("packageName", pkg)
            }
            FrameworkCompat.startActivityAsShell(am, intent)
        }

        override fun checkSelfPermission(): Boolean = isUidAuthorized(Binder.getCallingUid())

        override fun shouldShowRequestPermissionRationale(): Boolean = false

        override fun attachApplication(application: IShizukuApplication?, args: Bundle?) {
            if (application == null) return
            val callingUid = Binder.getCallingUid()
            val callingPid = Binder.getCallingPid()
            val pkg = args?.getString(ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME)
                ?: packageForUid(callingUid)
            val apiVersion = args?.getInt(ShizukuApiConstants.ATTACH_APPLICATION_API_VERSION, 13) ?: 13

            val record = ClientRecord(callingUid, callingPid, pkg, apiVersion, application)
            serviceClients[callingUid] = record
            application.asBinder().linkToDeath({ serviceClients.remove(callingUid) }, 0)

            val granted = isUidAuthorized(callingUid)
            val reply = Bundle().apply {
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_UID, Process.myUid())
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_VERSION, ShizukuApiConstants.SERVER_VERSION)
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_PATCH_VERSION, ShizukuApiConstants.SERVER_PATCH_VERSION)
                putString(ShizukuApiConstants.BIND_APPLICATION_SERVER_SECONTEXT, getSELinuxContext())
                putBoolean(ShizukuApiConstants.BIND_APPLICATION_PERMISSION_GRANTED, granted)
                putBoolean(ShizukuApiConstants.BIND_APPLICATION_SHOULD_SHOW_REQUEST_PERMISSION_RATIONALE, false)
            }
            runCatching { application.bindApplication(reply) }
            println("[MOZUKU_SERVER] attachApplication pkg=$pkg uid=$callingUid api=$apiVersion granted=$granted")
            System.out.flush()
        }

        override fun exit() {
            val callingUid = Binder.getCallingUid()
            if (callingUid != 0 && callingUid != 2000 && callingUid != Process.myUid()) {
                val pkg = packageForUid(callingUid)
                if (pkg != mozukuPackageName) {
                    throw SecurityException("Only Mozuku or shell may stop server")
                }
            }
            keepRunning = false
            exitProcess(0)
        }

        override fun dispatchPackageChanged(intent: Intent?) = Unit

        override fun isHidden(uid: Int): Boolean = false

        override fun dispatchPermissionConfirmationResult(
            requestUid: Int,
            requestPid: Int,
            requestCode: Int,
            data: Bundle?,
        ) {
            val callingUid = Binder.getCallingUid()
            val pm = FrameworkCompat.getPackageManager()
            val callerPkgs = if (pm != null) FrameworkCompat.getPackagesForUid(pm, callingUid) else emptyList()
            if (callingUid != 0 && callingUid != 2000 && !callerPkgs.contains(mozukuPackageName)) {
                throw SecurityException("Forbidden")
            }
            val bundle = data ?: Bundle()
            serviceClients[requestUid]?.application?.let { app ->
                runCatching { app.dispatchRequestPermissionResult(requestCode, bundle) }
            }
        }

        override fun getFlagsForUid(uid: Int, mask: Int): Int {
            return if (isUidAuthorized(uid)) 2 else 0 // ShizukuManagerConstants FLAG_ALLOWED = 1<<1
        }

        override fun updateFlagsForUid(uid: Int, mask: Int, value: Int) = Unit
    }

    private class MozukuRemoteProcessStub(
        private val process: java.lang.Process,
    ) : IRemoteProcess.Stub() {
        private val pfdOut: ParcelFileDescriptor by lazy { pipeToStream(process.outputStream) }
        private val pfdIn: ParcelFileDescriptor by lazy { pipeFromStream(process.inputStream) }
        private val pfdErr: ParcelFileDescriptor by lazy { pipeFromStream(process.errorStream) }

        override fun getOutputStream(): ParcelFileDescriptor = pfdOut
        override fun getInputStream(): ParcelFileDescriptor = pfdIn
        override fun getErrorStream(): ParcelFileDescriptor = pfdErr

        override fun waitFor(): Int = process.waitFor()

        override fun exitValue(): Int = process.exitValue()

        override fun destroy() {
            process.destroy()
        }

        override fun alive(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.isAlive
        } else {
            runCatching {
                process.exitValue()
                false
            }.getOrDefault(true)
        }

        override fun waitForTimeout(timeout: Long, unitName: String?): Boolean {
            val unit = runCatching {
                if (unitName != null) TimeUnit.valueOf(unitName) else TimeUnit.MILLISECONDS
            }.getOrDefault(TimeUnit.MILLISECONDS)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                process.waitFor(timeout, unit)
            } else {
                process.waitFor() == 0
            }
        }

        private fun pipeFromStream(src: InputStream): ParcelFileDescriptor {
            val pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]
            executor.execute {
                runCatching {
                    ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                        src.copyTo(out)
                        out.flush()
                    }
                }
            }
            return readEnd
        }

        private fun pipeToStream(dst: OutputStream): ParcelFileDescriptor {
            val pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]
            executor.execute {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(readEnd).use { input ->
                        input.copyTo(dst)
                        dst.flush()
                    }
                }
            }
            return writeEnd
        }
    }
}

/**
 * Helper entrypoint launched in a child UID-2000 process when a client app requests Shizuku.bindUserService().
 */
object MozukuUserServiceRunner {
    @SuppressLint("PrivateApi", "UnsafeDynamicallyLoadedCode", "RestrictedApi")
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size < 4) return
        val token = args[0]
        val clientPkg = args[1]
        val className = args[2]
        val mozukuPkg = args[3]

        if (Looper.getMainLooper() == null) {
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
        }

        runCatching {
            val activityThreadCls = Class.forName("android.app.ActivityThread")
            val systemMain = activityThreadCls.getMethod("systemMain").invoke(null)
            val sysCtx = activityThreadCls.getMethod("getSystemContext").invoke(systemMain) as Context
            val clientCtx = sysCtx.createPackageContext(
                clientPkg,
                Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY,
            )
            val cls = clientCtx.classLoader.loadClass(className)
            val ctorWithCtx = runCatching { cls.getConstructor(Context::class.java) }.getOrNull()
            val instance = if (ctorWithCtx != null) {
                ctorWithCtx.newInstance(clientCtx)
            } else {
                cls.getDeclaredConstructor().newInstance()
            }
            val userBinder = instance as IBinder

            val am = FrameworkCompat.getActivityManager() ?: error("No AM")
            // Pull Mozuku's running server binder is not needed if attached via provider; find active Mozuku binder
            val reply = FrameworkCompat.callExternalProvider(
                am = am,
                authority = "$mozukuPkg.shizuku",
                method = "getBinder",
                arg = null,
                extras = null,
            )
            reply?.classLoader = BinderContainer::class.java.classLoader
            val container = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                reply?.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER", BinderContainer::class.java)
            } else {
                @Suppress("DEPRECATION")
                reply?.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER")
            }
            val serverBinder = container?.binder ?: error("No live Shizuku server binder")
            val service = IShizukuService.Stub.asInterface(serverBinder)
            val extras = Bundle().apply { putString(ShizukuApiConstants.USER_SERVICE_ARG_TOKEN, token) }
            service.attachUserService(userBinder, extras)
        }.onFailure {
            println("[USER_SERVICE] Init failure: ${it.message}")
            it.printStackTrace()
        }

        Looper.loop()
    }
}

@SuppressLint("PrivateApi")
internal object FrameworkCompat {
    private val localToken = Binder()

    fun getActivityManager(): Any? = runCatching {
        val amClass = Class.forName("android.app.ActivityManager")
        amClass.getMethod("getService").invoke(null)
    }.getOrElse {
        runCatching {
            val sm = Class.forName("android.os.ServiceManager")
            val b = sm.getMethod("getService", String::class.java).invoke(null, "activity") as? IBinder
                ?: return@getOrElse null
            val stub = Class.forName("android.app.IActivityManager\$Stub")
            stub.getMethod("asInterface", IBinder::class.java).invoke(null, b)
        }.getOrNull()
    }

    fun getPackageManager(): Any? = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val b = sm.getMethod("getService", String::class.java).invoke(null, "package") as? IBinder
            ?: return@runCatching null
        val stub = Class.forName("android.content.pm.IPackageManager\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, b)
    }.getOrNull()

    fun getRunningAppProcesses(am: Any): List<android.app.ActivityManager.RunningAppProcessInfo> {
        return runCatching {
            @Suppress("UNCHECKED_CAST")
            am.javaClass.getMethod("getRunningAppProcesses").invoke(am)
                as? List<android.app.ActivityManager.RunningAppProcessInfo>
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun getPackagesForUid(pm: Any, uid: Int): List<String> {
        return runCatching {
            val arr = pm.javaClass.getMethod("getPackagesForUid", Int::class.javaPrimitiveType)
                .invoke(pm, uid) as? Array<*>
            arr?.filterIsInstance<String>() ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun getApkPath(pm: Any, packageName: String): String? {
        return runCatching {
            val methods3 = pm.javaClass.methods.filter {
                it.name == "getApplicationInfo" && it.parameterTypes.size == 3
            }
            for (method in methods3) {
                val arg1: Any = if (method.parameterTypes[1] == Long::class.javaPrimitiveType) 0L else 0
                val info = runCatching {
                    method.invoke(pm, packageName, arg1, 0) as? android.content.pm.ApplicationInfo
                }.getOrNull()
                if (info?.sourceDir != null) return@runCatching info.sourceDir
            }
            // Android 17 (API 37+) adds deviceId: Int at index 3
            val methods4 = pm.javaClass.methods.filter {
                it.name == "getApplicationInfo" && it.parameterTypes.size == 4
            }
            for (method in methods4) {
                val arg1: Any = if (method.parameterTypes[1] == Long::class.javaPrimitiveType) 0L else 0
                val info = runCatching {
                    method.invoke(pm, packageName, arg1, 0, 0) as? android.content.pm.ApplicationInfo
                }.getOrNull()
                if (info?.sourceDir != null) return@runCatching info.sourceDir
            }
            null
        }.getOrNull()
    }

    fun checkShellPermission(pm: Any, permission: String): Int {
        // 1. Try IPackageManager.checkPermission(String, String, int userId)
        val pmResult = runCatching {
            pm.javaClass.getMethod(
                "checkPermission",
                String::class.java,
                String::class.java,
                Int::class.javaPrimitiveType,
            ).invoke(pm, permission, "com.android.shell", 0) as? Int
        }.getOrNull()
        if (pmResult != null) return pmResult

        // 2. Try Android 17 4-arg checkPermission(String, String, int deviceId, int userId)
        val pmResult4 = runCatching {
            pm.javaClass.getMethod(
                "checkPermission",
                String::class.java,
                String::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            ).invoke(pm, permission, "com.android.shell", 0, 0) as? Int
        }.getOrNull()
        if (pmResult4 != null) return pmResult4

        // 3. Android 14–17 IPermissionManager ("permissionmgr") fallback
        return runCatching {
            val sm = Class.forName("android.os.ServiceManager")
            val binder = sm.getMethod("getService", String::class.java).invoke(null, "permissionmgr") as? IBinder
                ?: return@runCatching PackageManager.PERMISSION_DENIED
            val stub = Class.forName("android.permission.IPermissionManager\$Stub")
            val permMgr = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                ?: return@runCatching PackageManager.PERMISSION_DENIED
            val check4 = permMgr.javaClass.methods.firstOrNull {
                it.name == "checkPermission" && it.parameterTypes.size == 4
            }
            if (check4 != null) {
                (check4.invoke(permMgr, permission, "com.android.shell", "default:0", 0) as? Int)
                    ?: PackageManager.PERMISSION_DENIED
            } else {
                val check3 = permMgr.javaClass.methods.firstOrNull {
                    it.name == "checkPermission" && it.parameterTypes.size == 3
                }
                (check3?.invoke(permMgr, permission, "com.android.shell", 0) as? Int)
                    ?: PackageManager.PERMISSION_DENIED
            }
        }.getOrDefault(PackageManager.PERMISSION_DENIED)
    }

    private fun extractCompatList(container: Any?): List<*> {
        if (container == null) return emptyList<Any>()
        if (container is List<*>) return container
        // Android 12–17 ParceledListSlice & PackageInfoList multi-strategy extraction
        runCatching {
            val list = container.javaClass.getMethod("getList").invoke(container) as? List<*>
            if (list != null) return list
        }
        for (fieldName in listOf("mList", "list", "mItems", "items")) {
            runCatching {
                val f = container.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }
                val list = f.get(container) as? List<*>
                if (list != null) return list
            }
        }
        return emptyList<Any>()
    }

    fun getUserIds(): List<Int> {
        return runCatching {
            val sm = Class.forName("android.os.ServiceManager")
            val binder = sm.getMethod("getService", String::class.java).invoke(null, "user") as? IBinder
                ?: return@runCatching listOf(0)
            val stub = Class.forName("android.os.IUserManager\$Stub")
            val um = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                ?: return@runCatching listOf(0)
            val method = um.javaClass.methods.firstOrNull {
                it.name == "getUsers" && (it.parameterTypes.size == 1 || it.parameterTypes.size == 3)
            } ?: return@runCatching listOf(0)
            val rawUsers = if (method.parameterTypes.size == 3) {
                method.invoke(um, true, true, true)
            } else {
                method.invoke(um, true)
            }
            val list = extractCompatList(rawUsers)
            val ids = list.mapNotNull { u ->
                runCatching { u?.javaClass?.getField("id")?.getInt(u) }.getOrNull()
            }
            if (ids.isEmpty()) listOf(0) else ids
        }.getOrDefault(listOf(0))
    }

    fun queryShizukuProviders(pm: Any): List<ProviderInfo> {
        val discovered = LinkedHashMap<String, ProviderInfo>()
        fun collectProvider(info: ProviderInfo) {
            val auth = info.authority ?: ""
            val v3Meta = info.metaData?.getBoolean("moe.shizuku.client.V3_SUPPORT", false) == true
            if (auth.endsWith(".shizuku") || info.name == "rikka.shizuku.ShizukuProvider" || v3Meta) {
                val key = "${info.packageName}:$auth"
                discovered.putIfAbsent(key, info)
            }
        }

        // Strategy 1: IPackageManager.queryContentProviders across candidate signatures & users
        runCatching {
            val candidates = pm.javaClass.methods.filter {
                it.name == "queryContentProviders" && it.parameterTypes.size in 3..5
            }
            val userIds = getUserIds()
            for (uid in userIds) {
                for (method in candidates) {
                    val params = method.parameterTypes
                    val args = arrayOfNulls<Any?>(params.size)
                    for (i in params.indices) {
                        args[i] = when {
                            params[i] == String::class.java -> null
                            params[i] == Int::class.javaPrimitiveType ->
                                if (i == params.lastIndex || i == 2) uid else 0
                            params[i] == Long::class.javaPrimitiveType -> PackageManager.GET_META_DATA.toLong()
                            else -> null
                        }
                    }
                    val slice = runCatching { method.invoke(pm, *args) }.getOrNull() ?: continue
                    val list = extractCompatList(slice).filterIsInstance<ProviderInfo>()
                    list.forEach(::collectProvider)
                }
            }
        }

        // Strategy 2: Fallback via getInstalledPackages(GET_PROVIDERS | GET_META_DATA) for Android 17 / OEM throttling
        if (discovered.isEmpty()) {
            runCatching {
                val flags = (PackageManager.GET_PROVIDERS or PackageManager.GET_META_DATA).toLong()
                val methods = pm.javaClass.methods.filter {
                    it.name == "getInstalledPackages" && it.parameterTypes.size in 2..3
                }
                for (method in methods) {
                    val params = method.parameterTypes
                    val args = arrayOfNulls<Any?>(params.size)
                    for (i in params.indices) {
                        args[i] = when {
                            params[i] == Long::class.javaPrimitiveType -> flags
                            params[i] == Int::class.javaPrimitiveType -> if (i == 0) flags.toInt() else 0
                            else -> 0
                        }
                    }
                    val slice = runCatching { method.invoke(pm, *args) }.getOrNull() ?: continue
                    val pkgInfos = extractCompatList(slice).filterIsInstance<android.content.pm.PackageInfo>()
                    for (pkgInfo in pkgInfos) {
                        pkgInfo.providers?.forEach(::collectProvider)
                    }
                    if (discovered.isNotEmpty()) break
                }
            }
        }

        return discovered.values.toList()
    }

    fun startActivityAsShell(am: Any, intent: Intent) {
        runCatching {
            val method = am.javaClass.methods.firstOrNull { it.name == "startActivityAsUser" }
                ?: am.javaClass.methods.firstOrNull { it.name == "startActivity" }
                ?: return@runCatching
            val params = method.parameterTypes
            val args = arrayOfNulls<Any?>(params.size)
            for (i in params.indices) {
                args[i] = when (params[i]) {
                    String::class.java -> if (i <= 2) "com.android.shell" else null
                    Intent::class.java -> intent
                    Int::class.javaPrimitiveType -> 0
                    else -> null
                }
            }
            method.invoke(am, *args)
        }
    }

    fun callExternalProvider(
        am: Any,
        authority: String,
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        var acquiredHolder: Any? = null
        return try {
            val getMethod = am.javaClass.methods.firstOrNull {
                it.name == "getContentProviderExternal" && (it.parameterTypes.size == 4 || it.parameterTypes.size == 3)
            } ?: return null

            acquiredHolder = if (getMethod.parameterTypes.size == 4) {
                getMethod.invoke(am, authority, 0, localToken, "*mozuku*")
            } else {
                getMethod.invoke(am, authority, 0, localToken)
            } ?: return null

            val providerField = runCatching { acquiredHolder.javaClass.getField("provider") }.getOrNull()
                ?: runCatching { acquiredHolder.javaClass.getDeclaredField("provider").apply { isAccessible = true } }.getOrNull()
            val provider = providerField?.get(acquiredHolder) ?: return null

            invokeProviderCall(provider, authority, method, arg, extras)
        } catch (_: Throwable) {
            null
        } finally {
            if (acquiredHolder != null) {
                runCatching {
                    val rm = am.javaClass.methods.firstOrNull {
                        it.name == "removeContentProviderExternalAsUser" && it.parameterTypes.size == 3
                    }
                    if (rm != null) {
                        rm.invoke(am, authority, localToken, 0)
                    } else {
                        am.javaClass.getMethod(
                            "removeContentProviderExternal",
                            String::class.java,
                            IBinder::class.java,
                        ).invoke(am, authority, localToken)
                    }
                }
            }
        }
    }

    private fun invokeProviderCall(
        provider: Any,
        authority: String,
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        // Android 12–17 (API 31+): call(AttributionSource, String authority, String method, String arg, Bundle extras)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val attrMethod = provider.javaClass.methods.firstOrNull {
                it.name == "call" && it.parameterTypes.size == 5 &&
                    it.parameterTypes[0].name == "android.content.AttributionSource"
            }
            if (attrMethod != null) {
                val attrSource = AttributionSource.Builder(Process.myUid())
                    .setPackageName("com.android.shell")
                    .build()
                return attrMethod.invoke(provider, attrSource, authority, method, arg, extras) as? Bundle
            }
        }

        // Android 11 (API 30): call(String callingPkg, String featureId, String authority, String method, String arg, Bundle extras)
        val api30Method = provider.javaClass.methods.firstOrNull {
            it.name == "call" && it.parameterTypes.size == 6
        }
        if (api30Method != null) {
            return api30Method.invoke(provider, "com.android.shell", null, authority, method, arg, extras) as? Bundle
        }

        // Android 10 (API 29): call(String callingPkg, String authority, String method, String arg, Bundle extras)
        val api29Method = provider.javaClass.methods.firstOrNull {
            it.name == "call" && it.parameterTypes.size == 5 && it.parameterTypes[0] == String::class.java
        }
        if (api29Method != null) {
            return api29Method.invoke(provider, "com.android.shell", authority, method, arg, extras) as? Bundle
        }

        // Fallback API <= 28
        val legacyMethod = provider.javaClass.methods.firstOrNull {
            it.name == "call" && it.parameterTypes.size == 4
        }
        return legacyMethod?.invoke(provider, "com.android.shell", method, arg, extras) as? Bundle
    }
}
