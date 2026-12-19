package io.github.aedev.flowmusic.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class StreamOkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MetadataOkHttpClient

object SharedConnectionPool {
    val pool: ConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)
}

class ProxyAwareClient(
    private val configure: OkHttpClient.Builder.() -> OkHttpClient.Builder = { this },
) {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(SharedConnectionPool.pool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .configure()
            .build()
    }

    fun get(): OkHttpClient = client
}

object NetworkClients {
    val streamClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(SharedConnectionPool.pool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .build()
    }

    val metadataClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(SharedConnectionPool.pool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .build()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    @StreamOkHttpClient
    fun provideStreamOkHttpClient(): OkHttpClient = NetworkClients.streamClient

    @Provides
    @Singleton
    @MetadataOkHttpClient
    fun provideMetadataOkHttpClient(): OkHttpClient = NetworkClients.metadataClient
}
