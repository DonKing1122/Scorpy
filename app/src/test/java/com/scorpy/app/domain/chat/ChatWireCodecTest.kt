package com.scorpy.app.domain.chat

import com.scorpy.app.domain.model.AvatarPalette
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatWireCodecTest {

    private val color = AvatarPalette.COLORS[3]

    @Test
    fun `hello round trip keeps device id, nickname and color`() {
        val message = ChatWireMessage.Hello("device-12345678", "Скорпион", color)

        val decoded = ChatWireCodec.decode(ChatWireCodec.encode(message))

        assertEquals(message, decoded)
    }

    @Test
    fun `text round trip keeps unicode, separators and new lines`() {
        val text = "Привет | мир 😀\nвторая строка"
        val message = ChatWireMessage.Text("msg-00000001", 1_700_000_000_000L, text)

        val decoded = ChatWireCodec.decode(ChatWireCodec.encode(message))

        assertEquals(message, decoded)
    }

    @Test
    fun `ack round trip keeps the message id`() {
        val message = ChatWireMessage.Ack("msg-00000001")

        val decoded = ChatWireCodec.decode(ChatWireCodec.encode(message))

        assertEquals(message, decoded)
    }

    @Test
    fun `malformed payloads are ignored`() {
        assertNull(ChatWireCodec.decode("".encodeToByteArray()))
        assertNull(ChatWireCodec.decode("hello".encodeToByteArray()))
        assertNull(ChatWireCodec.decode("scorpy:v2|ack|msg-00000001".encodeToByteArray()))
        assertNull(ChatWireCodec.decode("scorpy:v1|unknown|msg-00000001".encodeToByteArray()))
        assertNull(ChatWireCodec.decode("scorpy:v1|ack|short".encodeToByteArray()))
        assertNull(ChatWireCodec.decode("scorpy:v1|text|msg-00000001|not-a-time|SGk".encodeToByteArray()))
        assertNull(ChatWireCodec.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00)))
    }

    @Test
    fun `blank and too long text are rejected`() {
        val blank = ChatWireCodec.encodeToString(ChatWireMessage.Text("msg-00000001", 1000L, ""))
        val tooLong = ChatWireCodec.encodeToString(
            ChatWireMessage.Text("msg-00000001", 1000L, "a".repeat(MAX_MESSAGE_LENGTH + 1)),
        )

        assertNull(ChatWireCodec.decode(blank))
        assertNull(ChatWireCodec.decode(tooLong))
    }

    @Test
    fun `hello with an unknown color falls back to the default color`() {
        val nickname = "Bob".toByteArray(StandardCharsets.UTF_8)
        val encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(nickname)
        val raw = "scorpy:v1|hello|device-12345678|$encoded|12345678"

        val decoded = ChatWireCodec.decode(raw)

        assertEquals(ChatWireMessage.Hello("device-12345678", "Bob", AvatarPalette.DEFAULT_COLOR), decoded)
    }

    @Test
    fun `hello without a nickname falls back to the app name`() {
        val message = ChatWireMessage.Hello("device-12345678", "   ", color)

        val decoded = ChatWireCodec.decode(ChatWireCodec.encodeToString(message))

        assertTrue(decoded is ChatWireMessage.Hello)
        assertEquals("Scorpy", (decoded as ChatWireMessage.Hello).nickname)
    }
}
