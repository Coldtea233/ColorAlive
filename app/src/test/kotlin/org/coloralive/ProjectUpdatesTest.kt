package org.coloralive

import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.MessageDigest

class ProjectUpdatesTest {
    private val expectedSha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test fun acceptsCompleteDownload() {
        ProjectUpdates.verifyDownload(3L, 3L, sha256("abc"), expectedSha256)
    }

    @Test fun rejectsTruncatedDownloadWithoutDigestMetadata() {
        assertThrows(ProjectUpdates.InvalidDownload::class.java) {
            ProjectUpdates.verifyDownload(2L, 3L, sha256("ab"), null)
        }
    }

    @Test fun rejectsModifiedDownloadWithCorrectSize() {
        assertThrows(ProjectUpdates.InvalidDownload::class.java) {
            ProjectUpdates.verifyDownload(3L, 3L, sha256("abd"), expectedSha256)
        }
    }

    private fun sha256(text: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
}
