package app.morpheus.update

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.Base64

/**
 * Verifies minisign signatures (https://jedisct1.github.io/minisign/).
 *
 * Public key, line 2 of a `.pub` file, base64: "Ed" | key id (8 bytes) | Ed25519 key (32 bytes).
 * Signature file: an untrusted comment, then base64 of "ED" or "Ed" | key id | signature (64),
 * then "trusted comment: ...", then base64 of a 64-byte global signature over
 * signature || trusted comment. "ED" signs the BLAKE2b-512 hash of the file, "Ed" the file itself.
 */
object Minisign {
    class PublicKey internal constructor(val keyId: ByteArray, val key: ByteArray)

    /** Accepts the whole `.pub` file or just its base64 key line. Null when malformed. */
    fun parsePublicKey(text: String): PublicKey? {
        val line = text.lineSequence().map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("untrusted comment:") } ?: return null
        val raw = runCatching { Base64.getDecoder().decode(line) }.getOrNull() ?: return null
        if (raw.size != 42 || raw[0] != 'E'.code.toByte() || raw[1] != 'd'.code.toByte()) return null
        return PublicKey(raw.copyOfRange(2, 10), raw.copyOfRange(10, 42))
    }

    /** True only when [signatureFile] is a valid minisign signature of [data] by [publicKey]. */
    fun verify(publicKey: PublicKey, data: ByteArray, signatureFile: String): Boolean {
        val lines = signatureFile.lines().map { it.trimEnd('\r') }
        if (lines.size < 4 || !lines[0].startsWith("untrusted comment:")) return false
        val sig = runCatching { Base64.getDecoder().decode(lines[1].trim()) }.getOrNull() ?: return false
        if (sig.size != 74) return false
        val prehashed = when {
            sig[0] == 'E'.code.toByte() && sig[1] == 'D'.code.toByte() -> true
            sig[0] == 'E'.code.toByte() && sig[1] == 'd'.code.toByte() -> false
            else -> return false
        }
        if (!sig.copyOfRange(2, 10).contentEquals(publicKey.keyId)) return false
        val signature = sig.copyOfRange(10, 74)

        val trustedPrefix = "trusted comment: "
        if (!lines[2].startsWith(trustedPrefix)) return false
        val trustedComment = lines[2].removePrefix(trustedPrefix).toByteArray(Charsets.UTF_8)
        val globalSig = runCatching { Base64.getDecoder().decode(lines[3].trim()) }.getOrNull() ?: return false
        if (globalSig.size != 64) return false

        val message = if (prehashed) blake2b512(data) else data
        if (!ed25519Verify(publicKey.key, message, signature)) return false
        return ed25519Verify(publicKey.key, signature + trustedComment, globalSig)
    }

    private fun blake2b512(data: ByteArray): ByteArray {
        val digest = Blake2bDigest(512)
        digest.update(data, 0, data.size)
        return ByteArray(64).also { digest.doFinal(it, 0) }
    }

    private fun ed25519Verify(key: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        val signer = Ed25519Signer()
        signer.init(false, Ed25519PublicKeyParameters(key, 0))
        signer.update(message, 0, message.size)
        return signer.verifySignature(signature)
    }
}
