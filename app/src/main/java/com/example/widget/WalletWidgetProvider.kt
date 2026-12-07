package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.capture.ScreenScanRequestActivity
import com.example.data.local.WalletDatabase
import com.example.data.model.CardStatus
import com.example.util.VoucherTextParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android Home Screen Widget for 拾券 displaying live local balance, active card count,
 * and a 1-tap "螢幕即掃" launcher to capture vouchers directly from any app screen.
 */
class WalletWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetInstances(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val REQ_WIDGET_SCREEN_SCAN = 5101
        private const val REQ_WIDGET_OPEN_WALLET = 5102

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, WalletWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    updateWidgetInstances(appContext, manager, ids)
                }
            }
        }

        fun canPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            return manager.isRequestPinAppWidgetSupported
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, WalletWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        private suspend fun updateWidgetInstances(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val cards = runCatching {
                WalletDatabase.getInstance(context).giftCardDao().getAllCardsOnce()
            }.getOrDefault(emptyList())

            val activeCards = cards.filter { it.cardStatus == CardStatus.ACTIVE }
            val activeBalance = activeCards.filter { !it.isItemVoucher }.sumOf { it.remainingBalance }
            val itemCards = activeCards.filter { it.isItemVoucher }
            val itemUnits = itemCards.sumOf { it.remainingBalance }

            val subtitleText = if (itemCards.isNotEmpty()) {
                "另有物品兌換券 ${itemCards.size} 張（剩 $itemUnits 份）"
            } else {
                "點「螢幕即掃」直接從其他 App 掃入票券"
            }

            val screenScanIntent = ScreenScanRequestActivity.createLaunchIntent(
                context = context,
                moveToHomeOnStart = false,
                toggleIfRunning = true
            )
            val screenScanPi = PendingIntent.getActivity(
                context,
                REQ_WIDGET_SCREEN_SCAN,
                screenScanIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openWalletIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openWalletPi = PendingIntent.getActivity(
                context,
                REQ_WIDGET_OPEN_WALLET,
                openWalletIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val views = RemoteViews(context.packageName, R.layout.widget_wallet_scanner).apply {
                setTextViewText(R.id.widget_total_balance, VoucherTextParser.formatCurrency(activeBalance))
                setTextViewText(R.id.widget_card_count, "${activeCards.size} 張可用")
                setTextViewText(R.id.widget_subtitle, subtitleText)
                setOnClickPendingIntent(R.id.widget_btn_screen_scan, screenScanPi)
                setOnClickPendingIntent(R.id.widget_btn_open_wallet, openWalletPi)
                setOnClickPendingIntent(R.id.widget_root, openWalletPi)
            }

            appWidgetIds.forEach { appWidgetId ->
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
