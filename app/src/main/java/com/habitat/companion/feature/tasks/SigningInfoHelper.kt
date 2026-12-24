package com.habitat.companion.feature.tasks

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Runtime APK signing SHA-1 fingerprint helper so the Google Tasks OAuth Setup card
 * prints the EXACT SHA-1 of the installed APK with zero keystore guesswork.
 */
object SigningInfoHelper {

    fun formatSha1ColonHex(sha1Bytes: ByteArray): String =
        sha1Bytes.joinToString(":") { b -> "%02X".format(b.toInt() and 0xFF) }

    fun computeSha1FromCertificateBytes(certBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        return formatSha1ColonHex(digest)
    }

    @Suppress("DEPRECATION")
    fun getInstalledSigningSha1(context: Context): String? = try {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = pkgInfo.signingInfo
            val sig = if (signingInfo != null && signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo?.signingCertificateHistory?.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }
        certBytes?.let(::computeSha1FromCertificateBytes)
    } catch (_: Throwable) {
        null
    }
}
