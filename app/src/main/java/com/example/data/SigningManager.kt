package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SigningValidationResult(
    val valid: Boolean,
    val alias: String,
    val keystoreType: String,
    val subjectDn: String,
    val message: String
)

class SigningManager(private val context: Context) {

    private val keystoresDir: File
        get() = File(context.filesDir, "keystores").apply { mkdirs() }

    private val prefs = context.getSharedPreferences("studio_signing_vault", Context.MODE_PRIVATE)

    fun getActiveKeystoreFile(): File = File(keystoresDir, "release_keystore.p12")

    fun hasActiveKeystore(): Boolean = getActiveKeystoreFile().exists()

    fun saveCredentialsLocally(alias: String, storePassword: String, keyPassword: String) {
        // Never write passwords to Firestore, logs, or AI prompts.
        prefs.edit()
            .putString("alias", alias.trim())
            .putString("store_pass_b64", Base64.encodeToString(storePassword.toByteArray(), Base64.NO_WRAP))
            .putString("key_pass_b64", Base64.encodeToString(keyPassword.toByteArray(), Base64.NO_WRAP))
            .apply()
    }

    fun getSavedAlias(): String = prefs.getString("alias", "release") ?: "release"

    fun hasSavedPasswords(): Boolean =
        !prefs.getString("store_pass_b64", "").isNullOrBlank() &&
            !prefs.getString("key_pass_b64", "").isNullOrBlank()

    fun getSavedStorePasswordOrNull(): String? {
        val raw = prefs.getString("store_pass_b64", null) ?: return null
        return runCatching { String(Base64.decode(raw, Base64.NO_WRAP)) }.getOrNull()
    }

    fun getSavedKeyPasswordOrNull(): String? {
        val raw = prefs.getString("key_pass_b64", null) ?: return null
        return runCatching { String(Base64.decode(raw, Base64.NO_WRAP)) }.getOrNull()
    }

    fun generatePkcs12Keystore(
        alias: String,
        storePassword: String,
        keyPassword: String,
        commonName: String,
        organization: String,
        countryCode: String
    ): SigningValidationResult {
        val cleanAlias = alias.trim().ifBlank { "release" }
        require(storePassword.length >= 6) { "Keystore password must be at least 6 characters." }
        require(keyPassword.length >= 6) { "Key password must be at least 6 characters." }

        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048, SecureRandom())
        val keyPair = keyGen.generateKeyPair()

        val cn = commonName.trim().ifBlank { "AI Code Studio Developer" }
        val org = organization.trim().ifBlank { "AI Code Studio" }
        val cc = countryCode.trim().uppercase().take(2).ifBlank { "US" }
        val cert = buildSelfSignedX509Certificate(keyPair, cn, org, cc)

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(cleanAlias, keyPair.private, keyPassword.toCharArray(), arrayOf(cert))

        val outFile = getActiveKeystoreFile()
        FileOutputStream(outFile).use { fos ->
            ks.store(fos, storePassword.toCharArray())
        }
        saveCredentialsLocally(cleanAlias, storePassword, keyPassword)

