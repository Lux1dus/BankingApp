package com.example.bankingapp.features.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.utils.UiFilterHelper
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

class BranchMapActivity : AppCompatActivity() {

    private lateinit var osmMapView: MapView
    private lateinit var tvLocationStatus: TextView
    private lateinit var cardRouteSummary: LinearLayout
    private lateinit var tvRouteTitle: TextView
    private lateinit var tvRouteDetails: TextView
    private lateinit var containerBranches: LinearLayout

    private var currentLat: Double = MapService.DEFAULT_LAT
    private var currentLng: Double = MapService.DEFAULT_LNG
    private var isGpsReal = false
    private var currentBranchFilter: BranchType? = null
    private lateinit var branchFilterButtons: List<MaterialButton>

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                resolveDeviceLocation()
            } else {
                isGpsReal = false
                currentLat = MapService.DEFAULT_LAT
                currentLng = MapService.DEFAULT_LNG
                tvLocationStatus.text =
                    "Quyền vị trí bị từ chối — dùng vị trí mặc định TDTU Quận 7 (${"%.4f".format(currentLat)}, ${"%.4f".format(currentLng)})"
                renderMapAndBranches()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "BakaBankStudentApp/1.0 (Android; TDTU)"
        val basePath = File(cacheDir, "osmdroid")
        val tileCache = File(basePath, "tiles")
        tileCache.mkdirs()
        osmConfig.osmdroidBasePath = basePath
        osmConfig.osmdroidTileCache = tileCache
        enableEdgeToEdge()
        setContentView(R.layout.activity_branch_map)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        osmMapView = findViewById(R.id.osmMapView)
        tvLocationStatus = findViewById(R.id.tvLocationStatus)
        cardRouteSummary = findViewById(R.id.cardRouteSummary)
        tvRouteTitle = findViewById(R.id.tvRouteTitle)
        tvRouteDetails = findViewById(R.id.tvRouteDetails)
        containerBranches = findViewById(R.id.containerBranches)

        osmMapView.setTileSource(
            XYTileSource(
                "OSMFrance",
                1,
                19,
                256,
                ".png",
                arrayOf(
                    "https://a.tile.openstreetmap.fr/osmfr/",
                    "https://b.tile.openstreetmap.fr/osmfr/",
                    "https://c.tile.openstreetmap.fr/osmfr/"
                )
            )
        )
        osmMapView.setMultiTouchControls(true)
        osmMapView.controller.setZoom(14.5)

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnMyLocation).setOnClickListener { requestOrRefreshLocation() }
        findViewById<MaterialButton>(R.id.btnNearestWalkRoute).setOnClickListener { routeToNearestBranch() }

        val btnFilterAll = findViewById<MaterialButton>(R.id.btnFilterBranchAll)
        val btnFilterBranch = findViewById<MaterialButton>(R.id.btnFilterBranchOnly)
        val btnFilterAtm = findViewById<MaterialButton>(R.id.btnFilterAtmOnly)
        branchFilterButtons = listOf(btnFilterAll, btnFilterBranch, btnFilterAtm)

        btnFilterAll.setOnClickListener {
            currentBranchFilter = null
            UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, branchFilterButtons, R.color.bank_primary)
            renderMapAndBranches()
        }
        btnFilterBranch.setOnClickListener {
            currentBranchFilter = BranchType.BRANCH
            UiFilterHelper.highlightSelectedFilter(this, btnFilterBranch, branchFilterButtons, R.color.bank_primary)
            renderMapAndBranches()
        }
        btnFilterAtm.setOnClickListener {
            currentBranchFilter = BranchType.ATM
            UiFilterHelper.highlightSelectedFilter(this, btnFilterAtm, branchFilterButtons, R.color.bank_primary)
            renderMapAndBranches()
        }
        UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, branchFilterButtons, R.color.bank_primary)

        requestOrRefreshLocation()
    }

    private fun requestOrRefreshLocation() {
        val fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            resolveDeviceLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun resolveDeviceLocation() {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var bestLocation: Location? = null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        for (provider in providers) {
            try {
                val loc = locationManager.getLastKnownLocation(provider)
                if (loc != null && (bestLocation == null || loc.accuracy < bestLocation.accuracy)) {
                    bestLocation = loc
                }
            } catch (_: SecurityException) {
            }
        }

        if (bestLocation != null) {
            val nearbyFromGps = DemoSessionProvider.mapService.findNearbyBranches(
                bestLocation.latitude,
                bestLocation.longitude,
                radiusKm = 50.0
            )
            if (nearbyFromGps.isNotEmpty()) {
                currentLat = bestLocation.latitude
                currentLng = bestLocation.longitude
                isGpsReal = true
                tvLocationStatus.text = "Vị trí GPS hiện tại: (${"%.4f".format(currentLat)}, ${"%.4f".format(currentLng)})"
            } else {
                currentLat = MapService.DEFAULT_LAT
                currentLng = MapService.DEFAULT_LNG
                isGpsReal = false
                tvLocationStatus.text =
                    "GPS ngoài khu vực TP.HCM (${"%.2f".format(bestLocation.latitude)}, ${"%.2f".format(bestLocation.longitude)}) — dùng vị trí mẫu TDTU Q7"
            }
        } else {
            currentLat = MapService.DEFAULT_LAT
            currentLng = MapService.DEFAULT_LNG
            isGpsReal = false
            tvLocationStatus.text = "Vị trí hiện tại (Mô phỏng TDTU Q7): (${"%.4f".format(currentLat)}, ${"%.4f".format(currentLng)})"
        }
        renderMapAndBranches()
    }

    private fun renderMapAndBranches(activeRoute: WalkingRoute? = null) {
        osmMapView.overlays.clear()

        // User Location Marker
        val userPoint = GeoPoint(currentLat, currentLng)
        val userMarker = Marker(osmMapView).apply {
            position = userPoint
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = if (isGpsReal) "Vị trí GPS của bạn" else "Vị trí của bạn (TDTU Q7)"
        }
        osmMapView.overlays.add(userMarker)

        // Nearby Branches
        val mapService = DemoSessionProvider.mapService
        val nearby = mapService.findNearbyBranches(
            currentLat,
            currentLng,
            radiusKm = 50.0,
            filterType = currentBranchFilter
        )
        nearby.forEach { (branch, distKm) ->
            val marker = Marker(osmMapView).apply {
                position = GeoPoint(branch.latitude, branch.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = branch.name
                snippet = "${branch.address} (${"%.2f".format(distKm)} km)"
            }
            osmMapView.overlays.add(marker)
        }

        // Draw Walking Route Polyline if requested
        if (activeRoute != null) {
            val polyline = Polyline(osmMapView).apply {
                setPoints(activeRoute.waypoints.map { GeoPoint(it.first, it.second) })
                outlinePaint.color = Color.parseColor("#00695C")
                outlinePaint.strokeWidth = 10f
            }
            osmMapView.overlays.add(polyline)
            osmMapView.controller.animateTo(
                GeoPoint(
                    (currentLat + activeRoute.destination.latitude) / 2.0,
                    (currentLng + activeRoute.destination.longitude) / 2.0
                )
            )
        } else {
            osmMapView.controller.setCenter(userPoint)
        }
        osmMapView.invalidate()

        renderBranchCards(nearby)
    }

    private fun renderBranchCards(nearby: List<Pair<BankBranch, Double>>) {
        containerBranches.removeAllViews()
        val dp = resources.displayMetrics.density
        nearby.forEachIndexed { index, (branch, distKm) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_rounded)
                val pad = (12 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * dp).toInt()
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val nearestTag = if (index == 0 && branch.isOpenNow()) " [GẦN NHẤT]" else ""
            val titleTv = TextView(this).apply {
                text = "${branch.name}$nearestTag"
                setTextColor(ContextCompat.getColor(this@BranchMapActivity, R.color.bank_text_primary))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val statusTv = TextView(this).apply {
                text = branch.status.name
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((8 * dp).toInt(), (3 * dp).toInt(), (8 * dp).toInt(), (3 * dp).toInt())
                if (branch.isOpenNow()) {
                    setBackgroundResource(R.drawable.bg_badge_success)
                    setTextColor(ContextCompat.getColor(this@BranchMapActivity, R.color.status_success_text))
                } else {
                    setBackgroundResource(R.drawable.bg_badge_warning)
                    setTextColor(ContextCompat.getColor(this@BranchMapActivity, R.color.status_warning_text))
                }
            }
            topRow.addView(titleTv)
            topRow.addView(statusTv)
            card.addView(topRow)

            val distText = if (distKm < 1.0) "${(distKm * 1000).toInt()} m" else "${"%.2f".format(distKm)} km"
            val infoTv = TextView(this).apply {
                text = "Loại: ${branch.branchType.name} | Cách bạn: $distText | Giờ: ${branch.openingHours}\nĐịa chỉ: ${branch.address}"
                setTextColor(ContextCompat.getColor(this@BranchMapActivity, R.color.bank_text_secondary))
                textSize = 12f
                setPadding(0, (6 * dp).toInt(), 0, (8 * dp).toInt())
            }
            card.addView(infoTv)

            val btnWalk = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Chỉ đường đi bộ tới đây"
                textSize = 12f
                setOnClickListener {
                    showWalkingRoute(branch)
                }
            }
            card.addView(btnWalk)
            containerBranches.addView(card)
        }
    }

    private fun routeToNearestBranch() {
        val nearest = DemoSessionProvider.mapService.findNearestOpenBranch(
            currentLat,
            currentLng,
            filterType = currentBranchFilter
        )
        if (nearest == null) {
            Toast.makeText(this, "Không tìm thấy chi nhánh mở cửa gần đây", Toast.LENGTH_SHORT).show()
            return
        }
        showWalkingRoute(nearest.first)
    }

    private fun showWalkingRoute(dest: BankBranch) {
        val originLat = currentLat
        val originLng = currentLng
        val route = DemoSessionProvider.mapService.buildWalkingRoute(originLat, originLng, dest)
        cardRouteSummary.visibility = View.VISIBLE
        tvRouteTitle.text = "Đi bộ đến: ${dest.name} (${route.distanceMeters}m • ~${route.estimatedMinutes} phút)"
        tvRouteDetails.text = route.instructions.joinToString("\n")
        renderMapAndBranches(route)

        Thread {
            val (osrmRoute, isRealOsrm) = DemoSessionProvider.mapService.fetchRealWalkingRouteOrFallback(
                originLat,
                originLng,
                dest
            )
            if (isRealOsrm && !isFinishing && !isDestroyed) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        tvRouteTitle.text =
                            "Đi bộ đến: ${dest.name} (${osrmRoute.distanceMeters}m • ~${osrmRoute.estimatedMinutes} phút)"
                        tvRouteDetails.text = osrmRoute.instructions.joinToString("\n")
                        renderMapAndBranches(osrmRoute)
                    }
                }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        osmMapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        osmMapView.onPause()
    }
}
