package com.example.ace.data.repository

import android.content.Context
import com.example.R
import com.example.ace.core.OperationType
import com.example.ace.core.handleFirestoreError
import com.example.ace.data.model.AnalyticsSnapshot
import com.example.ace.data.model.ApprovalStatus
import com.example.ace.data.model.AuditLogEntry
import com.example.ace.data.model.AuditSeverity
import com.example.ace.data.model.EngineState
import com.example.ace.data.model.FactCheckStatus
import com.example.ace.data.model.IntegrationRecord
import com.example.ace.data.model.LearningInsight
import com.example.ace.data.model.ProductionAsset
import com.example.ace.data.model.PublicationRecord
import com.example.ace.data.model.PublicationStatus
import com.example.ace.data.model.ScriptDocument
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.WorkflowRun
import com.example.ace.data.model.WorkflowStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AceFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeWorkspace(userId: String): Flow<UserWorkspace?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeIntegrations(userId: String): Flow<List<IntegrationRecord>> =
        observeSubcollection(userId, "integrations", IntegrationRecord::class.java)

    fun observeWorkflows(userId: String): Flow<List<WorkflowRun>> =
        observeSubcollection(userId, "workflows", WorkflowRun::class.java)

    fun observeScripts(userId: String): Flow<List<ScriptDocument>> =
        observeSubcollection(userId, "scripts", ScriptDocument::class.java)

    fun observeProductions(userId: String): Flow<List<ProductionAsset>> =
        observeSubcollection(userId, "productions", ProductionAsset::class.java)

    fun observePublications(userId: String): Flow<List<PublicationRecord>> =
        observeSubcollection(userId, "publications", PublicationRecord::class.java)

    fun observeAnalytics(userId: String): Flow<List<AnalyticsSnapshot>> =
        observeSubcollection(userId, "analytics", AnalyticsSnapshot::class.java)

    fun observeLearningInsights(userId: String): Flow<List<LearningInsight>> =
        observeSubcollection(userId, "learning_memory", LearningInsight::class.java)

    fun observeAuditLogs(userId: String): Flow<List<AuditLogEntry>> =
        observeSubcollection(userId, "audit_logs", AuditLogEntry::class.java)

    private fun <T> observeSubcollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val path = "users/$userId/$collectionName"
        emitAll(
            userDoc(userId).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun unwrapAndLog(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun ensureWorkspaceInitialized(defaultBrand: String): Result<UserWorkspace> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val snap = userDoc(uid).get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val initial = UserWorkspace(
                userId = uid,
                brandName = defaultBrand.ifBlank { "ACE Creator Studio" }
            )
            userDoc(uid).set(initial.toCreateMap()).await()
            Result.success(initial.copy(id = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getWorkspaceOnce(userId: String): UserWorkspace? {
        return try {
            val snap = userDoc(userId).get().await()
            if (snap.exists()) snap.toObject(UserWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            null
        }
    }

    suspend fun getScriptOnce(userId: String, scriptId: String): ScriptDocument? {
        if (scriptId.isBlank()) return null
        return try {
            val snap = userDoc(userId).collection("scripts").document(scriptId).get().await()
            if (snap.exists()) snap.toObject(ScriptDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId/scripts/$scriptId")
            null
        }
    }

    suspend fun getProductionOnce(userId: String, productionId: String): ProductionAsset? {
        if (productionId.isBlank()) return null
        return try {
            val snap = userDoc(userId).collection("productions").document(productionId).get().await()
            if (snap.exists()) snap.toObject(ProductionAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId/productions/$productionId")
            null
        }
    }

    suspend fun updateWorkspaceFields(fields: Map<String, Any>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val payload = fields.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                remove("id")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setEngineState(state: EngineState, killSwitch: Boolean): Result<Unit> =
        updateWorkspaceFields(
            mapOf(
                "engineState" to state.name,
                "killSwitchActive" to killSwitch
            )
        )

    suspend fun recordSpend(deltaUsd: Double): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            userDoc(uid).update(
                mapOf(
                    "spentTodayUsd" to FieldValue.increment(deltaUsd.coerceAtLeast(0.0)),
                    "monthlySpentUsd" to FieldValue.increment(deltaUsd.coerceAtLeast(0.0)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertIntegration(record: IntegrationRecord): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docId = record.providerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            path = "users/$uid/integrations/$docId"
            val docRef = userDoc(uid).collection("integrations").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "providerName" to record.providerName.take(100),
                        "category" to record.categoryEnum().name,
                        "status" to record.statusEnum().name,
                        "maskedSuffix" to record.maskedSuffix.take(32),
                        "capabilities" to record.capabilities.take(400),
                        "dailyLimitUsd" to record.dailyLimitUsd.coerceAtLeast(0.0),
                        "spentTodayUsd" to record.spentTodayUsd.coerceAtLeast(0.0),
                        "lastTestMessage" to record.lastTestMessage.take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(record.copy(userId = uid, providerId = docId).toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createWorkflowRun(run: WorkflowRun, runId: String): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeId = runId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            path = "users/$uid/workflows/$safeId"
            userDoc(uid).collection("workflows").document(safeId)
                .set(run.copy(userId = uid).toCreateMap()).await()
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkflowRun(
        runId: String,
        phase: Long,
        phaseName: String,
        activeAgent: String,
        status: WorkflowStatus,
        estimatedCostUsd: Double? = null,
        actualCostUsd: Double? = null,
        summary: String? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/workflows/$runId"
            val map = mutableMapOf<String, Any>(
                "currentPhase" to phase.coerceIn(1L, 10L),
                "phaseName" to phaseName.take(120),
                "activeAgent" to activeAgent.take(100),
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (estimatedCostUsd != null) map["estimatedCostUsd"] = estimatedCostUsd.coerceAtLeast(0.0)
            if (actualCostUsd != null) map["actualCostUsd"] = actualCostUsd.coerceAtLeast(0.0)
            if (summary != null) map["summary"] = summary.take(2000)
            userDoc(uid).collection("workflows").document(runId).update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScript(script: ScriptDocument, scriptId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("scripts")
            val docRef = if (scriptId.isNullOrBlank()) col.document() else col.document(scriptId)
            path = docRef.path
            docRef.set(script.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScriptReview(
        scriptId: String,
        factCheckStatus: FactCheckStatus,
        factCheckSummary: String,
        approvalStatus: ApprovalStatus
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/scripts/$scriptId"
            userDoc(uid).collection("scripts").document(scriptId).update(
                mapOf(
                    "factCheckStatus" to factCheckStatus.name,
                    "factCheckSummary" to factCheckSummary.take(4000),
                    "approvalStatus" to approvalStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProduction(asset: ProductionAsset, productionId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("productions")
            val docRef = if (productionId.isNullOrBlank()) col.document() else col.document(productionId)
            path = docRef.path
            docRef.set(asset.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProductionFields(productionId: String, fields: Map<String, Any>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/productions/$productionId"
            val map = fields.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                remove("id")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("productions").document(productionId).update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePublication(pub: PublicationRecord, publicationId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("publications")
            val docRef = if (publicationId.isNullOrBlank()) col.document() else col.document(publicationId)
            path = docRef.path
            docRef.set(pub.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePublicationStatus(
        publicationId: String,
        status: PublicationStatus,
        publishedUrl: String = "",
        platformVideoId: String = "",
        errorDetail: String = ""
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/publications/$publicationId"
            userDoc(uid).collection("publications").document(publicationId).update(
                mapOf(
                    "status" to status.name,
                    "publishedUrl" to publishedUrl.take(500),
                    "platformVideoId" to platformVideoId.take(160),
                    "errorDetail" to errorDetail.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAnalyticsSnapshot(snapshot: AnalyticsSnapshot, snapshotId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("analytics")
            val docRef = if (snapshotId.isNullOrBlank()) col.document() else col.document(snapshotId)
            path = docRef.path
            docRef.set(snapshot.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveLearningInsight(insight: LearningInsight, insightId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("learning_memory")
            val docRef = if (insightId.isNullOrBlank()) col.document() else col.document(insightId)
            path = docRef.path
            docRef.set(insight.copy(userId = uid).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun logAudit(
        agentId: String,
        action: String,
        severity: AuditSeverity = AuditSeverity.INFO,
        detail: String,
        costUsd: Double = 0.0
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("audit_logs").document()
            path = docRef.path
            val entry = AuditLogEntry(
                userId = uid,
                agentId = agentId,
                action = action,
                severity = severity.name,
                detail = detail,
                costUsd = costUsd
            )
            docRef.set(entry.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