        return SigningValidationResult(
            valid = true,
            alias = cleanAlias,
            keystoreType = "PKCS12",
            subjectDn = cert.subjectX500Principal.name,
            message = "Generated 2048-bit RSA PKCS12 keystore saved securely on device."
        )
    }

    fun importKeystoreFromUri(
        sourceUri: Uri,
        alias: String,
        storePassword: String,
        keyPassword: String
    ): SigningValidationResult {
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Cannot open selected keystore file")
        val bytes = input.use { it.readBytes() }
        require(bytes.size <= 512_000) { "Keystore file is too large" }

        val cleanAlias = alias.trim().ifBlank { "release" }
        val detectedType = detectAndVerifyKeystore(bytes, cleanAlias, storePassword, keyPassword)
        val destFile = getActiveKeystoreFile()
        destFile.writeBytes(bytes)
        saveCredentialsLocally(cleanAlias, storePassword, keyPassword)

        return SigningValidationResult(
            valid = true,
            alias = cleanAlias,
            keystoreType = detectedType.first,
            subjectDn = detectedType.second,
            message = "Imported and verified ${detectedType.first} keystore for alias '$cleanAlias'."
        )
    }

    fun exportKeystoreBase64ForWorker(): String? {
        val file = getActiveKeystoreFile()
        if (!file.exists()) return null
        return Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
    }

    private fun detectAndVerifyKeystore(
        bytes: ByteArray,
        alias: String,
        storePassword: String,
        keyPassword: String
    ): Pair<String, String> {
        val typesToTry = listOf("PKCS12", "BKS", "JKS")
        for (type in typesToTry) {
            try {
                val ks = KeyStore.getInstance(type)
                ks.load(ByteArrayInputStream(bytes), storePassword.toCharArray())
                val resolvedAlias = if (ks.containsAlias(alias)) alias else ks.aliases().toList().firstOrNull()
                    ?: continue
                val key = ks.getKey(resolvedAlias, keyPassword.toCharArray()) as? PrivateKey ?: continue
                val cert = ks.getCertificate(resolvedAlias) as? X509Certificate
                if (key.encoded != null || cert != null) {
                    return type to (cert?.subjectX500Principal?.name ?: "CN=$resolvedAlias")
                }
            } catch (_: Exception) {
            }
        }
        throw IllegalArgumentException("Could not unlock keystore with provided alias or passwords.")
    }

    private fun buildSelfSignedX509Certificate(
        keyPair: KeyPair,
        cn: String,
        org: String,
        cc: String
    ): X509Certificate {
        val now = Date()
        val notAfter = Date(now.time + 3650L * 24 * 60 * 60 * 1000) // 10 years
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)

        val subjectDer = derSequence(
            derSet(derSequence(derOid(intArrayOf(2, 5, 4, 3)), derUtf8(cn))),
            derSet(derSequence(derOid(intArrayOf(2, 5, 4, 10)), derUtf8(org))),
            derSet(derSequence(derOid(intArrayOf(2, 5, 4, 6)), derPrintable(cc)))
        )

        val sha256WithRsaAlgId = derSequence(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)),
            byteArrayOf(0x05, 0x00) // NULL
        )

        val validityDer = derSequence(derUtcTime(now), derUtcTime(notAfter))
        val versionExplicit = derTagged(0, derInteger(BigInteger.valueOf(2)))

        val tbsCert = derSequence(
            versionExplicit,
            derInteger(serial),
            sha256WithRsaAlgId,
            subjectDer,
            validityDer,
            subjectDer,
            keyPair.public.encoded
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbsCert)
        val sigBytes = signer.sign()

        val fullCertDer = derSequence(
            tbsCert,
            sha256WithRsaAlgId,
            derBitString(sigBytes)
        )

        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(fullCertDer)) as X509Certificate
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> {
                out.write(0x81)
                out.write(len)
            }
            else -> {
                out.write(0x82)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun derSequence(vararg parts: ByteArray): ByteArray {
        val buf = ByteArrayOutputStream()
        parts.forEach { buf.write(it) }
        return derTag(0x30, buf.toByteArray())
    }

    private fun derSet(vararg parts: ByteArray): ByteArray {
        val buf = ByteArrayOutputStream()
        parts.forEach { buf.write(it) }
        return derTag(0x31, buf.toByteArray())
    }

    private fun derTagged(tagIndex: Int, content: ByteArray): ByteArray =
        derTag(0xA0 or tagIndex, content)

    private fun derInteger(value: BigInteger): ByteArray =
        derTag(0x02, value.toByteArray())

    private fun derUtf8(value: String): ByteArray =
        derTag(0x0C, value.toByteArray(StandardCharsets.UTF_8))

    private fun derPrintable(value: String): ByteArray =
        derTag(0x13, value.toByteArray(StandardCharsets.US_ASCII))

    private fun derUtcTime(date: Date): ByteArray {
        val sdf = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return derTag(0x17, sdf.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derBitString(bytes: ByteArray): ByteArray {
        val payload = ByteArray(bytes.size + 1)
        payload[0] = 0x00
        System.arraycopy(bytes, 0, payload, 1, bytes.size)
        return derTag(0x03, payload)
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val buf = ByteArrayOutputStream()
        buf.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = ArrayList<Int>()
            stack.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                stack.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            for (j in stack.size - 1 downTo 0) {
                buf.write(stack[j])
            }
        }
        return derTag(0x06, buf.toByteArray())
    }
}
