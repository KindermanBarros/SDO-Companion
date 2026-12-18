package com.kinderman.sdo.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.kinderman.sdo.data.local.CampaignDao
import com.kinderman.sdo.data.local.CampaignRecord
import com.kinderman.sdo.data.local.DeityGmCacheDao
import com.kinderman.sdo.data.local.DeityGmCacheRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.domain.catalog.BuiltInCatalog
import com.kinderman.sdo.domain.model.AppDispatchers
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.DeityGmContent
import com.kinderman.sdo.domain.model.DeityPublicProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.toDeityPublicProfile
import com.kinderman.sdo.domain.policy.DeityAccessPolicy
import com.kinderman.sdo.domain.repository.CatalogRepository
import com.kinderman.sdo.domain.repository.ConnectivityMonitor
import com.kinderman.sdo.domain.repository.DeityRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface DeityGmRemoteDataSource {
    suspend fun fetchGmContent(
        session: UserSession,
        deityId: String,
        campaignId: String?,
    ): DeityGmContent?
}

@Singleton
class FirestoreDeityGmRemoteDataSource @Inject constructor(
    private val dispatchers: AppDispatchers,
) : DeityGmRemoteDataSource {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun fetchGmContent(
        session: UserSession,
        deityId: String,
        campaignId: String?,
    ): DeityGmContent? = withContext(dispatchers.io) {
        if (session.uid == "demo-player" || deityId.isBlank()) return@withContext null
        val store = runCatching { Firebase.firestore }.getOrNull() ?: return@withContext null
        val normalizedCampaignId = normalizeCampaignId(campaignId.orEmpty())
        if (!session.isAdmin && normalizedCampaignId.isBlank()) return@withContext null
        fetchGmContentWithContext(store, session, deityId, normalizedCampaignId)
    }

    private suspend fun fetchGmContentWithContext(
        store: FirebaseFirestore,
        session: UserSession,
        deityId: String,
        normalizedCampaignId: String,
    ): DeityGmContent? {
        val context = store.collection(FirestoreCollections.GM_ACTIVE_CONTEXT).document(session.uid)
        return try {
            runCatching {
                fetchCampaignOverride(store, normalizedCampaignId, deityId)
                    ?: fetchGlobalGmWithContext(store, context, session, normalizedCampaignId, deityId)
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrNull()
        } finally {
            if (!session.isAdmin) context.delete()
        }
    }

    private suspend fun fetchGlobalGmWithContext(
        store: FirebaseFirestore,
        context: DocumentReference,
        session: UserSession,
        normalizedCampaignId: String,
        deityId: String,
    ): DeityGmContent? {
        if (!session.isAdmin) publishGmContext(context, session, normalizedCampaignId)
        return fetchGlobalGmContent(store, deityId)
    }

    private suspend fun fetchCampaignOverride(
        store: FirebaseFirestore,
        campaignId: String,
        deityId: String,
    ): DeityGmContent? {
        if (campaignId.isBlank()) return null
        val campaignDoc = runCatching {
            store.collection(FirestoreCollections.CAMPAIGNS)
                .document(campaignId)
                .collection(FirestoreCollections.CAMPAIGN_DEITY_SECRETS_SUBCOLLECTION)
                .document(deityId)
                .get(Source.SERVER)
                .await()
        }.getOrNull()
        return decodeGmContent(campaignDoc?.takeIf { it.exists() }?.getString("payloadJson"))
    }

    private suspend fun publishGmContext(
        context: DocumentReference,
        session: UserSession,
        campaignId: String,
    ) {
        context.set(
            mapOf(
                "uid" to session.uid,
                "activeCampaignId" to campaignId,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    private suspend fun fetchGlobalGmContent(
        store: FirebaseFirestore,
        deityId: String,
    ): DeityGmContent? {
        val globalDoc = runCatching {
            store.collection(FirestoreCollections.DEITY_GM_CATALOG)
                .document(deityId)
                .get(Source.SERVER)
                .await()
        }.getOrNull()
        return decodeGmContent(globalDoc?.takeIf { it.exists() }?.getString("payloadJson"))
    }

    private fun decodeGmContent(payloadJson: String?): DeityGmContent? =
        payloadJson?.takeIf(String::isNotBlank)?.let { raw ->
            runCatching { json.decodeFromString<DeityGmContent>(raw) }.getOrNull()
        }
}

@Singleton
class SecuredDeityRepository @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val campaignDao: CampaignDao,
    private val gmCacheDao: DeityGmCacheDao,
    private val remoteDataSource: DeityGmRemoteDataSource,
    private val connectivityMonitor: ConnectivityMonitor,
    private val dispatchers: AppDispatchers,
) : DeityRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun observePublicDeities(): Flow<List<DeityPublicProfile>> =
        catalogRepository.observe()
            .map { entries ->
                val deityEntries = entries.filter { it.kind == CatalogKind.DEITY }
                    .ifEmpty { BuiltInCatalog.entries.filter { it.kind == CatalogKind.DEITY } }
                deityEntries
                    .distinctBy(CatalogEntry::id)
                    .map(CatalogEntry::toDeityPublicProfile)
                    .sortedWith(compareBy(DeityPublicProfile::navigationOrder, DeityPublicProfile::name))
            }
            .distinctUntilChanged()
            .flowOn(dispatchers.default)

    override suspend fun getDeityDetail(
        session: UserSession?,
        deityId: String,
        campaignId: String?,
    ): DeityDetailView? = withContext(dispatchers.io) {
        val publicEntry = catalogRepository.observe().first()
            .firstOrNull { it.kind == CatalogKind.DEITY && it.id == deityId }
            ?: BuiltInCatalog.entries.firstOrNull { it.kind == CatalogKind.DEITY && it.id == deityId }
            ?: return@withContext null
        val publicProfile = publicEntry.toDeityPublicProfile()

        val campaignsById = campaignDao.allCampaigns()
            .map(CampaignRecord::toDomain)
            .associateBy { it.id }

        if (!DeityAccessPolicy.canReadGmContent(session, campaignId, campaignsById)) {
            return@withContext DeityDetailView(publicProfile = publicProfile, gmContent = null)
        }

        val verifiedSession = checkNotNull(session)
        val normalizedCampaignId = normalizeCampaignId(campaignId.orEmpty())
        val cacheScope = if (verifiedSession.isAdmin && normalizedCampaignId.isBlank()) {
            "ADMIN"
        } else {
            normalizedCampaignId
        }

        val online = connectivityMonitor.isOnline.value
        val remote = if (online) {
            remoteDataSource.fetchGmContent(verifiedSession, deityId, normalizedCampaignId)?.also { fetched ->
                gmCacheDao.upsert(
                    DeityGmCacheRecord(
                        viewerUid = verifiedSession.uid,
                        campaignScopeId = cacheScope,
                        deityId = deityId,
                        payloadJson = json.encodeToString(DeityGmContent.serializer(), fetched),
                        cachedAt = System.currentTimeMillis(),
                    ),
                )
            }
        } else {
            null
        }

        val resolvedGm = if (online) remote else gmCacheDao.find(verifiedSession.uid, cacheScope, deityId)
            ?.payloadJson
            ?.let { raw -> runCatching { json.decodeFromString<DeityGmContent>(raw) }.getOrNull() }

        DeityDetailView(publicProfile = publicProfile, gmContent = resolvedGm)
    }

    override suspend fun clearUnauthorizedCaches(activeUid: String?) = withContext(dispatchers.io) {
        if (activeUid.isNullOrBlank()) {
            gmCacheDao.deleteAll()
        } else {
            gmCacheDao.deleteOtherViewers(activeUid)
        }
    }
}
