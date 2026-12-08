package com.example.service

import android.content.Context
import android.util.Base64
import com.example.debug.MozukuLog
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/**
 * Generates and persists an RSA-2048 ADB keypair & self-signed X.509 certificate
 * labeled with device identity "mozuku" for Wireless Debugging (SPAKE2 + TLSv1.3).
 */
object MozukuAdbKeyStore {
    private const val TAG = "MozukuAdbKeys"
    private const val KEY_DIR = "adb_keys"
    private const val PRIV_FILE = "mozuku_adb.pk8"
    private const val CERT_FILE = "mozuku_adb.der"

    data class StoredAdbIdentity(
        val privateKey: PrivateKey,
        val certificate: X509Certificate,
    )

    @Volatile
    private var cached: StoredAdbIdentity? = null

    @Synchronized
    fun getOrCreate(context: Context): StoredAdbIdentity {
        cached?.let { return it }

        val dir = File(context.applicationContext.filesDir, KEY_DIR).apply { mkdirs() }
        val privFile = File(dir, PRIV_FILE)
        val certFile = File(dir, CERT_FILE)

        if (privFile.exists() && certFile.exists()) {
            val loaded = runCatching {
                val privBytes = privFile.readBytes()
                val certBytes = certFile.readBytes()
                val privKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(PKCS8EncodedKeySpec(privBytes))
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
                StoredAdbIdentity(privKey, cert)
            }.onFailure {
                MozukuLog.w(TAG, "Saved ADB key invalid, regenerating: ${it.message}")
            }.getOrNull()

            if (loaded != null) {
                cached = loaded
                return loaded
            }
        }

        val generated = generateNewIdentity()
        runCatching {
            privFile.writeBytes(generated.privateKey.encoded)
            certFile.writeBytes(generated.certificate.encoded)
            MozukuLog.i(TAG, "Generated persistent RSA-2048 ADB identity ('mozuku', sha256=${certFingerprint(generated.certificate)})")
        }.onFailure {
            MozukuLog.recordSilentError(TAG, "persistAdbKeys", it)
        }
        cached = generated
        return generated
    }

    private fun generateNewIdentity(): StoredAdbIdentity {
        val kpg = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048, SecureRandom())
        }
        val keyPair = kpg.generateKeyPair()
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 20L * 365L * 86_400_000L)
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)
        val subject = X500Name("CN=mozuku, O=Mozuku, C=US")

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val holder = certBuilder.build(signer)
        val cert = JcaX509CertificateConverter().getCertificate(holder)
        return StoredAdbIdentity(keyPair.private, cert)
    }

    fun certFingerprint(cert: Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    fun publicKeyPreviewBase64(context: Context): String {
        val identity = getOrCreate(context)
        return Base64.encodeToString(identity.certificate.publicKey.encoded, Base64.NO_WRAP).take(24)
    }
}
