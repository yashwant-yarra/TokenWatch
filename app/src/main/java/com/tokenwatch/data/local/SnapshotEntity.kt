package com.tokenwatch.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One cached snapshot per account, stored as JSON. The schema stays tiny while the
 * domain model evolves; the backend (Phase 2) owns the normalized relational history.
 */
@Entity(tableName = "provider_snapshots")
data class SnapshotEntity(
    /** The account's id ([com.tokenwatch.domain.model.AccountKey.id]); named for when each provider had only one. */
    @PrimaryKey val provider: String,
    val json: String,
    val updatedAtMillis: Long,
)
