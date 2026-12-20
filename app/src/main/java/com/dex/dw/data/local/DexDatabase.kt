package com.dex.dw.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.dex.dw.data.local.dao.ChallengeDao
import com.dex.dw.data.local.dao.FocusDao
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.dao.InterventionDao
import com.dex.dw.data.local.dao.RulesDao
import com.dex.dw.data.local.dao.UsageDao
import com.dex.dw.data.local.entity.AchievementEntity
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.local.entity.InterventionLogEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.data.local.entity.XpTransactionEntity

@Database(
    entities = [
        DailyAppUsageEntity::class,
        DailyDeviceStatsEntity::class,
        AppRuleEntity::class,
        CategoryRuleEntity::class,
        ScheduleBlockEntity::class,
        InterventionLogEntity::class,
        FocusProfileEntity::class,
        FocusSessionEntity::class,
        ChallengeEntity::class,
        XpTransactionEntity::class,
        AchievementEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DexDatabase : RoomDatabase() {
    abstract fun usageDao(): UsageDao
    abstract fun rulesDao(): RulesDao
    abstract fun interventionDao(): InterventionDao
    abstract fun focusDao(): FocusDao
    abstract fun challengeDao(): ChallengeDao
    abstract fun gamificationDao(): GamificationDao

    companion object {
        const val DB_NAME = "dex_dw.db"

        fun create(context: Context): DexDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DexDatabase::class.java,
                DB_NAME
            ).build()
        }
    }
}
