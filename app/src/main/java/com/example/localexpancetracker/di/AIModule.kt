package com.example.localexpancetracker.di

import android.content.Context
import com.example.localexpancetracker.ai.HybridSmsParserManager
import com.example.localexpancetracker.ai.parsers.AICoreParser
import com.example.localexpancetracker.ai.parsers.EnhancedRuleBasedParser
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AIModule {

    @Provides
    @Singleton
    fun provideGson(): Gson {
        return GsonBuilder()
            .setPrettyPrinting()
            .create()
    }

    @Provides
    @Singleton
    fun provideAICoreParser(
        @ApplicationContext context: Context,
        gson: Gson
    ): AICoreParser {
        return AICoreParser(context, gson)
    }

    @Provides
    @Singleton
    fun provideEnhancedRuleBasedParser(): EnhancedRuleBasedParser {
        return EnhancedRuleBasedParser()
    }

    @Provides
    @Singleton
    fun provideHybridSmsParserManager(
        aiCoreParser: AICoreParser,
        enhancedRuleParser: EnhancedRuleBasedParser
    ): HybridSmsParserManager {
        return HybridSmsParserManager(aiCoreParser, enhancedRuleParser)
    }
}