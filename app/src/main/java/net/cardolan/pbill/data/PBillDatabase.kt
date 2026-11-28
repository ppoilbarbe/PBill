package net.cardolan.pbill.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GroupEntity::class, MemberEntity::class, ExpenseEntity::class, ShareEntity::class],
    version = 2,
)
abstract class PBillDatabase : RoomDatabase() {
    abstract fun dao(): PBillDao

    companion object {
        /**
         * Participants' currency and exchange rate: existing tabs get their currency and a rate
         * of 1. Currency of the reimbursements: existing ones are in the payment currency.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN memberCurrency TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE expense_groups SET memberCurrency = currency")
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN exchangeRate TEXT NOT NULL DEFAULT '1'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN inMemberCurrency INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): PBillDatabase =
            Room.databaseBuilder(context, PBillDatabase::class.java, "pbill.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
