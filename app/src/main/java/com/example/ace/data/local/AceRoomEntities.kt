package com.example.ace.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workflow_checkpoints")
data class WorkflowCheckpointEntity(
    @PrimaryKey val runId: String,
    val userId: String,
    val currentPhase: Int,
    val phaseName: String,
    val status: String,
    val scriptId: String = "",
    val productionId: String = "",
    val payloadJson: String = "{}",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val taskId: String,
    val runId: String,
    val userId: String,
    val agentId: String,
    val status: String,
    val attemptCount: Int = 0,
    val lastError: String = "",
    val idempotencyKey: String = "",
    val durationMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "render_jobs")
data class RenderJobEntity(
    @PrimaryKey val jobId: String,
    val userId: String,
    val productionId: String,
    val format: String,
    val resolution: String,
    val outputPath: String,
    val status: String,
    val progressPercent: Int = 0,
    val errorDetail: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "research_cache")
data class ResearchCacheEntity(
    @PrimaryKey val cacheKey: String,
    val userId: String,
    val niche: String,
    val responseJson: String,
    val cachedAtMs: Long = System.currentTimeMillis(),
    val ttlMs: Long = 6 * 60 * 60 * 1000L
)

@Entity(tableName = "local_notifications")
data class LocalNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val title: String,
    val message: String,
    val category: String,
    val actionRoute: String = "",
    val acknowledged: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)
