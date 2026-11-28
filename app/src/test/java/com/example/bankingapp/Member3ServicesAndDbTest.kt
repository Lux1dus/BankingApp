package com.example.bankingapp

import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.features.chatbot.ChatActionType
import com.example.bankingapp.features.chatbot.ChatInputType
import com.example.bankingapp.features.chatbot.ChatSender
import com.example.bankingapp.features.chatbot.ChatbotService
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.transactions.MockAccountRepository
import com.example.bankingapp.features.transactions.TransactionService
import com.example.bankingapp.features.utilities.UtilityEngine
import com.example.bankingapp.features.utilities.UtilityOrderStatus
import com.example.bankingapp.features.utilities.UtilityServiceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

class Member3ServicesAndDbTest {

    private lateinit var accountRepo: MockAccountRepository
    private lateinit var securityService: SecurityService
    private lateinit var accountService: AccountService
    private lateinit var txService: TransactionService
    private lateinit var utilityEngine: UtilityEngine
    private lateinit var mapService: MapService
    private lateinit var chatbotService: ChatbotService

    @Before
    fun setUp() {
        AuthService.logout()
        AuthService.resetDefaultUsers()
        accountRepo = MockAccountRepository()
        securityService = SecurityService()
        accountService = AccountService(accountRepo, securityService)
        txService = TransactionService(accountRepo, securityService)
        utilityEngine = UtilityEngine(txService, securityService)
        txService.onTerminalStatusChanged = { tx ->
            utilityEngine.syncOrderStatusForTransaction(tx.transactionId, tx.status)
        }
        mapService = MapService()
        chatbotService = ChatbotService(accountRepo, accountService, txService, securityService, mapService)
    }

    @Test
    fun utilities_billLookupAndCarrierDetection_returnExpectedValues() {
        val elecDebt = utilityEngine.queryBillDebt(UtilityServiceType.ELECTRICITY, "PE010012345")
        val waterDebt = utilityEngine.queryBillDebt(UtilityServiceType.WATER, "NUOC998877")
        assertEquals(0, BigDecimal("845000").compareTo(elecDebt))
        assertEquals(0, BigDecimal("215000").compareTo(waterDebt))

        assertEquals("Viettel", utilityEngine.detectCarrier("0981234567"))
        assertEquals("MobiFone", utilityEngine.detectCarrier("0901234567"))
        assertEquals("VinaPhone", utilityEngine.detectCarrier("0911234567"))
    }

    @Test
    fun utilities_paymentThroughOtpDeductsBalanceAndMarksOrderPaid() {
        val checkingBefore = accountRepo.getAccountById("acc_checking_01")!!.balance
        val svc = utilityEngine.getServiceByType(UtilityServiceType.ELECTRICITY)!!
        val amount = BigDecimal("845000")

        val (order, tx) = utilityEngine.createUtilityOrderAndTransaction(
            userId = "user_cust_01",
            srcAccId = "acc_checking_01",
            serviceId = svc.serviceId,
            providerCustomerId = "PE010012345",
            amount = amount,
            metadataPayload = """{"serviceType":"ELECTRICITY"}""",
            description = "Thanh toán tiền điện EVN"
        )
        assertEquals(UtilityOrderStatus.PENDING, order.status)

        val challenge = securityService.requestOtp("user_cust_01", tx.transactionId)
        val otp = securityService.getDemoOtpForDisplay(challenge.challengeId)!!
        assertTrue(securityService.verifyOtp(challenge.challengeId, otp))

        val committed = txService.commitTransaction(tx.transactionId, challenge.challengeId, null)
        assertEquals(TransactionStatus.COMPLETED, committed.status)

        val updatedOrder = utilityEngine.getOrdersByUser("user_cust_01").first { it.orderId == order.orderId }
        assertEquals(UtilityOrderStatus.PAID, updatedOrder.status)
        assertEquals(0, checkingBefore.subtract(amount).compareTo(accountRepo.getAccountById("acc_checking_01")!!.balance))
    }

    @Test
    fun utilities_highValueBookingRequiresBiometricAndFailsCleanlyIfRejected() {
        val checkingBefore = accountRepo.getAccountById("acc_checking_01")!!.balance
        val svc = utilityEngine.getServiceByType(UtilityServiceType.FLIGHT)!!

        val (order, tx) = utilityEngine.createUtilityOrderAndTransaction(
            userId = "user_cust_01",
            srcAccId = "acc_checking_01",
            serviceId = svc.serviceId,
            providerCustomerId = "VN-BIZ-01",
            amount = BigDecimal("12500000"),
            metadataPayload = """{"serviceType":"FLIGHT"}""",
            description = "Vé máy bay Thương gia"
        )
        assertTrue(tx.isHighValue)

        val failed = txService.failTransaction(tx.transactionId, "Từ chối sinh trắc học")
        assertEquals(TransactionStatus.FAILED, failed.status)
        val updatedOrder = utilityEngine.getOrdersByUser("user_cust_01").first { it.orderId == order.orderId }
        assertEquals(UtilityOrderStatus.FAILED, updatedOrder.status)
        assertEquals(0, checkingBefore.compareTo(accountRepo.getAccountById("acc_checking_01")!!.balance))
    }

    @Test
    fun navigation_findNearbyBranchesAndBuildWalkingRoute_picksNearestOpenBranch() {
        val nearby = mapService.findNearbyBranches(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)
        assertTrue(nearby.size >= 5)

        val nearest = mapService.findNearestOpenBranch(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)
        assertNotNull(nearest)
        assertEquals("br_tdtu_q7", nearest!!.first.branchId)

        val route = mapService.buildWalkingRoute(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG, nearest.first)
        assertTrue(route.distanceMeters > 0)
        assertTrue(route.estimatedMinutes >= 1)
        assertTrue(route.waypoints.size >= 4)
        assertTrue(route.instructions.isNotEmpty())
    }

    @Test
    fun chatbot_intentsAndDeepLinks_returnLiveBalancesAndActionLinks() {
        val elecReply = chatbotService.processUserInput("user_cust_01", "Tôi muốn thanh toán tiền điện", ChatInputType.TEXT)
        assertEquals(ChatSender.BOT, elecReply.sender)
        assertEquals("PAY_ELECTRICITY", elecReply.detectedIntent)
        assertEquals(ChatActionType.NAVIGATE, elecReply.actionType)
        assertEquals("app://utilities/electricity", elecReply.actionDestination)

        val mapReply = chatbotService.processUserInput("user_cust_01", "Tìm chi nhánh gần nhất", ChatInputType.QUICK_REPLY)
        assertEquals("FIND_NEAREST_BRANCH", mapReply.detectedIntent)
        assertEquals("app://navigation/branches", mapReply.actionDestination)
        assertTrue(mapReply.messageText.contains("PGD Nguyễn Hữu Thọ"))

        val balReply = chatbotService.processUserInput("user_cust_01", "Kiểm tra số dư và lãi suất", ChatInputType.TEXT)
        assertEquals("VIEW_ACCOUNTS", balReply.detectedIntent)
        assertEquals("app://accounts/manage", balReply.actionDestination)
        assertTrue(balReply.messageText.contains("50,000,000 VNĐ"))
    }
}
