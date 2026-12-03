const express = require('express');
const router = express.Router();
const { sql, getPool } = require('../db');

function toDateOrNow(value) {
    if (!value) return new Date();
    const num = Number(value);
    if (!Number.isNaN(num) && num > 0) return new Date(num);
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
}

function toNullableDate(value) {
    if (value === null || value === undefined || value === '') return null;
    const num = Number(value);
    if (!Number.isNaN(num) && num > 0) return new Date(num);
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? null : parsed;
}

async function ensureSystemUser(pool) {
    await pool.request().query(`
        IF NOT EXISTS (SELECT 1 FROM dbo.users WHERE user_id = 'SYSTEM')
        BEGIN
            INSERT INTO dbo.users (user_id, username, password_hash, full_name, email, phone_number, role, status)
            VALUES ('SYSTEM', 'system_service', 'SYSTEM_INTERNAL', N'Hệ thống BakaBank', 'system@bakabank.vn', '19001000', 'BANK_OFFICER', 'ACTIVE');
        END
    `);
}

async function upsertUser(pool, u) {
    if (!u || !u.userId) return;
    await pool.request()
        .input('user_id', sql.NVarChar(36), String(u.userId))
        .input('username', sql.NVarChar(50), String(u.username || u.userId))
        .input('password_hash', sql.NVarChar(255), String(u.passwordHash || ''))
        .input('full_name', sql.NVarChar(150), String(u.fullName || ''))
        .input('email', sql.NVarChar(150), u.email ? String(u.email) : null)
        .input('phone_number', sql.NVarChar(20), u.phoneNumber ? String(u.phoneNumber) : null)
        .input('role', sql.NVarChar(20), String(u.role || 'CUSTOMER'))
        .input('status', sql.NVarChar(20), String(u.status || 'ACTIVE'))
        .input('created_at', sql.DateTime2(0), toDateOrNow(u.createdAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
                UPDATE dbo.users
                SET full_name = @full_name, email = @email, phone_number = @phone_number,
                    password_hash = @password_hash, role = @role, status = @status
                WHERE user_id = @user_id;
            ELSE IF NOT EXISTS (SELECT 1 FROM dbo.users WHERE username = @username)
                INSERT INTO dbo.users (user_id, username, password_hash, full_name, email, phone_number, role, status, created_at)
                VALUES (@user_id, @username, @password_hash, @full_name, @email, @phone_number, @role, @status, @created_at);
            ELSE
                UPDATE dbo.users
                SET full_name = @full_name, email = @email, phone_number = @phone_number,
                    password_hash = @password_hash, role = @role, status = @status
                WHERE username = @username;
        `);
}

async function upsertAccount(pool, a) {
    if (!a || !a.accountId || !a.userId) return;
    await pool.request()
        .input('account_id', sql.NVarChar(36), String(a.accountId))
        .input('account_number', sql.NVarChar(20), String(a.accountNumber || a.accountId))
        .input('user_id', sql.NVarChar(36), String(a.userId))
        .input('account_type', sql.NVarChar(20), String(a.accountType || 'CHECKING'))
        .input('balance', sql.Decimal(18, 2), Number(a.balance || 0))
        .input('currency', sql.NVarChar(10), String(a.currency || 'VND'))
        .input('status', sql.NVarChar(20), String(a.status || 'ACTIVE'))
        .input('created_at', sql.DateTime2(0), toDateOrNow(a.createdAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.accounts WHERE account_id = @account_id)
                    UPDATE dbo.accounts
                    SET balance = @balance, status = @status, account_type = @account_type, currency = @currency
                    WHERE account_id = @account_id;
                ELSE IF NOT EXISTS (SELECT 1 FROM dbo.accounts WHERE account_number = @account_number)
                    INSERT INTO dbo.accounts (account_id, account_number, user_id, account_type, balance, currency, status, created_at)
                    VALUES (@account_id, @account_number, @user_id, @account_type, @balance, @currency, @status, @created_at);
                ELSE
                    UPDATE dbo.accounts
                    SET balance = @balance, status = @status
                    WHERE account_number = @account_number;
            END
        `);
}

async function upsertSavingRate(pool, r) {
    if (!r || !r.rateId) return;
    await pool.request()
        .input('rate_id', sql.NVarChar(36), String(r.rateId))
        .input('term_months', sql.Int, Number(r.termMonths || 12))
        .input('interest_rate', sql.Decimal(9, 4), Number(r.interestRate || 0))
        .input('updated_by', sql.NVarChar(36), r.updatedByOfficerId ? String(r.updatedByOfficerId) : null)
        .input('updated_at', sql.DateTime2(0), toDateOrNow(r.updatedAt))
        .query(`
            DECLARE @validOfficer NVARCHAR(36) = NULL;
            IF @updated_by IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @updated_by)
                SET @validOfficer = @updated_by;

            IF EXISTS (SELECT 1 FROM dbo.saving_rates WHERE rate_id = @rate_id)
                UPDATE dbo.saving_rates
                SET term_months = @term_months, interest_rate = @interest_rate,
                    updated_by_officer_id = @validOfficer, updated_at = @updated_at
                WHERE rate_id = @rate_id;
            ELSE
                INSERT INTO dbo.saving_rates (rate_id, term_months, interest_rate, updated_by_officer_id, updated_at)
                VALUES (@rate_id, @term_months, @interest_rate, @validOfficer, @updated_at);
        `);
}

async function upsertSavingDetail(pool, d) {
    if (!d || !d.accountId || !d.rateId) return;
    await pool.request()
        .input('account_id', sql.NVarChar(36), String(d.accountId))
        .input('rate_id', sql.NVarChar(36), String(d.rateId))
        .input('initial_deposit', sql.Decimal(18, 2), Number(d.initialDeposit || 0))
        .input('start_date', sql.DateTime2(0), toDateOrNow(d.startDate))
        .input('maturity_date', sql.DateTime2(0), toDateOrNow(d.maturityDate))
        .input('monthly_profit', sql.Decimal(18, 2), Number(d.monthlyProfit || 0))
        .input('auto_renew', sql.Bit, d.autoRenew ? 1 : 0)
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.accounts WHERE account_id = @account_id)
               AND EXISTS (SELECT 1 FROM dbo.saving_rates WHERE rate_id = @rate_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.saving_details WHERE account_id = @account_id)
                    UPDATE dbo.saving_details
                    SET rate_id = @rate_id, initial_deposit = @initial_deposit, start_date = @start_date,
                        maturity_date = @maturity_date, monthly_profit = @monthly_profit, auto_renew = @auto_renew
                    WHERE account_id = @account_id;
                ELSE
                    INSERT INTO dbo.saving_details (account_id, rate_id, initial_deposit, start_date, maturity_date, monthly_profit, auto_renew)
                    VALUES (@account_id, @rate_id, @initial_deposit, @start_date, @maturity_date, @monthly_profit, @auto_renew);
            END
        `);
}

async function upsertMortgageDetail(pool, m) {
    if (!m || !m.accountId) return;
    await pool.request()
        .input('account_id', sql.NVarChar(36), String(m.accountId))
        .input('total_loan', sql.Decimal(18, 2), Number(m.totalLoan || 0))
        .input('remaining_debt', sql.Decimal(18, 2), Number(m.remainingDebt || 0))
        .input('interest_rate', sql.Decimal(9, 4), Number(m.interestRate || 0))
        .input('payment_frequency', sql.NVarChar(20), String(m.paymentFrequency || 'MONTHLY'))
        .input('payment_amount', sql.Decimal(18, 2), Number(m.paymentAmount || 0))
        .input('next_due_date', sql.DateTime2(0), toNullableDate(m.nextDueDate))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.accounts WHERE account_id = @account_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.mortgage_details WHERE account_id = @account_id)
                    UPDATE dbo.mortgage_details
                    SET total_loan = @total_loan, remaining_debt = @remaining_debt, interest_rate = @interest_rate,
                        payment_frequency = @payment_frequency, payment_amount = @payment_amount, next_due_date = @next_due_date
                    WHERE account_id = @account_id;
                ELSE
                    INSERT INTO dbo.mortgage_details (account_id, total_loan, remaining_debt, interest_rate, payment_frequency, payment_amount, next_due_date)
                    VALUES (@account_id, @total_loan, @remaining_debt, @interest_rate, @payment_frequency, @payment_amount, @next_due_date);
            END
        `);
}

