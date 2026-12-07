package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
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

private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

class FirestoreJudicialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("በFirestore ለመጠቀም መጀመሪያ በGoogle መለያ ይግቡ።")
    }

    fun observeCases(userId: String): Flow<List<CloudCase>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for Firestore listener." }
        val path = "users/$uid/cases"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("cases")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudCase::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertCase(
        userId: String,
        entity: CaseEntity,
        knownInCloud: Boolean = false
    ): Result<Unit> {
        val safeDocId = entity.id.trim()
        var docPath = "users/$userId/cases/$safeDocId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(safeDocId.isNotBlank() && safeDocId.length <= 128 && VALID_ID_REGEX.matches(safeDocId)) {
                "Invalid Firestore case document ID: $safeDocId"
            }

            val docRef = db.collection("users")
                .document(uid)
                .collection("cases")
                .document(safeDocId)
            docPath = docRef.path

            val existsRemote = knownInCloud || runCatching { docRef.get().await().exists() }.getOrDefault(false)
            if (existsRemote) {
                docRef.update(entity.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(entity.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCase(userId: String, caseId: String): Result<Unit> {
        val safeDocId = caseId.trim()
        var docPath = "users/$userId/cases/$safeDocId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(safeDocId.isNotBlank() && VALID_ID_REGEX.matches(safeDocId)) {
                "Invalid Firestore case document ID for delete"
            }
            val docRef = db.collection("users")
                .document(uid)
                .collection("cases")
                .document(safeDocId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
