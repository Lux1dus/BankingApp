package com.example.bankingapp.features.corebanking

import com.example.bankingapp.common.model.User
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import java.util.UUID

/**
 * Member 1 Authentication & User Profile / Customer Management Service.
 * Thread-safe and aligned with Class_Unified.drawio.
 */
object AuthService {
    private val users = mutableListOf<User>()

    var onUserSaved: ((User) -> Unit)? = null

    @get:JvmName("currentUserProp")
    @set:JvmName("setCurrentUserProp")
    var currentUser: User? = null
        private set

    init {
        seedUsers()
    }

    @Synchronized
    private fun seedUsers() {
        users.clear()
        users.addAll(
            listOf(
                User(
                    userId = "user_cust_01",
                    username = "customer",
                    passwordHash = FormatAndSecurityUtils.sha256("123456"),
                    fullName = "Nguyễn Văn An",
                    email = "an@demo.vn",
                    phoneNumber = "0901000001",
                    role = UserRole.CUSTOMER,
                    status = UserStatus.ACTIVE
                ),
                User(
                    userId = "user_cust_02",
                    username = "tranthibinh",
                    passwordHash = FormatAndSecurityUtils.sha256("123456"),
                    fullName = "Trần Thị Bình",
                    email = "binh.tran@demo.vn",
                    phoneNumber = "0912000002",
                    role = UserRole.CUSTOMER,
                    status = UserStatus.ACTIVE
                ),
                User(
                    userId = "user_cust_03",
                    username = "lehoangcuong",
                    passwordHash = FormatAndSecurityUtils.sha256("123456"),
                    fullName = "Lê Hoàng Cường",
                    email = "cuong.le@demo.vn",
                    phoneNumber = "0933000003",
                    role = UserRole.CUSTOMER,
                    status = UserStatus.LOCKED
                ),
                User(
                    userId = "user_officer_01",
                    username = "officer",
                    passwordHash = FormatAndSecurityUtils.sha256("123456"),
                    fullName = "Lê Thu Hà",
                    email = "ha.officer@bank.vn",
                    phoneNumber = "0901000002",
                    role = UserRole.BANK_OFFICER,
                    status = UserStatus.ACTIVE
                )
            )
        )
    }

    @Synchronized
    fun resetDefaultUsers() {
        val activeUserId = currentUser?.userId
        seedUsers()
        currentUser = activeUserId?.let { id -> users.find { it.userId == id } }
    }

    @Synchronized
    fun login(username: String, rawPwd: String): User? {
        val hashed = FormatAndSecurityUtils.sha256(rawPwd)
        val user = users.find {
            it.username == username.trim() &&
                it.passwordHash == hashed &&
                it.status == UserStatus.ACTIVE
        }
        currentUser = user
        return user
    }

    @Synchronized
    fun logout() {
        currentUser = null
    }

    @Synchronized
    fun getCurrentUser(): User? = currentUser

    @Synchronized
    fun getUserById(userId: String): User? = users.find { it.userId == userId }

    @Synchronized
    fun getAllUsers(): List<User> = users.toList()

    @Synchronized
    fun getAllCustomers(): List<User> = users.filter { it.role == UserRole.CUSTOMER }

    @Synchronized
    fun clearAndLoadUsers(loaded: List<User>) {
        val activeId = currentUser?.userId
        users.clear()
        users.addAll(loaded)
        currentUser = activeId?.let { id -> users.find { it.userId == id } }
    }

    @Synchronized
    fun register(user: User): Boolean {
        if (users.any { it.username.equals(user.username, ignoreCase = true) || it.userId == user.userId }) {
            return false
        }
        users.add(user)
        onUserSaved?.invoke(user)
        return true
    }

    @Synchronized
    fun createCustomer(
        username: String,
        rawPwd: String,
        fullName: String,
        email: String,
        phoneNumber: String
    ): User {
        val cleanUsername = username.trim()
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phoneNumber.trim()

        require(cleanUsername.length >= 3) { "Tên đăng nhập phải từ 3 ký tự trở lên" }
        require(rawPwd.length >= 4) { "Mật khẩu phải từ 4 ký tự trở lên" }
        require(cleanName.isNotBlank()) { "Vui lòng nhập họ và tên khách hàng" }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Email không đúng định dạng" }
        require(cleanPhone.matches(Regex("^\\d{9,11}$"))) { "Số điện thoại phải gồm 9–11 chữ số" }
        require(users.none { it.username.equals(cleanUsername, ignoreCase = true) }) {
            "Tên đăng nhập '$cleanUsername' đã tồn tại"
        }

        val newUser = User(
            userId = "user_cust_${UUID.randomUUID().toString().take(6).lowercase()}",
            username = cleanUsername,
            passwordHash = FormatAndSecurityUtils.sha256(rawPwd),
            fullName = cleanName,
            email = cleanEmail,
            phoneNumber = cleanPhone,
            role = UserRole.CUSTOMER,
            status = UserStatus.ACTIVE
        )
        users.add(newUser)
        onUserSaved?.invoke(newUser)
        return newUser
    }

    @Synchronized
    fun updateCustomerProfile(
        userId: String,
        fullName: String,
        email: String,
        phoneNumber: String
    ): User {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phoneNumber.trim()

        require(cleanName.isNotBlank()) { "Họ và tên không được để trống" }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Email không đúng định dạng" }
        require(cleanPhone.matches(Regex("^\\d{9,11}$"))) { "Số điện thoại phải gồm 9–11 chữ số" }

        val idx = users.indexOfFirst { it.userId == userId }
        require(idx >= 0) { "Không tìm thấy người dùng $userId" }

        val updated = users[idx].copy(
            fullName = cleanName,
            email = cleanEmail,
            phoneNumber = cleanPhone
        )
        users[idx] = updated
        if (currentUser?.userId == userId) {
            currentUser = updated
        }
        onUserSaved?.invoke(updated)
        return updated
    }

    @Synchronized
    fun updateUserStatus(userId: String, status: UserStatus): Boolean {
        val idx = users.indexOfFirst { it.userId == userId }
        if (idx < 0) return false
        val updated = users[idx].copy(status = status)
        users[idx] = updated
        if (currentUser?.userId == userId) {
            currentUser = updated
        }
        onUserSaved?.invoke(updated)
        return true
    }

    @Synchronized
    fun changePassword(userId: String, currentRawPwd: String, newRawPwd: String): Boolean {
        require(newRawPwd.length >= 6) { "Mật khẩu mới phải từ 6 ký tự trở lên" }
        require(newRawPwd != currentRawPwd) { "Mật khẩu mới phải khác mật khẩu hiện tại" }
        val idx = users.indexOfFirst { it.userId == userId }
        require(idx >= 0) { "Không tìm thấy người dùng $userId" }
        val existing = users[idx]
        if (existing.passwordHash != FormatAndSecurityUtils.sha256(currentRawPwd)) {
            throw IllegalArgumentException("Mật khẩu hiện tại không chính xác")
        }
        val updated = existing.copy(passwordHash = FormatAndSecurityUtils.sha256(newRawPwd))
        users[idx] = updated
        if (currentUser?.userId == userId) {
            currentUser = updated
        }
        onUserSaved?.invoke(updated)
        return true
    }
}