async function upsertEkyc(pool, e) {
    if (!e || !e.ekycId || !e.userId) return;
    await pool.request()
        .input('ekyc_id', sql.NVarChar(36), String(e.ekycId))
        .input('user_id', sql.NVarChar(36), String(e.userId))
        .input('id_card_number', sql.NVarChar(20), String(e.idCardNumber || ''))
        .input('document_photo_url', sql.NVarChar(500), String(e.documentPhotoUrl || ''))
        .input('face_photo_url', sql.NVarChar(500), String(e.facePhotoUrl || ''))
        .input('status', sql.NVarChar(20), String(e.status || 'PENDING'))
        .input('reviewed_by', sql.NVarChar(36), e.reviewedBy ? String(e.reviewedBy) : null)
        .input('reviewed_at', sql.DateTime2(0), toNullableDate(e.reviewedAt))
        .input('rejection_reason', sql.NVarChar(500), e.rejectionReason ? String(e.rejectionReason) : null)
        .input('created_at', sql.DateTime2(0), toDateOrNow(e.createdAt))
        .input('updated_at', sql.DateTime2(0), toDateOrNow(e.updatedAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                DECLARE @validReviewer NVARCHAR(36) = NULL;
                IF @reviewed_by IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @reviewed_by)
                    SET @validReviewer = @reviewed_by;

                IF EXISTS (SELECT 1 FROM dbo.ekyc_verifications WHERE ekyc_id = @ekyc_id)
                    UPDATE dbo.ekyc_verifications
                    SET id_card_number = @id_card_number, document_photo_url = @document_photo_url,
                        face_photo_url = @face_photo_url, status = @status, reviewed_by = @validReviewer,
                        reviewed_at = @reviewed_at, rejection_reason = @rejection_reason, updated_at = @updated_at
                    WHERE ekyc_id = @ekyc_id;
                ELSE
                    INSERT INTO dbo.ekyc_verifications (
                        ekyc_id, user_id, id_card_number, document_photo_url, face_photo_url,
                        status, reviewed_by, reviewed_at, rejection_reason, created_at, updated_at
                    ) VALUES (
                        @ekyc_id, @user_id, @id_card_number, @document_photo_url, @face_photo_url,
                        @status, @validReviewer, @reviewed_at, @rejection_reason, @created_at, @updated_at
                    );
            END
        `);
}

async function upsertAuditLog(pool, l) {
    if (!l || !l.logId) return;
    await ensureSystemUser(pool);
    await pool.request()
        .input('log_id', sql.NVarChar(36), String(l.logId))
        .input('actor_id', sql.NVarChar(36), String(l.actorId || 'SYSTEM'))
        .input('action', sql.NVarChar(100), String(l.action || 'EVENT'))
        .input('entity_name', sql.NVarChar(100), String(l.entityName || 'system'))
        .input('entity_id', sql.NVarChar(100), String(l.entityId || 'N/A'))
        .input('status', sql.NVarChar(50), String(l.status || 'INFO'))
        .input('details', sql.NVarChar(sql.MAX), l.details ? String(l.details) : null)
        .input('ip_address', sql.NVarChar(50), l.ipAddress ? String(l.ipAddress) : 'android-app')
        .input('timestamp', sql.DateTime2(0), toDateOrNow(l.timestamp))
        .query(`
            DECLARE @safeActor NVARCHAR(36) = 'SYSTEM';
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @actor_id)
                SET @safeActor = @actor_id;

            IF NOT EXISTS (SELECT 1 FROM dbo.security_audit_logs WHERE log_id = @log_id)
                INSERT INTO dbo.security_audit_logs (log_id, actor_id, action, entity_name, entity_id, status, details, ip_address, timestamp)
                VALUES (@log_id, @safeActor, @action, @entity_name, @entity_id, @status, @details, @ip_address, @timestamp);
        `);
}

async function upsertTransaction(pool, t) {
    if (!t || !t.transactionId || !t.userId) return;
    await pool.request()
        .input('transaction_id', sql.NVarChar(36), String(t.transactionId))
        .input('user_id', sql.NVarChar(36), String(t.userId))
        .input('transaction_type', sql.NVarChar(30), String(t.transactionType || 'INTERNAL_TRANSFER'))
        .input('source_account_id', sql.NVarChar(36), t.sourceAccountId ? String(t.sourceAccountId) : null)
        .input('target_account_id', sql.NVarChar(36), t.targetAccountId ? String(t.targetAccountId) : null)
        .input('target_account_number', sql.NVarChar(36), t.targetAccountNumber ? String(t.targetAccountNumber) : null)
        .input('target_bank_code', sql.NVarChar(20), t.targetBankCode ? String(t.targetBankCode) : null)
        .input('receiver_name', sql.NVarChar(150), t.receiverName ? String(t.receiverName) : null)
        .input('amount', sql.Decimal(18, 2), Number(t.amount || 0))
        .input('currency', sql.NVarChar(10), String(t.currency || 'VND'))
        .input('description', sql.NVarChar(500), t.description ? String(t.description) : null)
        .input('status', sql.NVarChar(20), String(t.status || 'PENDING'))
        .input('is_high_value', sql.Bit, t.isHighValue ? 1 : 0)
        .input('is_2fa_verified', sql.Bit, t.is2faVerified ? 1 : 0)
        .input('is_biometric_verified', sql.Bit, t.isBiometricVerified ? 1 : 0)
        .input('created_at', sql.DateTime2(0), toDateOrNow(t.createdAt))
        .input('completed_at', sql.DateTime2(0), toNullableDate(t.completedAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                DECLARE @safeSrc NVARCHAR(36) = NULL;
                DECLARE @safeDst NVARCHAR(36) = NULL;
                IF @source_account_id IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.accounts WHERE account_id = @source_account_id)
                    SET @safeSrc = @source_account_id;
                IF @target_account_id IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.accounts WHERE account_id = @target_account_id)
                    SET @safeDst = @target_account_id;

                IF EXISTS (SELECT 1 FROM dbo.transactions WHERE transaction_id = @transaction_id)
                    UPDATE dbo.transactions
                    SET status = @status, is_2fa_verified = @is_2fa_verified,
                        is_biometric_verified = @is_biometric_verified, completed_at = @completed_at,
                        description = @description
                    WHERE transaction_id = @transaction_id;
                ELSE
                    INSERT INTO dbo.transactions (
                        transaction_id, user_id, transaction_type, source_account_id, target_account_id,
                        target_account_number, target_bank_code, receiver_name, amount, currency,
                        description, status, is_high_value, is_2fa_verified, is_biometric_verified,
                        created_at, completed_at
                    ) VALUES (
                        @transaction_id, @user_id, @transaction_type, @safeSrc, @safeDst,
                        @target_account_number, @target_bank_code, @receiver_name, @amount, @currency,
                        @description, @status, @is_high_value, @is_2fa_verified, @is_biometric_verified,
                        @created_at, @completed_at
                    );
            END
        `);
}

