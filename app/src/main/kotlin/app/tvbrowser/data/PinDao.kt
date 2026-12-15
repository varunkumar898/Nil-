package app.tvbrowser.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PinDao {
    @Query("SELECT * FROM pins ORDER BY `order` ASC, id ASC")
    fun observeAll(): Flow<List<Pin>>

    @Query("SELECT COUNT(*) FROM pins")
    suspend fun count(): Int

    @Query("SELECT * FROM pins WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): Pin?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(pin: Pin): Long

    @Update
    suspend fun update(pin: Pin)

    @Delete
    suspend fun delete(pin: Pin)
}
