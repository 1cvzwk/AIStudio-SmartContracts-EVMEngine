package com.solforge.studio.cloud

import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.solforge.studio.BuildConfig
import kotlinx.coroutines.tasks.await

data class StudioFileItem(
    val id: String,
    val path: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class StudioDeploymentRecord(
    val id: String,
    val projectId: String,
    val contractName: String,
    val sourcePath: String,
    val networkId: String,
    val networkName: String,
    val chainId: Long,
    val address: String,
    val txHash: String,
    val explorerUrl: String,
    val abiJson: String,
    val timestamp: Long,
    val simulated: Boolean = false
)

data class StudioProjectFolder(
    val id: String,
    val name: String,
    val description: String,
    val backendLanguage: String = "node",
    val readyToDeploy: Boolean = false,
    val files: List<StudioFileItem>,
    val deployments: List<StudioDeploymentRecord> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Syncs Google-signed-in users' SolForge profiles, AI Studio model preferences,
 * and workspace projects with the shared Cloud Firestore database.
 */
class FirestoreStudioRepository {
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(
            FirebaseApp.getInstance(),
            BuildConfig.FIRESTORE_DATABASE_ID
        )
    }

    suspend fun upsertUserProfile(
        uid: String,
        email: String,
        displayName: String,
        photoUrl: String,
        aiProvider: String,
        aiModel: String
    ) {
        val docRef = db.collection("users").document(uid)
        val existing = runCatching { docRef.get().await() }.getOrNull()
        val createdAtVal = existing?.get("createdAt") ?: FieldValue.serverTimestamp()

        val payload = hashMapOf(
            "uid" to uid,
            "email" to email.take(254),
            "displayName" to displayName.take(120),
            "photoURL" to photoUrl.take(512),
            "aiProvider" to if (aiProvider == "openrouter") "openrouter" else "google",
            "aiModel" to aiModel.ifBlank { "gemini-helium" }.take(160),
            "createdAt" to createdAtVal,
            "updatedAt" to FieldValue.serverTimestamp(),
            "lastLoginAt" to FieldValue.serverTimestamp()
        )
        runCatching { docRef.set(payload).await() }
    }

    suspend fun loadCloudProjects(uid: String): List<StudioProjectFolder> {
        val snap = db.collection("users").document(uid)
            .collection("projects")
            .whereEqualTo("ownerId", uid)
            .limit(40)
            .get()
            .await()

        return snap.documents.mapNotNull { doc ->
            val id = doc.getString("id") ?: doc.id
            val name = doc.getString("name") ?: return@mapNotNull null
            val description = doc.getString("description") ?: ""
            val backendLanguage = doc.getString("backendLanguage") ?: "node"
            val readyToDeploy = doc.getBoolean("readyToDeploy") ?: false
            val rawFiles = doc.get("files") as? List<*> ?: emptyList<Any>()
            val files = rawFiles.mapIndexedNotNull { idx, item ->
                val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
                val p = map["path"] as? String ?: return@mapIndexedNotNull null
                val c = map["content"] as? String ?: ""
                val fid = (map["id"] as? String)?.ifBlank { null } ?: "f_$idx"
                StudioFileItem(id = fid, path = p, content = c)
            }
            StudioProjectFolder(
                id = id,
                name = name,
                description = description,
                backendLanguage = backendLanguage,
                readyToDeploy = readyToDeploy,
                files = files
            )
        }
    }

    suspend fun saveCloudProject(uid: String, project: StudioProjectFolder) {
        val docRef = db.collection("users").document(uid)
            .collection("projects").document(project.id)
        val existing = runCatching { docRef.get().await() }.getOrNull()
        val createdAtVal: Any = existing?.get("createdAt") ?: Timestamp.now()

        val filesList = project.files.take(60).map { f ->
            hashMapOf(
                "id" to f.id,
                "path" to f.path.take(240),
                "content" to f.content.take(160_000),
                "updatedAt" to f.updatedAt
            )
        }

        val payload = hashMapOf(
            "id" to project.id,
            "ownerId" to uid,
            "name" to project.name.take(120),
            "description" to project.description.take(1000),
            "backendLanguage" to project.backendLanguage,
            "readyToDeploy" to project.readyToDeploy,
            "files" to filesList,
            "deployments" to emptyList<Map<String, Any>>(),
            "createdAt" to createdAtVal,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching { docRef.set(payload).await() }
    }
}
