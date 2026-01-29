package com.example.sms_autofill

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException


class AppSignatureHelper(private val context: Context) {

    companion object {
        private const val TAG = "AppSignatureHelper"
        private const val HASH_TYPE = "SHA-256"
        private const val NUM_HASHED_BYTES = 9
        private const val NUM_BASE64_CHAR = 11
    }


    fun getAppSignatures(): List<String> {
        val appSignatures = mutableListOf<String>()

        try {
            val packageName = context.packageName

            val packageManager = context.packageManager
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNATURES
                )
            }

            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }

            signatures?.forEach { signature ->
                val hash = hash(packageName, signature.toCharsString())
                hash?.let { appSignatures.add(it) }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error getting app signatures", e)
        }

        return appSignatures
    }


    private fun hash(packageName: String, signature: String): String? {
        val appInfo = "$packageName $signature"

        try {
            val messageDigest = MessageDigest.getInstance(HASH_TYPE)
            messageDigest.update(appInfo.toByteArray(StandardCharsets.UTF_8))

            var hashSignature = messageDigest.digest()

            hashSignature = hashSignature.copyOfRange(0, NUM_HASHED_BYTES)

            var base64Hash = Base64.encodeToString(
                hashSignature,
                Base64.NO_PADDING or Base64.NO_WRAP
            )

            base64Hash = base64Hash.substring(0, NUM_BASE64_CHAR)

            Log.d(TAG, "App Hash: $base64Hash")
            return base64Hash

        } catch (e: NoSuchAlgorithmException) {
            Log.e(TAG, "Hash algorithm not found", e)
        }

        return null
    }


    fun getSmsMessageTemplate(otp: String): String {
        val hash = getAppSignatures().firstOrNull() ?: "HASH_NOT_FOUND"
        return "<#> Your OTP is: $otp $hash"
    }
}