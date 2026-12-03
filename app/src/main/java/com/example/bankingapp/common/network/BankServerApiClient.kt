package com.example.bankingapp.common.network

import android.content.Context
import com.example.bankingapp.features.utilities.CatalogOffer
import com.example.bankingapp.features.utilities.FlightOffer
import com.example.bankingapp.features.utilities.UtilityServiceType
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class RemoteChatReply(
    val replyText: String,
    val intent: String,
    val actionLabel: String?,
    val deepLink: String?,
    val aiProvider: String,
    val aiModel: String?
)

/**
 * REST API Client kết nối ứng dụng chính BakaBank (`app/`) tới `BankServer` (`http://10.0.2.2:3030/v1`).
 * Hỗ trợ xác thực JWT (`/v1/auth/login` + fallback `/v1/dev/seed`), truy vấn chuyến bay thật từ Duffel API
 * (`/v1/utilities/catalog/FLIGHT`) và danh mục tiện ích (`/v1/utilities/catalog/:type`).
 */
object BankServerApiClient {

    private const val PREF_NAME = "bakabank_server_prefs"
    private const val KEY_BASE_URL = "bank_server_base_url"

    const val DEFAULT_EMULATOR_BASE_URL = "http://10.0.2.2:3030/v1"

    @Volatile
    var baseUrl: String = DEFAULT_EMULATOR_BASE_URL
        private set

    @Volatile
    var accessToken: String? = null
        private set

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 20_000
    private val syncExecutor = Executors.newSingleThreadExecutor()

