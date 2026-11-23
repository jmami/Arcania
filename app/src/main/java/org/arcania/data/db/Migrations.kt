package org.arcania.data.db

import androidx.sqlite.execSQL

/** v2 adds accent-free search keys; they are filled by the next sync. */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
        for (table in listOf("songs", "albums", "artists")) {
            connection.execSQL("ALTER TABLE $table ADD COLUMN search TEXT NOT NULL DEFAULT ''")
        }
    }
}

/** v3 adds internet radio stations. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `radios` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `streamUrl` TEXT NOT NULL, " +
                "`homePageUrl` TEXT, `pending` INTEGER NOT NULL, `localOnly` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
    }
}

/** v4 lets songs be excluded from mixes. */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `mix_exclusions` (`songId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
    }
}
