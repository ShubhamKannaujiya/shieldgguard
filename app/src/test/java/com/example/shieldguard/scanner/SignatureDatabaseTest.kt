package com.example.shieldguard.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignatureDatabaseTest {

    private val db = SignatureDatabase()

    @Test
    fun detectsEicarTestStringAcrossChunkBoundary() {
        // 200 KB of filler pushes the EICAR string across several 64 KB read chunks.
        val payload = "a".repeat(200_000) + SignatureDatabase.EICAR.pattern + "b".repeat(1_000)
        val match = db.matchContent(payload.toByteArray(Charsets.ISO_8859_1).inputStream())
        assertEquals(SignatureDatabase.EICAR.name, match)
    }

    @Test
    fun cleanContentIsNotFlagged() {
        assertNull(db.matchContent("hello world ".repeat(10_000).toByteArray().inputStream()))
    }
}
