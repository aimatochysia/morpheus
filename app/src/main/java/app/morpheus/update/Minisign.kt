package app.morpheus.update

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.File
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
        val parsed = parseSignature(publicKey, signatureFile) ?: return false
        val message = if (parsed.prehashed) blake2b512(data) else data
        return parsed.check(publicKey, message)
    }

    /**
     * Like [verify] for a file, read in a stream so large runtime packs are never held in memory.
     * Only prehashed ("ED") signatures are accepted, which is what minisign writes by default.
     */
    fun verifyFile(publicKey: PublicKey, file: File, signatureFile: String): Boolean {
        val parsed = parseSignature(publicKey, signatureFile) ?: return false
        if (!parsed.prehashed) return false
        val digest = Blake2bDigest(512)
        val buf = ByteArray(1 shl 16)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        val hash = ByteArray(64).also { digest.doFinal(it, 0) }
        return parsed.check(publicKey, hash)
    }

    private class ParsedSignature(
        val prehashed: Boolean,
        val signature: ByteArray,
        val trustedComment: ByteArray,
        val globalSig: ByteArray,
    ) {
        fun check(publicKey: PublicKey, message: ByteArray): Boolean =
            ed25519Verify(publicKey.key, message, signature) &&
                ed25519Verify(publicKey.key, signature + trustedComment, globalSig)
    }

    private fun parseSignature(publicKey: PublicKey, signatureFile: String): ParsedSignature? {
        val lines = signatureFile.lines().map { it.trimEnd('\r') }
        if (lines.size < 4 || !lines[0].startsWith("untrusted comment:")) return null
        val sig = runCatching { Base64.getDecoder().decode(lines[1].trim()) }.getOrNull() ?: return null
        if (sig.size != 74) return null
        val prehashed = when {
            sig[0] == 'E'.code.toByte() && sig[1] == 'D'.code.toByte() -> true
            sig[0] == 'E'.code.toByte() && sig[1] == 'd'.code.toByte() -> false
            else -> return null
        }
        if (!sig.copyOfRange(2, 10).contentEquals(publicKey.keyId)) return null

        val trustedPrefix = "trusted comment: "
        if (!lines[2].startsWith(trustedPrefix)) return null
        val trustedComment = lines[2].removePrefix(trustedPrefix).toByteArray(Charsets.UTF_8)
        val globalSig = runCatching { Base64.getDecoder().decode(lines[3].trim()) }.getOrNull() ?: return null
        if (globalSig.size != 64) return null
        return ParsedSignature(prehashed, sig.copyOfRange(10, 74), trustedComment, globalSig)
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
