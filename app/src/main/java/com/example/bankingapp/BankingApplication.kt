package com.example.bankingapp

import android.app.Application
import com.example.bankingapp.common.db.BankingDatabaseHelper
import com.example.bankingapp.common.network.BankServerApiClient
import com.example.bankingapp.common.utils.ThemePreferenceManager
import com.example.bankingapp.features.transactions.DemoSessionProvider

/**
 * Application entry point that restores the user's saved theme preference,
 * initializes the on-device 14-table SQLite database, and hydrates repositories.
 */
class BankingApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemePreferenceManager.applySavedTheme(this)
        BankServerApiClient.initFromPrefs(this)
        val dbHelper = BankingDatabaseHelper(this)
        DemoSessionProvider.attachDatabase(dbHelper)
        DemoSessionProvider.enableRemoteSync(true)
        DemoSessionProvider.syncFullSnapshotToServerAsync()
    }
}
