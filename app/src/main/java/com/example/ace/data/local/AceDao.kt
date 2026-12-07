package com.example.ace.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AceDao {
    // Checkpoints
    @Query("SELECT * FROM workflow_checkpoints WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeCheckpoints(userId: String): Flow<List<WorkflowCheckpointEntity>>

    @Query("SELECT * FROM workflow_checkpoints WHERE runId = :runId LIMIT 1")
    suspend fun getCheckpoint(runId: String): WorkflowCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckpoint(checkpoint: WorkflowCheckpointEntity)

    // Agent Tasks
    @Query("SELECT * FROM agent_tasks WHERE userId = :userId ORDER BY updatedAtMs DESC LIMIT 50")
    fun observeAgentTasks(userId: String): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE idempotencyKey = :key AND status = 'COMPLETED' LIMIT 1")
    suspend fun findCompletedByIdempotency(key: String): AgentTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: AgentTaskEntity)

    // Render Jobs
    @Query("SELECT * FROM render_jobs WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeRenderJobs(userId: String): Flow<List<RenderJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRenderJob(job: RenderJobEntity)

    // Research Cache
    @Query("SELECT * FROM research_cache WHERE cacheKey = :key AND userId = :userId LIMIT 1")
    suspend fun getResearchCache(key: String, userId: String): ResearchCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResearchCache(cache: ResearchCacheEntity)

    // Notifications
    @Query("SELECT * FROM local_notifications WHERE userId = :userId ORDER BY createdAtMs DESC LIMIT 100")
    fun observeNotifications(userId: String): Flow<List<LocalNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: LocalNotificationEntity)

    @Query("UPDATE local_notifications SET acknowledged = 1 WHERE id = :id")
    suspend fun acknowledgeNotification(id: Long)

    @Query("DELETE FROM local_notifications WHERE userId = :userId")
    suspend fun clearNotifications(userId: String)
}
