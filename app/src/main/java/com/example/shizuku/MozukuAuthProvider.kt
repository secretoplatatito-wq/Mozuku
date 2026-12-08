package com.example.shizuku

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import com.example.data.MozukuPreferencesRepository
import com.example.debug.MozukuLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

object MozukuAuthBridge {
    const val AUTH_FILE_PATH = "/data/local/tmp/mozuku_auth.txt"
    const val SCOPES_FILE_PATH = "/data/local/tmp/mozuku_scopes.txt"
    const val SERVER_LOG_PATH = "/data/local/tmp/mozuku_server.log"

    const val METHOD_GET_AUTHORIZED_PACKAGES = "getAuthorizedPackages"
    const val METHOD_SET_PACKAGE_AUTHORIZED = "setPackageAuthorized"
    const val METHOD_GET_PACKAGE_SCOPES = "getPackageScopes"
    const val EXTRA_PACKAGES = "mozuku:authorized_packages"
    const val EXTRA_SCOPES = "mozuku:package_scopes"
    const val EXTRA_PACKAGE_NAME = "mozuku:package_name"
    const val EXTRA_ALLOWED = "mozuku:allowed"

    fun authority(context: Context): String = "${context.packageName}.shizuku_auth"
}

/**
 * Restricted ContentProvider allowing Mozuku's UID-2000 shell daemon
 * (MozukuPrivilegedServer) to read and update per-app authorization decisions
 * persisted in DataStore. Strict UID check enforces zero third-party access.
 */
class MozukuAuthProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val callerUid = Binder.getCallingUid()
        if (callerUid != Process.myUid() && callerUid != 2000 && callerUid != 0) {
            MozukuLog.w("MozukuAuthProvider", "Blocked unauthorized caller uid=$callerUid")
            throw SecurityException("Access restricted to Mozuku and shell UID")
        }
        val ctx = context?.applicationContext ?: return null
        val repo = MozukuPreferencesRepository(ctx)

        return when (method) {
            MozukuAuthBridge.METHOD_GET_AUTHORIZED_PACKAGES -> {
                val pkgs = runBlocking {
                    runCatching { repo.preferencesFlow.first().authorizedPackages }.getOrDefault(emptySet())
                }
                Bundle().apply {
                    putStringArrayList(
                        MozukuAuthBridge.EXTRA_PACKAGES,
                        ArrayList((pkgs + ctx.packageName).sorted()),
                    )
                }
            }
            MozukuAuthBridge.METHOD_GET_PACKAGE_SCOPES -> {
                val scopes = runBlocking {
                    runCatching { repo.preferencesFlow.first().packageScopes }.getOrDefault(emptyMap())
                }
                val serialized = scopes.entries.map { "${it.key}=${it.value.sorted().joinToString(",")}" }
                Bundle().apply {
                    putStringArrayList(MozukuAuthBridge.EXTRA_SCOPES, ArrayList(serialized))
                }
            }
            MozukuAuthBridge.METHOD_SET_PACKAGE_AUTHORIZED -> {
                val pkg = extras?.getString(MozukuAuthBridge.EXTRA_PACKAGE_NAME).orEmpty()
                val allowed = extras?.getBoolean(MozukuAuthBridge.EXTRA_ALLOWED, false) ?: false
                if (pkg.isNotBlank()) {
                    runBlocking { repo.setPackageAuthorized(pkg, allowed) }
                    MozukuLog.i("MozukuAuthProvider", "Synced package auth $pkg -> $allowed (callerUid=$callerUid)")
                }
                Bundle().apply { putBoolean("ok", true) }
            }
            else -> null
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
