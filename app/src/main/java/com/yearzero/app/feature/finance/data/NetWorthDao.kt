package com.yearzero.app.feature.finance.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao interface NetWorthDao {
    @Query("SELECT * FROM assets ORDER BY name") fun observeAssets(): Flow<List<AssetEntity>>
    @Query("SELECT * FROM liabilities ORDER BY name") fun observeLiabilities(): Flow<List<LiabilityEntity>>
    @Query("SELECT * FROM net_worth_snapshots ORDER BY yearMonth") fun observeSnapshots(): Flow<List<NetWorthSnapshotEntity>>
    @Query("SELECT * FROM net_worth_snapshots WHERE yearMonth = :month LIMIT 1") suspend fun snapshot(month: String): NetWorthSnapshotEntity?
    @Upsert suspend fun upsertAsset(item: AssetEntity)
    @Upsert suspend fun upsertLiability(item: LiabilityEntity)
    @Upsert suspend fun upsertSnapshot(item: NetWorthSnapshotEntity)
}
