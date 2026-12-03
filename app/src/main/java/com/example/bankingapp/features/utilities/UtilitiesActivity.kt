package com.example.bankingapp.features.utilities

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.network.BankServerApiClient
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.UiFilterHelper
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.TransactionConfirmActivity
import com.google.android.material.button.MaterialButton
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class UtilitiesActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PRESELECT_TYPE = "extra_preselect_type"
    }

    private lateinit var spinnerUtilityAccount: Spinner
    private lateinit var tvSelectedServiceTitle: TextView
    private lateinit var tvSelectedServiceProvider: TextView
    private lateinit var layoutFlightSearch: LinearLayout
    private lateinit var etFlightOrigin: EditText
    private lateinit var etFlightDestination: EditText
    private lateinit var etFlightDate: EditText
    private lateinit var btnSearchFlights: MaterialButton
    private lateinit var btnConfigureServer: MaterialButton
    private lateinit var tvFlightSearchStatus: TextView
    private lateinit var tvRefInputLabel: TextView
    private lateinit var etUtilityRef: EditText
    private lateinit var btnLookupBillOrCarrier: MaterialButton
    private lateinit var tvLookupResult: TextView
    private lateinit var tvQuickOptionsLabel: TextView
    private lateinit var containerQuickOptions: LinearLayout
    private lateinit var etUtilityAmount: EditText
    private lateinit var etUtilityNote: EditText
    private lateinit var tvUtilityError: TextView
    private lateinit var containerUtilityOrders: LinearLayout

    private lateinit var categoryButtons: List<MaterialButton>
    private var selectedType = UtilityServiceType.ELECTRICITY
    private var displayedAccounts: List<BankAccount> = emptyList()
    private var selectedDuffelOfferId: String? = null
    private var selectedCatalogItemId: String? = null

    private val networkExecutor = Executors.newCachedThreadPool()
    private val requestSeq = AtomicInteger(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_utilities)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        spinnerUtilityAccount = findViewById(R.id.spinnerUtilityAccount)
        tvSelectedServiceTitle = findViewById(R.id.tvSelectedServiceTitle)
        tvSelectedServiceProvider = findViewById(R.id.tvSelectedServiceProvider)
        layoutFlightSearch = findViewById(R.id.layoutFlightSearch)
        etFlightOrigin = findViewById(R.id.etFlightOrigin)
        etFlightDestination = findViewById(R.id.etFlightDestination)
        etFlightDate = findViewById(R.id.etFlightDate)
        btnSearchFlights = findViewById(R.id.btnSearchFlights)
        btnConfigureServer = findViewById(R.id.btnConfigureServer)
        tvFlightSearchStatus = findViewById(R.id.tvFlightSearchStatus)
        tvRefInputLabel = findViewById(R.id.tvRefInputLabel)
        etUtilityRef = findViewById(R.id.etUtilityRef)
        btnLookupBillOrCarrier = findViewById(R.id.btnLookupBillOrCarrier)
        tvLookupResult = findViewById(R.id.tvLookupResult)
        tvQuickOptionsLabel = findViewById(R.id.tvQuickOptionsLabel)
        containerQuickOptions = findViewById(R.id.containerQuickOptions)
        etUtilityAmount = findViewById(R.id.etUtilityAmount)
        etUtilityNote = findViewById(R.id.etUtilityNote)
        tvUtilityError = findViewById(R.id.tvUtilityError)
        containerUtilityOrders = findViewById(R.id.containerUtilityOrders)

        etFlightDate.setText(defaultUpcomingFlightDate())

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }

        val btnElec = findViewById<MaterialButton>(R.id.btnSvcElec)
        val btnWater = findViewById<MaterialButton>(R.id.btnSvcWater)
        val btnTopup = findViewById<MaterialButton>(R.id.btnSvcTopup)
        val btnFlight = findViewById<MaterialButton>(R.id.btnSvcFlight)
        val btnMovie = findViewById<MaterialButton>(R.id.btnSvcMovie)
        val btnHotel = findViewById<MaterialButton>(R.id.btnSvcHotel)
        val btnEcom = findViewById<MaterialButton>(R.id.btnSvcEcom)
        categoryButtons = listOf(btnElec, btnWater, btnTopup, btnFlight, btnMovie, btnHotel, btnEcom)

        val typeButtonMap = listOf(
            UtilityServiceType.ELECTRICITY to btnElec,
            UtilityServiceType.WATER to btnWater,
            UtilityServiceType.PHONE_TOPUP to btnTopup,
            UtilityServiceType.FLIGHT to btnFlight,
            UtilityServiceType.MOVIE to btnMovie,
            UtilityServiceType.HOTEL to btnHotel,
            UtilityServiceType.ECOMMERCE to btnEcom
        )

        typeButtonMap.forEach { (type, btn) ->
            btn.setOnClickListener {
                selectServiceType(type, btn)
            }
        }

        btnSearchFlights.setOnClickListener { searchFlightsFromDuffel() }
        btnConfigureServer.setOnClickListener { showServerConfigDialog() }
        btnLookupBillOrCarrier.setOnClickListener { handleLookup() }
        findViewById<MaterialButton>(R.id.btnPayUtility).setOnClickListener { handlePayUtility() }

        val initialTypeName = intent.getStringExtra(EXTRA_PRESELECT_TYPE)
        val initialType = UtilityServiceType.values().firstOrNull { it.name.equals(initialTypeName, ignoreCase = true) }
            ?: UtilityServiceType.ELECTRICITY
        val initialBtn = typeButtonMap.first { it.first == initialType }.second

        refreshAccounts()
        selectServiceType(initialType, initialBtn)
        renderOrders()
    }

    override fun onResume() {
        super.onResume()
        refreshAccounts()
        renderOrders()
    }

    override fun onDestroy() {
        super.onDestroy()
        networkExecutor.shutdownNow()
    }

    private fun defaultUpcomingFlightDate(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 14)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun showServerConfigDialog() {
        val input = EditText(this).apply {
            hint = "http://10.0.2.2:3030"
            setText(BankServerApiClient.baseUrl.removeSuffix("/v1"))
            setPadding(36, 24, 36, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Địa chỉ BankServer")
            .setMessage("Emulator dùng http://10.0.2.2:3030\nĐiện thoại thật cùng Wi-Fi dùng IP LAN (VD: http://192.168.x.x:3030)")
            .setView(input)
            .setPositiveButton("Lưu & Tìm lại") { _, _ ->
                val raw = input.text.toString().trim()
                if (raw.startsWith("http://") || raw.startsWith("https://")) {
                    BankServerApiClient.saveServerBaseUrl(this, raw)
                    Toast.makeText(this, "Đã lưu server: ${BankServerApiClient.baseUrl}", Toast.LENGTH_SHORT).show()
                    if (selectedType == UtilityServiceType.FLIGHT) {
                        searchFlightsFromDuffel()
                    }
                } else {
                    Toast.makeText(this, "URL phải bắt đầu bằng http:// hoặc https://", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Mặc định Emulator") { _, _ ->
                BankServerApiClient.saveServerBaseUrl(this, BankServerApiClient.DEFAULT_EMULATOR_BASE_URL)
                if (selectedType == UtilityServiceType.FLIGHT) {
                    searchFlightsFromDuffel()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun refreshAccounts() {
        val selectedPos = spinnerUtilityAccount.selectedItemPosition.coerceAtLeast(0)
        val userId = DemoSessionProvider.activeCustomerId()
        displayedAccounts = DemoSessionProvider.accountService.getAccountsByUserId(userId)
            .filter { it.accountType != AccountType.MORTGAGE }
        val labels = displayedAccounts.map { acc ->
            "${FormatAndSecurityUtils.accountTypeLabel(acc.accountType)} (${acc.accountNumber}) — ${FormatAndSecurityUtils.formatVnd(acc.balance)}"
        }
        spinnerUtilityAccount.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        if (selectedPos < labels.size) {
            spinnerUtilityAccount.setSelection(selectedPos)
        }
    }

    private fun selectServiceType(type: UtilityServiceType, activeBtn: MaterialButton) {
        selectedType = type
        selectedDuffelOfferId = null
        selectedCatalogItemId = null
        UiFilterHelper.highlightSelectedFilter(this, activeBtn, categoryButtons, R.color.bank_primary)
        tvUtilityError.visibility = View.GONE
        tvLookupResult.visibility = View.GONE
        tvFlightSearchStatus.visibility = View.GONE
        layoutFlightSearch.visibility = if (type == UtilityServiceType.FLIGHT) View.VISIBLE else View.GONE

        val service = DemoSessionProvider.utilityEngine.getServiceByType(type)
        tvSelectedServiceTitle.text = service?.serviceName ?: type.labelVi
        tvSelectedServiceProvider.text = "Đối tác: ${service?.providerCode ?: "PARTNER"} • Cổng: ${service?.aggregatorGateway ?: "VNPAY"}"

        containerQuickOptions.removeAllViews()
        when (type) {
            UtilityServiceType.ELECTRICITY -> {
                tvRefInputLabel.text = "Mã khách hàng EVN"
                etUtilityRef.setText("PE010012345")
                etUtilityAmount.setText("845000")
                etUtilityNote.setText("Thanh toán tiền điện EVN kỳ 11/2026")
                btnLookupBillOrCarrier.visibility = View.VISIBLE
                btnLookupBillOrCarrier.text = "Tra cứu nợ"
                tvQuickOptionsLabel.visibility = View.GONE
            }
            UtilityServiceType.WATER -> {
                tvRefInputLabel.text = "Mã danh bạ Nước (SAWACO)"
                etUtilityRef.setText("NUOC998877")
                etUtilityAmount.setText("215000")
                etUtilityNote.setText("Thanh toán tiền nước SAWACO")
                btnLookupBillOrCarrier.visibility = View.VISIBLE
                btnLookupBillOrCarrier.text = "Tra cứu nợ"
                tvQuickOptionsLabel.visibility = View.GONE
            }
            UtilityServiceType.PHONE_TOPUP -> {
                tvRefInputLabel.text = "Số điện thoại cần nạp"
                etUtilityRef.setText("0901234567")
                etUtilityAmount.setText("100000")
                etUtilityNote.setText("Nạp tiền điện thoại trả trước")
                btnLookupBillOrCarrier.visibility = View.VISIBLE
                btnLookupBillOrCarrier.text = "Nhận diện mạng"
                tvQuickOptionsLabel.text = "Chọn nhanh mệnh giá nạp:"
                addQuickPicks(
                    listOf(
                        "50,000 VNĐ" to ("50000" to "Nạp ĐT 50,000 VNĐ"),
                        "100,000 VNĐ" to ("100000" to "Nạp ĐT 100,000 VNĐ"),
                        "200,000 VNĐ" to ("200000" to "Nạp ĐT 200,000 VNĐ"),
                        "500,000 VNĐ" to ("500000" to "Nạp ĐT 500,000 VNĐ")
                    )
                )
            }
            UtilityServiceType.FLIGHT -> {
                tvRefInputLabel.text = "Mã chuyến bay / Offer ID"
                etUtilityRef.setText("")
                etUtilityAmount.setText("")
                etUtilityNote.setText("")
                btnLookupBillOrCarrier.visibility = View.GONE
                tvQuickOptionsLabel.text = "Kết quả tìm chuyến bay (Duffel API):"
                tvQuickOptionsLabel.visibility = View.VISIBLE
                searchFlightsFromDuffel()
            }
            UtilityServiceType.MOVIE -> {
                tvRefInputLabel.text = "Rạp & Ghế CGV"
                etUtilityRef.setText("CGV-VIVOCITY-G12-G13")
                etUtilityAmount.setText("240000")
                etUtilityNote.setText("Đặt 2 vé xem phim CGV VivoCity Q7")
                btnLookupBillOrCarrier.visibility = View.GONE
                tvQuickOptionsLabel.text = "Danh mục phim & suất chiếu:"
                addQuickPicks(
                    listOf(
                        "2 Vé 2D Tiêu chuẩn (200,000 VNĐ)" to ("200000" to "2 Vé xem phim CGV Tiêu chuẩn"),
                        "2 Vé IMAX VIP (380,000 VNĐ)" to ("380000" to "2 Vé xem phim CGV IMAX VIP")
                    )
                )
                loadCatalogFromServer(UtilityServiceType.MOVIE)
            }
            UtilityServiceType.HOTEL -> {
                tvRefInputLabel.text = "Tên Khách sạn / Số đêm"
                etUtilityRef.setText("HTL-MUONGTHANH-LUXURY-SGN")
                etUtilityAmount.setText("1650000")
                etUtilityNote.setText("Đặt phòng Khách sạn 1 đêm")
                btnLookupBillOrCarrier.visibility = View.GONE
                tvQuickOptionsLabel.text = "Danh mục khách sạn:"
                addQuickPicks(
                    listOf(
                        "Phòng Deluxe Q1 1 đêm (1,650,000 VNĐ)" to ("1650000" to "Đặt phòng Deluxe Q1 1 đêm"),
                        "Resort Nha Trang 2 đêm (4,200,000 VNĐ)" to ("4200000" to "Đặt Resort Nha Trang 2 đêm")
                    )
                )
                loadCatalogFromServer(UtilityServiceType.HOTEL)
            }
            UtilityServiceType.ECOMMERCE -> {
                tvRefInputLabel.text = "Mã đơn hàng mua sắm"
                etUtilityRef.setText("ORD-SHOPEE-889911")
                etUtilityAmount.setText("650000")
                etUtilityNote.setText("Thanh toán đơn hàng mua sắm trực tuyến")
                btnLookupBillOrCarrier.visibility = View.GONE
                tvQuickOptionsLabel.text = "Sản phẩm / Đơn hàng:"
                addQuickPicks(
                    listOf(
                        "Đơn Phụ kiện Công nghệ (650,000 VNĐ)" to ("650000" to "Thanh toán đơn Phụ kiện"),
                        "Đơn Điện máy (14,900,000 VNĐ)" to ("14900000" to "Thanh toán đơn Điện máy")
                    )
                )
                loadCatalogFromServer(UtilityServiceType.ECOMMERCE)
            }
        }
    }

    private fun searchFlightsFromDuffel() {
        tvUtilityError.visibility = View.GONE
        val origin = etFlightOrigin.text.toString().trim().uppercase()
        val dest = etFlightDestination.text.toString().trim().uppercase()
        val date = etFlightDate.text.toString().trim()

        if (!origin.matches(Regex("^[A-Z]{3}$")) || !dest.matches(Regex("^[A-Z]{3}$"))) {
            showError("Mã sân bay IATA phải gồm 3 chữ cái (VD: SGN, HAN, DAD, PQC)")
            return
        }
        if (origin == dest) {
            showError("Điểm đi và điểm đến không được trùng nhau")
            return
        }
        if (!date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            showError("Ngày bay phải theo định dạng YYYY-MM-DD (VD: 2026-12-20)")
            return
        }

        val mySeq = requestSeq.incrementAndGet()
        btnSearchFlights.isEnabled = false
        btnSearchFlights.text = "Đang tìm..."
        tvFlightSearchStatus.visibility = View.VISIBLE
        tvFlightSearchStatus.setBackgroundResource(R.drawable.bg_badge_info)
        tvFlightSearchStatus.setTextColor(ContextCompat.getColor(this, R.color.status_info_text))
        tvFlightSearchStatus.text = "Đang truy vấn Duffel API qua BankServer (${BankServerApiClient.baseUrl}) cho chặng $origin → $dest ($date)..."
        containerQuickOptions.removeAllViews()

        networkExecutor.execute {
            try {
                val offers = BankServerApiClient.searchFlightsSync(origin, dest, date)
                runOnUiThread {
                    if (isFinishing || isDestroyed || requestSeq.get() != mySeq || selectedType != UtilityServiceType.FLIGHT) return@runOnUiThread
                    btnSearchFlights.isEnabled = true
                    btnSearchFlights.text = "Tìm chuyến bay (Duffel)"

                    if (offers.isEmpty()) {
                        tvFlightSearchStatus.setBackgroundResource(R.drawable.bg_badge_warning)
                        tvFlightSearchStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
                        tvFlightSearchStatus.text = "Duffel API không trả về chuyến bay cho chặng $origin → $dest ngày $date. Hãy thử ngày hoặc sân bay khác."
                    } else {
                        tvFlightSearchStatus.setBackgroundResource(R.drawable.bg_badge_success)
                        tvFlightSearchStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
                        tvFlightSearchStatus.text = "Đã tải ${offers.size} chuyến bay trực tiếp từ Duffel API qua BankServer ($origin → $dest • $date)"
                        renderFlightOffers(offers.take(8))
                    }
                }
            } catch (e: Exception) {
                val fallbackOffers = buildFallbackFlights(origin, dest, date)
                runOnUiThread {
                    if (isFinishing || isDestroyed || requestSeq.get() != mySeq || selectedType != UtilityServiceType.FLIGHT) return@runOnUiThread
                    btnSearchFlights.isEnabled = true
                    btnSearchFlights.text = "Tìm chuyến bay (Duffel)"
                    tvFlightSearchStatus.setBackgroundResource(R.drawable.bg_badge_warning)
                    tvFlightSearchStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
                    tvFlightSearchStatus.text = "Chưa kết nối được BankServer (${e.message ?: "offline"}) — hiển thị ${fallbackOffers.size} chuyến dự phòng cho $origin → $dest"
                    renderFlightOffers(fallbackOffers)
                }
            }
        }
    }

    private fun buildFallbackFlights(origin: String, dest: String, date: String): List<FlightOffer> {
        return listOf(
            FlightOffer(
                offerId = "FALLBACK-${origin}-${dest}-01",
                providerCode = "VNA",
                airline = "Vietnam Airlines (Dự phòng)",
                flightNumber = "VN240",
                origin = origin,
                originName = origin,
                destination = dest,
                destinationName = dest,
                departureDate = date,
                departureTime = "08:00",
                arrivalTime = "10:10",
                priceVnd = BigDecimal("1850000"),
                originalAmount = 1850000.0,
                originalCurrency = "VND",
                title = "Vietnam Airlines VN240: $origin → $dest",
                isLiveDuffel = false
            ),
            FlightOffer(
                offerId = "FALLBACK-${origin}-${dest}-02",
                providerCode = "VIETJET",
                airline = "Vietjet Air (Dự phòng)",
                flightNumber = "VJ128",
                origin = origin,
                originName = origin,
                destination = dest,
                destinationName = dest,
                departureDate = date,
                departureTime = "13:30",
                arrivalTime = "15:35",
                priceVnd = BigDecimal("1390000"),
                originalAmount = 1390000.0,
                originalCurrency = "VND",
                title = "Vietjet Air VJ128: $origin → $dest",
                isLiveDuffel = false
            )
        )
    }

    private fun renderFlightOffers(offers: List<FlightOffer>) {
        containerQuickOptions.removeAllViews()
        tvQuickOptionsLabel.visibility = View.VISIBLE
        val dp = resources.displayMetrics.density

        offers.forEachIndexed { idx, offer ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_input_box)
                val pad = (10 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (6 * dp).toInt()
                }
                isClickable = true
                isFocusable = true
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val airlineTv = TextView(this).apply {
                text = "${offer.airline} • ${offer.flightNumber}"
                setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.bank_text_primary))
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val badgeTv = TextView(this).apply {
                text = if (offer.isLiveDuffel) "Duffel Live" else "Dự phòng"
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((7 * dp).toInt(), (2 * dp).toInt(), (7 * dp).toInt(), (2 * dp).toInt())
                if (offer.isLiveDuffel) {
                    setBackgroundResource(R.drawable.bg_badge_success)
                    setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_success_text))
                } else {
                    setBackgroundResource(R.drawable.bg_badge_warning)
                    setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_warning_text))
                }
            }
            topRow.addView(airlineTv)
            topRow.addView(badgeTv)
            card.addView(topRow)

            val origPriceNote = if (!offer.originalCurrency.equals("VND", ignoreCase = true) && offer.originalAmount > 0) {
                " (${String.format(Locale.US, "%.2f", offer.originalAmount)} ${offer.originalCurrency})"
            } else {
                ""
            }
            val subTv = TextView(this).apply {
                text = "${offer.origin} ${offer.departureTime} → ${offer.destination} ${offer.arrivalTime} • ${offer.departureDate}\n" +
                    "Giá vé: ${FormatAndSecurityUtils.formatVnd(offer.priceVnd)}$origPriceNote"
                setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.bank_text_secondary))
                textSize = 12f
                setPadding(0, (4 * dp).toInt(), 0, 0)
            }
            card.addView(subTv)

            val applyOffer = {
                selectedDuffelOfferId = offer.offerId
                selectedCatalogItemId = offer.offerId
                etUtilityRef.setText("${offer.flightNumber}-${offer.origin}-${offer.destination}")
                etUtilityAmount.setText(offer.priceVnd.toPlainString())
                etUtilityNote.setText("${offer.airline} ${offer.flightNumber} (${offer.origin} → ${offer.destination} • ${offer.departureDate} ${offer.departureTime}-${offer.arrivalTime})")
            }

            card.setOnClickListener {
                applyOffer()
                Toast.makeText(this, "Đã chọn chuyến ${offer.flightNumber} — ${FormatAndSecurityUtils.formatVnd(offer.priceVnd)}", Toast.LENGTH_SHORT).show()
            }
            containerQuickOptions.addView(card)

            if (idx == 0 && etUtilityAmount.text.isNullOrBlank()) {
                applyOffer()
            }
        }
    }

    private fun loadCatalogFromServer(type: UtilityServiceType) {
        val mySeq = requestSeq.incrementAndGet()
        networkExecutor.execute {
            try {
                val items = BankServerApiClient.fetchCatalogSync(type)
                if (items.isEmpty()) return@execute
                runOnUiThread {
                    if (isFinishing || isDestroyed || requestSeq.get() != mySeq || selectedType != type) return@runOnUiThread
                    tvQuickOptionsLabel.text = "Danh mục trực tiếp từ BankServer (${items.size} mục):"
                    containerQuickOptions.removeAllViews()
                    val dp = resources.displayMetrics.density
                    items.take(6).forEach { cat ->
                        val btn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
                            text = "${cat.title} (${FormatAndSecurityUtils.formatVnd(cat.priceVnd)})"
                            textSize = 11f
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                topMargin = (4 * dp).toInt()
                            }
                            setOnClickListener {
                                selectedCatalogItemId = cat.catalogItemId
                                etUtilityRef.setText(cat.catalogItemId)
                                etUtilityAmount.setText(cat.priceVnd.toPlainString())
                                etUtilityNote.setText(cat.title)
                            }
                        }
                        containerQuickOptions.addView(btn)
                    }
                }
            } catch (_: Exception) {
                // Keep local fallback quick-picks silently when BankServer is offline
            }
        }
    }

    private fun addQuickPicks(options: List<Pair<String, Pair<String, String>>>) {
        tvQuickOptionsLabel.visibility = View.VISIBLE
        val dp = resources.displayMetrics.density
        options.forEach { (label, values) ->
            val btn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
                text = label
                textSize = 11f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (4 * dp).toInt()
                }
                setOnClickListener {
                    etUtilityAmount.setText(values.first)
                    if (selectedType == UtilityServiceType.PHONE_TOPUP) {
                        val phone = etUtilityRef.text.toString().trim()
                        val carrier = DemoSessionProvider.utilityEngine.detectCarrier(phone)
                        etUtilityNote.setText("Nạp ĐT $carrier ${values.first} VNĐ${if (phone.isNotBlank()) " ($phone)" else ""}")
                    } else {
                        etUtilityNote.setText(values.second)
                    }
                }
            }
            containerQuickOptions.addView(btn)
        }
    }

    private fun handleLookup() {
        tvUtilityError.visibility = View.GONE
        val ref = etUtilityRef.text.toString().trim()
        try {
            if (selectedType == UtilityServiceType.PHONE_TOPUP) {
                if (!ref.matches(Regex("^0\\d{8,10}$"))) {
                    showError("Số điện thoại không hợp lệ (bắt đầu bằng 0, 9–11 số)")
                    return
                }
                val carrier = DemoSessionProvider.utilityEngine.detectCarrier(ref)
                tvLookupResult.text = "Nhà mạng nhận diện: $carrier ($ref)"
                tvLookupResult.visibility = View.VISIBLE
                etUtilityNote.setText("Nạp tiền điện thoại $carrier ($ref)")
            } else {
                val debt = DemoSessionProvider.utilityEngine.queryBillDebt(selectedType, ref)
                etUtilityAmount.setText(debt.toPlainString())
                tvLookupResult.text = "Hóa đơn chưa thanh toán ($ref): ${FormatAndSecurityUtils.formatVnd(debt)}"
                tvLookupResult.visibility = View.VISIBLE
            }
        } catch (e: IllegalArgumentException) {
            showError(e.message ?: "Mã tra cứu không hợp lệ")
        }
    }

    private fun handlePayUtility() {
        tvUtilityError.visibility = View.GONE
        val accIdx = spinnerUtilityAccount.selectedItemPosition
        if (accIdx !in displayedAccounts.indices) {
            showError("Khách hàng chưa có tài khoản thanh toán hợp lệ")
            return
        }
        val srcAcc = displayedAccounts[accIdx]
        val service = DemoSessionProvider.utilityEngine.getServiceByType(selectedType)
        if (service == null) {
            showError("Không tìm thấy dịch vụ tiện ích")
            return
        }
        val amount = etUtilityAmount.text.toString().trim().toBigDecimalOrNull()
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            showError("Số tiền thanh toán phải lớn hơn 0 VNĐ")
            return
        }

        val ref = etUtilityRef.text.toString().trim()
        if (selectedType == UtilityServiceType.PHONE_TOPUP && !ref.matches(Regex("^0\\d{8,10}$"))) {
            showError("Số điện thoại không hợp lệ (bắt đầu bằng 0, 9–11 số)")
            return
        }
        val note = etUtilityNote.text.toString().trim()
        fun escapeJson(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
        val extraOfferField = selectedDuffelOfferId?.let { ""","duffelOfferId":"${escapeJson(it)}"""" } ?: ""
        val extraCatalogField = selectedCatalogItemId?.let { ""","catalogItemId":"${escapeJson(it)}"""" } ?: ""
        val metadata = """{"serviceType":"${selectedType.name}","ref":"${escapeJson(ref)}","note":"${escapeJson(note)}"$extraOfferField$extraCatalogField}"""

        try {
            val (_, tx) = DemoSessionProvider.utilityEngine.createUtilityOrderAndTransaction(
                userId = DemoSessionProvider.activeCustomerId(),
                srcAccId = srcAcc.accountId,
                serviceId = service.serviceId,
                providerCustomerId = ref,
                amount = amount,
                metadataPayload = metadata,
                description = note.ifBlank { "${service.serviceName}: $ref" }
            )
            val intent = Intent(this, TransactionConfirmActivity::class.java).apply {
                putExtra(TransactionConfirmActivity.EXTRA_TX_ID, tx.transactionId)
            }
            startActivity(intent)
        } catch (e: IllegalArgumentException) {
            showError(e.message ?: "Không thể khởi tạo thanh toán tiện ích")
        }
    }

    private fun renderOrders() {
        containerUtilityOrders.removeAllViews()
        val orders = DemoSessionProvider.utilityEngine.getOrdersByUser(DemoSessionProvider.activeCustomerId())
        if (orders.isEmpty()) {
            val tv = TextView(this).apply {
                text = "Chưa có đơn hàng tiện ích nào. Hãy thử thanh toán 1 dịch vụ phía trên!"
                setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.bank_text_secondary))
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(12, 20, 12, 20)
            }
            containerUtilityOrders.addView(tv)
            return
        }

        val dp = resources.displayMetrics.density
        orders.forEach { order ->
            val service = DemoSessionProvider.utilityEngine.getServiceById(order.serviceId)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_rounded)
                val pad = (12 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * dp).toInt()
                }
            }
            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleTv = TextView(this).apply {
                text = "${service?.serviceType?.labelVi ?: order.serviceId} • ${order.orderId}"
                setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.bank_text_primary))
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val statusTv = TextView(this).apply {
                text = order.status.name
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((8 * dp).toInt(), (3 * dp).toInt(), (8 * dp).toInt(), (3 * dp).toInt())
                when (order.status) {
                    UtilityOrderStatus.PAID, UtilityOrderStatus.COMPLETED -> {
                        setBackgroundResource(R.drawable.bg_badge_success)
                        setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_success_text))
                    }
                    UtilityOrderStatus.FAILED -> {
                        setBackgroundResource(R.drawable.bg_badge_error)
                        setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_error_text))
                    }
                    UtilityOrderStatus.REFUNDED -> {
                        setBackgroundResource(R.drawable.bg_badge_purple)
                        setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_purple_text))
                    }
                    else -> {
                        setBackgroundResource(R.drawable.bg_badge_warning)
                        setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.status_warning_text))
                    }
                }
            }
            topRow.addView(titleTv)
            topRow.addView(statusTv)
            card.addView(topRow)

            val detailTv = TextView(this).apply {
                text = "Mã/Tham chiếu: ${order.providerCustomerId} | Số tiền: ${FormatAndSecurityUtils.formatVnd(order.totalAmount)}\n" +
                    "Mã GD: ${order.transactionId ?: "N/A"} | ${FormatAndSecurityUtils.formatTimestamp(order.createdAt)}"
                setTextColor(ContextCompat.getColor(this@UtilitiesActivity, R.color.bank_text_secondary))
                textSize = 12f
                setPadding(0, (6 * dp).toInt(), 0, 0)
            }
            card.addView(detailTv)
            containerUtilityOrders.addView(card)
        }
    }

    private fun showError(msg: String) {
        tvUtilityError.text = "Lỗi: $msg"
        tvUtilityError.visibility = View.VISIBLE
    }
}
