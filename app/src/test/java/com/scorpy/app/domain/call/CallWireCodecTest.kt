package com.scorpy.app.domain.call

import com.scorpy.app.domain.chat.ChatWireCodec
import com.scorpy.app.domain.chat.ChatWireMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallWireCodecTest {

    private val callId = "a".repeat(32)

    @Test
    fun `all call signals round trip`() {
        val messages = listOf(
            CallWireMessage.Invite(callId),
            CallWireMessage.Accept(callId),
            CallWireMessage.Reject(callId),
            CallWireMessage.Busy(callId),
            CallWireMessage.End(callId),
        )

        messages.forEach { message ->
            assertEquals(message, CallWireCodec.decode(CallWireCodec.encode(message)))
        }
    }

    @Test
    fun `malformed call signals are ignored`() {
        assertNull(CallWireCodec.decode("".encodeToByteArray()))
        assertNull(CallWireCodec.decode("scorpy:v1|call_invite|short".encodeToByteArray()))
        assertNull(CallWireCodec.decode("scorpy:v1|call_invite|$callId|extra".encodeToByteArray()))
        assertNull(CallWireCodec.decode("scorpy:v2|call_invite|$callId".encodeToByteArray()))
        assertNull(CallWireCodec.decode("scorpy:v1|call_unknown|$callId".encodeToByteArray()))
        assertNull(CallWireCodec.decode("scorpy:v1|call_invite|bad id with spaces".encodeToByteArray()))
    }

    @Test
    fun `chat and call codecs ignore each other's messages`() {
        assertNull(ChatWireCodec.decode(CallWireCodec.encode(CallWireMessage.Invite(callId))))
        assertNull(ChatWireCodec.decode(CallWireCodec.encode(CallWireMessage.End(callId))))
        assertNull(CallWireCodec.decode(ChatWireCodec.encode(ChatWireMessage.Ack("msg-00000001"))))
        assertNull(CallWireCodec.decode(ChatWireCodec.encode(ChatWireMessage.Hello("device-12345678", "Ann", 0xFFD97706.toInt()))))
    }
}
