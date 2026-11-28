package com.example.bankingapp.features.utilities

import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.transactions.TransactionService
import java.math.BigDecimal
import java.util.UUID
import kotlin.math.abs

/**
 * Member 3 Utilities Service Engine aligned with `utility_services` & `utility_orders` in ERD_Unified.drawio.
 * Integrates directly with [TransactionService] so every utility payment goes through Member 2's
 * balance validation, OTP 2FA, and high-value BiometricPrompt flow.
 */
class UtilityEngine(
    private val transactionService: TransactionService,
    private val securityService: SecurityService
) {
    private val services = LinkedHashMap<String, UtilityServiceItem>()
    private val orders = LinkedHashMap<String, UtilityOrder>()

    var onServiceSaved: ((UtilityServiceItem) -> Unit)? = null
    var onOrderSaved: ((UtilityOrder) -> Unit)? = null

    init {
        seedDefaultServices()
    }

    @Synchronized
    fun clearAndSeedDefaults() {
        services.clear()
        orders.clear()
        seedDefaultServices()
    }

    @Synchronized
    fun clearAllOnly() {
        services.clear()
        orders.clear()
    }

    @Synchronized
    private fun seedDefaultServices() {
        val now = System.currentTimeMillis()
        listOf(
            UtilityServiceItem("SVC_ELEC", "EVN_HCMC", "Điện lực TP.HCM (EVN)", UtilityServiceType.ELECTRICITY, "PAYOO", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_WATER", "SAWACO", "Cấp nước Sài Gòn (SAWACO)", UtilityServiceType.WATER, "PAYOO", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_TOPUP", "TELCO_ALL", "Nạp tiền điện thoại đa mạng", UtilityServiceType.PHONE_TOPUP, "VNPAY", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_FLIGHT", "VNA_DUFFEL", "Đặt vé máy bay nội địa & quốc tế", UtilityServiceType.FLIGHT, "DIRECT", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_MOVIE", "CGV_CINEMA", "Đặt vé xem phim CGV Cinemas", UtilityServiceType.MOVIE, "VNPAY", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_HOTEL", "AGODA_PARTNER", "Đặt phòng Khách sạn & Resort", UtilityServiceType.HOTEL, "DIRECT", ServiceStatus.ACTIVE, now),
            UtilityServiceItem("SVC_ECOM", "SHOPEE_PAY", "Thanh toán đơn hàng E-Commerce", UtilityServiceType.ECOMMERCE, "NAPAS", ServiceStatus.ACTIVE, now)
        ).forEach { services[it.serviceId] = it }
    }

    @Synchronized
    fun seedService(item: UtilityServiceItem) {
        services[item.serviceId] = item
    }

    @Synchronized
    fun seedOrder(order: UtilityOrder) {
        orders[order.orderId] = order
    }

    @Synchronized
    fun getAllServices(): List<UtilityServiceItem> = services.values.toList()

    @Synchronized
    fun getServiceById(serviceId: String): UtilityServiceItem? = services[serviceId]

    @Synchronized
    fun getServiceByType(type: UtilityServiceType): UtilityServiceItem? =
        services.values.firstOrNull { it.serviceType == type }

    @Synchronized
    fun getOrdersByUser(userId: String): List<UtilityOrder> =
        orders.values.filter { it.userId == userId }.sortedByDescending { it.createdAt }

    @Synchronized
    fun getAllOrders(): List<UtilityOrder> =
        orders.values.sortedByDescending { it.createdAt }

    fun queryBillDebt(serviceType: UtilityServiceType, customerCode: String): BigDecimal {
        val code = customerCode.trim().uppercase()
        require(code.length >= 4) { "Mã khách hàng / hợp đồng phải từ 4 ký tự trở lên" }
        return when (code) {
            "PE010012345" -> BigDecimal("845000")
            "NUOC998877" -> BigDecimal("215000")
            else -> {
                val base = when (serviceType) {
                    UtilityServiceType.ELECTRICITY -> 350_000L
                    UtilityServiceType.WATER -> 120_000L
                    else -> 200_000L
                }
                val offset = (abs(code.hashCode()) % 12) * 50_000L
                BigDecimal.valueOf(base + offset)
            }
        }
    }

    fun detectCarrier(phoneNumber: String): String {
        val clean = phoneNumber.trim()
        return when {
            clean.startsWith("096") || clean.startsWith("097") || clean.startsWith("098") ||
                clean.startsWith("032") || clean.startsWith("033") || clean.startsWith("034") ||
                clean.startsWith("035") || clean.startsWith("036") || clean.startsWith("037") ||
                clean.startsWith("038") || clean.startsWith("039") || clean.startsWith("086") -> "Viettel"
            clean.startsWith("090") || clean.startsWith("093") || clean.startsWith("089") ||
                clean.startsWith("070") || clean.startsWith("076") || clean.startsWith("077") ||
                clean.startsWith("078") || clean.startsWith("079") -> "MobiFone"
            clean.startsWith("091") || clean.startsWith("094") || clean.startsWith("088") ||
                clean.startsWith("081") || clean.startsWith("082") || clean.startsWith("083") ||
                clean.startsWith("084") || clean.startsWith("085") -> "VinaPhone"
            else -> "Nhà mạng Việt Nam"
        }
    }

    @Synchronized
    fun createUtilityOrderAndTransaction(
        userId: String,
        srcAccId: String,
        serviceId: String,
        providerCustomerId: String,
        amount: BigDecimal,
        metadataPayload: String,
        description: String
    ): Pair<UtilityOrder, Transaction> {
        val service = services[serviceId]
            ?: throw IllegalArgumentException("Không tìm thấy dịch vụ tiện ích $serviceId")
        require(!service.isUnderMaintenance() && service.status == ServiceStatus.ACTIVE) {
            "Dịch vụ ${service.serviceName} hiện đang bảo trì hoặc tạm ngưng"
        }
        val cleanRef = providerCustomerId.trim()
        require(cleanRef.isNotBlank()) { "Vui lòng nhập mã khách hàng / số điện thoại / thông tin đơn" }

        val tx = transactionService.createUtilityPayment(
            userId = userId,
            srcAccId = srcAccId,
            amt = amount,
            desc = description.ifBlank { "${service.serviceName} ($cleanRef)" }
        )

        val order = UtilityOrder(
            orderId = "ORD-${UUID.randomUUID().toString().take(8).uppercase()}",
            userId = userId,
            serviceId = service.serviceId,
            transactionId = tx.transactionId,
            providerCustomerId = cleanRef,
            totalAmount = amount,
            metadataPayload = metadataPayload,
            status = UtilityOrderStatus.PENDING
        )
        orders[order.orderId] = order
        onOrderSaved?.invoke(order)

        securityService.logEvent(
            actorId = userId,
            action = "UTILITY_ORDER_CREATED",
            entity = "utility_orders",
            entityId = order.orderId,
            status = "PENDING",
            details = "Khởi tạo đơn ${service.serviceType.name} ($cleanRef) số tiền ${FormatAndSecurityUtils.formatVnd(amount)}"
        )
        return Pair(order, tx)
    }

    @Synchronized
    fun syncOrderStatusForTransaction(txId: String, txStatus: TransactionStatus) {
        val matching = orders.values.filter { it.transactionId == txId }
        matching.forEach { order ->
            val nextStatus = when (txStatus) {
                TransactionStatus.COMPLETED -> UtilityOrderStatus.PAID
                TransactionStatus.FAILED, TransactionStatus.CANCELLED -> UtilityOrderStatus.FAILED
                TransactionStatus.REFUNDED -> UtilityOrderStatus.REFUNDED
                else -> UtilityOrderStatus.PENDING
            }
            val updated = order.copy(status = nextStatus)
            orders[order.orderId] = updated
            onOrderSaved?.invoke(updated)
        }
    }
}