async function upsertOtpChallenge(pool, o) {
    if (!o || !o.challengeId || !o.transactionId || !o.userId) return;
    await pool.request()
        .input('challenge_id', sql.NVarChar(36), String(o.challengeId))
        .input('transaction_id', sql.NVarChar(36), String(o.transactionId))
        .input('user_id', sql.NVarChar(36), String(o.userId))
        .input('otp_hash', sql.NVarChar(255), String(o.otpHash || ''))
        .input('channel', sql.NVarChar(20), String(o.channel || 'SMS'))
        .input('attempts_count', sql.Int, Number(o.attemptsCount || 0))
        .input('max_attempts', sql.Int, Number(o.maxAttempts || 3))
        .input('is_used', sql.Bit, o.isUsed ? 1 : 0)
        .input('expires_at', sql.DateTime2(0), toDateOrNow(o.expiresAt))
        .input('status', sql.NVarChar(20), String(o.status || 'PENDING'))
        .input('created_at', sql.DateTime2(0), toDateOrNow(o.createdAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.transactions WHERE transaction_id = @transaction_id)
               AND EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.otp_challenges WHERE challenge_id = @challenge_id)
                    UPDATE dbo.otp_challenges
                    SET attempts_count = @attempts_count, is_used = @is_used, status = @status, expires_at = @expires_at
                    WHERE challenge_id = @challenge_id;
                ELSE
                    INSERT INTO dbo.otp_challenges (
                        challenge_id, transaction_id, user_id, otp_hash, channel,
                        attempts_count, max_attempts, is_used, expires_at, status, created_at
                    ) VALUES (
                        @challenge_id, @transaction_id, @user_id, @otp_hash, @channel,
                        @attempts_count, @max_attempts, @is_used, @expires_at, @status, @created_at
                    );
            END
        `);
}

async function upsertUtilityService(pool, s) {
    if (!s || !s.serviceId || !s.providerCode) return;
    await pool.request()
        .input('service_id', sql.NVarChar(36), String(s.serviceId))
        .input('provider_code', sql.NVarChar(50), String(s.providerCode))
        .input('service_name', sql.NVarChar(150), String(s.serviceName || s.providerCode))
        .input('service_type', sql.NVarChar(20), String(s.serviceType || 'ELECTRICITY'))
        .input('aggregator_gateway', sql.NVarChar(20), String(s.aggregatorGateway || 'VNPAY'))
        .input('status', sql.NVarChar(20), String(s.status || 'ACTIVE'))
        .input('created_at', sql.DateTime2(0), toDateOrNow(s.createdAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.utility_services WHERE service_id = @service_id)
                UPDATE dbo.utility_services
                SET service_name = @service_name, status = @status, aggregator_gateway = @aggregator_gateway
                WHERE service_id = @service_id;
            ELSE IF NOT EXISTS (SELECT 1 FROM dbo.utility_services WHERE provider_code = @provider_code)
                INSERT INTO dbo.utility_services (service_id, provider_code, service_name, service_type, aggregator_gateway, status, created_at)
                VALUES (@service_id, @provider_code, @service_name, @service_type, @aggregator_gateway, @status, @created_at);
        `);
}

