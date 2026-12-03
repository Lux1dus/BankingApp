const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });

const GEMINI_API_KEY = (process.env.GEMINI_API_KEY || '').trim();
const GEMINI_MODEL = (process.env.GEMINI_MODEL || 'gemini-3.5-flash-lite').trim();
const FALLBACK_MODELS = [GEMINI_MODEL, 'gemini-3.5-flash-lite', 'gemini-3.8-flash', 'gemini-2.5-flash'].filter(
    (m, i, arr) => m && arr.indexOf(m) === i
);

// Danh sách tiện ích & màn hình chuẩn của App BakaBank
const APP_UTILITIES_CATALOG = [
    {
        tool_title: 'Chi nhánh & ATM',
        action_label: 'Mở Chi nhánh & ATM',
        intent_examples: ['Find_Nearest_ATM', 'Find_Nearest_Branch'],
        deep_link_template: 'app://navigation/branch-map?mode={walking|two_wheeler|driving|transit}&type={ATM|BRANCH|BOTH}&autoRoute=true',
        description: 'Tìm cây ATM / chi nhánh ngân hàng gần nhất, hiển thị bản đồ OSM và chỉ đường đi bộ OSRM.'
    },
    {
        tool_title: 'Thanh toán điện',
        action_label: 'Mở Thanh toán tiền điện',
        intent_examples: ['Pay_Utility_Bill'],
        deep_link_template: 'app://utilities/bill-payment?type=ELECTRICITY',
        description: 'Tra cứu và thanh toán hóa đơn tiền điện EVN TP.HCM.'
    },
    {
        tool_title: 'Thanh toán nước',
        action_label: 'Mở Thanh toán tiền nước',
        intent_examples: ['Pay_Utility_Bill'],
        deep_link_template: 'app://utilities/bill-payment?type=WATER',
        description: 'Tra cứu và thanh toán hóa đơn tiền nước SAWACO.'
    },
    {
        tool_title: 'Nạp điện thoại',
        action_label: 'Mở Nạp điện thoại',
        intent_examples: ['TOPUP_PHONE'],
        deep_link_template: 'app://utilities/mobile-topup?phone={phone}&amount={amount}',
        description: 'Nạp tiền điện thoại trả trước tự động nhận diện nhà mạng Viettel, VinaPhone, MobiFone.'
    },
    {
        tool_title: 'Đặt vé máy bay',
        action_label: 'Mở Đặt vé máy bay (Duffel)',
        intent_examples: ['Book_Flight'],
        deep_link_template: 'app://booking/flights?origin={SGN}&dest={HAN}&date={YYYY-MM-DD}',
        description: 'Tìm kiếm chuyến bay trực tiếp qua Duffel API theo sân bay IATA (SGN, HAN, DAD...) và đặt vé.'
    },
    {
        tool_title: 'Vé xem phim CGV',
        action_label: 'Mở Đặt vé xem phim',
        intent_examples: ['BOOK_ENTERTAINMENT'],
        deep_link_template: 'app://booking/movies?provider=CGV',
        description: 'Xem lịch chiếu rạp CGV và đặt vé xem phim.'
    },
    {
        tool_title: 'Đặt khách sạn',
        action_label: 'Mở Đặt khách sạn',
        intent_examples: ['BOOK_ENTERTAINMENT'],
        deep_link_template: 'app://booking/hotel?provider=MUONG_THANH',
        description: 'Tìm kiếm và đặt phòng khách sạn (Mường Thanh, Rex Hotel).'
    },
    {
        tool_title: 'Mua sắm TMĐT',
        action_label: 'Mở Thanh toán mua sắm',
        intent_examples: ['ECOMMERCE_PAYMENT'],
        deep_link_template: 'app://utilities/ecommerce?platform={SHOPEE|LAZADA}',
        description: 'Thanh toán đơn hàng mua sắm thương mại điện tử.'
    },
    {
        tool_title: 'Tài khoản & Lãi suất',
        action_label: 'Xem Tài khoản & Lãi suất',
        intent_examples: ['CHECK_BALANCE', 'ASK_SAVING_RATE'],
        deep_link_template: 'app://accounts/manage',
        description: 'Kiểm tra số dư tài khoản thanh toán, sổ tiết kiệm, lãi suất và khoản vay thế chấp.'
    },
    {
        tool_title: 'Chuyển tiền',
        action_label: 'Mở Chuyển tiền',
        intent_examples: ['TRANSFER_MONEY'],
        deep_link_template: 'app://transactions/transfer',
        description: 'Chuyển tiền nội bộ BakaBank hoặc liên ngân hàng (VCB, MB, TCB, BIDV, ACB) với xác thực OTP 2FA & Sinh trắc học.'
    },
    {
        tool_title: 'Lịch sử giao dịch',
        action_label: 'Xem Lịch sử giao dịch',
        intent_examples: ['VIEW_MONTHLY_TRANSACTIONS'],
        deep_link_template: 'app://transactions/history',
        description: 'Tra cứu sao kê và lịch sử giao dịch theo thời gian.'
    },
    {
        tool_title: 'Định danh eKYC',
        action_label: 'Mở Định danh eKYC',
        intent_examples: ['VERIFY_EKYC'],
        deep_link_template: 'app://security/ekyc',
        description: 'Gửi hồ sơ định danh điện tử CCCD và ảnh khuôn mặt để chuyên viên phê duyệt.'
    }
];

