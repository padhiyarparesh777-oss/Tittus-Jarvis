package com.tittu.jarvis.control

import com.tittu.jarvis.ai.AiAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandRouterTest {

    @Test
    fun `torch commands map accurately`() {
        assertEquals(AiAction("torch_on"), CommandRouter.parseOffline("torch on"))
        assertEquals(AiAction("torch_off"), CommandRouter.parseOffline("flashlight off"))
        assertEquals(AiAction("torch_off"), CommandRouter.parseOffline("light bujha do"))
        assertEquals(AiAction("torch_on"), CommandRouter.parseOffline("light jalao"))
    }

    @Test
    fun `timer parses hours minutes and seconds to total seconds`() {
        assertEquals(AiAction("set_timer", "600"), CommandRouter.parseOffline("10 minute timer"))
        assertEquals(AiAction("set_timer", "30"), CommandRouter.parseOffline("30 second timer"))
        assertEquals(AiAction("set_timer", "90"), CommandRouter.parseOffline("1 min 30 sec timer"))
        assertEquals(AiAction("set_timer", "300"), CommandRouter.parseOffline("5 ka timer lagao"))
    }

    @Test
    fun `alarm parses 12h hinglish meridiem and minutes`() {
        assertEquals(AiAction("set_alarm", "17:30"), CommandRouter.parseOffline("shaam 5:30 baje alarm lagao"))
        assertEquals(AiAction("set_alarm", "06:00"), CommandRouter.parseOffline("subah 6 baje alarm"))
        assertEquals(AiAction("set_alarm", "00:15"), CommandRouter.parseOffline("12:15 am alarm"))
    }

    @Test
    fun `date and time commands match without regex bug`() {
        assertEquals(AiAction("date_now"), CommandRouter.parseOffline("what is the date today"))
        assertEquals(AiAction("date_now"), CommandRouter.parseOffline("aaj ki date"))
        assertEquals(AiAction("time_now"), CommandRouter.parseOffline("kitne baje hain"))
    }

    @Test
    fun `lock does not trigger on clock app or unlock`() {
        assertEquals(AiAction("lock_screen"), CommandRouter.parseOffline("lock karo"))
        assertEquals(AiAction("open_app", "clock"), CommandRouter.parseOffline("clock app kholo"))
        assertNull(CommandRouter.parseOffline("unlock phone"))
    }

    @Test
    fun `sms and whatsapp extract target and message cleanly`() {
        assertEquals(
            AiAction("sms", "papa|ghar aa raha hoon"),
            CommandRouter.parseOffline("papa ko message bata do ki ghar aa raha hoon")
        )
        assertEquals(
            AiAction("sms", "mummy|hello there"),
            CommandRouter.parseOffline("send message to mummy saying hello there")
        )
        assertEquals(
            AiAction("whatsapp", "rahul|on my way"),
            CommandRouter.parseOffline("whatsapp pe rahul ko message bhejo ki on my way")
        )
    }

    @Test
    fun `conversational questions fall through to AI`() {
        assertNull(CommandRouter.parseOffline("what does this error message mean"))
        assertNull(CommandRouter.parseOffline("open source software kya hai"))
        assertNull(CommandRouter.parseOffline("tell me a joke"))
    }

    @Test
    fun `calls, brightness percentage, media, and apps route properly`() {
        assertEquals(AiAction("call", "mummy"), CommandRouter.parseOffline("mummy ko call lagao"))
        assertEquals(AiAction("call", "rahul"), CommandRouter.parseOffline("call lagao rahul ko"))
        assertEquals(AiAction("call", "papa"), CommandRouter.parseOffline("papa par phone lagao"))
        assertEquals(AiAction("call", "9876543210"), CommandRouter.parseOffline("call 9876543210"))
        assertEquals(AiAction("brightness_set", "70"), CommandRouter.parseOffline("brightness 70%"))
        assertEquals(AiAction("media_next"), CommandRouter.parseOffline("agla gaana"))
        assertEquals(AiAction("open_app", "whatsapp"), CommandRouter.parseOffline("whatsapp kholo"))
    }
}
