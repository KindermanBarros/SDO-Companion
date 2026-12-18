package com.kinderman.sdo.data.local

import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

interface CampaignInviteDao {
    @Query("SELECT * FROM campaign_invites WHERE campaignId = :campaignId ORDER BY createdAt DESC")
    fun observeInvites(campaignId: String): Flow<List<CampaignInviteRecord>>

    @Query("SELECT * FROM campaign_invites ORDER BY createdAt ASC")
    fun observeAllInvites(): Flow<List<CampaignInviteRecord>>

    @Query("SELECT * FROM campaign_invites WHERE code = :code LIMIT 1")
    suspend fun inviteByCode(code: String): CampaignInviteRecord?

    @Query("SELECT * FROM campaign_invites WHERE campaignId = :campaignId ORDER BY createdAt ASC LIMIT 1")
    suspend fun canonicalInvite(campaignId: String): CampaignInviteRecord?

    @Query("SELECT * FROM campaign_invites WHERE dirty = 1")
    suspend fun dirtyInvites(): List<CampaignInviteRecord>

    @Query("SELECT * FROM campaign_invites")
    suspend fun allInvites(): List<CampaignInviteRecord>

    @Upsert suspend fun upsertInvite(value: CampaignInviteRecord)

    @Query("UPDATE campaign_invites SET dirty = 0, lastSyncedAt = :updatedAt WHERE id = :id")
    suspend fun markInviteSynced(id: String, updatedAt: Long)

    @Query("DELETE FROM campaign_invites WHERE id = :id")
    suspend fun purgeInvite(id: String)

    @Query("DELETE FROM campaign_invites WHERE campaignId = :campaignId")
    suspend fun purgeInvitesForCampaign(campaignId: String)
}
