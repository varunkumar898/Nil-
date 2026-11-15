package app.tvbrowser.di

import android.content.Context
import androidx.room.Room
import app.tvbrowser.data.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "tvbrowser-db"
        ).fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun providePinDao(db: AppDatabase) = db.pinDao()
}
