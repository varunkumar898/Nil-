package app.tvbrowser.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pins")
data class Pin(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val url: String,
    val order: Int = 0,
    val faviconPath: String? = null,
    val siteMode: String = SiteMode.DESKTOP.name,
    val zoomPercent: Int = 100
)
