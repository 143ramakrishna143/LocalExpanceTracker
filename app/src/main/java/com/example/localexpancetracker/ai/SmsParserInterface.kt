package com.example.localexpancetracker.ai

import com.example.localexpancetracker.ai.model.SmsData
import com.example.localexpancetracker.ai.model.SmsParseResult

/**
 * Base interface for SMS parsing strategies
 */
interface SmsParserInterface {
    /**
     * Check if this parser is available on the current device
     */
    suspend fun isAvailable(): Boolean

    /**
     * Parse SMS message and extract transaction details
     */
    suspend fun parse(smsData: SmsData): SmsParseResult?

    /**
     * Get the priority of this parser (higher = preferred)
     */
    fun getPriority(): Int

    /**
     * Get the name of this parser
     */
    fun getName(): String
}