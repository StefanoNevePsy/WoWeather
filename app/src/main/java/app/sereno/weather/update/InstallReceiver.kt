package app.sereno.weather.update

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.sereno.weather.SerenoApplication

/** Hears from Android how an installation went, or that it wants the user's consent. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updater = (context.applicationContext as? SerenoApplication)?.container?.updater ?: return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                // Only over our own screen: a system dialog appearing out of
                // nowhere looks like malware, and Android would block it anyway.
                if (confirm != null && inForeground()) {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { updater.installFinished(success = false, abortedByUser = false) }
                } else updater.installFinished(success = false, abortedByUser = true)
            }
            PackageInstaller.STATUS_SUCCESS -> updater.installFinished(success = true, abortedByUser = false)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.installFinished(success = false, abortedByUser = true)
            else -> updater.installFinished(success = false, abortedByUser = false)
        }
    }

    companion object {
        fun inForeground(): Boolean {
            val info = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(info)
            return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        }
    }
}
