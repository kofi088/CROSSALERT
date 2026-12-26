package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class CrossAlertRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- USERS ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile read." }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                },
        )
    }

    suspend fun createUserProfile(
        displayName: String,
        email: String,
        role: UserRole,
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "CrossAlert User" }.take(100)
            val safeEmail = email.trim().take(200)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val payload = mapOf(
                "uid" to uid,
                "displayName" to safeName,
                "email" to safeEmail,
                "role" to role.value,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(displayName: String): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim()
            require(safeName.length in 1..100) { "Display name must be between 1 and 100 characters." }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserProfile(): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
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

    // --- CROSSING REQUESTS ---

    suspend fun createCrossingRequest(reading: GpsReading): Result<String> {
        val collectionPath = "crossingRequests"
        return try {
            val uid = requireUserId()
            require(reading.isValidCoordinate) {
                "Invalid GPS coordinates."
            }
            require(reading.isAccurateForTesting) {
                "GPS accuracy (${reading.accuracyMetres.toInt()} m) exceeds the ${CrossAlertConfig.MAX_GPS_ACCURACY_METRES.toInt()} m prototype limit."
            }
            val geohash = GeoUtils.encodeGeohash(
                reading.latitude,
                reading.longitude,
                CrossAlertConfig.GEOHASH_PRECISION,
            )
            val expiresAt = Timestamp(
                Date(System.currentTimeMillis() + CrossAlertConfig.REQUEST_TTL_SECONDS * 1000L),
            )
            val docRef = db.collection(collectionPath).document()
            val payload = mapOf(
                "pedestrianUid" to uid,
                "latitude" to reading.latitude,
                "longitude" to reading.longitude,
                "geohash" to geohash,
                "statusGeohash" to "${CrossingStatus.ACTIVE.value}_$geohash",
                "accuracyMetres" to reading.accuracyMetres,
                "status" to CrossingStatus.ACTIVE.value,
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt,
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionPath)
            Result.failure(e)
        }
    }

    suspend fun cancelCrossingRequest(requestId: String, geohash: String): Result<Unit> {
        val docPath = "crossingRequests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID cannot be blank." }
            require(geohash.isNotBlank()) { "Geohash cannot be blank when cancelling." }
            db.collection("crossingRequests").document(requestId)
                .update(
                    mapOf(
                        "status" to CrossingStatus.CANCELLED.value,
                        "statusGeohash" to "${CrossingStatus.CANCELLED.value}_$geohash",
                        "cancelledAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCrossingRequest(requestId: String): Result<Unit> {
        val docPath = "crossingRequests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID cannot be blank." }
            db.collection("crossingRequests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeOwnCrossingRequests(userId: String): Flow<List<CrossingRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user crossingRequests read." }
        val path = "crossingRequests"
        emitAll(
            db.collection(path)
                .whereEqualTo("pedestrianUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CrossingRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    data class NearbySnapshot(
        val requests: List<CrossingRequest>,
        val isFromCache: Boolean,
        val activeBoundCount: Int,
    )

    /**
     * Bounded geohash listener for rider mode using a single-field index on `statusGeohash`.
     * Queries only active crossing requests inside the rider's nearby geohash prefix bounds,
     * deduplicates overlapping bounds, and emits server-vs-cache sync metadata.
     */
    fun observeNearbyActiveRequests(
        centerLat: Double,
        centerLng: Double,
        radiusMetres: Double = CrossAlertConfig.WARNING_RADIUS_METRES,
        paddingMetres: Double = CrossAlertConfig.LISTENER_REATTACH_DISTANCE_METRES,
    ): Flow<NearbySnapshot> = callbackFlow {
        val uid = requireUserId()
        val bounds = GeoUtils.geohashQueryBounds(
            centerLat = centerLat,
            centerLng = centerLng,
            radiusMetres = radiusMetres,
            paddingMetres = paddingMetres,
        )
        val byBound = Array(bounds.size) { emptyMap<String, CrossingRequest>() }
        val fromCacheByBound = BooleanArray(bounds.size) { true }
        val registrations = mutableListOf<ListenerRegistration>()

        fun emitMerged() {
            val merged = LinkedHashMap<String, CrossingRequest>()
            for (map in byBound) {
                for ((id, req) in map) {
                    merged[id] = req
                }
            }
            val anyFromCache = fromCacheByBound.any { it }
            trySend(
                NearbySnapshot(
                    requests = merged.values.toList(),
                    isFromCache = anyFromCache,
                    activeBoundCount = bounds.size,
                ),
            )
        }

        val activePrefix = "${CrossingStatus.ACTIVE.value}_"
        bounds.forEachIndexed { index, bound ->
            val query = db.collection("crossingRequests")
                .whereGreaterThanOrEqualTo("statusGeohash", "$activePrefix${bound.startHash}")
                .whereLessThanOrEqualTo("statusGeohash", "$activePrefix${bound.endHash}")

            val reg = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "crossingRequests")
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val docsMap = LinkedHashMap<String, CrossingRequest>()
                    for (doc in snapshot.documents) {
                        val req = doc.toObject(
                            CrossingRequest::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                        if (req != null &&
                            req.requestId.isNotBlank() &&
                            req.parsedStatus == CrossingStatus.ACTIVE
                        ) {
                            docsMap[req.requestId] = req
                        }
                    }
                    byBound[index] = docsMap
                    fromCacheByBound[index] = snapshot.metadata.isFromCache
                    emitMerged()
                }
            }
            registrations.add(reg)
        }

        awaitClose {
            registrations.forEach { it.remove() }
            registrations.clear()
        }
    }

    // --- ALERT EVENTS ---

    suspend fun recordAlertEvent(
        request: CrossingRequest,
        approximateDistanceMetres: Double,
        gpsAccuracyMetres: Double?,
        headingAvailable: Boolean,
        alertType: AlertType,
    ): Result<String> {
        val collectionPath = "alertEvents"
        return try {
            val uid = requireUserId()
            require(request.requestId.isNotBlank()) { "Missing requestId for alert event." }
            require(request.pedestrianUid.isNotBlank()) { "Missing pedestrianUid for alert event." }
            val docRef = db.collection(collectionPath).document()
            val safeRequestCreatedAt = request.createdAt?.takeIf {
                it.toDate().time <= System.currentTimeMillis()
            }
            val payload = mutableMapOf<String, Any?>(
                "requestId" to request.requestId,
                "riderUid" to uid,
                "pedestrianUid" to request.pedestrianUid,
                "receivedAt" to FieldValue.serverTimestamp(),
                "approximateDistanceMetres" to approximateDistanceMetres.coerceIn(0.0, 5000.0),
                "headingAvailable" to headingAvailable,
                "alertType" to alertType.value,
                "falseAlert" to false,
                "gpsAccuracyMetres" to gpsAccuracyMetres?.coerceIn(0.0, 500.0),
                "requestCreatedAt" to safeRequestCreatedAt,
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionPath)
            Result.failure(e)
        }
    }

    suspend fun setFalseAlertFlag(eventId: String, falseAlert: Boolean): Result<Unit> {
        val docPath = "alertEvents/$eventId"
        return try {
            requireUserId()
            require(eventId.isNotBlank()) { "Event ID cannot be blank." }
            db.collection("alertEvents").document(eventId)
                .update(mapOf("falseAlert" to falseAlert))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlertEvent(eventId: String): Result<Unit> {
        val docPath = "alertEvents/$eventId"
        return try {
            requireUserId()
            require(eventId.isNotBlank()) { "Event ID cannot be blank." }
            db.collection("alertEvents").document(eventId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeRiderAlertEvents(userId: String): Flow<List<AlertEvent>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user alertEvents read." }
        emitAll(
            db.collection("alertEvents")
                .whereEqualTo("riderUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AlertEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.receivedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "alertEvents")
                    }
                    throw error
                },
        )
    }

    fun observePedestrianAcknowledgements(userId: String): Flow<List<AlertEvent>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user alertEvents acknowledgement read." }
        emitAll(
            db.collection("alertEvents")
                .whereEqualTo("pedestrianUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AlertEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.receivedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "alertEvents")
                    }
                    throw error
                },
        )
    }
}
