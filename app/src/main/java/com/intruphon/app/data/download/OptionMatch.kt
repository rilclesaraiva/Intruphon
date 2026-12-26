package com.intruphon.app.data.download

import com.intruphon.app.data.media.DownloadOption
import com.intruphon.app.data.media.Plan

/** The option of a fresh read that stands for [wanted] (the one that failed): the same id, else the same kind, format and quality. */
internal fun matchOption(options: List<DownloadOption>, wanted: DownloadOption): DownloadOption? =
    options.firstOrNull { it.id == wanted.id }
        ?: options.firstOrNull { it.kind == wanted.kind && it.format == wanted.format && it.quality == wanted.quality }

/**
 * The option of a fresh read that stands for what a failed entry downloaded: its option id when it kept one, else the same kind,
 * quality and extension (and format when known). Null when the entry has no quality (a playlist item that could not be read).
 */
internal fun matchSaved(options: List<DownloadOption>, record: DownloadRecord): DownloadOption? {
    if (record.quality.isEmpty()) return null
    if (record.optionId.isNotEmpty()) options.firstOrNull { it.id == record.optionId && it.kind == record.kind }?.let { return it }
    return options.firstOrNull {
        it.kind == record.kind && it.quality == record.quality && it.extension == record.extension && (record.format.isEmpty() || it.format == record.format)
    }
}

/** True when two entries are the same download (same link, type, quality and file type): a finished one makes a failed twin pointless. */
internal fun sameDownload(a: DownloadRecord, b: DownloadRecord): Boolean =
    a.quality.isNotEmpty() && a.sourceLink == b.sourceLink && a.kind == b.kind && a.quality == b.quality && a.extension == b.extension

/** The stream addresses a plan will request, in order. */
internal fun planUrls(plan: Plan): List<String> = when (plan) {
    is Plan.Direct -> listOf(plan.url)
    is Plan.AudioM4a -> listOf(plan.url)
    is Plan.AudioMp3 -> listOf(plan.url)
    is Plan.Mux -> listOf(plan.videoUrl, plan.audioUrl)
}
