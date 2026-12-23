package com.kinderman.sdo.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OperationsDao {
    @Query("SELECT * FROM session_operations WHERE campaignId IN (:campaignIds) ORDER BY createdAt DESC")
    fun observeAudit(campaignIds: Set<String>): Flow<List<SessionOperationRecord>>
    @Query("SELECT * FROM campaign_library_entries WHERE campaignId IN (:campaignIds) ORDER BY archived, updatedAt DESC")
    fun observeLibrary(campaignIds: Set<String>): Flow<List<CampaignLibraryRecord>>
    @Query("SELECT * FROM campaign_deliveries WHERE recipientId = :uid OR campaignId IN (:campaignIds) ORDER BY createdAt DESC")
    fun observeDeliveries(uid: String, campaignIds: Set<String>): Flow<List<CampaignDeliveryRecord>>
    @Query("SELECT * FROM campaign_alert_settings WHERE campaignId IN (:campaignIds)")
    fun observeAlertSettings(campaignIds: Set<String>): Flow<List<CampaignAlertSettingsRecord>>
    @Query("SELECT * FROM session_operations WHERE dirty = 1") suspend fun dirtyOperations(): List<SessionOperationRecord>
    @Query("SELECT * FROM campaign_library_entries WHERE dirty = 1") suspend fun dirtyLibrary(): List<CampaignLibraryRecord>
    @Query("SELECT * FROM campaign_deliveries WHERE dirty = 1") suspend fun dirtyDeliveries(): List<CampaignDeliveryRecord>
    @Upsert suspend fun upsertOperation(value: SessionOperationRecord)
    @Upsert suspend fun upsertLibrary(value: CampaignLibraryRecord)
    @Upsert suspend fun upsertDelivery(value: CampaignDeliveryRecord)
    @Upsert suspend fun upsertAlertSettings(value: CampaignAlertSettingsRecord)
    @Query("SELECT * FROM characters WHERE id = :id LIMIT 1") suspend fun character(id: String): CharacterRecord?
    @Query("SELECT * FROM session_operations WHERE idempotencyKey = :key LIMIT 1") suspend fun operationByIdempotencyKey(key: String): SessionOperationRecord?
    @Query("SELECT * FROM campaign_library_entries WHERE id = :id LIMIT 1") suspend fun library(id: String): CampaignLibraryRecord?
    @Query("UPDATE session_operations SET dirty = 0, lastSyncedAt = :at WHERE id = :id") suspend fun markOperationSynced(id: String, at: Long)
    @Query("UPDATE campaign_library_entries SET dirty = 0, lastSyncedAt = :at WHERE id = :id") suspend fun markLibrarySynced(id: String, at: Long)
    @Query("UPDATE campaign_deliveries SET dirty = 0, lastSyncedAt = :at WHERE id = :id") suspend fun markDeliverySynced(id: String, at: Long)
    @Query("SELECT COALESCE(MAX(lastSyncedAt), 0) FROM session_operations WHERE campaignId = :campaignId") suspend fun maxSyncedAuditAt(campaignId: String): Long
    @Query("SELECT COALESCE(MAX(lastSyncedAt), 0) FROM campaign_library_entries WHERE campaignId = :campaignId") suspend fun maxSyncedLibraryAt(campaignId: String): Long
}
