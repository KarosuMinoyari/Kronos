/*
 * Xiaomi/HyperOS: Erlaubnis „Pop-up-Fenster im Hintergrund öffnen“ lesen und die passende Einstellungsseite öffnen.
 */
package de.oscar.tagesplan.nachtmodus.ui

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import de.oscar.tagesplan.nachtmodus.logik.NightPermissions

/** Zugriff auf die Xiaomi-eigene Erlaubnis „Pop-up-Fenster im Hintergrund öffnen“. */
internal object XiaomiPermissions {
    /** Nummer der Xiaomi-Operation „Hintergrund-Aktivität starten“ (OP_BACKGROUND_START_ACTIVITY) */
    private const val OP_BACKGROUND_START_ACTIVITY = 10021

    /**
     * Ob dieses Handy von Xiaomi ist.
     *
     * @return true bei Xiaomi, Redmi oder Poco
     */
    fun isXiaomi(): Boolean = NightPermissions.isXiaomi(Build.MANUFACTURER)

    /**
     * Liest, ob „Pop-up-Fenster im Hintergrund öffnen“ erlaubt ist. Die Nummer ist nicht öffentlich dokumentiert;
     * scheitert die Abfrage, ist das Ergebnis null und es wird nichts behauptet.
     *
     * @param context Android-Context
     * @return true erlaubt, false nicht erlaubt, null nicht feststellbar (kein Xiaomi oder Abfrage nicht möglich)
     */
    fun backgroundPopupAllowed(context: Context): Boolean? {
        if (!isXiaomi()) return null
        return runCatching {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val method = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            val mode = method.invoke(ops, OP_BACKGROUND_START_ACTIVITY, Process.myUid(), context.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    /**
     * Öffnet die Xiaomi-Seite mit den Erlaubnissen von Kronos; gibt es sie nicht, die App-Info von Android.
     *
     * @param context Android-Context
     */
    fun openPermissionPage(context: Context) {
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"))
            .putExtra("extra_pkgname", context.packageName)
        val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        runCatching { context.startActivity(miui) }.onFailure { context.startActivity(appInfo) }
    }
}
