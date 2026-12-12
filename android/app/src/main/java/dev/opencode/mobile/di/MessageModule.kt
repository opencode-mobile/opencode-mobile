package dev.opencode.mobile.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.data.remote.AttachmentUploadApi
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.domain.message.AttachmentUploadService
import dev.opencode.mobile.domain.message.DefaultAttachmentUploadService
import dev.opencode.mobile.domain.message.DefaultMessageRepository
import dev.opencode.mobile.domain.message.DefaultServerFilePreviews
import dev.opencode.mobile.domain.message.DisplayMessagePipeline
import dev.opencode.mobile.domain.message.MessageContentPreparer
import dev.opencode.mobile.domain.message.MessageDomainAdapter
import dev.opencode.mobile.domain.message.MessageHistoryQuery
import dev.opencode.mobile.domain.message.MessageHistoryWindow
import dev.opencode.mobile.domain.message.MessageRemote
import dev.opencode.mobile.domain.message.MessageRepository
import dev.opencode.mobile.domain.message.MessageSync
import dev.opencode.mobile.domain.message.ProtocolSelectedMessageRemote
import dev.opencode.mobile.domain.message.ServerFilePreviews
import dev.opencode.mobile.domain.message.SessionMessageEngine
import dev.opencode.mobile.domain.message.TranscriptPrefetcher
import dev.opencode.mobile.domain.message.isHotForPrefetch
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sync.SyncCoordinator
import dev.opencode.mobile.network.OpencodeHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MessageModule {
    @Binds
    @Singleton
    abstract fun bindMessageRepository(impl: DefaultMessageRepository): MessageRepository

    @Binds
    @Singleton
    abstract fun bindMessageRemote(impl: ProtocolSelectedMessageRemote): MessageRemote

    @Binds
    @Singleton
    abstract fun bindServerFilePreviews(impl: DefaultServerFilePreviews): ServerFilePreviews

    @Binds
    @Singleton
    abstract fun bindAttachmentUploadService(impl: DefaultAttachmentUploadService): AttachmentUploadService

    companion object {
        @Provides
        @Singleton
        fun provideAttachmentUploadApi(httpClient: OpencodeHttpClient): AttachmentUploadApi = AttachmentUploadApi(httpClient)

        @Provides
        @Singleton
        fun provideMessageDomainAdapter(): MessageDomainAdapter = MessageDomainAdapter()

        @Provides
        @Singleton
        fun provideDisplayMessagePipeline(
            messageSync: MessageSync,
            contentPreparer: MessageContentPreparer,
        ): DisplayMessagePipeline =
            DisplayMessagePipeline(
                messageSync = messageSync,
                contentPreparer = contentPreparer,
            )

        @Provides
        @Singleton
        fun provideTranscriptPrefetcher(
            messageRemote: MessageRemote,
            adapter: MessageDomainAdapter,
            messageSync: MessageSync,
            sessionCache: SessionCache,
            syncCoordinator: SyncCoordinator,
            deviceNetworkPath: dev.opencode.mobile.domain.connection.DeviceNetworkPath,
            liveConnection: dev.opencode.mobile.domain.event.LiveConnection,
            liveStoreScope: LiveStoreScope,
        ): TranscriptPrefetcher =
            TranscriptPrefetcher(
                fetchFirstFrame = { sessionId, directory ->
                    runCatching {
                        messageRemote.listMessagePage(
                            sessionId,
                            directory,
                            MessageHistoryQuery.tail(MessageHistoryWindow.FIRST_FRAME_LIMIT),
                        )
                    }.getOrElse { throw adapter.mapError(it) }
                },
                sessionCache = sessionCache,
                syncCoordinator = syncCoordinator,
                deviceNetworkPath = deviceNetworkPath,
                isWarm = { sessionId, directory -> messageSync.retainsTranscript(sessionId, directory) },
                isHot = { directory -> liveConnection.snapshot.value.isHotForPrefetch(directory) },
                scope = liveStoreScope.coroutineScope,
            )

        @Provides
        @Singleton
        fun provideMessageSync(
            messageRemote: MessageRemote,
            adapter: MessageDomainAdapter,
            engine: SessionMessageEngine,
            eventStream: ForegroundEventStream,
            liveStoreScope: LiveStoreScope,
            syncCoordinator: SyncCoordinator,
            activeConnectionManager: dev.opencode.mobile.network.ActiveConnectionManager,
            sessionCache: SessionCache,
            worldSignals: dev.opencode.mobile.domain.event.WorldSignals,
            sessionLiveStore: dev.opencode.mobile.domain.live.SessionLiveStore,
        ): MessageSync =
            MessageSync(
                listMessages = { sessionId, directory ->
                    runCatching { messageRemote.listMessages(sessionId, directory) }
                        .getOrElse { throw adapter.mapError(it) }
                },
                listMessageTail = { sessionId, directory ->
                    runCatching {
                        messageRemote.listMessagePage(sessionId, directory, MessageHistoryQuery.tail())
                    }.getOrElse { throw adapter.mapError(it) }
                },
                listFirstFrame = { sessionId, directory ->
                    runCatching {
                        messageRemote.listMessagePage(
                            sessionId,
                            directory,
                            MessageHistoryQuery.tail(MessageHistoryWindow.FIRST_FRAME_LIMIT),
                        )
                    }.getOrElse { throw adapter.mapError(it) }
                },
                listOlderMessages = { sessionId, directory, cursor ->
                    runCatching {
                        messageRemote.listMessagePage(
                            sessionId,
                            directory,
                            MessageHistoryQuery.older(cursor),
                        )
                    }.getOrElse { throw adapter.mapError(it) }
                },
                listSplitTurnMessages = { sessionId, directory, cursor ->
                    runCatching {
                        messageRemote.listMessagePage(
                            sessionId,
                            directory,
                            MessageHistoryQuery.older(cursor, MessageHistoryWindow.TAIL_LIMIT),
                        )
                    }.getOrElse { throw adapter.mapError(it) }
                },
                getMessage = { sessionId, directory, messageId ->
                    runCatching { messageRemote.getMessage(sessionId, messageId, directory) }
                        .getOrElse { throw adapter.mapError(it) }
                },
                engine = engine,
                eventStream = eventStream,
                liveStoreScope = liveStoreScope,
                worldSignals = worldSignals,
                syncCoordinator = syncCoordinator,
                connectionProfileIdProvider = {
                    val profile = activeConnectionManager.currentProfile()
                    val profileId = profile?.id?.ifBlank { null }
                    if (profileId != null) {
                        profileId
                    } else {
                        val connection = activeConnectionManager.current()
                        if (connection == null) {
                            "local"
                        } else {
                            "${connection.baseUrl.lowercase()}|${connection.username.lowercase()}"
                        }
                    }
                },
                sessionCache = sessionCache,
                knownSessionUpdatedAt = { sessionId -> sessionLiveStore.knownSession(sessionId)?.updatedAtEpochMs },
            )
    }
}
