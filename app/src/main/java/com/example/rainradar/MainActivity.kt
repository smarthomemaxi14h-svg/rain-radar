package com.example.rainradar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    private var map: MapView? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var rainTileOverlay: TilesOverlay? = null
    private var referenceTileOverlay: TilesOverlay? = null
    private var userMarker: Marker? = null

    private var seekBarTime: SeekBar? = null
    private var tvRadarTime: TextView? = null
    private var tvStartTime: TextView? = null
    private var tvEndTime: TextView? = null
    private var btnNat: TextView? = null
    private var btnInt: TextView? = null
    private var etLocation: EditText? = null
    private var btnLocationPin: ImageView? = null
    private var tvTitle: TextView? = null
    private var tvAnsichtLabel: TextView? = null
    private var tvOrtLabel: TextView? = null
    private var tvFooter: TextView? = null

    // Zwei-Zustands-UI Elemente
    private var layoutDryState: LinearLayout? = null
    private var ivDryWeatherIcon: ImageView? = null
    private var tvDryTemp: TextView? = null
    private var tvDryStatusText: TextView? = null

    private var layoutRainState: LinearLayout? = null
    private var ivRainWeatherIcon: ImageView? = null
    private var tvRainTemp: TextView? = null
    private var tvRainPrecip: TextView? = null
    private var tvRainActionTitle: TextView? = null
    private var tvRainActionTime: TextView? = null

    private var warningContainer: LinearLayout? = null
    private var tvWarning: TextView? = null

    private var selectedViewMode = "NAT"
    private var rainViewerHost = "https://tilecache.rainviewer.com"
    private var currentRainPath = ""
    private var lastLat: Double = 48.8075
    private var lastLon: Double = 11.3686
    private var currentPlaceName = "Aktueller Standort"

    data class RadarFrame(val time: Long, val path: String)
    private val radarFrames = mutableListOf<RadarFrame>()
    private var centerIndex = 6

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)

            val osmConfig = Configuration.getInstance()
            osmConfig.load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            osmConfig.userAgentValue = packageName

            setContentView(R.layout.activity_main)

            fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

            map = findViewById(R.id.map)
            seekBarTime = findViewById(R.id.seekBarTime)
            tvRadarTime = findViewById(R.id.tvRadarTime)
            tvStartTime = findViewById(R.id.tvStartTime)
            tvEndTime = findViewById(R.id.tvEndTime)
            btnNat = findViewById(R.id.btnNat)
            btnInt = findViewById(R.id.btnInt)
            etLocation = findViewById(R.id.etLocation)
            btnLocationPin = findViewById(R.id.btnLocationPin)
            tvTitle = findViewById(R.id.tvTitle)
            tvAnsichtLabel = findViewById(R.id.tvAnsichtLabel)
            tvOrtLabel = findViewById(R.id.tvOrtLabel)
            tvFooter = findViewById(R.id.tvFooter)

            layoutDryState = findViewById(R.id.layoutDryState)
            ivDryWeatherIcon = findViewById(R.id.ivDryWeatherIcon)
            tvDryTemp = findViewById(R.id.tvDryTemp)
            tvDryStatusText = findViewById(R.id.tvDryStatusText)

            layoutRainState = findViewById(R.id.layoutRainState)
            ivRainWeatherIcon = findViewById(R.id.ivRainWeatherIcon)
            tvRainTemp = findViewById(R.id.tvRainTemp)
            tvRainPrecip = findViewById(R.id.tvRainPrecip)
            tvRainActionTitle = findViewById(R.id.tvRainActionTitle)
            tvRainActionTime = findViewById(R.id.tvRainActionTime)

            warningContainer = findViewById(R.id.warningContainer)
            tvWarning = findViewById(R.id.tvWarning)

            val prefs = getSharedPreferences("RainRadarPrefs", MODE_PRIVATE)
            lastLat = prefs.getFloat("last_lat", 48.8075f).toDouble()
            lastLon = prefs.getFloat("last_lon", 11.3686f).toDouble()

            applyGaretFonts()
            setupMap()
            setupSegmentSwitch()
            setupSeekBar()
            setupLocationSearch()

            requestPermissions()
            scheduleBackgroundCheck()

            fetchWeatherDwdAndFallback(lastLat, lastLon)
            fetchRainViewerData()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupMap() {
        val currentMap = map ?: return
        currentMap.setMultiTouchControls(true)
        currentMap.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        currentMap.maxZoomLevel = 18.0
        currentMap.minZoomLevel = 3.0
        currentMap.tileProvider?.tileCache?.ensureCapacity(400)

        val esriDarkBase = object : OnlineTileSourceBase(
            "EsriDarkBase", 0, 18, 256, "",
            arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$zoom/$y/$x"
            }
        }
        currentMap.setTileSource(esriDarkBase)

        val esriDarkRef = object : OnlineTileSourceBase(
            "EsriDarkRef", 0, 18, 256, "",
            arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$zoom/$y/$x"
            }
        }
        referenceTileOverlay = TilesOverlay(MapTileProviderBasic(this, esriDarkRef), baseContext).apply {
            loadingBackgroundColor = Color.TRANSPARENT
        }
        currentMap.overlays.add(referenceTileOverlay)
    }

    private fun applyGaretFonts() {
        try {
            val garetRegular = ResourcesCompat.getFont(this, R.font.garet)
            val garetBold = ResourcesCompat.getFont(this, R.font.garet_bold)

            if (garetRegular != null) {
                tvRadarTime?.typeface = garetRegular
                tvStartTime?.typeface = garetRegular
                tvEndTime?.typeface = garetRegular
                etLocation?.typeface = garetRegular
                tvRainPrecip?.typeface = garetRegular
                tvDryStatusText?.typeface = garetRegular
                tvWarning?.typeface = garetRegular
                tvFooter?.typeface = garetRegular
            }

            if (garetBold != null) {
                tvTitle?.typeface = garetBold
                tvAnsichtLabel?.typeface = garetBold
                tvOrtLabel?.typeface = garetBold
                btnNat?.typeface = garetBold
                btnInt?.typeface = garetBold
                tvDryTemp?.typeface = garetBold
                tvRainTemp?.typeface = garetBold
                tvRainActionTitle?.typeface = garetBold
                tvRainActionTime?.typeface = garetBold
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupLocationSearch() {
        etLocation?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val query = etLocation?.text.toString().trim()
                if (query.isNotEmpty()) {
                    searchCityDirect(query)
                }
                hideKeyboard()
                true
            } else {
                false
            }
        }

        btnLocationPin?.setOnClickListener {
            loadUserLocationAndRadar()
            hideKeyboard()
        }
    }

    private fun searchCityDirect(query: String) {
        thread {
            try {
                val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=${java.net.URLEncoder.encode(query, "UTF-8")}&count=1&language=de&format=json"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "RainRadarApp/1.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                if (json.has("results")) {
                    val results = json.getJSONArray("results")
                    if (results.length() > 0) {
                        val place = results.getJSONObject(0)
                        lastLat = place.getDouble("latitude")
                        lastLon = place.getDouble("longitude")
                        currentPlaceName = place.optString("name", query)

                        getSharedPreferences("RainRadarPrefs", MODE_PRIVATE).edit()
                            .putFloat("last_lat", lastLat.toFloat())
                            .putFloat("last_lon", lastLon.toFloat())
                            .apply()

                        runOnUiThread {
                            val geoPoint = GeoPoint(lastLat, lastLon)
                            val zoom = if (selectedViewMode == "NAT") 7.0 else 5.0
                            map?.controller?.setZoom(zoom)
                            map?.controller?.setCenter(geoPoint)
                            updateUserMarker(geoPoint, currentPlaceName)
                            fetchWeatherDwdAndFallback(lastLat, lastLon)
                            refreshRadarLayer()
                            etLocation?.setText(currentPlaceName)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun setupSegmentSwitch() {
        val activeNat = btnNat ?: return
        val activeInt = btnInt ?: return

        fun animateSwitch(selected: TextView, unselected: TextView) {
            selected.animate().scaleX(1.05f).scaleY(1.05f).setDuration(150).withEndAction {
                selected.animate().scaleX(1f).scaleY(1f).duration = 100
            }
            unselected.animate().alpha(0.6f).setDuration(150).withEndAction {
                unselected.animate().alpha(1f).duration = 100
            }
        }

        activeNat.setOnClickListener {
            if (selectedViewMode != "NAT") {
                selectedViewMode = "NAT"
                activeNat.background = ContextCompat.getDrawable(this, R.drawable.bg_segment_selected)
                activeNat.setTextColor(Color.BLACK)
                activeInt.background = null
                activeInt.setTextColor(Color.parseColor("#888888"))
                animateSwitch(activeNat, activeInt)

                map?.controller?.setZoom(7.0)
                map?.controller?.setCenter(GeoPoint(lastLat, lastLon))
                map?.invalidate()
                refreshRadarLayer()
            }
        }

        activeInt.setOnClickListener {
            if (selectedViewMode != "INT") {
                selectedViewMode = "INT"
                activeInt.background = ContextCompat.getDrawable(this, R.drawable.bg_segment_selected)
                activeInt.setTextColor(Color.BLACK)
                activeNat.background = null
                activeNat.setTextColor(Color.parseColor("#888888"))
                animateSwitch(activeInt, activeNat)

                map?.controller?.setZoom(5.0)
                map?.controller?.setCenter(GeoPoint(lastLat, lastLon))
                map?.invalidate()
                refreshRadarLayer()
            }
        }
    }

    private fun setupSeekBar() {
        seekBarTime?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (radarFrames.isNotEmpty()) {
                    val index = progress.coerceIn(0, radarFrames.size - 1)
                    val frame = radarFrames[index]
                    currentRainPath = frame.path
                    tvRadarTime?.text = "${formatTimeBerlin(frame.time)} Uhr"
                    refreshRadarLayer()
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun formatTimeBerlin(utcEpochSeconds: Long): String {
        val date = Date(utcEpochSeconds * 1000L)
        val sdf = SimpleDateFormat("HH:mm", Locale.GERMANY)
        sdf.timeZone = TimeZone.getTimeZone("Europe/Berlin")
        return sdf.format(date)
    }

    private fun fetchRainViewerData() {
        thread {
            try {
                val url = URL("https://api.rainviewer.com/public/weather-maps.json")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "RainRadarApp/1.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)

                if (json.has("host")) {
                    rainViewerHost = json.getString("host")
                }

                val radar = json.getJSONObject("radar")
                val past = radar.getJSONArray("past")
                val nowcast = radar.getJSONArray("nowcast")

                val apiFrames = mutableListOf<RadarFrame>()
                for (i in 0 until past.length()) {
                    val obj = past.getJSONObject(i)
                    apiFrames.add(RadarFrame(obj.getLong("time"), obj.getString("path")))
                }
                for (i in 0 until nowcast.length()) {
                    val obj = nowcast.getJSONObject(i)
                    apiFrames.add(RadarFrame(obj.getLong("time"), obj.getString("path")))
                }

                if (apiFrames.isNotEmpty()) {
                    val nowSec = System.currentTimeMillis() / 1000L
                    val roundedNowSec = (nowSec / 600L) * 600L

                    val symmetricTimeline = mutableListOf<RadarFrame>()
                    for (offsetStep in -6..6) {
                        val targetTime = roundedNowSec + (offsetStep * 600L)
                        val closestApiFrame = apiFrames.minByOrNull {
                            kotlin.math.abs(it.time - targetTime)
                        } ?: apiFrames.last()
                        symmetricTimeline.add(RadarFrame(targetTime, closestApiFrame.path))
                    }

                    radarFrames.clear()
                    radarFrames.addAll(symmetricTimeline)
                    centerIndex = 6
                    currentRainPath = radarFrames[centerIndex].path
                }

                runOnUiThread {
                    updateSeekBarUI()
                    loadUserLocationAndRadar()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread { loadUserLocationAndRadar() }
            }
        }
    }

    private fun updateSeekBarUI() {
        if (radarFrames.isEmpty()) return
        centerIndex = centerIndex.coerceIn(0, radarFrames.size - 1)
        currentRainPath = radarFrames[centerIndex].path

        tvStartTime?.text = "${formatTimeBerlin(radarFrames.first().time)} Uhr"
        tvEndTime?.text = "${formatTimeBerlin(radarFrames.last().time)} Uhr"
        tvRadarTime?.text = "${formatTimeBerlin(radarFrames[centerIndex].time)} Uhr"

        seekBarTime?.max = radarFrames.size - 1
        seekBarTime?.progress = centerIndex
        refreshRadarLayer()
    }

    private fun loadUserLocationAndRadar() {
        currentPlaceName = "Aktueller Standort"
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    if (location != null) {
                        lastLat = location.latitude
                        lastLon = location.longitude
                        getSharedPreferences("RainRadarPrefs", MODE_PRIVATE).edit()
                            .putFloat("last_lat", lastLat.toFloat())
                            .putFloat("last_lon", lastLon.toFloat())
                            .apply()
                    }
                    val geoPoint = GeoPoint(lastLat, lastLon)
                    val zoom = if (selectedViewMode == "NAT") 7.0 else 5.0
                    map?.controller?.setZoom(zoom)
                    map?.controller?.setCenter(geoPoint)
                    updateUserMarker(geoPoint, currentPlaceName)
                    fetchWeatherDwdAndFallback(lastLat, lastLon)
                    etLocation?.setText("")
                }
                .addOnFailureListener {
                    setDefaultLocation()
                }
        } else {
            setDefaultLocation()
        }
        refreshRadarLayer()
    }

    private fun setDefaultLocation() {
        val geoPoint = GeoPoint(lastLat, lastLon)
        val zoom = if (selectedViewMode == "NAT") 7.0 else 5.0
        map?.controller?.setZoom(zoom)
        map?.controller?.setCenter(geoPoint)
        updateUserMarker(geoPoint, "Standort")
        fetchWeatherDwdAndFallback(lastLat, lastLon)
        refreshRadarLayer()
    }

    private fun updateUserMarker(p: GeoPoint, title: String) {
        val currentMap = map ?: return
        if (userMarker != null) {
            currentMap.overlays.remove(userMarker)
        }
        userMarker = Marker(currentMap).apply {
            position = p
            icon = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.ic_menu_mylocation)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setTitle(title)
        }
        currentMap.overlays.add(userMarker)
        currentMap.invalidate()
    }

    private fun refreshRadarLayer() {
        val currentMap = map ?: return
        if (rainTileOverlay != null) {
            currentMap.overlays.remove(rainTileOverlay)
        }

        if (currentRainPath.isEmpty()) return

        val tileSource = object : OnlineTileSourceBase(
            "Radar_${currentRainPath.hashCode()}", 0, 18, 256, ".png", arrayOf(rainViewerHost)
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                val z = if (zoom > 7) 7 else zoom.toInt()
                return "$rainViewerHost$currentRainPath/256/$z/$x/$y/2/1_1.png"
            }
        }

        rainTileOverlay = TilesOverlay(MapTileProviderBasic(this, tileSource), baseContext).apply {
            loadingBackgroundColor = Color.TRANSPARENT
        }

        currentMap.overlays.add(rainTileOverlay)
        referenceTileOverlay?.let {
            currentMap.overlays.remove(it)
            currentMap.overlays.add(it)
        }
        currentMap.invalidate()
    }

    /**
     * Astronomische Sonnenstands-Berechnung für exakte Tag-/Nacht-Unterscheidung am GPS-Standort
     */
    private fun calculateIsDayAtLocation(lat: Double, lon: Double): Boolean {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY) +
                cal.get(Calendar.MINUTE) / 60.0 +
                cal.get(Calendar.SECOND) / 3600.0

        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        val jd = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + hour / 24.0 + b - 1524.5
        val n = jd - 2451545.0

        val l = (280.460 + 0.9856474 * n) % 360.0
        val g = Math.toRadians((357.528 + 0.9856003 * n) % 360.0)
        val lambda = Math.toRadians(l + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val epsilon = Math.toRadians(23.439 - 0.0000004 * n)

        val alpha = Math.toDegrees(atan2(cos(epsilon) * sin(lambda), cos(lambda)))
        val delta = Math.toDegrees(Math.asin(sin(epsilon) * sin(lambda)))

        val gmst = (6.697375 + 0.0657098242 * n + hour) % 24.0
        val lmst = (gmst * 15.0 + lon) % 360.0
        var hourAngle = lmst - alpha
        if (hourAngle < -180.0) hourAngle += 360.0
        if (hourAngle > 180.0) hourAngle -= 360.0

        val latRad = Math.toRadians(lat)
        val decRad = Math.toRadians(delta)
        val haRad = Math.toRadians(hourAngle)

        val sinElevation = sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(haRad)
        val elevationDeg = Math.toDegrees(Math.asin(sinElevation.coerceIn(-1.0, 1.0)))

        return elevationDeg > -0.833
    }

    /**
     * Ruft primär offizielle DWD-Stationsdaten, 10-Min-Niederschlag & DWD-Unwetterwarnungen über BrightSky ab.
     * Außerhalb Deutschlands automatischer Fallback auf Open-Meteo.
     */
    private fun fetchWeatherDwdAndFallback(lat: Double, lon: Double) {
        thread {
            val isDay = calculateIsDayAtLocation(lat, lon)
            try {
                // 1. DWD Current Weather (BrightSky API)
                val currentUrl = "https://api.brightsky.dev/current_weather?lat=$lat&lon=$lon"
                val currentConn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "RainRadarApp/1.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val currentJson = JSONObject(currentConn.inputStream.bufferedReader().use { it.readText() })
                val weatherObj = currentJson.getJSONObject("weather")

                val temperature = weatherObj.optDouble("temperature", Double.NaN)
                val precip10 = weatherObj.optDouble("precipitation_10", 0.0)
                val precip30 = weatherObj.optDouble("precipitation_30", 0.0)
                val precip60 = weatherObj.optDouble("precipitation_60", 0.0)
                val condition = weatherObj.optString("condition", "dry")
                val iconName = weatherObj.optString("icon", "clear-day")

                // 2. DWD 2h-Prognose (stündliche/10-min Daten ab jetzt)
                val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Europe/Berlin")
                }.format(Date())
                val isoPlus3h = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Europe/Berlin")
                }.format(Date(System.currentTimeMillis() + 3 * 3600 * 1000L))

                val forecastUrl = "https://api.brightsky.dev/weather?lat=$lat&lon=$lon&date=${java.net.URLEncoder.encode(isoNow, "UTF-8")}&last_date=${java.net.URLEncoder.encode(isoPlus3h, "UTF-8")}"
                val forecastConn = (URL(forecastUrl).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "RainRadarApp/1.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val forecastJson = JSONObject(forecastConn.inputStream.bufferedReader().use { it.readText() })
                val weatherArray = forecastJson.getJSONArray("weather")

                // 3. Amtliche DWD-Unwetterwarnungen abrufen
                val alertsList = mutableListOf<String>()
                try {
                    val alertsUrl = "https://api.brightsky.dev/alerts?lat=$lat&lon=$lon"
                    val alertsConn = (URL(alertsUrl).openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "RainRadarApp/1.0")
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    val alertsJson = JSONObject(alertsConn.inputStream.bufferedReader().use { it.readText() })
                    val alertsArray = alertsJson.optJSONArray("alerts")
                    if (alertsArray != null) {
                        for (i in 0 until alertsArray.length()) {
                            val alert = alertsArray.getJSONObject(i)
                            val eventDe = alert.optString("event_de", "")
                            if (eventDe.isNotEmpty() && !alertsList.contains(eventDe)) {
                                alertsList.add(eventDe)
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // Auswertung Niederschlag & Zeit bis Regenbeginn/-ende
                val activePrecip = maxOf(precip10 * 6.0, precip30 * 2.0, precip60)
                val isPrecipCondition = condition in setOf("rain", "snow", "sleet", "hail", "thunderstorm")
                val isRainingNow = activePrecip > 0.05 || isPrecipCondition

                var minutesUntilChange = -1
                var upcomingPrecipAmount = activePrecip

                if (weatherArray.length() > 0) {
                    for (i in 0 until minOf(3, weatherArray.length())) {
                        val slot = weatherArray.getJSONObject(i)
                        val slotPrecip = slot.optDouble("precipitation", 0.0)
                        val slotCond = slot.optString("condition", "dry")
                        val slotIsWet = slotPrecip > 0.05 || slotCond in setOf("rain", "snow", "sleet", "hail", "thunderstorm")

                        if (isRainingNow && !slotIsWet && i > 0) {
                            minutesUntilChange = i * 30
                            break
                        } else if (!isRainingNow && slotIsWet) {
                            minutesUntilChange = if (i == 0) 20 else i * 30
                            upcomingPrecipAmount = maxOf(upcomingPrecipAmount, slotPrecip)
                            break
                        }
                    }
                }

                val tempRounded = if (!temperature.isNaN()) "${temperature.roundToInt()}°" else "--°"
                val iconRes = mapDwdIconToDrawable(iconName, condition, isDay)

                runOnUiThread {
                    updateWeatherCardsUI(
                        tempText = tempRounded,
                        iconRes = iconRes,
                        isRainingNow = isRainingNow,
                        minutesUntilChange = minutesUntilChange,
                        precipMm = if ((isRainingNow || minutesUntilChange > 0) && upcomingPrecipAmount < 0.1) 0.1 else upcomingPrecipAmount,
                        condition = condition,
                        alerts = alertsList
                    )
                }

            } catch (e: Exception) {
                e.printStackTrace()
                // Fallback auf Open-Meteo (z. B. außerhalb Deutschlands)
                fetchOpenMeteoFallback(lat, lon, isDay)
            }
        }
    }

    private fun fetchOpenMeteoFallback(lat: Double, lon: Double, isDay: Boolean) {
        try {
            val urlString = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$lat&longitude=$lon" +
                    "¤t=temperature_2m,precipitation,rain,showers,weather_code" +
                    "&minutely_15=precipitation,weather_code" +
                    "&forecast_days=1" +
                    "&timezone=Europe%2FBerlin"

            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "RainRadarApp/1.0")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val current = json.getJSONObject("current")
            val currentTimeIso = current.optString("time", "")
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val currentPrecip = current.optDouble("precipitation", 0.0)
            val weatherCode = current.getInt("weather_code")

            val minutely15 = json.getJSONObject("minutely_15")
            val time15Array = minutely15.getJSONArray("time")
            val precip15Array = minutely15.getJSONArray("precipitation")
            val code15Array = minutely15.getJSONArray("weather_code")

            var startIndex = 0
            if (currentTimeIso.isNotEmpty()) {
                for (i in 0 until time15Array.length()) {
                    if (time15Array.getString(i) >= currentTimeIso) {
                        startIndex = i
                        break
                    }
                }
            }

            val rainCodes = setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)
            val slot0Precip = if (startIndex < precip15Array.length()) precip15Array.getDouble(startIndex) else 0.0
            val activePrecip = maxOf(currentPrecip, slot0Precip * 4.0)
            val isRainingNow = activePrecip > 0.05 || weatherCode in rainCodes

            var minutesUntilChange = -1
            var upcomingPrecip = activePrecip
            val endIndex = minOf(startIndex + 8, precip15Array.length())

            for (i in (startIndex + 1) until endIndex) {
                val p = precip15Array.getDouble(i)
                val c = code15Array.getInt(i)
                val wet = p > 0.02 || c in rainCodes
                if (isRainingNow && !wet) {
                    minutesUntilChange = (i - startIndex) * 15
                    break
                } else if (!isRainingNow && wet) {
                    minutesUntilChange = (i - startIndex) * 15
                    upcomingPrecip = maxOf(upcomingPrecip, p * 4.0)
                    break
                }
            }

            val tempRounded = if (!temp.isNaN()) "${temp.roundToInt()}°" else "--°"
            val iconRes = mapWmoCodeToDrawable(weatherCode, isDay)

            runOnUiThread {
                updateWeatherCardsUI(
                    tempText = tempRounded,
                    iconRes = iconRes,
                    isRainingNow = isRainingNow,
                    minutesUntilChange = minutesUntilChange,
                    precipMm = if ((isRainingNow || minutesUntilChange > 0) && upcomingPrecip < 0.1) 0.1 else upcomingPrecip,
                    condition = if (weatherCode in setOf(71, 73, 75, 77, 85, 86)) "snow" else "rain",
                    alerts = emptyList()
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateWeatherCardsUI(
        tempText: String,
        iconRes: Int,
        isRainingNow: Boolean,
        minutesUntilChange: Int,
        precipMm: Double,
        condition: String,
        alerts: List<String>
    ) {
        // Warnungs-Pille anzeigen, falls DWD-Warnungen aktiv sind
        if (alerts.isNotEmpty()) {
            warningContainer?.visibility = View.VISIBLE
            val shortAlerts = alerts.take(2).joinToString(" / ")
            tvWarning?.text = "Aktuelle Wetterwarnung vor:\n$shortAlerts"
        } else {
            warningContainer?.visibility = View.GONE
        }

        // Umschalten zwischen Entwurf 1 (Regen / Regen in XXmin) und Entwurf 2 (Trocken)
        if (isRainingNow || minutesUntilChange > 0) {
            layoutDryState?.visibility = View.GONE
            layoutRainState?.visibility = View.VISIBLE

            ivRainWeatherIcon?.setImageResource(iconRes)
            tvRainTemp?.text = tempText
            tvRainPrecip?.text = String.format(Locale.US, "%.1fmm Niederschlag", precipMm)

            val precipLabel = if (condition == "snow") "Schnee" else "Regen"
            if (isRainingNow) {
                if (minutesUntilChange > 0) {
                    tvRainActionTitle?.text = "$precipLabel endet in"
                    tvRainActionTime?.text = "${minutesUntilChange}min"
                } else {
                    tvRainActionTitle?.text = "Aktuell"
                    tvRainActionTime?.text = precipLabel
                }
            } else {
                tvRainActionTitle?.text = "$precipLabel in"
                tvRainActionTime?.text = "${minutesUntilChange}min"
            }
        } else {
            layoutRainState?.visibility = View.GONE
            layoutDryState?.visibility = View.VISIBLE

            ivDryWeatherIcon?.setImageResource(iconRes)
            tvDryTemp?.text = tempText
            tvDryStatusText?.text = "Es bleibt vorerst trocken"
        }
    }

    private fun mapDwdIconToDrawable(iconName: String, condition: String, isDay: Boolean): Int {
        return when {
            condition == "thunderstorm" || iconName.contains("thunder") -> R.drawable.ic_weather_storm
            condition in setOf("snow", "sleet") || iconName.contains("snow") || iconName.contains("sleet") -> R.drawable.ic_weather_snow
            condition in setOf("rain", "hail") || iconName.contains("rain") || iconName.contains("hail") -> R.drawable.ic_weather_rain
            condition == "fog" || iconName.contains("fog") -> R.drawable.ic_weather_fog
            iconName.contains("partly-cloudy") -> if (isDay) R.drawable.ic_weather_cloud_sun else R.drawable.ic_weather_cloud_moon
            iconName.contains("cloudy") || iconName.contains("wind") -> R.drawable.ic_weather_cloud
            else -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
        }
    }

    private fun mapWmoCodeToDrawable(code: Int, isDay: Boolean): Int {
        return when (code) {
            0, 1 -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
            2 -> if (isDay) R.drawable.ic_weather_cloud_sun else R.drawable.ic_weather_cloud_moon
            3 -> R.drawable.ic_weather_cloud
            45, 48 -> R.drawable.ic_weather_fog
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_weather_rain
            71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
            95, 96, 99 -> R.drawable.ic_weather_storm
            else -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
        }
    }

    private fun requestPermissions() {
        try {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS),
                100
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun scheduleBackgroundCheck() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val rainWorkRequest = PeriodicWorkRequest.Builder(
                RainNotificationWorker::class.java,
                1, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "RainRadarCheck",
                ExistingPeriodicWorkPolicy.KEEP,
                rainWorkRequest
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
    }

    override fun onPause() {
        super.onPause()
        map?.onPause()
    }
}