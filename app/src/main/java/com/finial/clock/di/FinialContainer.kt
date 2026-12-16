package com.finial.clock.di

import android.content.Context
import com.finial.clock.data.local.FinialDatabase
import com.finial.clock.data.plinth.PlinthApiClient
import com.finial.clock.data.plinth.PlinthNsdDiscovery
import com.finial.clock.data.prefs.FinialPreferencesDataStore
import com.finial.clock.data.repository.PlinthRepository
import com.finial.clock.media.MediaBridgeController

class FinialContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: FinialDatabase = FinialDatabase.getInstance(appContext)
    val preferences: FinialPreferencesDataStore = FinialPreferencesDataStore(appContext)

    val plinthApiClient: PlinthApiClient = PlinthApiClient()
    val plinthNsdDiscovery: PlinthNsdDiscovery = PlinthNsdDiscovery(appContext)

    val plinthRepository: PlinthRepository = PlinthRepository(
        apiClient = plinthApiClient,
        nsdDiscovery = plinthNsdDiscovery,
        cacheDao = database.plinthCacheDao(),
        prefs = preferences
    )

    val mediaBridgeController: MediaBridgeController = MediaBridgeController(
        context = appContext,
        repository = plinthRepository,
        preferences = preferences
    )
}
