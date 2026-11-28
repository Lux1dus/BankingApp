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
