package com.rayclient.v2ray.netintel

import org.json.JSONObject

object IpInformationManager {

    private fun classifyNetworkType(orgOrIsp: String): Pair<String, String> {
        val l = orgOrIsp.lowercase()
        val hostingKeywords = listOf(
            "hetzner", "digitalocean", "linode", "akamai", "vultr", "ovh", "contabo",
            "amazon", "aws", "google cloud", "gcp", "microsoft", "azure", "oracle",
            "cloudflare", "host", "vps", "server", "datacenter", "data center", "cloud", "colocation"
        )
        return if (hostingKeywords.any { l.contains(it) }) {
            "Datacenter / Hosting" to "Likely VPN / Proxy / Server IP (heuristic)"
        } else if (orgOrIsp.isBlank() || orgOrIsp == "-") {
            "Unknown" to "Insufficient data"
        } else {
            "Residential / ISP" to "No hosting keyword detected (IPQS/MaxMind key needed for full reputation)"
        }
    }

    fun fetchReport(useLocalProxy: Boolean): IpIntelReport {
        val sources = mutableListOf<IpSourceResult>()

        // Source 1: ipwho.is
        runCatching {
            val (code, raw) = NetworkRoutingManager.fetchText("https://ipwho.is/", useLocalProxy, 5500)
            if (code in 200..299) {
                val obj = JSONObject(raw)
                if (obj.optBoolean("success", true)) {
                    val conn = obj.optJSONObject("connection")
                    val isp = conn?.optString("isp", "")?.ifBlank { conn.optString("org", "-") } ?: "-"
                    val asn = conn?.optLong("asn", 0L)?.let { if (it > 0L) "AS$it" else "-" } ?: "-"
                    val (netType, _) = classifyNetworkType("$isp $asn")
                    sources.add(
                        IpSourceResult(
                            sourceName = "ipwho.is",
                            ip = obj.optString("ip", "-"),
                            country = obj.optString("country", "-"),
                            countryCode = obj.optString("country_code", ""),
                            city = obj.optString("city", "-"),
                            isp = isp,
                            asn = asn,
                            networkType = netType
                        )
                    )
                }
            }
        }

        // Source 2: ipapi.co
        runCatching {
            val (code, raw) = NetworkRoutingManager.fetchText("https://ipapi.co/json/", useLocalProxy, 5500)
            if (code in 200..299) {
                val obj = JSONObject(raw)
                val ip = obj.optString("ip", "")
                if (ip.isNotBlank()) {
                    val org = obj.optString("org", "-")
                    val asn = obj.optString("asn", "-")
                    val (netType, _) = classifyNetworkType("$org $asn")
                    sources.add(
                        IpSourceResult(
                            sourceName = "ipapi.co",
                            ip = ip,
                            country = obj.optString("country_name", "-"),
                            countryCode = obj.optString("country_code", ""),
                            city = obj.optString("city", "-"),
                            isp = org,
                            asn = asn,
                            networkType = netType
                        )
                    )
                }
            }
        }

        // Source 3: api.ip.sb
        runCatching {
            val (code, raw) = NetworkRoutingManager.fetchText("https://api.ip.sb/geoip", useLocalProxy, 5500)
            if (code in 200..299) {
                val obj = JSONObject(raw)
                val ip = obj.optString("ip", "")
                if (ip.isNotBlank()) {
                    val org = obj.optString("isp", obj.optString("organization", "-"))
                    val asn = obj.optLong("asn", 0L).let { if (it > 0L) "AS$it" else "-" }
                    val (netType, _) = classifyNetworkType("$org $asn")
                    sources.add(
                        IpSourceResult(
                            sourceName = "ip.sb",
                            ip = ip,
                            country = obj.optString("country", "-"),
                            countryCode = obj.optString("country_code", ""),
                            city = obj.optString("city", "-"),
                            isp = org,
                            asn = asn,
                            networkType = netType
                        )
                    )
                }
            }
        }

        val ipv4 = runCatching {
            val (c, r) = NetworkRoutingManager.fetchText("https://api4.ipify.org?format=json", useLocalProxy, 5000)
            if (c in 200..299) JSONObject(r).optString("ip", "-") else "-"
        }.getOrDefault(sources.firstOrNull()?.ip ?: "-")

        val ipv6 = runCatching {
            val (c, r) = NetworkRoutingManager.fetchText("https://api6.ipify.org?format=json", useLocalProxy, 4500)
            if (c in 200..299) JSONObject(r).optString("ip", "-") else "-"
        }.getOrDefault("-")

        val primary = sources.firstOrNull()
        val distinctCountries = sources.map { it.countryCode.uppercase() }.filter { it.isNotBlank() }.distinct()
        val hasMismatch = distinctCountries.size > 1
        val (_, vpnHeuristic) = classifyNetworkType("${primary?.isp ?: ""} ${primary?.asn ?: ""}")

        return IpIntelReport(
            checkedAtMs = System.currentTimeMillis(),
            ipv4 = ipv4.ifBlank { primary?.ip ?: "-" },
            ipv6 = ipv6.ifBlank { "-" },
            country = primary?.country ?: "-",
            countryCode = primary?.countryCode ?: "",
            city = primary?.city ?: "-",
            isp = primary?.isp ?: "-",
            asn = primary?.asn ?: "-",
            networkType = primary?.networkType ?: "Unknown",
            vpnHeuristic = vpnHeuristic,
            hasGeoMismatch = hasMismatch,
            sources = sources,
            note = if (hasMismatch) "Geo mismatch detected across sources: ${distinctCountries.joinToString(", ")}" else "Public sources queried over active route"
        )
    }
}
