package app.morpheus.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vectors made with PyNaCl and hashlib.blake2b in minisign's prehashed ("ED") format. */
class MinisignTest {
    private val pub = "untrusted comment: minisign public key 0807060504030201\n" +
        "RWQBAgMEBQYHCAOhB7/zzhC+HXDdGOdLwJln5NYwm6UNXx3chmQSVTG4"
    private val data = """{"versionCode":2,"versionName":"0.1.0"}""".toByteArray()
    private val sig = "untrusted comment: signature from minisign secret key\n" +
        "RUQBAgMEBQYHCB32fuspfVNB95C5AnUWbCGGs8zAJCPmAE0qEl0sB53yvmCcojQpMJJPN+5LiDlrmhfGSbc7mmn/oWeL2sGa+AM=\n" +
        "trusted comment: timestamp:1765100000\tfile:update.json\thashed\n" +
        "IT3gU9hbydR/2ksEiqsRR5dqoAeOfjzynxskwE6KlxGu5BqtdfAbfL31xilMJ/OCPdN3rNq8qTiJbaGJx+MfDA==\n"

    private val key get() = assertNotNull(Minisign.parsePublicKey(pub)).let { Minisign.parsePublicKey(pub)!! }

    @Test fun validSignatureVerifies() = assertTrue(Minisign.verify(key, data, sig))

    @Test fun changedDataFails() =
        assertFalse(Minisign.verify(key, """{"versionCode":3,"versionName":"0.1.0"}""".toByteArray(), sig))

    @Test fun changedTrustedCommentFails() =
        assertFalse(Minisign.verify(key, data, sig.replace("timestamp:1765100000", "timestamp:1765100001")))

    @Test fun otherKeyIdFails() {
        val other = Minisign.parsePublicKey("RWQJAgMEBQYHCAOhB7/zzhC+HXDdGOdLwJln5NYwm6UNXx3chmQSVTG4")!!
        assertFalse(Minisign.verify(other, data, sig))
    }

    @Test fun fileVerifiesInAStream() {
        val f = java.io.File.createTempFile("minisign", ".json").apply { writeBytes(data); deleteOnExit() }
        assertTrue(Minisign.verifyFile(key, f, sig))
        f.appendBytes(byteArrayOf(0))
        assertFalse(Minisign.verifyFile(key, f, sig))
    }

    @Test fun emptyKeyIsRejected() = assertNull(Minisign.parsePublicKey(""))
}
