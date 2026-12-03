package com.example.bankingapp.features.utilities

import java.math.BigDecimal

enum class UtilityServiceType(val labelVi: String) {
    ELECTRICITY("Tiền Điện"),
    WATER("Tiền Nước"),
    PHONE_TOPUP("Nạp Điện Thoại"),
    FLIGHT("Vé Máy Bay"),
    MOVIE("Vé Xem Phim"),
    HOTEL("Đặt Khách Sạn"),
    ECOMMERCE("Mua Sắm E-Commerce")
}

enum class ServiceStatus {
    ACTIVE,
    MAINTENANCE,
    SUSPENDED
}

enum class UtilityOrderStatus {
    PENDING,
    PAID,
    COMPLETED,
    FAILED,
    REFUNDED
}

data class UtilityServiceItem(
    val serviceId: String,
    val providerCode: String,
    val serviceName: String,
    val serviceType: UtilityServiceType,
    val aggregatorGateway: String,
    val status: ServiceStatus = ServiceStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun isUnderMaintenance(): Boolean = status == ServiceStatus.MAINTENANCE
}

data class UtilityOrder(
    val orderId: String,
    val userId: String,
    val serviceId: String,
    val transactionId: String?,
    val providerCustomerId: String,
    val totalAmount: BigDecimal,
    val metadataPayload: String,
    val status: UtilityOrderStatus = UtilityOrderStatus.PENDING,
    val holdExpiresAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class FlightOffer(
    val offerId: String,
    val providerCode: String,
    val airline: String,
    val flightNumber: String,
    val origin: String,
    val originName: String,
    val destination: String,
    val destinationName: String,
    val departureDate: String,
    val departureTime: String,
    val arrivalTime: String,
    val priceVnd: BigDecimal,
    val originalAmount: Double = 0.0,
    val originalCurrency: String = "VND",
    val title: String = "",
    val isLiveDuffel: Boolean = true
)

data class CatalogOffer(
    val catalogItemId: String,
    val serviceType: String,
    val providerCode: String,
    val title: String,
    val priceVnd: BigDecimal,
    val subtitle: String = "",
    val isLiveFromServer: Boolean = true
)
