package com.intruphon.app.data.download

import com.intruphon.app.data.media.DownloadOption
import com.intruphon.app.data.media.Plan

/** The option of a fresh read that stands for [wanted] (the one that failed): the same id, else the same kind, format and quality. */
internal fun matchOption(options: List<DownloadOption>, wanted: DownloadOption): DownloadOption? =
    options.firstOrNull { it.id == wanted.id }
        ?: options.firstOrNull { it.kind == wanted.kind && it.format == wanted.format && it.quality == wanted.quality }

/** The stream addresses a plan will request, in order. */
internal fun planUrls(plan: Plan): List<String> = when (plan) {
    is Plan.Direct -> listOf(plan.url)
    is Plan.AudioM4a -> listOf(plan.url)
    is Plan.AudioMp3 -> listOf(plan.url)
    is Plan.Mux -> listOf(plan.videoUrl, plan.audioUrl)
}
