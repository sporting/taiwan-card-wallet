package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ShareLog

@Database(
    entities = [
        GiftCard::class,
        CardTransaction::class,
        ShareLog::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun giftCardDao(): GiftCardDao

    companion object {
        private const val DATABASE_NAME = "shiquan_local_wallet.db"

        @Volatile
        private var instance: WalletDatabase? = null

        fun getInstance(context: Context): WalletDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WalletDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
