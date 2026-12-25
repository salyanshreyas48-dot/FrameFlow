package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.ClipDao
import com.example.data.local.dao.MediaAssetDao
import com.example.data.local.dao.ProjectDao
import com.example.data.local.dao.ProjectSnapshotDao
import com.example.data.local.dao.TrackDao
import com.example.data.local.dao.TransitionDao
import com.example.data.local.entity.ClipEntity
import com.example.data.local.entity.MediaAssetEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.ProjectSnapshotEntity
import com.example.data.local.entity.TrackEntity
import com.example.data.local.entity.TransitionEntity

@Database(
    entities = [
        ProjectEntity::class,
        TrackEntity::class,
        ClipEntity::class,
        TransitionEntity::class,
        ProjectSnapshotEntity::class,
        MediaAssetEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
@TypeConverters(FrameFlowConverters::class)
abstract class FrameFlowDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun trackDao(): TrackDao
    abstract fun clipDao(): ClipDao
    abstract fun transitionDao(): TransitionDao
    abstract fun projectSnapshotDao(): ProjectSnapshotDao
    abstract fun mediaAssetDao(): MediaAssetDao

    companion object {
        private const val DB_NAME = "frameflow_offline.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_assets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `project_id` INTEGER NOT NULL,
                        `uri` TEXT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `media_kind` TEXT NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `rotation_degrees` INTEGER NOT NULL,
                        `frame_rate` REAL,
                        `has_audio` INTEGER NOT NULL,
                        `file_size_bytes` INTEGER NOT NULL,
                        `thumbnail_path` TEXT,
                        `has_persisted_permission` INTEGER NOT NULL,
                        `validation_status` TEXT NOT NULL,
                        `validation_note` TEXT,
                        `imported_at_ms` INTEGER NOT NULL,
                        FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_assets_project_id` ON `media_assets` (`project_id`)",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `clips` ADD COLUMN `source_duration_ms` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "UPDATE `clips` SET `source_duration_ms` = MAX(`trim_end_ms`, `duration_ms`)",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `is_solo` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `fade_in_ms` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `fade_out_ms` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `clip_kind` TEXT NOT NULL DEFAULT 'MEDIA'")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_text` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_font_family` TEXT NOT NULL DEFAULT 'DISPLAY'")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_font_size_sp` REAL NOT NULL DEFAULT 28.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_text_color_argb` INTEGER NOT NULL DEFAULT -920071")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_bg_color_argb` INTEGER NOT NULL DEFAULT -871558631")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_bg_pill_enabled` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_pos_x` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_pos_y` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_scale` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `overlay_rotation_deg` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `brightness` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `contrast` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `saturation` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `shader_preset` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `shader_intensity` REAL NOT NULL DEFAULT 0.75")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `is_muted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `keep_pitch` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `speed_curve_preset` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `speed_curve_points` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `exposure` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `highlights` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `shadows` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `temperature` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `tint` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `sharpness` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `vignette` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `opacity` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `blur` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `keyframes_json` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_shape` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_center_x` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_center_y` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_width` REAL NOT NULL DEFAULT 0.56")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_height` REAL NOT NULL DEFAULT 0.56")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_rotation_deg` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_feather` REAL NOT NULL DEFAULT 0.08")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_corner_radius` REAL NOT NULL DEFAULT 0.16")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `mask_inverted` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `text_style_json` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `projects` ADD COLUMN `global_effects_json` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `effects_json` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun build(context: Context): FrameFlowDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FrameFlowDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                )
                .build()
    }
}
