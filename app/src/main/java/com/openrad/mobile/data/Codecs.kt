package com.openrad.mobile.data

import com.openrad.mobile.engine.Identity
import com.openrad.mobile.engine.Ip
import com.openrad.mobile.engine.hexToBytes
import com.openrad.mobile.engine.toHex
import com.openrad.mobile.model.AppSettings
import org.json.JSONObject

/** JSON forms of persisted data. Passwords are never part of any codec. */
object Codecs {
    fun encodeIdentity(id: Identity): String = JSONObject()
        .put("format", "openrad-identity-v1")
        .put("rid", java.lang.Long.toUnsignedString(id.rid))
        .put("vip", Ip.format(id.vip))
        .put("node_name", id.nodeName)
        .put("address", id.address.toHex())
        .put("credential", id.credential.toHex())
        .put("server_address", id.serverAddress)
        .toString()

    fun decodeIdentity(text: String): Identity {
        val o = JSONObject(text)
        require(o.optString("format", "openrad-identity-v1") == "openrad-identity-v1") { "unsupported identity format" }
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
        .toString()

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
        ).normalized()
    }
}
