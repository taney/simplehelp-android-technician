package com.heartpressed.simplehelptech.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SHWBDecoderTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    @Test
    fun decodeSingleTileBigEndian() {
        val encoded = SHWBDecoder.encodeSingle(x = 128, y = 256, png = png)
        assertEquals(0x53, encoded[0].toInt() and 0xFF)
        assertEquals(0x48, encoded[1].toInt() and 0xFF)
        assertEquals(0x57, encoded[2].toInt() and 0xFF)
        assertEquals(0x42, encoded[3].toInt() and 0xFF)
        val frame = SHWBDecoder.decode(encoded)
        assertEquals(2, frame.outerPlane)
        assertEquals(1, frame.innerPlane)
        assertEquals(1, frame.tiles.size)
        assertEquals(196631, frame.tiles[0].type)
        assertEquals(128, frame.tiles[0].x)
        assertEquals(256, frame.tiles[0].y)
        assertArrayEquals(png, frame.tiles[0].pngData)
    }

    @Test
    fun decodeBatchAndRejectTrailingBytes() {
        val tiles = listOf(
            ScreenTile(196631, 0, 0, png),
            ScreenTile(196631, 128, 64, png + byteArrayOf(1, 2, 3)),
        )
        val encoded = SHWBDecoder.encodeBatch(tiles = tiles)
        val frame = SHWBDecoder.decode(encoded)
        assertEquals(2, frame.tiles.size)
        assertEquals(128, frame.tiles[1].x)
        assertEquals(64, frame.tiles[1].y)

        val trailing = encoded + byteArrayOf(0x00)
        try {
            SHWBDecoder.decode(trailing)
            throw AssertionError("expected trailing bytes error")
        } catch (error: SHWBDecoderError) {
            assertTrue(error is SHWBDecoderError.TrailingBytes)
        }
    }

    @Test
    fun rejectsBadMagicVersionAndTruncation() {
        val encoded = SHWBDecoder.encodeSingle(x = 1, y = 2, png = png)
        val badMagic = encoded.copyOf()
        badMagic[0] = 0
        expect(SHWBDecoderError.BadMagic) { SHWBDecoder.decode(badMagic) }

        val badVersion = encoded.copyOf()
        badVersion[7] = 9
        expect(SHWBDecoderError.UnsupportedVersion) { SHWBDecoder.decode(badVersion) }

        expect(SHWBDecoderError.TooShort) { SHWBDecoder.decode(byteArrayOf(1, 2, 3)) }
        expect(SHWBDecoderError.Truncated) { SHWBDecoder.decode(encoded.copyOf(encoded.size - 2)) }
    }

    private fun expect(expected: SHWBDecoderError, block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected $expected")
        } catch (error: SHWBDecoderError) {
            assertEquals(expected::class, error::class)
        }
    }
}