async function upsertUtilityOrder(pool, o) {
    if (!o || !o.orderId || !o.userId || !o.serviceId) return;
    await pool.request()
        .input('order_id', sql.NVarChar(36), String(o.orderId))
        .input('user_id', sql.NVarChar(36), String(o.userId))
        .input('service_id', sql.NVarChar(36), String(o.serviceId))
        .input('transaction_id', sql.NVarChar(36), o.transactionId ? String(o.transactionId) : null)
        .input('provider_customer_id', sql.NVarChar(100), String(o.providerCustomerId || ''))
        .input('total_amount', sql.Decimal(18, 2), Number(o.totalAmount || 0))
        .input('metadata_payload', sql.NVarChar(sql.MAX), o.metadataPayload ? String(o.metadataPayload) : null)
        .input('status', sql.NVarChar(20), String(o.status || 'PENDING'))
        .input('hold_expires_at', sql.DateTime2(0), toNullableDate(o.holdExpiresAt))
        .input('created_at', sql.DateTime2(0), toDateOrNow(o.createdAt))
        .query(`
            DECLARE @resolvedServiceId NVARCHAR(36) = NULL;
            IF EXISTS (SELECT 1 FROM dbo.utility_services WHERE service_id = @service_id)
                SET @resolvedServiceId = @service_id;
            ELSE
                SELECT TOP 1 @resolvedServiceId = service_id FROM dbo.utility_services;

            DECLARE @safeTxId NVARCHAR(36) = NULL;
            IF @transaction_id IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.transactions WHERE transaction_id = @transaction_id)
                SET @safeTxId = @transaction_id;

            IF @resolvedServiceId IS NOT NULL AND EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.utility_orders WHERE order_id = @order_id)
                    UPDATE dbo.utility_orders
                    SET status = @status, transaction_id = @safeTxId, metadata_payload = @metadata_payload
                    WHERE order_id = @order_id;
                ELSE
                    INSERT INTO dbo.utility_orders (
                        order_id, user_id, service_id, transaction_id, provider_customer_id,
                        total_amount, metadata_payload, status, hold_expires_at, created_at
                    ) VALUES (
                        @order_id, @user_id, @resolvedServiceId, @safeTxId, @provider_customer_id,
                        @total_amount, @metadata_payload, @status, @hold_expires_at, @created_at
                    );
            END
        `);
}

