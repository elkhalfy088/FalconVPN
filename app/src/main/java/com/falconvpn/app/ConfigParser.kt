package com.falconvpn.app

import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.URI

/**
 * Parses VMess / VLESS / Trojan share links into Xray JSON config.
 */
object ConfigParser {

    data class ParseResult(val name: String, val json: String)

    fun parse(link: String): ParseResult {
        val trimmed = link.trim()
        return when {
            trimmed.startsWith("vmess://")  -> parseVmess(trimmed)
            trimmed.startsWith("vless://")  -> parseVless(trimmed)
            trimmed.startsWith("trojan://") -> parseTrojan(trimmed)
            else -> throw IllegalArgumentException("رابط غير مدعوم. يجب أن يبدأ بـ vmess:// أو vless:// أو trojan://")
        }
    }

    // ── VMess ────────────────────────────────────────────────────────────────

    private fun parseVmess(link: String): ParseResult {
        val b64 = link.removePrefix("vmess://")
        val json = String(Base64.decode(b64, Base64.DEFAULT or Base64.NO_WRAP or Base64.URL_SAFE))
        val obj  = Gson().fromJson(json, JsonObject::class.java)

        val add  = obj.get("add")?.asString  ?: throw IllegalArgumentException("VMess: missing add")
        val port = obj.get("port")?.asString?.toIntOrNull() ?: throw IllegalArgumentException("VMess: missing port")
        val id   = obj.get("id")?.asString   ?: throw IllegalArgumentException("VMess: missing id")
        val net  = obj.get("net")?.asString  ?: "tcp"
        val tls  = obj.get("tls")?.asString  ?: ""
        val path = obj.get("path")?.asString ?: ""
        val host = obj.get("host")?.asString ?: ""
        val sni  = obj.get("sni")?.asString  ?: host
        val alterId = obj.get("aid")?.asString?.toIntOrNull() ?: 0
        val ps   = obj.get("ps")?.asString   ?: add

        val config = buildXrayConfig(
            protocol = "vmess",
            address  = add,
            port     = port,
            vmessId  = id,
            alterId  = alterId,
            network  = net,
            tlsType  = if (tls == "tls") "tls" else "none",
            path     = path,
            host     = host,
            sni      = sni
        )
        return ParseResult(ps, config)
    }

    // ── VLESS ─────────────────────────────────────────────────────────────────

    private fun parseVless(link: String): ParseResult {
        // vless://uuid@host:port?type=...&security=...&sni=...&path=...#name
        val uri = URI(link)
        val id      = uri.userInfo ?: throw IllegalArgumentException("VLESS: missing uuid")
        val address = uri.host     ?: throw IllegalArgumentException("VLESS: missing host")
        val port    = if (uri.port > 0) uri.port else 443
        val name    = if (uri.fragment != null) java.net.URLDecoder.decode(uri.fragment, "UTF-8") else address

        val params  = parseQuery(uri.rawQuery)
        val network  = params["type"]     ?: "tcp"
        val security = params["security"] ?: "none"
        val sni      = params["sni"]      ?: params["peer"] ?: ""
        val path     = params["path"]?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: ""
        val host     = params["host"]     ?: ""
        val flow     = params["flow"]     ?: ""

        val config = buildXrayConfig(
            protocol = "vless",
            address  = address,
            port     = port,
            vlessId  = id,
            flow     = flow,
            network  = network,
            tlsType  = security,
            path     = path,
            host     = host,
            sni      = sni
        )
        return ParseResult(name, config)
    }

    // ── Trojan ────────────────────────────────────────────────────────────────

    private fun parseTrojan(link: String): ParseResult {
        val uri      = URI(link)
        val password = uri.userInfo ?: throw IllegalArgumentException("Trojan: missing password")
        val address  = uri.host     ?: throw IllegalArgumentException("Trojan: missing host")
        val port     = if (uri.port > 0) uri.port else 443
        val name     = if (uri.fragment != null) java.net.URLDecoder.decode(uri.fragment, "UTF-8") else address

        val params   = parseQuery(uri.rawQuery)
        val sni      = params["sni"] ?: params["peer"] ?: ""
        val network  = params["type"] ?: "tcp"

        val config = buildTrojanConfig(address, port, password, sni, network)
        return ParseResult(name, config)
    }

    // ── Xray JSON builders ────────────────────────────────────────────────────

