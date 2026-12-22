package hk.buseta.app.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import hk.buseta.app.data.BusOperator
import hk.buseta.app.data.BusStopItem
import hk.buseta.app.ui.theme.NeoColors

/**
 * Interactive route MapViewer framed in Neo-Brutalism style.
 *
 * Renders the bus route polyline (走線) and numbered stop markers using Leaflet
 * inside an Android WebView (no API key required).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouteMapViewer(
    operator: BusOperator,
    stops: List<BusStopItem>,
    selectedStopId: String?,
    modifier: Modifier = Modifier
) {
    val validStops = remember(stops) {
        stops.filter { it.lat != null && it.lng != null }
    }

    NeoBrutalCard(
        modifier = modifier
            .fillMaxWidth()
            .height(230.dp),
        containerColor = NeoColors.CardWhite,
        shadowOffset = 4.dp,
        cornerRadius = 10.dp
    ) {
        if (validStops.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NeoColors.MutedGray),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "未能取得巴士站座標資料",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = NeoColors.InkBlack
                )
            }
        } else {
            val lineColor = if (operator == BusOperator.KMB) "#E30613" else "#FFD400"
            val html = remember(validStops, lineColor, selectedStopId) {
                buildLeafletHtml(validStops, lineColor, selectedStopId)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(
                            "https://unpkg.com/",
                            html,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                )

                // Small Neo-Brutalism map badge overlay
                NeoBadge(
                    text = "MAPVIEWER · ${validStops.size} 站",
                    backgroundColor = NeoColors.ElectricLime,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
            }
        }
    }
}

private fun buildLeafletHtml(
    stops: List<BusStopItem>,
    lineColor: String,
    selectedStopId: String?
): String {
    val coordsJs = stops.joinToString(",") { "[${it.lat}, ${it.lng}]" }
    val markersJs = stops.joinToString("\n") { stop ->
        val isSelected = stop.stopId == selectedStopId
        val fill = if (isSelected) "#B8FF5A" else lineColor
        val radius = if (isSelected) 9 else 6
        val safeName = stop.nameTc.replace("'", "\\'")
        """
        L.circleMarker([${stop.lat}, ${stop.lng}], {
            radius: $radius,
            fillColor: '$fill',
            color: '#0A0A0A',
            weight: 2.5,
            opacity: 1,
            fillOpacity: 1
        }).addTo(map).bindPopup('<b>${stop.seq}. $safeName</b>');
        """.trimIndent()
    }

    val focusJs = stops.firstOrNull { it.stopId == selectedStopId }?.let { s ->
        "map.setView([${s.lat}, ${s.lng}], 16, { animate: true });"
    } ?: "map.fitBounds(routeLine.getBounds().pad(0.18));"

    return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
      <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
      <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
      <style>
        html, body, #map { margin: 0; padding: 0; height: 100%; width: 100%; background: #FFFDF0; }
        .leaflet-control-attribution { font-size: 9px; }
      </style>
    </head>
    <body>
      <div id="map"></div>
      <script>
        var map = L.map('map', { zoomControl: false });
        L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png', {
          maxZoom: 19,
          attribution: '&copy; OSM &copy; CARTO'
        }).addTo(map);

        var coords = [$coordsJs];
        // Black outline under the colored bus route polyline (Neo-Brutalism style)
        L.polyline(coords, { color: '#0A0A0A', weight: 9, opacity: 1, lineCap: 'round', lineJoin: 'round' }).addTo(map);
        var routeLine = L.polyline(coords, { color: '$lineColor', weight: 5, opacity: 1, lineCap: 'round', lineJoin: 'round' }).addTo(map);

        $markersJs
        $focusJs
      </script>
    </body>
    </html>
    """.trimIndent()
}
