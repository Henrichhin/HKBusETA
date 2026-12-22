package hk.buseta.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class BusOperator(val labelTc: String, val code: String) {
    KMB("九巴", "KMB"),
    CTB("城巴", "CTB")
}

data class BusRouteItem(
    val operator: BusOperator,
    val route: String,
    val direction: String, // "O" or "I"
    val serviceType: String = "1",
    val originTc: String,
    val destTc: String,
    val fareText: String = ""
) {
    val apiDirection: String
        get() = if (direction == "O") "outbound" else "inbound"

    val uniqueKey: String
        get() = "${operator.code}_${route}_${direction}_${serviceType}"
}

data class RoutePoint(
    val lat: Double,
    val lng: Double
)

data class BusStopItem(
    val seq: Int,
    val stopId: String,
    val nameTc: String,
    val nameEn: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val fareText: String = ""
)

data class EtaEntry(
    val etaIso: String?,
    val minutesRemaining: Int?,
    val remarkTc: String,
    val seq: Int
)

// KMB API DTOs
@Serializable
data class KmbRouteListResponse(
    val data: List<KmbRouteDto> = emptyList()
)

@Serializable
data class KmbRouteDto(
    val route: String = "",
    val bound: String = "",
    @SerialName("service_type") val serviceType: String = "1",
    @SerialName("orig_tc") val origTc: String = "",
    @SerialName("dest_tc") val destTc: String = ""
)

@Serializable
data class KmbRouteStopResponse(
    val data: List<KmbRouteStopDto> = emptyList()
)

@Serializable
data class KmbRouteStopDto(
    val seq: String = "0",
    val stop: String = ""
)

@Serializable
data class StopDetailResponse(
    val data: StopDetailDto? = null
)

@Serializable
data class StopDetailDto(
    val stop: String = "",
    @SerialName("name_tc") val nameTc: String = "",
    @SerialName("name_en") val nameEn: String = "",
    val lat: String? = null,
    val long: String? = null
)

@Serializable
data class EtaListResponse(
    val data: List<EtaDto> = emptyList()
)

@Serializable
data class EtaDto(
    val dir: String = "",
    val seq: Int = 0,
    val eta: String? = null,
    @SerialName("rmk_tc") val rmkTc: String = ""
)

// CTB API DTOs
@Serializable
data class CtbRouteListResponse(
    val data: List<CtbRouteDto> = emptyList()
)

@Serializable
data class CtbRouteDto(
    val route: String = "",
    @SerialName("orig_tc") val origTc: String = "",
    @SerialName("dest_tc") val destTc: String = ""
)

@Serializable
data class CtbRouteStopResponse(
    val data: List<CtbRouteStopDto> = emptyList()
)

@Serializable
data class CtbRouteStopDto(
    val seq: Int = 0,
    val stop: String = ""
)