    fun initFromPrefs(context: Context) {
        val saved = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BASE_URL, null)
            ?.trim()
        if (!saved.isNullOrBlank()) {
            setServerBaseUrl(saved)
        }
    }

    fun saveServerBaseUrl(context: Context, rawUrl: String) {
        setServerBaseUrl(rawUrl)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, baseUrl)
            .apply()
    }

    fun setServerBaseUrl(rawUrl: String) {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isNotEmpty()) {
            val normalized = if (cleaned.endsWith("/v1")) cleaned else "$cleaned/v1"
            if (normalized != baseUrl) {
                baseUrl = normalized
                accessToken = null
            }
        }
    }

    fun clearAuthToken() {
        accessToken = null
    }

    fun healthUrl(): String {
        return baseUrl.removeSuffix("/v1").trimEnd('/') + "/health"
    }

    fun checkHealthSync(): Boolean {
        return try {
            val conn = (URL(healthUrl()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3_000
                readTimeout = 3_000
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    @Throws(Exception::class)
    fun ensureAuthenticatedSync(username: String = "nguyenvana"): String {
        accessToken?.takeIf { it.isNotBlank() }?.let { return it }

        return try {
            val body = JSONObject().put("username", username)
            val res = requestJsonSync("POST", "/auth/login", body = body, requireAuth = false)
            val token = res.optString("access_token")
            if (token.isNotBlank()) {
                accessToken = token
                return token
            }
            seedAndFetchTokenSync()
        } catch (_: Exception) {
            seedAndFetchTokenSync()
        }
    }

    @Throws(Exception::class)
    private fun seedAndFetchTokenSync(): String {
        val seedRes = requestJsonSync("POST", "/dev/seed", body = JSONObject(), requireAuth = false)
        val token = seedRes.optString("test_jwt_token")
        if (token.isBlank()) {
            throw IllegalStateException("BankServer không trả về JWT token sau khi khởi tạo dữ liệu")
        }
        accessToken = token
        return token
    }

    @Throws(Exception::class)
    fun searchFlightsSync(
        origin: String,
        destination: String,
        departureDate: String
    ): List<FlightOffer> {
        ensureAuthenticatedSync()
        val fromCode = URLEncoder.encode(origin.trim().uppercase(), "UTF-8")
        val toCode = URLEncoder.encode(destination.trim().uppercase(), "UTF-8")
        val dateParam = URLEncoder.encode(departureDate.trim(), "UTF-8")
        val path = "/utilities/catalog/FLIGHT?from=$fromCode&to=$toCode&date=$dateParam"
        val json = requestJsonSync("GET", path, requireAuth = true)
        return parseFlightCatalogJson(json.toString(), origin.trim().uppercase(), destination.trim().uppercase(), departureDate.trim())
    }

    @Throws(Exception::class)
    fun fetchCatalogSync(
        serviceType: UtilityServiceType,
        query: String? = null,
        city: String? = null
    ): List<CatalogOffer> {
        ensureAuthenticatedSync()
        val params = mutableListOf<String>()
        if (!query.isNullOrBlank()) params += "q=${URLEncoder.encode(query.trim(), "UTF-8")}"
        if (!city.isNullOrBlank()) params += "city=${URLEncoder.encode(city.trim().uppercase(), "UTF-8")}"
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val path = "/utilities/catalog/${serviceType.name}$qs"
        val json = requestJsonSync("GET", path, requireAuth = true)
        return parseCatalogJson(json.toString())
    }

    @Throws(Exception::class)
    fun sendChatMessageSync(
        message: String,
        sessionId: String? = null,
        clientContextSummary: String? = null
    ): RemoteChatReply {
        val body = JSONObject().apply {
            put("message", message)
            if (!sessionId.isNullOrBlank()) put("session_id", sessionId)
            if (!clientContextSummary.isNullOrBlank()) put("client_context", clientContextSummary)
        }
        val json = requestJsonSync("POST", "/chat", body = body, requireAuth = false)
        val replyText = json.optString("message_text").ifBlank { json.optString("message") }
        val intent = json.optString("intent").ifBlank { "GENERAL_HELP" }
        val actionObj = json.optJSONObject("action")
        val actionLabel = actionObj?.optString("action_label")?.takeIf { it.isNotBlank() }
            ?: json.optString("tool_title").takeIf { it.isNotBlank() }?.let { "Mở $it" }
        val deepLink = actionObj?.optString("action_deep_link")?.takeIf { it.isNotBlank() }
            ?: actionObj?.optString("destination")?.takeIf { it.isNotBlank() }
        val aiProvider = json.optString("ai_provider").ifBlank { "gemini" }
        val aiModel = json.optString("ai_model").takeIf { it.isNotBlank() }

        return RemoteChatReply(
            replyText = replyText,
            intent = intent,
            actionLabel = actionLabel,
            deepLink = deepLink,
            aiProvider = aiProvider,
            aiModel = aiModel
        )
    }

    /**
     * Write-through đồng bộ bất đồng bộ 1 bản ghi từ SQLite cache lên SQL Server (`POST /v1/sync/upsert`).
     * Chạy tuần tự trên single-thread executor để đảm bảo thứ tự cha -> con và không chặn UI;
     * nếu server đang tắt thì âm thầm bỏ qua để app tiếp tục chạy mượt với SQLite local.
     */
    fun syncRecordAsync(entity: String, record: JSONObject) {
        syncExecutor.execute {
            try {
                val payload = JSONObject().apply {
                    put("entity", entity)
                    put("record", record)
                }
                requestJsonSync("POST", "/sync/upsert", body = payload, requireAuth = false)
            } catch (_: Exception) {
                // Offline fallback: local SQLite already persisted the record safely
            }
        }
    }

    /**
     * Đồng bộ toàn bộ 14 bảng từ SQLite cache lên SQL Server (`POST /v1/sync/snapshot`).
     */
    fun syncSnapshotAsync(snapshot: JSONObject) {
        syncExecutor.execute {
            try {
                requestJsonSync("POST", "/sync/snapshot", body = snapshot, requireAuth = false)
            } catch (_: Exception) {
                // Offline fallback
            }
        }
    }

    @Throws(Exception::class)
    private fun requestJsonSync(
        method: String,
        path: String,
        body: JSONObject? = null,
        requireAuth: Boolean = true,
        retriedAuth: Boolean = false
    ): JSONObject {
        val url = URL("$baseUrl$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            if (requireAuth) {
                val token = accessToken
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }

        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                    writer.flush()
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawText = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            if (code == 401 && requireAuth && !retriedAuth) {
                accessToken = null
                ensureAuthenticatedSync()
                return requestJsonSync(method, path, body, requireAuth = true, retriedAuth = true)
            }

            if (code !in 200..299) {
                val errMsg = try {
                    JSONObject(rawText).optString("message").ifBlank { "HTTP $code" }
                } catch (_: Exception) {
                    "HTTP $code"
                }
                throw IllegalStateException("BankServer lỗi ($code): $errMsg")
            }

            return if (rawText.isBlank()) JSONObject() else JSONObject(rawText)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Pure parser cho response `GET /v1/utilities/catalog/FLIGHT` từ BankServer (Duffel API).
     * Tách riêng để dễ unit test độc lập không cần mạng.
     */
    fun parseFlightCatalogJson(
        jsonText: String,
        defaultOrigin: String = "SGN",
        defaultDestination: String = "HAN",
        defaultDate: String = ""
    ): List<FlightOffer> {
        val root = JSONObject(jsonText)
        val items = root.optJSONArray("items") ?: JSONArray()
        val result = mutableListOf<FlightOffer>()

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val details = item.optJSONObject("details") ?: JSONObject()
            val offerId = details.optString("duffel_offer_id")
                .ifBlank { item.optString("catalog_item_id") }
                .ifBlank { "OFFER-$i" }
            val airline = details.optString("airline").ifBlank { "Duffel Airways" }
            val flightNumber = details.optString("flight_number").ifBlank { "FL${100 + i}" }
            val fromCode = details.optString("from").ifBlank { defaultOrigin }.uppercase()
            val fromName = details.optString("from_name").ifBlank { fromCode }
            val toCode = details.optString("to").ifBlank { defaultDestination }.uppercase()
            val toName = details.optString("to_name").ifBlank { toCode }
            val date = details.optString("date").ifBlank { defaultDate }
            val depTime = details.optString("departure").ifBlank { "08:00" }
            val arrTime = details.optString("arrival").ifBlank { "10:10" }
            val priceLong = item.optLong("price", 0L).coerceAtLeast(0L)
            val originalAmt = details.optDouble("original_amount", 0.0)
            val originalCur = details.optString("original_currency").ifBlank { item.optString("currency", "VND") }
            val providerCode = item.optString("provider_code").ifBlank { "DUFFEL" }
            val title = item.optString("title")
                .ifBlank { "$airline $flightNumber: $fromCode → $toCode" }

            result += FlightOffer(
                offerId = offerId,
                providerCode = providerCode,
                airline = airline,
                flightNumber = flightNumber,
                origin = fromCode,
                originName = fromName,
                destination = toCode,
                destinationName = toName,
                departureDate = date,
                departureTime = depTime,
                arrivalTime = arrTime,
                priceVnd = BigDecimal.valueOf(priceLong),
                originalAmount = originalAmt,
                originalCurrency = originalCur,
                title = title,
                isLiveDuffel = true
            )
        }
        return result.sortedBy { it.priceVnd }
    }

    /**
     * Pure parser cho response `GET /v1/utilities/catalog/:type` (HOTEL, MOVIE, ECOMMERCE).
     */
    fun parseCatalogJson(jsonText: String): List<CatalogOffer> {
        val root = JSONObject(jsonText)
        val items = root.optJSONArray("items") ?: JSONArray()
        val result = mutableListOf<CatalogOffer>()

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val details = item.optJSONObject("details") ?: JSONObject()
            val catalogId = item.optString("catalog_item_id").ifBlank { "CAT-$i" }
            val type = item.optString("service_type")
            val provider = item.optString("provider_code").ifBlank { "PARTNER" }
            val title = item.optString("title").ifBlank { catalogId }
            val priceLong = item.optLong("price", 0L).coerceAtLeast(0L)
            val subtitle = details.optString("address")
                .ifBlank { details.optString("cinema") }
                .ifBlank { details.optString("merchant") }
                .ifBlank { provider }

            result += CatalogOffer(
                catalogItemId = catalogId,
                serviceType = type,
                providerCode = provider,
                title = title,
                priceVnd = BigDecimal.valueOf(priceLong),
                subtitle = subtitle,
                isLiveFromServer = true
            )
        }
        return result
    }
}
