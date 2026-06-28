package com.mobimeta.core

/**
 * Exposes only the record boundaries needed by platform save verification.
 * Binary layout details otherwise remain internal to the shared core.
 */
fun BookDocument.recordOffsetsForPlatform(): List<Long> = layout.recordOffsets.toList()

fun BookDocument.sourceSizeForPlatform(): Long = layout.fileSize
