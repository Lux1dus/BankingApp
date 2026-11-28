package com.example.bankingapp.common.db

import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.User
import com.example.bankingapp.features.chatbot.ChatMessage
import com.example.bankingapp.features.chatbot.ChatbotSession
import com.example.bankingapp.features.corebanking.MortgageDetail
import com.example.bankingapp.features.corebanking.SavingDetail
import com.example.bankingapp.features.corebanking.SavingRate
import com.example.bankingapp.features.navigation.BankBranch
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.OtpChallenge
import com.example.bankingapp.features.utilities.UtilityOrder
import com.example.bankingapp.features.utilities.UtilityServiceItem

/**
 * Persistence contract covering all 14 tables in ERD_Unified.drawio.
 */
interface BankingDatabaseStore {
    fun isEmpty(): Boolean
    fun clearAllTables()
    fun getTableRowCounts(): Map<String, Int>

    fun loadAllUsers(): List<User>
    fun upsertUser(user: User)

    fun loadAllAccounts(): List<BankAccount>
    fun upsertAccount(account: BankAccount)

    fun loadAllSavingRates(): List<SavingRate>
    fun upsertSavingRate(rate: SavingRate)

    fun loadAllSavingDetails(): List<SavingDetail>
    fun upsertSavingDetail(detail: SavingDetail)

    fun loadAllMortgageDetails(): List<MortgageDetail>
    fun upsertMortgageDetail(detail: MortgageDetail)

    fun loadAllEkyc(): List<EkycVerification>
    fun upsertEkyc(ekyc: EkycVerification)

    fun loadAllAuditLogs(): List<AuditLog>
    fun upsertAuditLog(log: AuditLog)

    fun loadAllTransactions(): List<Transaction>
    fun upsertTransaction(tx: Transaction)

    fun upsertOtpChallenge(challenge: OtpChallenge)

    fun loadAllUtilityServices(): List<UtilityServiceItem>
    fun upsertUtilityService(service: UtilityServiceItem)

    fun loadAllUtilityOrders(): List<UtilityOrder>
    fun upsertUtilityOrder(order: UtilityOrder)

    fun loadAllBranches(): List<BankBranch>
    fun upsertBankBranch(branch: BankBranch)

    fun loadAllChatSessions(): List<ChatbotSession>
    fun upsertChatSession(session: ChatbotSession)

    fun loadAllChatMessages(): List<ChatMessage>
    fun upsertChatMessage(message: ChatMessage)
}
