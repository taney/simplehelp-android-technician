package com.heartpressed.simplehelptech.protocol

data class ScreenTile(
    val type: Int,
    val x: Int,
    val y: Int,
    val pngData: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScreenTile) return false
        return type == other.type && x == other.x && y == other.y && pngData.contentEquals(other.pngData)
    }

    override fun hashCode(): Int {
        var result = type
        result = 31 * result + x
        result = 31 * result + y
        result = 31 * result + pngData.contentHashCode()
        return result
    }
}

data class SHWBFrame(
    val outerPlane: Int,
    val innerPlane: Int,
    val tiles: List<ScreenTile>,
)

sealed class SHWBDecoderError(message: String) : Exception(message) {
    data object TooShort : SHWBDecoderError("tooShort")
    data object BadMagic : SHWBDecoderError("badMagic")
    data object UnsupportedVersion : SHWBDecoderError("unsupportedVersion")
    data object UnsupportedKind : SHWBDecoderError("unsupportedKind")
    data object Truncated : SHWBDecoderError("truncated")
    data object TrailingBytes : SHWBDecoderError("trailingBytes")
    data object InvalidLength : SHWBDecoderError("invalidLength")
}

object SHWBDecoder {
    const val magic: Int = 0x53485742
    const val version: Int = 1
    const val kindSingle: Int = 1
    const val kindBatch: Int = 2

    fun decode(data: ByteArray): SHWBFrame {
        if (data.size < 12) throw SHWBDecoderError.TooShort
        val magic = int32(data, 0)
        val version = int32(data, 4)
        val kind = int32(data, 8)
        if (magic != this.magic) throw SHWBDecoderError.BadMagic
        if (version != this.version) throw SHWBDecoderError.UnsupportedVersion
        return when (kind) {
            kindSingle -> decodeSingle(data)
            kindBatch -> decodeBatch(data)
            else -> throw SHWBDecoderError.UnsupportedKind
        }
    }

    private fun decodeSingle(data: ByteArray): SHWBFrame {
        if (data.size < 36) throw SHWBDecoderError.TooShort
        val outer = int32(data, 12)
        val inner = int32(data, 16)
        val type = int32(data, 20)
        val x = int32(data, 24)
        val y = int32(data, 28)
        val length = int32(data, 32)
        if (length < 0) throw SHWBDecoderError.InvalidLength
        if (data.size < 36 + length) throw SHWBDecoderError.Truncated
        val png = data.copyOfRange(36, 36 + length)
        return SHWBFrame(
            outerPlane = outer,
            innerPlane = inner,
            tiles = listOf(ScreenTile(type = type, x = x, y = y, pngData = png)),
        )
    }

    private fun decodeBatch(data: ByteArray): SHWBFrame {
        if (data.size < 24) throw SHWBDecoderError.TooShort
        val outer = int32(data, 12)
        val inner = int32(data, 16)
        val count = int32(data, 20)
        if (count < 0) throw SHWBDecoderError.InvalidLength
        var offset = 24
        val tiles = ArrayList<ScreenTile>(count)
        repeat(count) {
            if (offset + 16 > data.size) throw SHWBDecoderError.Truncated
            val type = int32(data, offset)
            val x = int32(data, offset + 4)
            val y = int32(data, offset + 8)
            val length = int32(data, offset + 12)
            offset += 16
            if (length < 0) throw SHWBDecoderError.InvalidLength
            if (offset + length > data.size) throw SHWBDecoderError.Truncated
            val png = data.copyOfRange(offset, offset + length)
            tiles.add(ScreenTile(type = type, x = x, y = y, pngData = png))
            offset += length
        }
        if (offset != data.size) throw SHWBDecoderError.TrailingBytes
        return SHWBFrame(outerPlane = outer, innerPlane = inner, tiles = tiles)
    }

    fun int32(data: ByteArray, offset: Int): Int {
        if (offset + 4 > data.size) throw SHWBDecoderError.Truncated
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    fun encodeSingle(
        outerPlane: Int = 2,
        innerPlane: Int = 1,
        type: Int = 196631,
        x: Int,
        y: Int,
        png: ByteArray,
    ): ByteArray {
        val out = ByteArray(36 + png.size)
        writeInt32(out, 0, magic)
        writeInt32(out, 4, version)
        writeInt32(out, 8, kindSingle)
        writeInt32(out, 12, outerPlane)
        writeInt32(out, 16, innerPlane)
        writeInt32(out, 20, type)
        writeInt32(out, 24, x)
        writeInt32(out, 28, y)
        writeInt32(out, 32, png.size)
        System.arraycopy(png, 0, out, 36, png.size)
        return out
    }

    fun encodeBatch(
        outerPlane: Int = 2,
        innerPlane: Int = 1,
        tiles: List<ScreenTile>,
    ): ByteArray {
        var size = 24
        tiles.forEach { size += 16 + it.pngData.size }
        val out = ByteArray(size)
        writeInt32(out, 0, magic)
        writeInt32(out, 4, version)
        writeInt32(out, 8, kindBatch)
        writeInt32(out, 12, outerPlane)
        writeInt32(out, 16, innerPlane)
        writeInt32(out, 20, tiles.size)
        var offset = 24
        for (tile in tiles) {
            writeInt32(out, offset, tile.type)
            writeInt32(out, offset + 4, tile.x)
            writeInt32(out, offset + 8, tile.y)
            writeInt32(out, offset + 12, tile.pngData.size)
            offset += 16
            System.arraycopy(tile.pngData, 0, out, offset, tile.pngData.size)
            offset += tile.pngData.size
        }
        return out
    }

    private fun writeInt32(out: ByteArray, offset: Int, value: Int) {
        out[offset] = ((value ushr 24) and 0xFF).toByte()
        out[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        out[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        out[offset + 3] = (value and 0xFF).toByte()
    }
}