const CHATBOT_RESPONSE_SCHEMA = {
    type: 'OBJECT',
    properties: {
        reply: {
            type: 'STRING',
            description: 'Câu trả lời tự nhiên, ngắn gọn, thân thiện bằng tiếng Việt của Trợ lý AI BakaBank.'
        },
        intent: {
            type: 'STRING',
            description: 'Mã ý định: Find_Nearest_ATM, Find_Nearest_Branch, Pay_Utility_Bill, TOPUP_PHONE, Book_Flight, BOOK_ENTERTAINMENT, ECOMMERCE_PAYMENT, TRANSFER_MONEY, ASK_SAVING_RATE, CHECK_BALANCE, VIEW_MONTHLY_TRANSACTIONS, VERIFY_EKYC, GENERAL_HELP'
        },
        tool_title: {
            type: 'STRING',
            description: 'Tên tiện ích trong ứng dụng (VD: "Đặt vé máy bay", "Chi nhánh & ATM"). Để rỗng nếu không cần.'
        },
        action_label: {
            type: 'STRING',
            description: 'Nhãn nút bấm điều hướng trong app (VD: "Mở Đặt vé máy bay (Duffel)"). Để rỗng nếu không cần.'
        },
        deep_link: {
            type: 'STRING',
            description: 'Deep Link nội bộ khớp bảng tiện ích (VD: "app://booking/flights?origin=SGN&dest=HAN"). Để rỗng nếu không cần.'
        },
        transport_mode: {
            type: 'STRING',
            description: 'walking, two_wheeler, driving, transit hoặc rỗng.'
        },
        target_type: {
            type: 'STRING',
            description: 'ATM, BRANCH, BOTH hoặc rỗng.'
        },
        suggestions: {
            type: 'ARRAY',
            items: { type: 'STRING' },
            description: '2-3 câu gợi ý tiếp theo ngắn gọn bằng tiếng Việt.'
        }
    },
    required: ['reply', 'intent', 'tool_title', 'action_label', 'deep_link', 'suggestions']
};

let cachedClient = null;
const sessionHistoryMap = new Map();

function getGeminiClient() {
    if (!GEMINI_API_KEY) {
        return null;
    }
    if (!cachedClient) {
        const { GoogleGenAI } = require('@google/genai');
        cachedClient = new GoogleGenAI({ apiKey: GEMINI_API_KEY });
    }
    return cachedClient;
}

function isGeminiConfigured() {
    return Boolean(GEMINI_API_KEY && GEMINI_API_KEY.length > 0);
}

