package com.example.security

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.util.Base64
import com.example.crypto.SecureMemory
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class NfcTokenReadResult(
    val tokenFingerprint: String,
    val protocolLabel: String,
    val wrappedSecretToken: String
)

/**
 * Hardware FIDO2 / NFC Security Key manager.
 * Uses Android NfcAdapter ReaderMode to communicate over IsoDep (probing FIDO2/CTAP2 AID
 * A0000006472F0001) or hardware tag UID challenge-response to bind/verify Vault unlock tokens.
 */
object NfcHardwareKeyManager {

    // Standard FIDO2 / U2F AID: A0 00 00 06 47 2F 00 01
    private val FIDO2_SELECT_APDU = byteArrayOf(
        0x00, 0xA4.toByte(), 0x04, 0x00,
        0x08,
        0xA0.toByte(), 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01,
        0x00
    )

    fun isNfcSupported(context: Context): Boolean =
        NfcAdapter.getDefaultAdapter(context) != null

    fun isNfcEnabled(context: Context): Boolean =
        NfcAdapter.getDefaultAdapter(context)?.isEnabled == true

    fun startReaderSession(
        activity: Activity,
        pairingSaltB64: String,
        onTokenDetected: (NfcTokenReadResult) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val adapter = NfcAdapter.getDefaultAdapter(activity)
        if (adapter == null) {
            onError("This device does not have NFC hardware.")
            return false
        }
        if (!adapter.isEnabled) {
            onError("NFC is disabled. Enable NFC in Android System Settings and tap your security key.")
            return false
        }

        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

        adapter.enableReaderMode(
            activity,
            { tag ->
                val result = processTag(tag, pairingSaltB64)
                activity.runOnUiThread {
                    result.onSuccess(onTokenDetected).onFailure {
                        onError(it.message ?: "Failed to read NFC security key.")
                    }
                }
            },
            flags,
            null
        )
        return true
    }

    fun stopReaderSession(activity: Activity) {
        runCatching { NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity) }
    }

    internal fun processTag(tag: Tag, pairingSaltB64: String): Result<NfcTokenReadResult> = runCatching {
        val uid = tag.id ?: error("NFC token has no readable hardware UID.")
        require(uid.isNotEmpty()) { "Empty NFC tag UID." }

        var protocolLabel = "NFC Hardware Token (UID)"
        var atrOrResponse = ByteArray(0)

        val isoDep = IsoDep.get(tag)
        if (isoDep != null) {
            runCatching {
                isoDep.connect()
                isoDep.timeout = 2500
                val resp = isoDep.transceive(FIDO2_SELECT_APDU)
                if (resp.size >= 2) {
                    val sw1 = resp[resp.size - 2].toInt() and 0xFF
                    val sw2 = resp[resp.size - 1].toInt() and 0xFF
                    if (sw1 == 0x90 && sw2 == 0x00) {
                        protocolLabel = "FIDO2 / CTAP2 Hardware Key"
                    } else {
                        protocolLabel = "ISO-DEP Smart Card Key"
                    }
                    atrOrResponse = resp
                }
            }.also {
                runCatching { isoDep.close() }
            }
        }

        val saltBytes = runCatching { Base64.decode(pairingSaltB64, Base64.NO_WRAP) }
            .getOrElse { ByteArray(16) }

        val wrappedToken = deriveTokenSecret(uid, atrOrResponse, saltBytes)
        val fpDigest = MessageDigest.getInstance("SHA-256").digest(uid + atrOrResponse)
        val fp = (0 until 6).joinToString(":") { String.format("%02X", fpDigest[it].toInt() and 0xFF) }

        NfcTokenReadResult(
            tokenFingerprint = fp,
            protocolLabel = protocolLabel,
            wrappedSecretToken = wrappedToken
        )
    }

    internal fun deriveTokenSecret(
        uid: ByteArray,
        apduResp: ByteArray,
        salt: ByteArray
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        val keyMaterial = ByteArray(uid.size + apduResp.size).apply {
            System.arraycopy(uid, 0, this, 0, uid.size)
            System.arraycopy(apduResp, 0, this, uid.size, apduResp.size)
        }
        return try {
            mac.init(SecretKeySpec(keyMaterial, "HmacSHA256"))
            mac.update("CIPHERVAULT-NFC-KEY-V1".toByteArray(Charsets.UTF_8))
            mac.update(salt)
            val digest = mac.doFinal()
            Base64.encodeToString(digest, Base64.NO_WRAP)
        } finally {
            SecureMemory.zeroize(keyMaterial)
        }
    }
}
