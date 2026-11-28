package com.example.bankingapp

import android.app.Application
import com.example.bankingapp.common.db.BankingDatabaseHelper
import com.example.bankingapp.features.transactions.DemoSessionProvider

/**
 * Application entry point that initializes the on-device 14-table SQLite database
 * and hydrates all Member 1, Member 2, and Member 3 repositories on startup.
 */
class BankingApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val dbHelper = BankingDatabaseHelper(this)
        DemoSessionProvider.attachDatabase(dbHelper)
    }
}
