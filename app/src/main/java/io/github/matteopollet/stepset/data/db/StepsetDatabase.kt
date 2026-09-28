package io.github.matteopollet.stepset.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProgramEntity::class, WorkoutEntity::class, PerformedSetEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class StepsetDatabase : RoomDatabase() {
    abstract fun programDao(): ProgramDao
    abstract fun workoutDao(): WorkoutDao

    companion object {
        fun create(context: Context): StepsetDatabase =
            Room.databaseBuilder(context, StepsetDatabase::class.java, "stepset.db").build()
    }
}
