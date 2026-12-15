package app.tvbrowser.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Pin::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun pinDao(): PinDao
}
