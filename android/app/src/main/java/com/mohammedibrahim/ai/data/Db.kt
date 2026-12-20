package com.mohammedibrahim.ai.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.io.File

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val originalText: String,
    val interpretation: String,
    val category: String,
    val status: String,
    val verification: String?,
    val createdAt: Long,
    val completedAt: Long?,
    val screenshotPath: String?,
    val error: String?,
    val stepLog: String
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT 1")
    suspend fun nextQueued(): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: String): TaskEntity?

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: String)

    /** Tasks left RUNNING by a crash / process death are closed honestly on next start. */
    @Query("UPDATE tasks SET status = 'FAILED', error = 'The app was closed while this task was running.' WHERE status IN ('ANALYZING','RUNNING','VERIFYING')")
    suspend fun closeOrphans()
}

@Database(entities = [TaskEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
}

class TaskRepository(private val dao: TaskDao) {
    val all: Flow<List<TaskEntity>> = dao.observeAll()
    suspend fun nextQueued() = dao.nextQueued()
    suspend fun get(id: String) = dao.get(id)
    suspend fun save(t: TaskEntity) = dao.upsert(t)
    suspend fun closeOrphans() = dao.closeOrphans()

    suspend fun delete(t: TaskEntity) {
        t.screenshotPath?.let { runCatching { File(it).delete() } }
        dao.delete(t.id)
    }
}
