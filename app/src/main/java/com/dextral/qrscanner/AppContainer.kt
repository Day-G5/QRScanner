package com.dextral.qrscanner

import android.content.Context
import com.dextral.qrscanner.ads.AdsManager
import com.dextral.qrscanner.billing.BillingManager
import com.dextral.qrscanner.data.AppDatabase
import com.dextral.qrscanner.data.HistoryRepository
import com.dextral.qrscanner.scan.ScanResult
import com.dextral.qrscanner.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** Manual DI container, created once in [QRScannerApp]. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val historyRepository: HistoryRepository by lazy { HistoryRepository(database.historyDao()) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }

    val billingManager: BillingManager by lazy { BillingManager(appContext) }
    val adsManager: AdsManager by lazy { AdsManager(appContext) { billingManager.adsRemoved.value } }

    /** The code whose result screen is (or was last) shown. Kept here so large content never travels in nav routes. */
    val currentResult = MutableStateFlow<ScanResult?>(null)
}
