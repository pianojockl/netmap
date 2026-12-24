package org.pianojockl.netmap.ui.components

import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun formatDateTime(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        .format(Date(timestamp))

fun durationSeconds(startedAt: Long, finishedAt: Long): Long =
    ((finishedAt - startedAt) / 1000L).coerceAtLeast(0L)