async function upsertBranch(pool, b) {
    if (!b || !b.branchId) return;
    await pool.request()
        .input('branch_id', sql.NVarChar(36), String(b.branchId))
        .input('name', sql.NVarChar(150), String(b.name || ''))
        .input('branch_type', sql.NVarChar(20), String(b.branchType || 'BOTH'))
        .input('address', sql.NVarChar(300), String(b.address || ''))
        .input('latitude', sql.Float, Number(b.latitude || 0))
        .input('longitude', sql.Float, Number(b.longitude || 0))
        .input('opening_hours', sql.NVarChar(100), b.openingHours ? String(b.openingHours) : null)
        .input('status', sql.NVarChar(20), String(b.status || 'OPEN'))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.bank_branches WHERE branch_id = @branch_id)
                UPDATE dbo.bank_branches
                SET name = @name, branch_type = @branch_type, address = @address,
                    latitude = @latitude, longitude = @longitude, opening_hours = @opening_hours, status = @status
                WHERE branch_id = @branch_id;
            ELSE
                INSERT INTO dbo.bank_branches (branch_id, name, branch_type, address, latitude, longitude, opening_hours, status)
                VALUES (@branch_id, @name, @branch_type, @address, @latitude, @longitude, @opening_hours, @status);
        `);
}

async function upsertChatSession(pool, s) {
    if (!s || !s.sessionId || !s.userId) return;
    await pool.request()
        .input('session_id', sql.NVarChar(36), String(s.sessionId))
        .input('user_id', sql.NVarChar(36), String(s.userId))
        .input('status', sql.NVarChar(20), String(s.status || 'ACTIVE'))
        .input('started_at', sql.DateTime2(0), toDateOrNow(s.startedAt))
        .input('ended_at', sql.DateTime2(0), toNullableDate(s.endedAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.users WHERE user_id = @user_id)
            BEGIN
                IF EXISTS (SELECT 1 FROM dbo.chatbot_sessions WHERE session_id = @session_id)
                    UPDATE dbo.chatbot_sessions SET status = @status, ended_at = @ended_at WHERE session_id = @session_id;
                ELSE
                    INSERT INTO dbo.chatbot_sessions (session_id, user_id, status, started_at, ended_at)
                    VALUES (@session_id, @user_id, @status, @started_at, @ended_at);
            END
        `);
}

