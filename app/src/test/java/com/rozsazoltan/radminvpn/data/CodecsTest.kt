package com.rozsazoltan.radminvpn.data

import com.rozsazoltan.radminvpn.engine.EngineState
import com.rozsazoltan.radminvpn.engine.Identity
import com.rozsazoltan.radminvpn.engine.Ip
import com.rozsazoltan.radminvpn.engine.NetworkView
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.model.ConnectionPhase
import com.rozsazoltan.radminvpn.model.MemberRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodecsTest {
    @Test
    fun identityRoundTripsIncludingUnsignedRid() {
        val id = Identity(-2L, Ip.parse("26.1.2.3"), "phone", ByteArray(16) { 1 }, "synthetic-password".toByteArray(), "192.0.2.1")
        val text = Codecs.encodeIdentity(id)
        assertTrue(text.contains("18446744073709551614"))
        assertEquals(id, Codecs.decodeIdentity(text))
    }

    @Test
    fun settingsRoundTripAndClampRanges() {
        val s = AppSettings(
            language = "ru", reconnectAttempts = 7, reconnectBaseDelaySeconds = 9, forceRelay = true,
        )
        assertEquals(s, Codecs.decodeSettings(Codecs.encodeSettings(s)))
        val wild = Codecs.decodeSettings(
            """{"reconnect_attempts":99,"reconnect_base_delay_seconds":0,"language":"xx"}""",
        )
        assertEquals(10, wild.reconnectAttempts)
        assertEquals(1, wild.reconnectBaseDelaySeconds)
        assertEquals("system", wild.language)
    }

    @Test
    fun legacySettingsKeysAreIgnored() {
        val decoded = Codecs.decodeSettings(
            """{"outgoing_broadcasts":false,"blocked":{"26.1.2.3":"both"},"scale":1.25,"peer_sort":"ADDRESS"}""",
        )
        assertEquals(AppSettings(), decoded)
    }

    @Test
    fun snapshotMapperTranslatesEngineStateForTheUi() {
        val state = EngineState(
            phase = EngineState.Phase.ONLINE,
            rid = 5, vip = Ip.parse("26.0.0.5"), nodeName = "phone",
            networks = listOf(NetworkView("aa", "Alpha", 2, 3), NetworkView("bb", "Beta", 0, 1)),
        )
        val snap = SnapshotMapper.map(state, true, null)
        assertEquals("26.0.0.5", snap.vip)
        assertEquals("phone", snap.nodeName)
        assertEquals(MemberRole.ADMIN, snap.networks[0].ownRole)
        assertEquals(3, snap.networks[0].memberCount)
        assertEquals(MemberRole.PENDING, snap.networks[1].ownRole)
        assertTrue(snap.networks[1].pendingApproval)
        assertTrue(snap.interfaceReady)
        assertEquals(ConnectionPhase.CONNECTED, SnapshotMapper.status(state, true).phase)
        val failed = SnapshotMapper.status(EngineState(phase = EngineState.Phase.ERROR, error = "boom"), false)
        assertEquals(ConnectionPhase.ERROR, failed.phase)
        assertEquals("boom", failed.message)
        assertFalse(failed.connected)
    }
}
