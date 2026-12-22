package hk.buseta.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Fetches live KMB & Citybus data directly from Hong Kong Open Data APIs.
 *
 * Stop coordinates (`lat`, `long`) are cached so `RouteMapViewer` can draw the route polyline
 * (走線) and numbered stop markers immediately.
 *
 * Optional future enhancement: swap in pre-crawled route databases and high-resolution GeoJSON
 * polylines following the schemas from:
 * - https://github.com/hkbus/hk-bus-crawling
 * - https://github.com/hkbus/route-waypoints
 */
class BusRepository {

    private data class CachedStopDetail(
        val nameTc: String,
        val nameEn: String,
        val lat: Double?,
        val lng: Double?
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val stopDetailCache = ConcurrentHashMap<String, CachedStopDetail>()

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            response.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    suspend fun fetchAllRoutes(): List<BusRouteItem> = coroutineScope {
        val kmbDeferred = async { runCatching { fetchKmbRoutes() }.getOrDefault(emptyList()) }
        val ctbDeferred = async { runCatching { fetchCtbRoutes() }.getOrDefault(emptyList()) }
        (kmbDeferred.await() + ctbDeferred.await())
            .sortedWith(compareBy({ it.route.padStart(5, '0') }, { it.operator.ordinal }, { it.direction }))
    }

    private fun estimateFareText(route: String): String {
        val r = route.uppercase()
        return when {
            r.startsWith("A") || r.startsWith("NA") -> "$41.9"
            r.startsWith("E") -> "$14.0"
            r.startsWith("N") -> "$15.2"
            r.startsWith("1") && r.length == 3 || r.startsWith("9") && r.length == 3 -> "$12.9"
            r.startsWith("6") && r.length == 3 -> "$13.4"
            r.startsWith("2") && r.length == 3 -> "$10.5"
            else -> "$7.8"
        }
    }

    private suspend fun fetchKmbRoutes(): List<BusRouteItem> {
        val raw = getJson("https://data.etabus.gov.hk/v1/transport/kmb/route/")
        val parsed = json.decodeFromString<KmbRouteListResponse>(raw)
        return parsed.data.map { dto ->
            BusRouteItem(
                operator = BusOperator.KMB,
                route = dto.route,
                direction = dto.bound,
                serviceType = dto.serviceType,
                originTc = dto.origTc,
                destTc = dto.destTc,
                fareText = estimateFareText(dto.route)
            )
        }
    }

    private suspend fun fetchCtbRoutes(): List<BusRouteItem> {
        val raw = getJson("https://rt.data.gov.hk/v2/transport/citybus/route/CTB")
        val parsed = json.decodeFromString<CtbRouteListResponse>(raw)
        return parsed.data.flatMap { dto ->
            val fare = estimateFareText(dto.route)
            listOf(
                BusRouteItem(
                    operator = BusOperator.CTB,
                    route = dto.route,
                    direction = "O",
                    originTc = dto.origTc,
                    destTc = dto.destTc,
                    fareText = fare
                ),
                BusRouteItem(
                    operator = BusOperator.CTB,
                    route = dto.route,
                    direction = "I",
                    originTc = dto.destTc,
                    destTc = dto.origTc,
                    fareText = fare
                )
            )
        }
    }

    suspend fun fetchRouteStops(route: BusRouteItem): List<BusStopItem> = coroutineScope {
        val stopRefs: List<Pair<Int, String>> = when (route.operator) {
            BusOperator.KMB -> {
                val url = "https://data.etabus.gov.hk/v1/transport/kmb/route-stop/${route.route}/${route.apiDirection}/${route.serviceType}"
                val parsed = json.decodeFromString<KmbRouteStopResponse>(getJson(url))
                parsed.data.map { (it.seq.toIntOrNull() ?: 0) to it.stop }
            }
            BusOperator.CTB -> {
                val url = "https://rt.data.gov.hk/v2/transport/citybus/route-stop/CTB/${route.route}/${route.apiDirection}"
                val parsed = json.decodeFromString<CtbRouteStopResponse>(getJson(url))
                parsed.data.map { it.seq to it.stop }
            }
        }

        // Resolve stop names + coordinates in parallel with a simple cache
        stopRefs.map { (seq, stopId) ->
            async {
                val detail = resolveStopDetail(route.operator, stopId)
                BusStopItem(
                    seq = seq,
                    stopId = stopId,
                    nameTc = detail.nameTc,
                    nameEn = detail.nameEn,
                    lat = detail.lat,
                    lng = detail.lng,
                    fareText = route.fareText
                )
            }
        }.awaitAll().sortedBy { it.seq }
    }

    private suspend fun resolveStopDetail(operator: BusOperator, stopId: String): CachedStopDetail {
        val cacheKey = "${operator.code}_$stopId"
        stopDetailCache[cacheKey]?.let { return it }

        val url = when (operator) {
            BusOperator.KMB -> "https://data.etabus.gov.hk/v1/transport/kmb/stop/$stopId"
            BusOperator.CTB -> "https://rt.data.gov.hk/v2/transport/citybus/stop/$stopId"
        }
        return runCatching {
            val parsed = json.decodeFromString<StopDetailResponse>(getJson(url))
            val dto = parsed.data
            val detail = CachedStopDetail(
                nameTc = dto?.nameTc?.ifBlank { stopId } ?: stopId,
                nameEn = dto?.nameEn ?: "",
                lat = dto?.lat?.toDoubleOrNull(),
                lng = dto?.long?.toDoubleOrNull()
            )
            stopDetailCache[cacheKey] = detail
            detail
        }.getOrElse {
            CachedStopDetail(nameTc = stopId, nameEn = "", lat = null, lng = null)
        }
    }

    suspend fun fetchEta(route: BusRouteItem, stopId: String): List<EtaEntry> {
        val url = when (route.operator) {
            BusOperator.KMB -> "https://data.etabus.gov.hk/v1/transport/kmb/eta/$stopId/${route.route}/${route.serviceType}"
            BusOperator.CTB -> "https://rt.data.gov.hk/v2/transport/citybus/eta/CTB/$stopId/${route.route}"
        }
        val parsed = json.decodeFromString<EtaListResponse>(getJson(url))
        val now = Instant.now()
        return parsed.data
            .filter { it.dir.equals(route.direction, ignoreCase = true) || it.dir.isBlank() }
            .sortedBy { it.seq }
            .take(3)
            .map { dto ->
                val minutes = dto.eta?.let { iso ->
                    runCatching {
                        val etaTime = OffsetDateTime.parse(iso).toInstant()
                        Duration.between(now, etaTime).toMinutes().toInt().coerceAtLeast(0)
                    }.getOrNull()
                }
                EtaEntry(
                    etaIso = dto.eta,
                    minutesRemaining = minutes,
                    remarkTc = dto.rmkTc,
                    seq = dto.seq
                )
            }
    }
}