    private fun buildXrayConfig(
        protocol: String,
        address:  String,
        port:     Int,
        vmessId:  String  = "",
        vlessId:  String  = "",
        alterId:  Int     = 0,
        flow:     String  = "",
        network:  String  = "tcp",
        tlsType:  String  = "none",
        path:     String  = "",
        host:     String  = "",
        sni:      String  = ""
    ): String {
        val userObj = if (protocol == "vmess") {
            """{
                "id": "$vmessId",
                "alterId": $alterId,
                "security": "auto"
            }"""
        } else {
            val flowPart = if (flow.isNotEmpty()) """, "flow": "$flow"""" else ""
            """{
                "id": "$vlessId",
                "encryption": "none"$flowPart
            }"""
        }

        val streamSettings = buildStreamSettings(network, tlsType, path, host, sni)

        return """{
  "log": { "loglevel": "warning" },
  "inbounds": [
    {
      "tag": "socks",
      "port": 10808,
      "listen": "127.0.0.1",
      "protocol": "socks",
      "sniffing": { "enabled": true, "destOverride": ["http", "tls", "fakedns"] },
      "settings": { "auth": "noauth", "udp": true }
    },
    {
      "tag": "http",
      "port": 10809,
      "listen": "127.0.0.1",
      "protocol": "http",
      "sniffing": { "enabled": true, "destOverride": ["http", "tls", "fakedns"] },
      "settings": {}
    }
  ],
  "outbounds": [
    {
      "tag": "proxy",
      "protocol": "$protocol",
      "settings": {
        "vnext": [
          {
            "address": "$address",
            "port": $port,
            "users": [ $userObj ]
          }
        ]
      },
      "streamSettings": $streamSettings,
      "mux": { "enabled": false }
    },
    { "tag": "direct", "protocol": "freedom", "settings": {} },
    { "tag": "block",  "protocol": "blackhole", "settings": { "response": { "type": "http" } } }
  ],
  "routing": {
    "domainStrategy": "IPIfNonMatch",
    "rules": [
      { "type": "field", "ip": ["geoip:private"], "outboundTag": "direct" }
    ]
  }
}"""
    }

    private fun buildTrojanConfig(
        address:  String,
        port:     Int,
        password: String,
        sni:      String,
        network:  String
    ): String {
        val streamSettings = buildStreamSettings(network, "tls", "", "", sni)
        return """{
  "log": { "loglevel": "warning" },
  "inbounds": [
    {
      "tag": "socks",
      "port": 10808,
      "listen": "127.0.0.1",
      "protocol": "socks",
      "sniffing": { "enabled": true, "destOverride": ["http", "tls", "fakedns"] },
      "settings": { "auth": "noauth", "udp": true }
    },
    {
      "tag": "http",
      "port": 10809,
      "listen": "127.0.0.1",
      "protocol": "http",
      "settings": {}
    }
  ],
  "outbounds": [
    {
      "tag": "proxy",
      "protocol": "trojan",
      "settings": {
        "servers": [
          { "address": "$address", "port": $port, "password": "$password" }
        ]
      },
      "streamSettings": $streamSettings
    },
    { "tag": "direct", "protocol": "freedom", "settings": {} },
    { "tag": "block",  "protocol": "blackhole", "settings": { "response": { "type": "http" } } }
  ],
  "routing": {
    "domainStrategy": "IPIfNonMatch",
    "rules": [
      { "type": "field", "ip": ["geoip:private"], "outboundTag": "direct" }
    ]
  }
}"""
    }

    private fun buildStreamSettings(
        network: String,
        tlsType: String,
        path:    String,
        host:    String,
        sni:     String
    ): String {
        val networkSettings = when (network) {
            "ws" -> {
                val headers = if (host.isNotEmpty()) """, "headers": { "Host": "$host" }""" else ""
                """, "wsSettings": { "path": "${path.ifEmpty { "/" }}"$headers }"""
            }
            "grpc" -> """, "grpcSettings": { "serviceName": "$path" }"""
            "h2"   -> """, "httpSettings": { "path": "${path.ifEmpty { "/" }}", "host": ["$host"] }"""
            else   -> ""
        }

        val tlsSettings = when (tlsType) {
            "tls"     -> """, "tlsSettings": { "serverName": "$sni", "allowInsecure": false }"""
            "reality" -> """, "realitySettings": { "serverName": "$sni" }"""
            else      -> ""
        }

        return """{ "network": "$network", "security": "$tlsType"$networkSettings$tlsSettings }"""
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrEmpty()) return emptyMap()
        return query.split("&").associate {
            val kv = it.split("=", limit = 2)
            (kv.getOrElse(0) { "" }) to java.net.URLDecoder.decode(kv.getOrElse(1) { "" }, "UTF-8")
        }
    }
}
