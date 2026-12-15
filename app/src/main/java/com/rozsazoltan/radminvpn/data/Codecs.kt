package com.rozsazoltan.radminvpn.data

import com.rozsazoltan.radminvpn.engine.Identity
import com.rozsazoltan.radminvpn.engine.Ip
import com.rozsazoltan.radminvpn.engine.hexToBytes
import com.rozsazoltan.radminvpn.engine.toHex
import com.rozsazoltan.radminvpn.model.AppSettings
import org.json.JSONArray
import org.json.JSONObject

/** JSON forms of persisted data. Passwords are never part of any codec. */
object Codecs {
    fun encodeIdentity(id: Identity): String = JSONObject()
        .put("format", "radminvpn-identity-v1")
        .put("rid", java.lang.Long.toUnsignedString(id.rid))
        .put("vip", Ip.format(id.vip))
        .put("node_name", id.nodeName)
        .put("address", id.address.toHex())
        .put("credential", id.credential.toHex())
        .put("server_address", id.serverAddress)
        .toString()

    fun decodeIdentity(text: String): Identity {
        val o = JSONObject(text)
        require(o.optString("format", "radminvpn-identity-v1") == "radminvpn-identity-v1") { "unsupported identity format" }
        return Identity(
            java.lang.Long.parseUnsignedLong(o.get("rid").toString()),
            Ip.parse(o.getString("vip")),
            o.getString("node_name"),
            hexToBytes(o.getString("address")),
            hexToBytes(o.getString("credential")),
            o.getString("server_address"),
        )
    }

    fun encodeSettings(s: AppSettings): String = JSONObject()
        .put("language", s.language)
        .put("auto_connect", s.autoConnect)
        .put("auto_reconnect", s.autoReconnect)
        .put("reconnect_attempts", s.reconnectAttempts)
        .put("reconnect_base_delay_seconds", s.reconnectBaseDelaySeconds)
        .put("node_name", s.nodeName)
        .put("force_relay", s.forceRelay)
        .put("start_on_boot", s.startOnBoot)
        .put("update_channel", s.updateChannel)
        .toString()

    fun encodePinnedNetworks(ids: Set<String>): String = JSONArray(ids.sorted()).toString()

    fun decodePinnedNetworks(text: String): Set<String> {
        val array = JSONArray(text)
        return buildSet {
            for (i in 0 until array.length()) {
                val id = array.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
    }

    fun decodeSettings(text: String): AppSettings {
        val o = JSONObject(text)
        val d = AppSettings()
        return AppSettings(
            language = o.optString("language", d.language),
            autoConnect = o.optBoolean("auto_connect", d.autoConnect),
            autoReconnect = o.optBoolean("auto_reconnect", d.autoReconnect),
            reconnectAttempts = o.optInt("reconnect_attempts", d.reconnectAttempts),
            reconnectBaseDelaySeconds = o.optInt("reconnect_base_delay_seconds", d.reconnectBaseDelaySeconds),
            nodeName = o.optString("node_name", d.nodeName),
            forceRelay = o.optBoolean("force_relay", d.forceRelay),
            startOnBoot = o.optBoolean("start_on_boot", d.startOnBoot),
            updateChannel = o.optString("update_channel", d.updateChannel),
        ).normalized()
    }
}