async function upsertChatMessage(pool, m) {
    if (!m || !m.messageId || !m.sessionId) return;
    await pool.request()
        .input('message_id', sql.NVarChar(36), String(m.messageId))
        .input('session_id', sql.NVarChar(36), String(m.sessionId))
        .input('sender', sql.NVarChar(10), String(m.sender || 'BOT'))
        .input('input_type', sql.NVarChar(20), String(m.inputType || 'TEXT'))
        .input('message_text', sql.NVarChar(sql.MAX), String(m.messageText || ''))
        .input('detected_intent', sql.NVarChar(50), m.detectedIntent ? String(m.detectedIntent) : null)
        .input('extracted_entities_json', sql.NVarChar(sql.MAX), m.extractedEntitiesJson ? String(m.extractedEntitiesJson) : null)
        .input('action_type', sql.NVarChar(20), String(m.actionType || 'NONE'))
        .input('action_destination', sql.NVarChar(200), m.actionDestination ? String(m.actionDestination) : null)
        .input('action_params_json', sql.NVarChar(sql.MAX), m.actionParamsJson ? String(m.actionParamsJson) : null)
        .input('created_at', sql.DateTime2(0), toDateOrNow(m.createdAt))
        .query(`
            IF EXISTS (SELECT 1 FROM dbo.chatbot_sessions WHERE session_id = @session_id)
            BEGIN
                IF NOT EXISTS (SELECT 1 FROM dbo.chat_messages WHERE message_id = @message_id)
                    INSERT INTO dbo.chat_messages (
                        message_id, session_id, sender, input_type, message_text,
                        detected_intent, extracted_entities_json, action_type,
                        action_destination, action_params_json, created_at
                    ) VALUES (
                        @message_id, @session_id, @sender, @input_type, @message_text,
                        @detected_intent, @extracted_entities_json, @action_type,
                        @action_destination, @action_params_json, @created_at
                    );
            END
        `);
}

