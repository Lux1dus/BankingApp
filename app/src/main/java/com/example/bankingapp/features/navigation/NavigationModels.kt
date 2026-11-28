package com.example.bankingapp.features.navigation

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class BranchType {
    BRANCH,
    ATM,
    BOTH
}

enum class BranchStatus {
    OPEN,
    CLOSED,
    MAINTENANCE
}

data class BankBranch(
    val branchId: String,
    val name: String,
    val branchType: BranchType,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val openingHours: String,
    val status: BranchStatus = BranchStatus.OPEN
) {
    fun calculateDistanceFrom(lat: Double, lng: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(latitude - lat)
        val dLng = Math.toRadians(longitude - lng)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(latitude)) * sin(dLng / 2).pow(2)
        return earthRadiusKm * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    fun isOpenNow(): Boolean = status == BranchStatus.OPEN
}

data class WalkingRoute(
    val destination: BankBranch,
    val distanceMeters: Int,
    val estimatedMinutes: Int,
    val waypoints: List<Pair<Double, Double>>,
    val instructions: List<String>
)
