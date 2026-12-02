package app.myoza.sync

import app.myoza.domain.MyozaWireJson
import app.myoza.domain.compat.decodeLenient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

/** Phone and watch are updated separately, so each must read the other's messages across versions. */
class WearCompatTest {
    private val base = TodayPayload(date = "2026-12-02", isRestDay = true, generatedAt = 1L)

    @Test fun payloadFromAnOlderPhoneHasNoVersionAndStillLoads() {
        val old = MyozaWireJson.encodeToJsonElement(TodayPayload.serializer(), base).jsonObject - "phone"
        val p = MyozaWireJson.decodeLenient(TodayPayload.serializer(), JsonObject(old).toString())
        assertNull(p.phone)
        assertTrue(p.isRestDay)
    }

    @Test fun payloadFromANewerPhoneWithUnknownPartsStillLoads() {
        val newer = MyozaWireJson.encodeToJsonElement(TodayPayload.serializer(), base.copy(phone = PeerInfo(protocol = 3, minPeerProtocol = 1, build = 40))).jsonObject +
            ("somethingNew" to JsonPrimitive(true))
        val p = MyozaWireJson.decodeLenient(TodayPayload.serializer(), JsonObject(newer).toString())
        assertEquals(40, p.phone?.build)
        assertFalse("a newer phone that still supports us needs no watch update", p.phone!!.requiresUpdateOfMe())
    }

    @Test fun updateDirectionIsReportedCorrectly() {
        assertTrue(PeerInfo(protocol = 9, minPeerProtocol = WearPaths.PROTOCOL_VERSION + 1).requiresUpdateOfMe())
        assertFalse(PeerInfo(protocol = 9, minPeerProtocol = WearPaths.PROTOCOL_VERSION).requiresUpdateOfMe())
        assertTrue(PeerInfo(protocol = WearPaths.MIN_PEER_PROTOCOL - 1).requiresUpdateOfPeer())
        assertFalse(PeerInfo().requiresUpdateOfPeer())
    }

    @Test fun emptyPingFromAnOlderWatchMeansProtocolOne() {
        val info = runCatching { MyozaWireJson.decodeLenient(PeerInfo.serializer(), "") }.getOrDefault(PeerInfo())
        assertEquals(1, info.protocol)
        assertFalse(info.requiresUpdateOfPeer())
    }
}
