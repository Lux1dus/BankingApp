package com.example.bankingapp.features.navigation

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * Member 3 Map & Branch Locator Service aligned with `bank_branches` in ERD_Unified.drawio.
 */
class MapService {

    companion object {
        // Default origin: Đại học Tôn Đức Thắng, Quận 7, TP.HCM
        const val DEFAULT_LAT = 10.7326
        const val DEFAULT_LNG = 106.6997
    }

    private val branches = LinkedHashMap<String, BankBranch>()

    init {
        seedDefaultBranches()
    }

    @Synchronized
    fun clearAndSeedDefaults() {
        branches.clear()
        seedDefaultBranches()
    }

    @Synchronized
    fun clearAllOnly() {
        branches.clear()
    }

    @Synchronized
    private fun seedDefaultBranches() {
        listOf(
            BankBranch(
                branchId = "br_tdtu_q7",
                name = "PGD Nguyễn Hữu Thọ (Gần TDTU)",
                branchType = BranchType.BOTH,
                address = "25 Nguyễn Hữu Thọ, Tân Phong, Quận 7, TP.HCM",
                latitude = 10.7341,
                longitude = 106.7012,
                openingHours = "08:00 - 17:00",
                status = BranchStatus.OPEN
            ),
            BankBranch(
                branchId = "atm_lotte_q7",
                name = "ATM Lotte Mart Quận 7",
                branchType = BranchType.ATM,
                address = "469 Nguyễn Hữu Thọ, Tân Hưng, Quận 7, TP.HCM",
                latitude = 10.7408,
                longitude = 106.7021,
                openingHours = "24/7",
                status = BranchStatus.OPEN
            ),
            BankBranch(
                branchId = "br_pmh_q7",
                name = "Chi nhánh Phú Mỹ Hưng",
                branchType = BranchType.BRANCH,
                address = "101 Tôn Dật Tiên, Tân Phú, Quận 7, TP.HCM",
                latitude = 10.7285,
                longitude = 106.7204,
                openingHours = "08:00 - 17:00",
                status = BranchStatus.OPEN
            ),
            BankBranch(
                branchId = "br_khanhhoi_q4",
                name = "PGD Khánh Hội Quận 4",
                branchType = BranchType.BOTH,
                address = "198 Khánh Hội, Phường 6, Quận 4, TP.HCM",
                latitude = 10.7582,
                longitude = 106.6974,
                openingHours = "08:00 - 16:30",
                status = BranchStatus.OPEN
            ),
            BankBranch(
                branchId = "br_leloi_q1",
                name = "Hội sở Trung tâm Lê Lợi Q1",
                branchType = BranchType.BOTH,
                address = "68 Lê Lợi, Bến Nghé, Quận 1, TP.HCM",
                latitude = 10.7734,
                longitude = 106.7010,
                openingHours = "08:00 - 17:30",
                status = BranchStatus.OPEN
            ),
            BankBranch(
                branchId = "atm_bitexco_q1",
                name = "ATM Bitexco Quận 1 (Bảo trì)",
                branchType = BranchType.ATM,
                address = "2 Hải Triều, Bến Nghé, Quận 1, TP.HCM",
                latitude = 10.7717,
                longitude = 106.7043,
                openingHours = "24/7",
                status = BranchStatus.MAINTENANCE
            )
        ).forEach { branches[it.branchId] = it }
    }

    @Synchronized
    fun seedBranch(branch: BankBranch) {
        branches[branch.branchId] = branch
    }

    @Synchronized
    fun getAllBranches(): List<BankBranch> = branches.values.toList()

    @Synchronized
    fun findNearbyBranches(
        lat: Double,
        lng: Double,
        radiusKm: Double = 25.0,
        filterType: BranchType? = null
    ): List<Pair<BankBranch, Double>> {
        return branches.values
            .filter { branch ->
                when (filterType) {
                    null -> true
                    BranchType.BRANCH -> branch.branchType == BranchType.BRANCH || branch.branchType == BranchType.BOTH
                    BranchType.ATM -> branch.branchType == BranchType.ATM || branch.branchType == BranchType.BOTH
                    BranchType.BOTH -> branch.branchType == BranchType.BOTH
                }
            }
            .map { branch -> branch to branch.calculateDistanceFrom(lat, lng) }
            .filter { (_, distKm) -> distKm <= radiusKm }
            .sortedBy { (_, distKm) -> distKm }
    }

