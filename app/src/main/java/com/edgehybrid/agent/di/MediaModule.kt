package com.edgehybrid.agent.di

import com.edgehybrid.agent.media.MediaVectorStore
import com.edgehybrid.agent.media.VectorBackend
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the persistent MediaPipe-backed vector store as the media search backend. */
@Module
@InstallIn(SingletonComponent::class)
abstract class MediaModule {

    @Binds
    @Singleton
    abstract fun bindVectorBackend(impl: MediaVectorStore): VectorBackend
}
