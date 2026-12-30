package org.mikud.app.provisioning.adb

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.crypto.params.AsymmetricKeyParameter
import org.bouncycastle.crypto.util.PrivateKeyFactory
import org.bouncycastle.operator.DefaultDigestAlgorithmIdentifierFinder
import org.bouncycastle.operator.DefaultSignatureAlgorithmIdentifierFinder
import org.bouncycastle.operator.bc.BcRSAContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPair
import java.security.SecureRandom
import java.util.Date
import java.util.Locale

/**
 * Generates the self-signed X.509 certificate (DER) and extracts the lightweight BouncyCastle
 * private key used to authenticate Mikud's RSA-2048 pair during TLS 1.3 Wireless debugging
 * pairing and connection sessions.
 *
 * Uses only BouncyCastle's lightweight API (`bcprov`/`bcpkix`), avoiding `BouncyCastleProvider`,
 * JCA `KeyFactory`/`Signature`, and collisions with Android's stripped `"BC"` system provider.
 *
 * The underlying RSA key pair is the same persistent `AdbAuthKey`; presenting its certificate in
 * TLS links that identity to `adbd`'s trusted `adb_keys` store.
 */
internal object AdbClientCertificate {

    // Fixed validity window immune to skewed clocks on freshly reset devices (1970-01-01 to 2048-01-01).
    private val CERT_NOT_BEFORE = Date(0L)
    private val CERT_NOT_AFTER = Date(2461449600_000L)

    fun extractPrivateKeyParam(keyPair: KeyPair): AsymmetricKeyParameter {
        return PrivateKeyFactory.createKey(keyPair.private.encoded)
    }

    fun createSelfSignedCertificateDer(keyPair: KeyPair): ByteArray {
        val privKeyParam = extractPrivateKeyParam(keyPair)
        return createSelfSignedCertificateDer(keyPair, privKeyParam)
    }

    internal fun createSelfSignedCertificateDer(
        keyPair: KeyPair,
        privKeyParam: AsymmetricKeyParameter
    ): ByteArray {
        val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)
        val subject = X500Name("CN=Mikud ADB Provisioning")
        val spki = SubjectPublicKeyInfo.getInstance(keyPair.public.encoded)

        val sigAlgId = DefaultSignatureAlgorithmIdentifierFinder().find("SHA256withRSA")
        val digAlgId = DefaultDigestAlgorithmIdentifierFinder().find(sigAlgId)
        val signer = BcRSAContentSignerBuilder(sigAlgId, digAlgId).build(privKeyParam)

        val builder = X509v3CertificateBuilder(
            subject,
            serial,
            CERT_NOT_BEFORE,
            CERT_NOT_AFTER,
            Locale.ROOT,
            subject,
            spki
        )
        return builder.build(signer).encoded
    }
}
