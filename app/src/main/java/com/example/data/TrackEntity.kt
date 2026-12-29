package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.TrackItem

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mimeType: String,
    val formatLabel: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepthLabel: String,
    val isHiRes: Boolean,
    val isLossless: Boolean,
    val coverPath: String?,
    val addedAt: Long,
    val isFavorite: Boolean
) {
    fun toModel(): TrackItem = TrackItem(
        id = id,
        uriString = uriString,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        mimeType = mimeType,
        formatLabel = formatLabel,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        bitDepthLabel = bitDepthLabel,
        channelCount = 2,
        isHiRes = isHiRes,
        isLossless = isLossless,
        coverPath = coverPath,
        addedAt = addedAt,
        isFavorite = isFavorite
    )

    companion object {
        fun fromModel(item: TrackItem): TrackEntity = TrackEntity(
            id = item.id,
            uriString = item.uriString,
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            mimeType = item.mimeType,
            formatLabel = item.formatLabel,
            bitrateKbps = item.bitrateKbps,
            sampleRateHz = item.sampleRateHz,
            bitDepthLabel = item.bitDepthLabel,
            isHiRes = item.isHiRes,
            isLossless = item.isLossless,
            coverPath = item.coverPath,
            addedAt = item.addedAt,
            isFavorite = item.isFavorite
        )
    }
}
