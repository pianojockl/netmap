package org.pianojockl.netmap

import android.app.Application
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.data.history.HistoryDatabase
import org.pianojockl.netmap.data.settings.AppSettings
import org.pianojockl.netmap.data.vendor.VendorDatabase

class NetMapApplication : Application() {
    val settings: AppSettings by lazy { AppSettings(this) }
    val vendorDatabase: VendorDatabase by lazy { VendorDatabase.load(this) }
    val historyDatabase: HistoryDatabase by lazy { HistoryDatabase.create(this) }
    val repository: NetRepository by lazy {
        NetRepository(this, historyDatabase.historyDao()) { vendorDatabase }
    }
}
