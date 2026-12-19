package com.amurcanov.tgwsproxy

import androidx.annotation.StringRes

@StringRes
internal fun Exception.updateDownloadErrorMessage(): Int =
    when ((this as? UpdateDownloadFailureException)?.failure) {
        UpdateDownloadFailure.CACHE -> R.string.update_download_cache_error
        UpdateDownloadFailure.SPACE -> R.string.update_download_space_error
        UpdateDownloadFailure.INTERRUPTED -> R.string.update_download_interrupted
        null -> R.string.update_download_failed
    }