    @Synchronized
    fun findNearestOpenBranch(
        lat: Double,
        lng: Double,
        filterType: BranchType? = null
    ): Pair<BankBranch, Double>? {
        return findNearbyBranches(lat, lng, radiusKm = 100.0, filterType = filterType)
            .firstOrNull { (branch, _) -> branch.isOpenNow() }
    }

    /**
     * Queries public OSRM foot routing API for street-following walking geometry;
     * transparently falls back to [buildWalkingRoute] when offline or rate-limited.
     * Pair second element is `true` when real OSRM street geometry was loaded.
     */
    fun fetchRealWalkingRouteOrFallback(
        originLat: Double,
        originLng: Double,
        dest: BankBranch
    ): Pair<WalkingRoute, Boolean> {
        val fallback = buildWalkingRoute(originLat, originLng, dest)
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = "https://router.project-osrm.org/route/v1/foot/$originLng,$originLat;${dest.longitude},${dest.latitude}?overview=full&geometries=geojson"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "BankingApp/1.0")
            }
            if (conn.responseCode != 200) return fallback to false
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val routes = json.optJSONArray("routes") ?: return fallback to false
            if (routes.length() == 0) return fallback to false
            val first = routes.getJSONObject(0)
            val coords = first.getJSONObject("geometry").getJSONArray("coordinates")
            val waypoints = mutableListOf<Pair<Double, Double>>()
            for (i in 0 until coords.length()) {
                val pair = coords.getJSONArray(i)
                val lon = pair.getDouble(0)
                val lat = pair.getDouble(1)
                waypoints.add(lat to lon)
            }
            if (waypoints.size < 2) return fallback to false
            val distMeters = first.optDouble("distance", fallback.distanceMeters.toDouble()).roundToInt().coerceAtLeast(20)
            val estMinutes = (first.optDouble("duration", (fallback.estimatedMinutes * 60).toDouble()) / 60.0)
                .roundToInt()
                .coerceAtLeast(1)
            val instructions = listOf(
                "1. Xuất phát từ vị trí hiện tại (${"%.4f".format(originLat)}, ${"%.4f".format(originLng)}).",
                "2. Đi bộ theo tuyến đường phố thực tế (OSRM) đến ${dest.address}.",
                "3. Tổng quãng đường: ${distMeters}m (ước tính ~$estMinutes phút đi bộ).",
                "4. Điểm đến: ${dest.name} (Giờ mở cửa: ${dest.openingHours})."
            )
            WalkingRoute(
                destination = dest,
                distanceMeters = distMeters,
                estimatedMinutes = estMinutes,
                waypoints = waypoints,
                instructions = instructions
            ) to true
        } catch (_: Throwable) {
            fallback to false
        } finally {
            conn?.disconnect()
        }
    }

    fun buildWalkingRoute(originLat: Double, originLng: Double, dest: BankBranch): WalkingRoute {
        val straightKm = dest.calculateDistanceFrom(originLat, originLng)
        // Street walking factor ~1.25x straight line
        val walkingMeters = (straightKm * 1000.0 * 1.25).roundToInt().coerceAtLeast(50)
        // Average walking speed ~80 m/min (4.8 km/h)
        val estimatedMinutes = (walkingMeters / 80.0).roundToInt().coerceAtLeast(1)

        // Generate intermediate waypoints along an L-shaped urban block path for clear Polyline rendering
        val midLat = (originLat + dest.latitude) / 2.0 + 0.0006
        val midLng = (originLng + dest.longitude) / 2.0 - 0.0004
        val waypoints = listOf(
            originLat to originLng,
            midLat to originLng,
            midLat to midLng,
            dest.latitude to dest.longitude
        )

        val instructions = listOf(
            "1. Xuất phát từ vị trí hiện tại (${"%.4f".format(originLat)}, ${"%.4f".format(originLng)}).",
            "2. Đi bộ dọc theo trục đường chính hướng về ${dest.address}.",
            "3. Tiếp tục khoảng ${walkingMeters}m (ước tính $estimatedMinutes phút đi bộ).",
            "4. Đến nơi: ${dest.name} (Giờ mở cửa: ${dest.openingHours})."
        )

        return WalkingRoute(
            destination = dest,
            distanceMeters = walkingMeters,
            estimatedMinutes = estimatedMinutes,
            waypoints = waypoints,
            instructions = instructions
        )
    }
}
