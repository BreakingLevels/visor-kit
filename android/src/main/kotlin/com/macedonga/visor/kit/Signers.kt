package com.macedonga.visor.kit

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.macedonga.visor.kit.protocol.KitProtocol
import java.security.MessageDigest

/**
 * The SHA-256 digests of the signing certificates an app trusts Visor to be signed with. Android lets only one app
 * hold Visor's package name, but not which one: without this, an app that took the name where Visor is not installed
 * would get every call, and the app's data with them.
 */
internal class Signers(digests: Collection<String>) {
    private val pins: List<ByteArray> = digests.map(::parse)

    init {
        require(pins.isNotEmpty()) { "Give at least one certificate digest." }
    }

    /** True when the Visor installed now is signed with one of these certificates. */
    fun trust(context: Context): Boolean {
        val packages = context.packageManager
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                pins.any { packages.hasSigningCertificate(KitProtocol.VISOR_PACKAGE, it, PackageManager.CERT_INPUT_SHA256) }
            } else {
                // Before Android 9 an app may have several signers, and each must be one trusted.
                @Suppress("DEPRECATION")
                val signatures = packages.getPackageInfo(KitProtocol.VISOR_PACKAGE, PackageManager.GET_SIGNATURES).signatures
                !signatures.isNullOrEmpty() && signatures.all { signature ->
                    val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    pins.any { MessageDigest.isEqual(it, digest) }
                }
            }
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private companion object {
        /** `AB:CD:...`, as apksigner and keytool print it, or the same without colons. */
        fun parse(digest: String): ByteArray {
            val hex = digest.replace(":", "").replace(" ", "")
            require(hex.length == 64 && hex.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) {
                "Not a SHA-256 certificate digest: $digest"
            }
            return ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        }
    }
}