const HANDLERS = {
    user: upsertUser,
    account: upsertAccount,
    saving_rate: upsertSavingRate,
    saving_detail: upsertSavingDetail,
    mortgage_detail: upsertMortgageDetail,
    ekyc: upsertEkyc,
    audit_log: upsertAuditLog,
    transaction: upsertTransaction,
    otp_challenge: upsertOtpChallenge,
    utility_service: upsertUtilityService,
    utility_order: upsertUtilityOrder,
    bank_branch: upsertBranch,
    chat_session: upsertChatSession,
    chat_message: upsertChatMessage
};

/**
 * POST /v1/sync/upsert
 * Đồng bộ đơn lẻ 1 bản ghi vừa thay đổi từ SQLite local lên SQL Server (Write-Through Cache -> Backend DB).
 */
router.post('/upsert', async (req, res) => {
    const { entity, record } = req.body || {};
    const handler = HANDLERS[entity];
    if (!handler || !record) {
        return res.status(400).json({ code: 'INVALID_SYNC_PAYLOAD', message: 'Thiếu entity hợp lệ hoặc record' });
    }
    try {
        const pool = await getPool();
        await handler(pool, record);
        return res.status(200).json({ synced: true, entity });
    } catch (err) {
        console.error(`Sync upsert error [${entity}]:`, err.message);
        return res.status(500).json({ code: 'SYNC_ERROR', message: err.message });
    }
});

/**
 * POST /v1/sync/snapshot
 * Đồng bộ toàn bộ 14 bảng từ SQLite cache lên SQL Server theo đúng thứ tự khóa ngoại (cha -> con).
 */
router.post('/snapshot', async (req, res) => {
    const body = req.body || {};
    const order = [
        ['users', upsertUser],
        ['accounts', upsertAccount],
        ['savingRates', upsertSavingRate],
        ['savingDetails', upsertSavingDetail],
        ['mortgageDetails', upsertMortgageDetail],
        ['ekycList', upsertEkyc],
        ['auditLogs', upsertAuditLog],
        ['transactions', upsertTransaction],
        ['otpChallenges', upsertOtpChallenge],
        ['utilityServices', upsertUtilityService],
        ['utilityOrders', upsertUtilityOrder],
        ['branches', upsertBranch],
        ['chatSessions', upsertChatSession],
        ['chatMessages', upsertChatMessage]
    ];

    try {
        const pool = await getPool();
        const counts = {};
        for (const [key, fn] of order) {
            const list = Array.isArray(body[key]) ? body[key] : [];
            let syncedCount = 0;
            for (const item of list) {
                await fn(pool, item);
                syncedCount += 1;
            }
            counts[key] = syncedCount;
        }
        return res.status(200).json({ synced: true, counts });
    } catch (err) {
        console.error('Sync snapshot error:', err.message);
        return res.status(500).json({ code: 'SYNC_SNAPSHOT_ERROR', message: err.message });
    }
});

module.exports = router;
