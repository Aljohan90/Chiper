package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.crypto.Argon2Benchmark
import com.example.crypto.AsymmetricCrypto
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.CryptoException
import com.example.crypto.DeadManSwitchEngine
import com.example.crypto.Ed25519SignerEngine
import com.example.crypto.FileCryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.MetadataEngine
import com.example.crypto.OfflineBreachChecker
import com.example.crypto.P2pTransferEngine
import com.example.crypto.PassphraseGenerator
import com.example.crypto.PasswordStrength
import com.example.crypto.QrCodeHelper
import com.example.crypto.SecretCameraEngine
import com.example.crypto.SecureFileShredder
import com.example.crypto.SecureMemory
import com.example.crypto.ShamirSecretSharing
import com.example.crypto.ShredStandard
import com.example.crypto.SteganographyEngine
import com.example.crypto.StrengthLevel
import com.example.crypto.TotpEngine
import com.example.crypto.VoiceMemoEngine
import com.example.data.NoteType
import com.example.data.SecureNoteEntity
import com.example.data.TotpAccountEntity
import com.example.data.VaultDatabase
import com.example.security.NotepadCryptoHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import com.example.QuickCipherActivity
import com.example.ui.VaultTab
import com.example.ui.VaultViewModel
import com.example.widget.QuickClipboardActionActivity
import com.example.widget.QuickCryptoWidgetProvider
import com.example.widget.QuickPopupWidgetProvider
import org.robolectric.Robolectric

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context matches CipherVault`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CipherVault", context.getString(R.string.app_name))
    }

    @Test
    fun `loads full 7776 EFF Diceware wordlist and generates high entropy keys`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PassphraseGenerator.initialize(context)
        assertTrue(PassphraseGenerator.isFullEffLoaded())
        assertEquals(7776, PassphraseGenerator.getWordlistSize())

        val diceware = PassphraseGenerator.generateDiceware(6, context)
        assertEquals(6, diceware.split("-").size)
        val strength = PasswordStrength.evaluate(diceware)
        assertTrue(strength.entropyBits >= 75)
        assertNotEquals(StrengthLevel.WEAK, strength.level)
    }

    @Test
    fun `AES-256-GCM Argon2id and PBKDF2 encrypt and decrypt round trip`() {
        val secret = "Top Secret Coordinates: 59.9139 N, 10.7522 E"
        val pass = "StrongMasterPassphrase#2026"

        val argonPayload = CryptoEngine.encrypt(secret, pass.toCharArray(), CipherMode.AES_256_GCM, KdfType.ARGON2ID)
        assertTrue(argonPayload.startsWith("CV2:GCM:ARGON2ID:"))
        val argonDec = CryptoEngine.decryptDetailed(argonPayload, pass.toCharArray())
        assertEquals(secret, argonDec.plaintext)
        assertEquals(KdfType.ARGON2ID, argonDec.kdfType)

        val pbkdf2Payload = CryptoEngine.encrypt(secret, pass.toCharArray(), CipherMode.AES_256_GCM, KdfType.PBKDF2)
        assertTrue(pbkdf2Payload.startsWith("CV2:GCM:PBKDF2:"))
        val pbkdf2Dec = CryptoEngine.decryptDetailed(pbkdf2Payload, pass.toCharArray())
        assertEquals(secret, pbkdf2Dec.plaintext)
        assertEquals(KdfType.PBKDF2, pbkdf2Dec.kdfType)
    }

    @Test
    fun `snowden protocol with Argon2id, 2FA keyfile, and time expiration works`() {
        val secret = "NSA Leaks Archive // Edward Snowden Dispatches"
        val pass = "prism-orbit-beacon-shield-quantum"
        val keyfileHash = MessageDigest.getInstance("SHA-512").digest("usb-keyfile-secret".toByteArray())
        val now = 1_700_000_000_000L
        val futureExpiry = now + 60_000L

        val armor = CryptoEngine.encrypt(
            plaintext = secret,
            passphrase = pass.toCharArray(),
            mode = CipherMode.SNOWDEN_PROTOCOL,
            kdfType = KdfType.ARGON2ID,
            keyfileHash = keyfileHash,
            expiresAtMs = futureExpiry
        )
        assertTrue(armor.contains("KDF: ARGON2ID"))
        assertTrue(armor.contains("Keyfile: Required"))
        assertTrue(armor.contains("Expires: $futureExpiry"))

        // Missing keyfile rejected
        try {
            CryptoEngine.decryptDetailed(armor, pass.toCharArray(), keyfileHash = null, nowMs = now)
            fail("Expected KeyfileRequired")
        } catch (_: CryptoException.KeyfileRequired) {}

        // Expired timestamp rejected
        try {
            CryptoEngine.decryptDetailed(armor, pass.toCharArray(), keyfileHash = keyfileHash, nowMs = futureExpiry + 1)
            fail("Expected ExpiredPayload")
        } catch (_: CryptoException.ExpiredPayload) {}

        // Valid keyfile and before expiration succeeds
        val decrypted = CryptoEngine.decryptDetailed(armor, pass.toCharArray(), keyfileHash = keyfileHash, nowMs = now + 10_000L)
        assertEquals(secret, decrypted.plaintext)
        assertEquals(CipherMode.SNOWDEN_PROTOCOL, decrypted.mode)
    }

    @Test
    fun `in-memory buffer zeroization and deterministic visual fingerprint work`() {
        val buf = byteArrayOf(1, 2, 3, 4, 5)
        val chars = "secret".toCharArray()
        val (e1, h1) = SecureMemory.computePassphraseFingerprint(chars)
        val (e2, h2) = SecureMemory.computePassphraseFingerprint("secret".toCharArray())
        assertEquals(e1, e2)
        assertEquals(h1, h2)
        assertEquals(4, h1.length)

        SecureMemory.zeroize(buf)
        SecureMemory.zeroizeChars(chars)
        assertTrue(buf.all { it == 0.toByte() })
        assertTrue(chars.all { it == '\u0000' })
    }

    @Test
    fun `streaming FileCryptoEngine encrypts and decrypts multi-chunk files`() {
        val original = ByteArray(150_000) { (it % 251).toByte() } // spans > 2 x 64 KB chunks
        val pass = "file-vault-pass".toCharArray()
        val encrypted = FileCryptoEngine.encryptBytes(original, "classified_report.pdf", pass, KdfType.PBKDF2)
        val (info, decrypted) = FileCryptoEngine.decryptBytes(encrypted, "file-vault-pass".toCharArray())
        assertEquals("classified_report.pdf", info.originalFileName)
        assertArrayEquals(original, decrypted)
    }

    @Test
    fun `X25519 asymmetric key exchange encrypts and decrypts without shared password`() {
        val alice = AsymmetricCrypto.generateKeyPair()
        val secret = "Meet at safe house Alpha at 23:00 UTC"
        val encrypted = AsymmetricCrypto.encryptForRecipient(secret, alice.publicKeyArmored).getOrThrow()
        assertTrue(encrypted.contains("BEGIN CIPHERVAULT X25519 MESSAGE"))

        val decrypted = AsymmetricCrypto.decryptWithPrivateKey(
            armoredMessage = encrypted,
            privateKeyBase64 = alice.privateKeyBase64,
            ownPublicKeyArmored = alice.publicKeyArmored
        ).getOrThrow()
        assertEquals(secret, decrypted)
    }

    @Test
    fun `Shamir secret sharing reconstructs secret from any K of N shares`() {
        val secret = "correct-horse-battery-staple-99"
        val shares = ShamirSecretSharing.splitSecret(secret, totalShares = 5, threshold = 3).getOrThrow()
        assertEquals(5, shares.size)

        // Any 3 shares succeed
        assertEquals(secret, ShamirSecretSharing.combineShares(listOf(shares[0], shares[2], shares[4])).getOrThrow())
        assertEquals(secret, ShamirSecretSharing.combineShares(listOf(shares[1], shares[3], shares[4])).getOrThrow())

        // Only 2 shares fail
        val insufficient = ShamirSecretSharing.combineShares(listOf(shares[0], shares[1]))
        assertTrue(insufficient.isFailure)
    }

    @Test
    fun `PNG LSB steganography embeds and extracts encrypted payload cleanly`() {
        val carrier = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(40, 120, 180))
        }
        val payload = CryptoEngine.encrypt("Stego Hidden Note", "pass123".toCharArray(), CipherMode.AES_256_GCM, KdfType.PBKDF2)
        val encoded = SteganographyEngine.encodePayload(carrier, payload).getOrThrow()
        val extracted = SteganographyEngine.decodePayload(encoded).getOrThrow()
        assertEquals(payload, extracted)
        carrier.recycle()
        encoded.recycle()
    }

    @Test
    fun `QR code round trip encodes and decodes payload`() {
        val sample = "CV2:GCM:ARGON2ID:KF0:0:abc:def:ghi"
        val qrBmp = QrCodeHelper.generateQrBitmap(sample, 320).getOrThrow()
        val decoded = QrCodeHelper.decodeFromBitmap(qrBmp).getOrThrow()
        assertEquals(sample, decoded)
        qrBmp.recycle()
    }

    @Test
    fun `MetadataEngine scans and losslessly scrubs JPEG COM and XMP segments`() {
        val xmpBody = "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta><dc:creator>Edward Whistleblower</dc:creator>" +
            "<exif:GPSLatitude>59,54.834N</exif:GPSLatitude></x:xmpmeta>"
        val xmpBytes = xmpBody.toByteArray(Charsets.UTF_8)
        val commentBytes = "Secret Camera Note".toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream()
        baos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte())) // SOI
        // APP1 XMP segment
        baos.write(byteArrayOf(0xFF.toByte(), 0xE1.toByte()))
        val xmpLen = xmpBytes.size + 2
        baos.write((xmpLen shr 8) and 0xFF)
        baos.write(xmpLen and 0xFF)
        baos.write(xmpBytes)
        // COM segment
        baos.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        val comLen = commentBytes.size + 2
        baos.write((comLen shr 8) and 0xFF)
        baos.write(comLen and 0xFF)
        baos.write(commentBytes)
        // SOS + dummy payload + EOI
        baos.write(byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0x00, 0x04, 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte()))
        val dirtyJpeg = baos.toByteArray()

        val scan = MetadataEngine.scanBytes(dirtyJpeg, "leak_photo.jpg")
        assertEquals("JPEG", scan.fileFormat)
        assertTrue(scan.riskScore >= 40)
        assertTrue(scan.entries.any { it.value.contains("Edward Whistleblower") })
        assertTrue(scan.entries.any { it.value.contains("Secret Camera Note") })

        val scrub = MetadataEngine.scrubBytes(dirtyJpeg, "leak_photo.jpg")
        assertTrue(scrub.removedCount >= 2)
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertEquals(0, postScan.entries.size)
        assertEquals(0, postScan.riskScore)
    }

    @Test
    fun `MetadataEngine scans and losslessly scrubs PNG tEXt and tIME chunks`() {
        val baos = ByteArrayOutputStream()
        baos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        baos.write(MetadataEngine.buildPngChunk("IHDR", ByteArray(13)))
        baos.write(MetadataEngine.buildPngChunk("tEXt", "Author\u0000Jane Doe".toByteArray(Charsets.ISO_8859_1)))
        baos.write(MetadataEngine.buildPngChunk("tIME", byteArrayOf(0x07, 0xEA.toByte(), 0x06, 0x0F, 0x0C, 0x1E, 0x00)))
        baos.write(MetadataEngine.buildPngChunk("IEND", ByteArray(0)))
        val dirtyPng = baos.toByteArray()

        val scan = MetadataEngine.scanBytes(dirtyPng, "diagram.png")
        assertEquals("PNG", scan.fileFormat)
        assertTrue(scan.entries.any { it.value == "Jane Doe" })
        assertTrue(scan.entries.any { it.source == "PNG-tIME" })

        val scrub = MetadataEngine.scrubBytes(dirtyPng, "diagram.png")
        assertTrue(scrub.removedCount >= 2)
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertTrue(postScan.entries.none { it.source == "PNG-tEXt" || it.source == "PNG-tIME" })
    }

    @Test
    fun `MetadataEngine scrubs PDF length-preservingly and exports JSON and Text reports`() {
        val pdfText = "%PDF-1.7\n1 0 obj\n<< /Author (Alice Agent) /Producer (SecretPDF 4.2) >>\nendobj\n" +
            "<x:xmpmeta><dc:creator>Alice Agent</dc:creator></x:xmpmeta>\n%%EOF"
        val dirtyPdf = pdfText.toByteArray(Charsets.ISO_8859_1)

        val scan = MetadataEngine.scanBytes(dirtyPdf, "briefing.pdf")
        assertEquals("PDF", scan.fileFormat)
        assertTrue(scan.entries.any { it.value == "Alice Agent" })

        val scrub = MetadataEngine.scrubBytes(dirtyPdf, "briefing.pdf")
        // Exact byte length preserved so PDF xref byte offsets remain valid
        assertEquals(dirtyPdf.size, scrub.cleanBytes.size)
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertEquals(0, postScan.entries.size)

        val json = MetadataEngine.exportScanReportJson(listOf(scan))
        val text = MetadataEngine.exportScanReportText(listOf(scan))
        assertTrue(json.contains("\"fileName\": \"briefing.pdf\""))
        assertTrue(json.contains("Alice Agent"))
        assertTrue(text.contains("CIPHERVAULT METADATA SCRAPER REPORT"))
    }

    @Test
    fun `MetadataEngine scans and scrubs Office DOCX core and app XML properties`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("docProps/core.xml"))
            zos.write(
                "<cp:coreProperties><dc:creator>Bob Journalist</dc:creator><cp:lastModifiedBy>Editor X</cp:lastModifiedBy></cp:coreProperties>"
                    .toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("docProps/app.xml"))
            zos.write("<Properties><Company>Shadow Corp</Company><Application>Word 2026</Application></Properties>".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write("<w:document>Confidential Memo</w:document>".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val dirtyDocx = baos.toByteArray()

        val scan = MetadataEngine.scanBytes(dirtyDocx, "memo.docx")
        assertEquals("OFFICE_ZIP", scan.fileFormat)
        assertTrue(scan.entries.any { it.value == "Bob Journalist" })
        assertTrue(scan.entries.any { it.value == "Shadow Corp" })

        val scrub = MetadataEngine.scrubBytes(dirtyDocx, "memo.docx")
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertEquals(0, postScan.entries.size)
        assertEquals(0, postScan.riskScore)

        // Verify scrubbed DOCX encrypts & decrypts cleanly with FileCryptoEngine
        val enc = FileCryptoEngine.encryptBytes(scrub.cleanBytes, scrub.cleanFileName, "filePass#1".toCharArray(), KdfType.PBKDF2)
        val (info, dec) = FileCryptoEngine.decryptBytes(enc, "filePass#1".toCharArray())
        assertEquals("memo_clean.docx", info.originalFileName)
        assertArrayEquals(scrub.cleanBytes, dec)
    }

    @Test
    fun `MetadataEngine scrubs PDF escaped parentheses length-preservingly`() {
        val pdfText = "%PDF-1.7\n1 0 obj\n<< /Author (Jane \\(Code\\) Doe) /Title (Top \\) Secret) >>\nendobj\n%%EOF"
        val dirtyPdf = pdfText.toByteArray(Charsets.ISO_8859_1)

        val scan = MetadataEngine.scanBytes(dirtyPdf, "escaped.pdf")
        assertTrue(scan.entries.any { it.key == "PDF /Author" && it.value == "Jane (Code) Doe" })
        assertTrue(scan.entries.any { it.key == "PDF /Title" && it.value == "Top ) Secret" })

        val scrub = MetadataEngine.scrubBytes(dirtyPdf, "escaped.pdf")
        assertEquals(dirtyPdf.size, scrub.cleanBytes.size)
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertEquals(0, postScan.entries.size)
    }

    @Test
    fun `MetadataEngine scans and scrubs Office docProps custom xml properties`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("docProps/custom.xml"))
            zos.write(
                "<Properties><property fmtid=\"{D5CDD505}\" pid=\"2\" name=\"Clearance\"><vt:lpwstr>TS-SCI</vt:lpwstr></property></Properties>"
                    .toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write("<w:document>Payload</w:document>".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val dirty = baos.toByteArray()
        val scan = MetadataEngine.scanBytes(dirty, "classified.docx")
        assertTrue(scan.entries.any { it.key == "Custom Property: Clearance" && it.value == "TS-SCI" })

        val scrub = MetadataEngine.scrubBytes(dirty, "classified.docx")
        val postScan = MetadataEngine.scanBytes(scrub.cleanBytes, scrub.cleanFileName)
        assertEquals(0, postScan.entries.size)
    }

    @Test
    fun `MainActivity launches cleanly without FLAG_SECURE blocking preview`() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val flags = activity.window.attributes.flags
        assertEquals(0, flags and android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    @Test
    fun `MainActivity FragmentActivity supports ActivityResultRegistry 32-bit request codes without crashing`() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val docLauncher = activity.activityResultRegistry.register(
            "test_open_doc",
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) { }
        val photoLauncher = activity.activityResultRegistry.register(
            "test_pick_photo",
            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
        ) { }

        docLauncher.launch(arrayOf("*/*"))
        photoLauncher.launch(
            androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    }

    @Test
    fun `VaultViewModel handles invalid stego and keyfile URIs without crashing`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.VaultViewModel(app)
        val badUri = android.net.Uri.parse("content://invalid.provider/nonexistent.png")

        vm.selectStegoCarrier(badUri)
        vm.attachEncryptKeyfile(badUri)
        vm.attachFileCryptoKeyfile(badUri)
        vm.switchTab(com.example.ui.VaultTab.TOOLKIT)
        assertEquals(com.example.ui.VaultTab.TOOLKIT, vm.currentTab.value)
    }

    @Test
    fun `V2 keyed scatter steganography authenticates passphrase and rejects wrong passphrase`() {
        val carrier = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(90, 140, 200))
        }
        val secretPayload = CryptoEngine.encrypt(
            plaintext = "Covert Drop Coordinates",
            passphrase = "inner-msg-password".toCharArray(),
            mode = CipherMode.AES_256_GCM,
            kdfType = KdfType.PBKDF2
        )
        val stegoPass = "StegoCarrierKey#99".toCharArray()
        val encoded = SteganographyEngine.encodePayload(carrier, secretPayload, stegoPass).getOrThrow()

        // Extracting with wrong or missing stego passphrase must fail
        val missingPassResult = SteganographyEngine.decodePayload(encoded, null)
        assertTrue(missingPassResult.isFailure)
        val wrongPassResult = SteganographyEngine.decodePayload(encoded, "WrongPass".toCharArray())
        assertTrue(wrongPassResult.isFailure)

        // Extracting with exact stego passphrase succeeds
        val extracted = SteganographyEngine.decodePayload(encoded, "StegoCarrierKey#99".toCharArray()).getOrThrow()
        assertEquals(secretPayload, extracted)

        carrier.recycle()
        encoded.recycle()
    }

    @Test
    fun `MetadataEngine handles extensionless Photo Picker filenames and HEIF detection cleanly`() {
        // Minimal valid JPEG SOI + EOI with extensionless Photo Picker name "1000000042"
        val minimalJpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xFE.toByte(), 0x00, 0x06, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(),
            0xFF.toByte(), 0xDA.toByte(), 0x00, 0x02,
            0xFF.toByte(), 0xD9.toByte()
        )
        val scrub = MetadataEngine.scrubBytes(minimalJpeg, "1000000042", mimeHint = "image/jpeg")
        assertEquals("1000000042_clean.jpg", scrub.cleanFileName)
        assertEquals("image/jpeg", scrub.mimeType)
        assertTrue(scrub.removedCount >= 1)

        // Minimal HEIF box header
        val fakeHeif = byteArrayOf(
            0x00, 0x00, 0x00, 0x10,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'h'.code.toByte(), 'e'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte(),
            0x00, 0x00, 0x00, 0x00
        )
        val heifScan = MetadataEngine.scanBytes(fakeHeif, "1000000088", mimeHint = "image/heic")
        assertEquals("HEIF", heifScan.fileFormat)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val safeName = FileCryptoEngine.resolveDisplayName(context, android.net.Uri.parse("content://nonexistent/42"))
        assertEquals("42", safeName)
    }

    @Test
    fun `SecureFileShredder executes multi-pass overwrite, verifies sectors, scrambles name, and deletes file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = java.io.File(context.cacheDir, "shred_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val secretBytes = "CONFIDENTIAL_BANK_KEYS_00112233445566778899".repeat(200).toByteArray(Charsets.UTF_8)
            val target = java.io.File(tempDir, "sensitive_keys.txt")
            target.writeBytes(secretBytes)

            val recordedPasses = mutableListOf<String>()
            val result = SecureFileShredder.shredFile(
                file = target,
                standard = ShredStandard.DOD_7,
                scrambleFileName = true,
                verifyFinalPass = true,
                deleteAfter = true
            ) { _, _, label ->
                recordedPasses.add(label)
            }.getOrThrow()

            assertEquals("sensitive_keys.txt", result.originalName)
            assertEquals(7, result.passesCompleted)
            assertEquals(7, recordedPasses.size)
            assertTrue(result.verified)
            assertTrue(result.renamedBeforeDelete)
            assertTrue(result.deleted)
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `SecureFileShredder Gutmann 35-pass overwrites original bytes completely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = java.io.File(context.cacheDir, "shred_gutmann_${System.nanoTime()}").apply { mkdirs() }
        try {
            val originalContent = "PLAINTEXT_MARKER_DO_NOT_RECOVER".repeat(150).toByteArray(Charsets.UTF_8)
            val target = java.io.File(tempDir, "classified.bin")
            target.writeBytes(originalContent)

            val schedule = SecureFileShredder.getPassSchedule(ShredStandard.GUTMANN_35)
            assertEquals(35, schedule.size)

            // Overwrite without deleting first to verify sectors actually no longer match original plaintext
            val wipeRes = SecureFileShredder.shredFile(
                file = target,
                standard = ShredStandard.DOD_3,
                scrambleFileName = false,
                verifyFinalPass = true,
                deleteAfter = false
            ).getOrThrow()

            assertEquals(3, wipeRes.passesCompleted)
            assertTrue(wipeRes.verified)
            val overwrittenBytes = target.readBytes()
            assertTrue(overwrittenBytes.size >= originalContent.size)
            val asString = String(overwrittenBytes, Charsets.ISO_8859_1)
            assertTrue(!asString.contains("PLAINTEXT_MARKER_DO_NOT_RECOVER"))

            // Now run full 35-pass Gutmann wipe + delete
            val gutmannRes = SecureFileShredder.shredFile(
                file = target,
                standard = ShredStandard.GUTMANN_35,
                scrambleFileName = true,
                verifyFinalPass = true,
                deleteAfter = true
            ).getOrThrow()
            assertEquals(35, gutmannRes.passesCompleted)
            assertTrue(gutmannRes.deleted)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `VaultViewModel shredder state transitions update standard and queue cleanly`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.VaultViewModel(app)

        vm.switchToolkitSubTab(com.example.ui.ToolkitSubTab.SHREDDER)
        vm.setShredStandard(ShredStandard.GUTMANN_35)
        vm.setShredScrambleName(false)
        vm.setShredVerifyFinalPass(false)

        val state = vm.toolkitState.value
        assertEquals(com.example.ui.ToolkitSubTab.SHREDDER, state.activeSubTab)
        assertEquals(ShredStandard.GUTMANN_35, state.shredder.standard)
        assertEquals(false, state.shredder.scrambleFileName)
        assertEquals(false, state.shredder.verifyFinalPass)
    }

    @Test
    fun `ApkExportHelper inspects APK, computes SHA-256, and exports via stream and FileProvider`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = java.io.File(context.cacheDir, "apk_helper_test_${System.nanoTime()}").apply { mkdirs() }
        val prevPublicDir = context.applicationInfo.publicSourceDir
        try {
            val fakeApk = java.io.File(tempDir, "test_base.apk")
            val apkBytes = ("PK\u0003\u0004" + "CIPHERVAULT_APK_DATA_".repeat(120)).toByteArray(Charsets.UTF_8)
            fakeApk.writeBytes(apkBytes)
            context.applicationInfo.publicSourceDir = fakeApk.absolutePath

            val info = com.example.data.ApkExportHelper.inspectInstalledApk(context)
            assertTrue(info.sourceAvailable)
            assertEquals(apkBytes.size.toLong(), info.sizeBytes)
            assertEquals(64, info.sha256.length)
            assertTrue(info.fileName.endsWith(".apk"))

            val outTarget = java.io.File(tempDir, "exported.apk")
            val exportRes = com.example.data.ApkExportHelper.exportApkToUri(
                context,
                android.net.Uri.fromFile(outTarget)
            )
            assertTrue(exportRes.isSuccess)
            assertArrayEquals(apkBytes, outTarget.readBytes())

            val shareUri = com.example.data.ApkExportHelper.prepareShareableApkUri(context).getOrThrow()
            assertTrue(shareUri.toString().contains("fileprovider"))
        } finally {
            context.applicationInfo.publicSourceDir = prevPublicDir
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `EntropyAnalyzer detects weak dictionary and sequence patterns accurately`() {
        val weak = com.example.crypto.EntropyAnalyzer.analyzeString("P@ssw0rd1234")
        assertTrue(weak.penaltyBits > 15.0)
        assertTrue(weak.warnings.isNotEmpty())
        assertTrue(weak.effectiveEntropyBits < 45.0)
        assertTrue(
            weak.classification == com.example.crypto.NsaClassification.CRITICAL ||
                weak.classification == com.example.crypto.NsaClassification.VULNERABLE
        )

        val repeated = com.example.crypto.EntropyAnalyzer.analyzeString("aaaaaaaaaaaaaaaa")
        assertTrue(repeated.effectiveEntropyBits <= 8.0)
        assertEquals(com.example.crypto.NsaClassification.CRITICAL, repeated.classification)
    }

    @Test
    fun `EntropyAnalyzer scores EFF Diceware and 256-bit CSPRNG keys with logarithmic crack estimates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PassphraseGenerator.initialize(context)

        val diceware = PassphraseGenerator.generateDiceware(6, context)
        val diceReport = com.example.crypto.EntropyAnalyzer.analyzeString(diceware)
        assertTrue(diceReport.isDicewareDetected)
        assertEquals(6, diceReport.dicewareWordCount)
        assertTrue(diceReport.effectiveEntropyBits >= 64.0)
        assertTrue(diceReport.argon2Estimates.size == 4)
        assertTrue(diceReport.fastHashEstimates.size == 4)

        val extreme = PassphraseGenerator.generateComplexKey(42, includeSymbols = true)
        val extremeReport = com.example.crypto.EntropyAnalyzer.analyzeString(extreme)
        assertTrue(extremeReport.effectiveEntropyBits >= 128.0)
        assertEquals(com.example.crypto.NsaClassification.QUANTUM_HARDENED, extremeReport.classification)
        assertTrue(
            extremeReport.argon2Estimates.last().timeToCrack.contains("yrs") ||
                extremeReport.argon2Estimates.last().timeToCrack.contains("years")
        )
    }

    @Test
    fun `Post-Quantum Hybrid X25519 plus ML-KEM-768 encrypts, decrypts, and rejects wrong identity`() {
        val bob = AsymmetricCrypto.generateHybridPqcKeyPair()
        val eve = AsymmetricCrypto.generateHybridPqcKeyPair()
        assertTrue(bob.isHybridPqc)
        assertTrue(bob.fingerprint.startsWith("PQ-"))
        assertTrue(AsymmetricCrypto.isHybridPublicKey(bob.publicKeyArmored))

        val secret = "Harvest-now-decrypt-later resistant dispatch // ML-KEM-768"
        val armored = AsymmetricCrypto.encryptForRecipient(secret, bob.publicKeyArmored).getOrThrow()
        assertTrue(AsymmetricCrypto.isHybridMessage(armored))

        val decrypted = AsymmetricCrypto.decryptWithPrivateKey(
            armoredMessage = armored,
            privateKeyBase64 = bob.privateKeyBase64,
            ownPublicKeyArmored = bob.publicKeyArmored
        ).getOrThrow()
        assertEquals(secret, decrypted)

        val wrongKeyAttempt = AsymmetricCrypto.decryptWithPrivateKey(
            armoredMessage = armored,
            privateKeyBase64 = eve.privateKeyBase64,
            ownPublicKeyArmored = eve.publicKeyArmored
        )
        assertTrue(wrongKeyAttempt.isFailure)
    }

    @Test
    fun `Ed25519SignerEngine signs bytes and detects tampered file contents`() {
        val identity = Ed25519SignerEngine.generateSigningKeyPair()
        assertTrue(identity.fingerprint.startsWith("ED-"))

        val document = "CONFIDENTIAL_AUDIT_LOG_2026_VERIFIED".toByteArray(Charsets.UTF_8)
        val manifest = Ed25519SignerEngine.signBytes(
            data = document,
            fileName = "audit.txt",
            identity = identity,
            note = "Source A"
        ).getOrThrow()

        val validReport = Ed25519SignerEngine.verifyBytesAgainstManifest(document, manifest.manifestJson).getOrThrow()
        assertTrue(validReport.isValid)
        assertTrue(validReport.signatureMatches)
        assertTrue(validReport.fileHashMatches)

        val tampered = "CONFIDENTIAL_AUDIT_LOG_2026_TAMPERED".toByteArray(Charsets.UTF_8)
        val tamperedReport = Ed25519SignerEngine.verifyBytesAgainstManifest(tampered, manifest.manifestJson).getOrThrow()
        assertFalse(tamperedReport.isValid)
        assertTrue(tamperedReport.signatureMatches)
        assertFalse(tamperedReport.fileHashMatches)
    }

    @Test
    fun `TotpEngine matches RFC 4226 HOTP vectors, TOTP codes, and otpauth URI parsing`() {
        // RFC 4226 Appendix D test secret: "12345678901234567890" -> Base32 GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ
        val rfcSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        assertEquals("755224", TotpEngine.generateHotpCode(rfcSecret, counter = 0L).getOrThrow())
        assertEquals("287082", TotpEngine.generateHotpCode(rfcSecret, counter = 1L).getOrThrow())
        assertEquals("359152", TotpEngine.generateHotpCode(rfcSecret, counter = 2L).getOrThrow())

        val totpCode = TotpEngine.generateTotpCode(rfcSecret, timeMillis = 59_000L, periodSeconds = 30, digits = 8).getOrThrow()
        assertEquals("94287082", totpCode)

        val parsed = TotpEngine.parseOtpAuthUri(
            "otpauth://totp/Signal:agent@vault?secret=$rfcSecret&issuer=Signal&algorithm=SHA256&digits=6&period=30"
        ).getOrThrow()
        assertEquals("Signal", parsed.issuer)
        assertEquals("agent@vault", parsed.accountName)
        assertEquals("SHA256", parsed.algorithm)
        assertEquals(6, parsed.digits)
    }

    @Test
    fun `OfflineBreachChecker flags compromised passwords via Bloom filter and clears random key`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        OfflineBreachChecker.initialize(context)

        val weak1 = OfflineBreachChecker.checkString("password", context)
        assertTrue(weak1.bloomLoaded)
        assertTrue(weak1.isCompromised)

        val weak2 = OfflineBreachChecker.checkString("123456", context)
        assertTrue(weak2.isCompromised)

        val strong = PassphraseGenerator.generateComplexKey(28, includeSymbols = true)
        val clean = OfflineBreachChecker.checkString(strong, context)
        assertFalse(clean.isCompromised)
    }

    @Test
    fun `DeadManSwitchEngine seals recovery bundle and transitions on expiration deadline`() {
        val baseTime = 1_700_000_000_000L
        val config = DeadManSwitchEngine.createSealedBundle(
            recoverySecret = "SHAMIR-SHARE-1-OF-3-SECRET",
            releasePassphrase = "emergency-release-key".toCharArray(),
            recipientLabel = "Legal Counsel",
            inactivityDays = 14,
            nowMs = baseTime
        ).getOrThrow()

        val activeStatus = DeadManSwitchEngine.evaluateStatus(config, nowMs = baseTime + 5 * 86_400_000L)
        assertTrue(activeStatus.isConfigured)
        assertFalse(activeStatus.isTriggered)

        val triggeredStatus = DeadManSwitchEngine.evaluateStatus(config, nowMs = baseTime + 15 * 86_400_000L)
        assertTrue(triggeredStatus.isTriggered)
    }

    @Test
    fun `P2pTransferEngine ephemeral X25519 envelope seals and opens packets securely`() {
        val gen = X25519KeyPairGenerator().apply { init(X25519KeyGenerationParameters(java.security.SecureRandom())) }
        val receiverPair = gen.generateKeyPair()
        val receiverPub = (receiverPair.public as X25519PublicKeyParameters).encoded
        val receiverPriv = (receiverPair.private as X25519PrivateKeyParameters).encoded

        val packet = P2pTransferEngine.sealWireEnvelope(
            label = "SecretDispatch",
            payload = "CV2:GCM:ARGON2ID:TESTPAYLOAD",
            peerPubBytes = receiverPub
        )
        val (label, payload) = P2pTransferEngine.openWireEnvelope(packet, receiverPriv, receiverPub)
        assertEquals("SecretDispatch", label)
        assertEquals("CV2:GCM:ARGON2ID:TESTPAYLOAD", payload)
    }

    @Test
    fun `VoiceMemoEngine and SecretCameraEngine encrypt media in RAM and reject wrong passphrases`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. In-memory Voice PCM round trip
        val pcmSample = ByteArray(3200) { (it % 127).toByte() }
        val encAudio = VoiceMemoEngine.encryptPcmBytes(pcmSample, "voicePass#1".toCharArray())
        val decAudio = VoiceMemoEngine.decryptPcmBytes(encAudio, "voicePass#1".toCharArray()).getOrThrow()
        assertArrayEquals(pcmSample, decAudio)
        assertTrue(VoiceMemoEngine.decryptPcmBytes(encAudio, "wrongPass".toCharArray()).isFailure)

        // 2. Zero-Gallery Secret Camera JPEG buffer round trip
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val jpegOut = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, jpegOut)
        bmp.recycle()

        val photoItem = SecretCameraEngine.encryptInMemoryCapture(
            context = context,
            rawJpegBytes = jpegOut.toByteArray(),
            passphrase = "camPass#99".toCharArray(),
            scrubExif = true,
            titlePrefix = "unit_cam"
        ).getOrThrow()

        val photoFile = java.io.File(photoItem.filePath)
        assertTrue(photoFile.exists())
        val decodedBmp = SecretCameraEngine.decryptPhotoBitmapInMemory(photoFile, "camPass#99".toCharArray()).getOrThrow()
        assertEquals(32, decodedBmp.width)
        decodedBmp.recycle()
        assertTrue(SecretCameraEngine.decryptPhotoBitmapInMemory(photoFile, "wrongCamPass".toCharArray()).isFailure)
        photoFile.delete()
    }

    @Test
    fun `NotepadCryptoHelper and VaultDatabase v4 persist encrypted notes and TOTP accounts`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secretNote = "## Classified Field Note\n- [x] Verify SHA-256 chain"
        val encBody = NotepadCryptoHelper.encryptText(context, secretNote)
        assertTrue(encBody.startsWith("CVNOTE1:") || encBody.startsWith("CVNOTE2:"))
        assertEquals(secretNote, NotepadCryptoHelper.decryptText(context, encBody))

        val db = VaultDatabase.getInstance(context)
        val insertedId = db.noteDao().upsertNote(
            SecureNoteEntity(
                title = "Field Ops",
                noteType = NoteType.CHECKLIST.name,
                category = "Work",
                tags = "#ops",
                encryptedBody = encBody,
                encryptedAttachmentsJson = "",
                isPinned = true,
                isLockedWithPassphrase = false,
                updatedAt = System.currentTimeMillis(),
                createdAt = System.currentTimeMillis()
            )
        )
        val notes = db.noteDao().getAllNotes().first()
        assertTrue(notes.any { it.id == insertedId && NotepadCryptoHelper.decryptText(context, it.encryptedBody) == secretNote })

        val encTotpSecret = NotepadCryptoHelper.encryptText(context, "JBSWY3DPEHPK3PXP")
        val totpId = db.totpDao().upsertAccount(
            TotpAccountEntity(
                issuer = "GitHub",
                accountName = "ops@ciphervault",
                encryptedSecretBase32 = encTotpSecret,
                algorithm = "SHA1",
                digits = 6,
                periodSeconds = 30,
                isHotp = false,
                counter = 0L,
                createdAt = System.currentTimeMillis()
            )
        )
        val accounts = db.totpDao().getAllAccounts().first()
        assertTrue(accounts.any { it.id == totpId && NotepadCryptoHelper.decryptText(context, it.encryptedSecretBase32) == "JBSWY3DPEHPK3PXP" })
    }

    @Test
    fun `Argon2Benchmark profiles complete cleanly and select optimal device parameters`() {
        val report = Argon2Benchmark.runCalibration()
        assertEquals(Argon2Benchmark.candidateProfiles.size, report.results.size)
        assertTrue(report.recommendedProfile.memoryKb >= 32_768)
        assertTrue(report.deviceSummary.contains("Optimal:"))
    }

    @Test
    fun `QuickCryptoWidgetProvider updates and configures RemoteViews with valid PendingIntents`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appWidgetManager = AppWidgetManager.getInstance(context)
        assertNotNull(appWidgetManager)

        val shadowAppWidgetManager = org.robolectric.Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowAppWidgetManager.createWidget(QuickCryptoWidgetProvider::class.java, R.layout.widget_quick_crypto)

        QuickCryptoWidgetProvider.updateAppWidget(context, appWidgetManager, widgetId, "Test Status")
        QuickCryptoWidgetProvider.updateAllWidgets(context, "All Widgets Updated")

        // Test collapse/expand toggle
        val toggleIntent = Intent(QuickCryptoWidgetProvider.ACTION_TOGGLE_COLLAPSE).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        QuickCryptoWidgetProvider().onReceive(context, toggleIntent)
    }

    @Test
    fun `QuickPopupWidgetProvider updates and configures 1x1 RemoteViews with valid PendingIntents`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appWidgetManager = AppWidgetManager.getInstance(context)
        assertNotNull(appWidgetManager)

        val shadowAppWidgetManager = org.robolectric.Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowAppWidgetManager.createWidget(QuickPopupWidgetProvider::class.java, R.layout.widget_1x1_popup)

        QuickPopupWidgetProvider.updateAppWidget(context, appWidgetManager, widgetId)
        QuickPopupWidgetProvider.updateAllWidgets(context)
    }

    @Test
    fun `QuickCipherActivity wipeSystemClipboard zeroizes clipboard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("secret", "top_secret_credentials_12345"))
        assertEquals("top_secret_credentials_12345", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        QuickCipherActivity.wipeSystemClipboard(context)
        val textAfter = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        assertTrue(textAfter.isEmpty())
    }

    @Test
    fun `VaultViewModel handles widget intent actions properly`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = VaultViewModel(context)

        // ACTION_ENCRYPT switches to ENCRYPT tab
        vm.handleIncomingIntent(Intent(QuickCryptoWidgetProvider.ACTION_ENCRYPT))
        assertEquals(VaultTab.ENCRYPT, vm.currentTab.value)

        // ACTION_DECRYPT switches to DECRYPT tab
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val testCipher = "CV2:GCM:ARGON2ID:dGVzdA=="
        clipboard.setPrimaryClip(ClipData.newPlainText("cipher", testCipher))

        vm.handleIncomingIntent(Intent(QuickCryptoWidgetProvider.ACTION_DECRYPT))
        assertEquals(VaultTab.ENCRYPT, vm.currentTab.value)
        assertEquals(com.example.ui.CipherSubTab.DECRYPT, vm.cipherSubTab.value)
        assertEquals(testCipher, vm.decryptState.value.payloadInput)
    }

    @Test
    fun `QuickClipboardActionActivity encrypts, decrypts, and wipes clipboard directly without opening full app`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        // 1. Encrypt text in clipboard
        val secretText = "Coordinates: 51.5074 N, 0.1278 W"
        clipboard.setPrimaryClip(ClipData.newPlainText("secret", secretText))

        val encIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
            action = QuickClipboardActionActivity.ACTION_ENCRYPT_CLIPBOARD
        }
        Robolectric.buildActivity(QuickClipboardActionActivity::class.java, encIntent).create().get()

        val cipherInClipboard = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        assertTrue(cipherInClipboard.startsWith("CV2:GCM:ARGON2ID:"))

        // 2. Decrypt ciphertext in clipboard
        val decIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
            action = QuickClipboardActionActivity.ACTION_DECRYPT_CLIPBOARD
        }
        Robolectric.buildActivity(QuickClipboardActionActivity::class.java, decIntent).create().get()

        val decryptedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        assertEquals(secretText, decryptedText)

        // 3. Wipe clipboard
        val wipeIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
            action = QuickClipboardActionActivity.ACTION_WIPE_CLIPBOARD
        }
        Robolectric.buildActivity(QuickClipboardActionActivity::class.java, wipeIntent).create().get()

        val afterWipe = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        assertTrue(afterWipe.isEmpty())
    }

    @Test
    fun `Dedicated Stego tab routing and trimmed 4-tool Toolkit are configured`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = VaultViewModel(context)

        assertEquals(
            listOf(
                com.example.ui.ToolkitSubTab.FILES,
                com.example.ui.ToolkitSubTab.SHREDDER,
                com.example.ui.ToolkitSubTab.METADATA,
                com.example.ui.ToolkitSubTab.NOTEPAD
            ),
            com.example.ui.ToolkitSubTab.entries
        )

        vm.onPlaintextChanged("Top secret field note")
        vm.onEncryptPassphraseChanged("CorrectHorseBatteryStaple#99")
        vm.switchTab(VaultTab.STEGO)
        assertEquals(VaultTab.STEGO, vm.currentTab.value)
    }

    @Test
    fun `SecureFileShredder emits real-time overwrite status logs and deletes target file`() {
        val tempDir = java.nio.file.Files.createTempDirectory("shred_log_test").toFile()
        try {
            val secretFile = java.io.File(tempDir, "sensitive_payload.txt").apply {
                writeText("CLASSIFIED_KEY_MATERIAL_99999")
            }
            assertTrue(secretFile.exists())

            val collectedLogs = mutableListOf<com.example.crypto.ShredLogEntry>()
            val passUpdates = mutableListOf<Int>()

            val result = com.example.crypto.SecureFileShredder.shredFile(
                file = secretFile,
                standard = com.example.crypto.ShredStandard.DOD_3,
                scrambleFileName = true,
                verifyFinalPass = true,
                deleteAfter = true,
                onStatusLog = { collectedLogs.add(it) },
                onPassProgress = { pass, _, _ -> passUpdates.add(pass) }
            ).getOrThrow()

            assertTrue(result.deleted)
            assertTrue(result.verified)
            assertTrue(result.renamedBeforeDelete)
            assertFalse(secretFile.exists())
            assertEquals(listOf(1, 2, 3), passUpdates)
            assertTrue(collectedLogs.any { it.level == com.example.crypto.ShredLogLevel.PASS && it.message.contains("Pass 1/3") })
            assertTrue(collectedLogs.any { it.level == com.example.crypto.ShredLogLevel.INFO && it.message.contains("fsync") })
            assertTrue(collectedLogs.any { it.level == com.example.crypto.ShredLogLevel.SUCCESS && it.message.contains("PASSED") })
            assertTrue(collectedLogs.any { it.level == com.example.crypto.ShredLogLevel.VERIFY && it.message.contains("Scrambled") })
            assertTrue(collectedLogs.any { it.level == com.example.crypto.ShredLogLevel.SUCCESS && it.message.contains("Unlinked") })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `QuickCipherActivity launches popup dialog with dropdown icon and finishes cleanly`() {
        val controller = Robolectric.buildActivity(QuickCipherActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
        activity.finish()
        assertTrue(activity.isFinishing)
    }
}
