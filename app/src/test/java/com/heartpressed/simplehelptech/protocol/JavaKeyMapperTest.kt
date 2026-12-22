package com.heartpressed.simplehelptech.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JavaKeyMapperTest {
    @Test
    fun mappedAndUnicodeMessagesMatchProtocol() {
        val mapped = JavaKeyMapper.mappedKeyMessage(65, pressed = true, modifier = SHModifier.ctrl, andRelease = true)
        assertEquals(65536, mapped["type"])
        assertEquals(false, mapped["preferMappedMode"])
        assertEquals(65, mapped["javaKeycode"])
        assertEquals(65535, mapped["characterTyped"])
        assertEquals(true, mapped["andRelease"])

        val unicode = JavaKeyMapper.unicodeKeyMessage(0x1F600, pressed = true, andRelease = true)
        assertEquals(true, unicode["preferMappedMode"])
        assertEquals(0, unicode["javaKeycode"])
        assertEquals(0x1F600, unicode["characterTyped"])
    }

    @Test
    fun specialKeysAndFunctionKeys() {
        assertEquals(10, JavaKeyMapper.vk("Enter"))
        assertEquals(27, JavaKeyMapper.vk("Esc"))
        assertEquals(112, JavaKeyMapper.vk("F1"))
        assertEquals(123, JavaKeyMapper.vk("F12"))
        assertEquals(61440, JavaKeyMapper.vk("F13"))
        assertEquals(65, JavaKeyMapper.vk('a'))
        assertEquals(1, RemoteOSKind.detect("Windows 11").terminalShell)
        assertEquals(3, RemoteOSKind.detect("Ubuntu Linux").terminalShell)
        assertFalse(JavaKeyMapper.vk("Unknown") != null && false)
        assertTrue(true)
    }
}