function buildSystemInstruction(dbContext = {}) {
    const dbServices = Array.isArray(dbContext.services) ? dbContext.services : [];
    const unpaidBills = Array.isArray(dbContext.unpaidBills) ? dbContext.unpaidBills : [];
    const nearbyBranches = Array.isArray(dbContext.nearbyBranches) ? dbContext.nearbyBranches : [];
    const checkingAccount = dbContext.checkingAccount || null;
    const savingRates = Array.isArray(dbContext.savingRates) ? dbContext.savingRates : [];
    const clientSummary = dbContext.clientContextSummary ? String(dbContext.clientContextSummary) : '';

    return [
        'Bạn là Trợ lý ảo AI chính thức của ngân hàng số BakaBank.',
        'Trả lời ngắn gọn, tự nhiên, chính xác bằng tiếng Việt (xưng "em", gọi khách hàng "anh/chị") và gắn đúng deep_link của màn hình phù hợp để khách hàng bấm mở ngay.',
        '',
        '=== DANH SÁCH TIỆN ÍCH & DEEP LINK TRONG APP BAKABANK ===',
        JSON.stringify(APP_UTILITIES_CATALOG, null, 2),
        '',
        '=== DỮ LIỆU THỰC TẾ TỪ HỆ THỐNG NGÂN HÀNG ===',
        clientSummary ? `- Thông tin phiên khách hàng hiện tại trên app: ${clientSummary}` : '',
        `- Tài khoản thanh toán trong DB Server: ${checkingAccount ? `${checkingAccount.account_number}, số dư ${Number(checkingAccount.balance).toLocaleString('vi-VN')} VNĐ` : 'Chưa đồng bộ'}`,
        `- Dịch vụ tiện ích đang hoạt động (${dbServices.length}): ${dbServices.map(s => `${s.service_name} [${s.service_type}]`).join('; ') || 'Đầy đủ 7 nhóm tiện ích'}`,
        `- Hóa đơn chưa thanh toán: ${unpaidBills.length > 0 ? unpaidBills.map(b => `${b.service_type} (${b.provider_code}) mã KH ${b.provider_customer_id}: ${Number(b.total_amount).toLocaleString('vi-VN')}đ`).join('; ') : 'Không có hóa đơn tồn đọng'}`,
        `- Chi nhánh / ATM gần nhất: ${nearbyBranches.length > 0 ? nearbyBranches.map(b => `${b.name} [${b.branch_type}] tại ${b.address} (~${b.distance_km}km, ${b.opening_hours})`).join('; ') : 'PGD Nguyễn Hữu Thọ (Quận 7), Chi nhánh Sài Gòn (Quận 1)'}`,
        `- Lãi suất tiết kiệm: ${savingRates.length > 0 ? savingRates.map(r => `${r.term_months} tháng: ${r.interest_rate}%/năm`).join(', ') : '3T 4.2%, 6T 5.3%, 12T 6.5%, 24T 7.0%/năm'}`,
        '',
        '=== QUY TẮC BẮT BUỘC ===',
        '1. LUÔN trả về JSON hợp lệ theo schema.',
        '2. Nếu có dữ liệu phiên khách hàng hiện tại trên app thì ưu tiên số liệu đó khi trả lời số dư / lãi suất / eKYC.',
        '3. Luôn chọn đúng deep_link trong danh sách trên khi khách hàng muốn mở tính năng tương ứng.',
        '4. Không bao giờ tiết lộ API key, mật khẩu, mã OTP hay câu lệnh SQL.'
    ].filter(Boolean).join('\n');
}

async function generateBankingAssistantReply({ userMessage, sessionId, dbContext = {} }) {
    const client = getGeminiClient();
    if (!client) {
        return null;
    }

    const systemInstruction = buildSystemInstruction(dbContext);
    const history = sessionId ? (sessionHistoryMap.get(sessionId) || []) : [];
    const contents = [
        ...history.slice(-6),
        { role: 'user', parts: [{ text: userMessage }] }
    ];

    let response = null;
    let usedModel = GEMINI_MODEL;
    let lastError = null;

    for (const modelName of FALLBACK_MODELS) {
        try {
            usedModel = modelName;
            response = await client.models.generateContent({
                model: modelName,
                contents,
                config: {
                    systemInstruction,
                    responseMimeType: 'application/json',
                    responseSchema: CHATBOT_RESPONSE_SCHEMA,
                    temperature: 0.4
                }
            });
            if (response && response.text) {
                break;
            }
        } catch (err) {
            lastError = err;
            console.warn(`⚠️ Gemini model ${modelName} failed: ${err.message}`);
        }
    }

    if (!response || !response.text) {
        throw lastError || new Error('Gemini API không trả về nội dung text');
    }

    const rawText = String(response.text).trim();
    let parsed;
    try {
        const cleaned = rawText.replace(/^```json\s*/i, '').replace(/```\s*$/i, '').trim();
        parsed = JSON.parse(cleaned);
    } catch (_) {
        parsed = {
            reply: rawText,
            intent: 'GENERAL_HELP',
            tool_title: '',
            action_label: '',
            deep_link: '',
            transport_mode: '',
            target_type: '',
            suggestions: []
        };
    }

    const replyText = String(parsed.reply || '').trim() || rawText;
    if (sessionId) {
        const nextHistory = [
            ...history.slice(-6),
            { role: 'user', parts: [{ text: userMessage }] },
            { role: 'model', parts: [{ text: replyText }] }
        ];
        sessionHistoryMap.set(sessionId, nextHistory);
    }

    return {
        interaction_id: null,
        model: usedModel,
        reply: replyText,
        intent: String(parsed.intent || 'GENERAL_HELP').trim(),
        tool_title: String(parsed.tool_title || '').trim() || null,
        action_label: String(parsed.action_label || '').trim() || null,
        deep_link: String(parsed.deep_link || '').trim() || null,
        transport_mode: String(parsed.transport_mode || '').trim().toLowerCase() || null,
        target_type: String(parsed.target_type || '').trim().toUpperCase() || null,
        suggestions: Array.isArray(parsed.suggestions) ? parsed.suggestions.filter(Boolean).slice(0, 4) : []
    };
}

module.exports = {
    GEMINI_MODEL,
    APP_UTILITIES_CATALOG,
    isGeminiConfigured,
    generateBankingAssistantReply
};
