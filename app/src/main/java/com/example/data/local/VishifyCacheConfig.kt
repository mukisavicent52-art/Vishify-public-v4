package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object VishifyCacheConfig {
    const val COVER_CACHE_FOLDER = "cover_cache"
    private const val MAX_COVER_DISK_BYTES = 120L * 1024L * 1024L
    private const val MAX_FIRESTORE_CACHE_BYTES = 50L * 1024L * 1024L

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isOnlineFlow = MutableStateFlow(true)
    private val networkObserverStarted = AtomicBoolean(false)
    private val firestorePersistenceConfigured = AtomicBoolean(false)

    @Volatile
    private var initialized = false

    fun configureFirestorePersistence(firestore: FirebaseFirestore) {
        if (!firestorePersistenceConfigured.compareAndSet(false, true)) return
        runCatching {
            val cacheSettings = PersistentCacheSettings.newBuilder()
                .setSizeBytes(MAX_FIRESTORE_CACHE_BYTES)
                .build()
            firestore.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(cacheSettings)
            }
        }
    }

    fun installGlobalImageLoader(context: Context) {
        val appCtx = context.applicationContext
        ensureNetworkObserverStarted(appCtx)
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            Coil.setImageLoader {
                ImageLoader.Builder(appCtx)
                    .respectCacheHeaders(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCache {
                        MemoryCache.Builder(appCtx)
                            .maxSizePercent(0.20)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(File(appCtx.cacheDir, COVER_CACHE_FOLDER))
                            .maxSizeBytes(MAX_COVER_DISK_BYTES)
                            .build()
                    }
                    .crossfade(true)
                    .build()
            }
            initialized = true
        }
    }

    suspend fun warmUp(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        installGlobalImageLoader(appCtx)
        _isOnlineFlow.value = isNetworkAvailable(appCtx)
        appCtx.imageLoader
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrElse { true }
    }

    fun onlineStateFlow(context: Context): StateFlow<Boolean> {
        ensureNetworkObserverStarted(context.applicationContext)
        return _isOnlineFlow.asStateFlow()
    }

    fun observeIsOnline(context: Context): Flow<Boolean> = onlineStateFlow(context)

    private fun ensureNetworkObserverStarted(appCtx: Context) {
        if (!networkObserverStarted.compareAndSet(false, true)) return
        backgroundScope.launch {
            _isOnlineFlow.value = isNetworkAvailable(appCtx)
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@launch
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnlineFlow.value = isNetworkAvailable(appCtx)
                }

                override fun onLost(network: Network) {
                    _isOnlineFlow.value = isNetworkAvailable(appCtx)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    _isOnlineFlow.value = online
                }
            }
            val registered = runCatching {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, callback)
            }.isSuccess
            if (!registered) {
                networkObserverStarted.set(false)
            }
        }
    }

    suspend fun prefetchCoversAsync(context: Context, coverUrls: List<String?>) = withContext(Dispatchers.IO) {
        prefetchCovers(context, coverUrls)
    }

    fun prefetchCovers(context: Context, coverUrls: List<String?>) {
        val appCtx = context.applicationContext
        installGlobalImageLoader(appCtx)
        if (!isNetworkAvailable(appCtx)) {
            _isOnlineFlow.value = false
            return
        }
        val loader = appCtx.imageLoader
        coverUrls
            .asSequence()
            .filterNotNull()
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
            .take(60)
            .forEach { url ->
                val request = ImageRequest.Builder(appCtx)
                    .data(url)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.enqueue(request)
            }
    }

    fun getCoverCacheSizeBytes(context: Context): Long {
        val dir = File(context.applicationContext.cacheDir, COVER_CACHE_FOLDER)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun clearCoverCache(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val size = getCoverCacheSizeBytes(appCtx)
        runCatching { appCtx.imageLoader.memoryCache?.clear() }
        runCatching { appCtx.imageLoader.diskCache?.clear() }
        val dir = File(appCtx.cacheDir, COVER_CACHE_FOLDER)
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        }
        size
    }
}
