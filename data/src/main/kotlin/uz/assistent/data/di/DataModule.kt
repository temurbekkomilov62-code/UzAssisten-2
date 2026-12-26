package uz.assistent.data.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient
import uz.assistent.data.ai.HttpProviderInspector
import uz.assistent.data.auth.RoomAuthRepository
import uz.assistent.data.chat.InMemoryDraftPromptRepository
import uz.assistent.data.chat.PipelineFactoryImpl
import uz.assistent.data.chat.RoomConversationRepository
import uz.assistent.data.config.SecureConfigRepository
import uz.assistent.data.db.AppDatabase
import uz.assistent.data.db.ChatDao
import uz.assistent.data.db.MIGRATION_1_2
import uz.assistent.data.db.MIGRATION_2_3
import uz.assistent.data.db.MIGRATION_3_4
import uz.assistent.data.db.MIGRATION_4_5
import uz.assistent.data.db.MemoryDao
import uz.assistent.data.db.SpaceDao
import uz.assistent.data.db.ToolLogDao
import uz.assistent.data.db.TraceDao
import uz.assistent.data.db.UserDao
import uz.assistent.data.mcp.HttpMcpClient
import uz.assistent.data.memory.RoomMemoryRepository
import uz.assistent.data.memory.RoomToolLogRepository
import uz.assistent.data.settings.DataStoreSettingsRepository
import uz.assistent.data.spaces.RoomSpaceRepository
import uz.assistent.data.tools.AndroidContactsGateway
import uz.assistent.data.tools.AndroidDeviceControlGateway
import uz.assistent.data.tools.AndroidFilesGateway
import uz.assistent.data.tools.AndroidPhoneAppsGateway
import uz.assistent.data.tools.AndroidScreenAgentController
import uz.assistent.data.tools.RealtimeToolExecutorImpl
import uz.assistent.data.traces.RoomTraceStore
import uz.assistent.data.voice.HttpSpeechTranscriptionEngine
import uz.assistent.data.voice.HttpVoiceSynthesisEngine
import uz.assistent.data.voice.WebSocketRealtimeProvider
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ContactsGateway
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.FilesGateway
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.RealtimeProvider
import uz.assistent.domain.ai.RealtimeToolExecutor
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.mcp.McpClient
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.traces.TraceStore

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun auth(impl: RoomAuthRepository): AuthRepository
    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds abstract fun backup(impl: uz.assistent.data.backup.BackupManager): uz.assistent.domain.repository.BackupRepository
    @Binds abstract fun config(impl: SecureConfigRepository): ConfigRepository
    @Binds abstract fun providerInspector(impl: HttpProviderInspector): ProviderInspector
    @Binds abstract fun conversations(impl: RoomConversationRepository): ConversationRepository
    @Binds abstract fun spaces(impl: RoomSpaceRepository): SpaceRepository
    @Binds abstract fun memory(impl: RoomMemoryRepository): MemoryRepository
    @Binds abstract fun toolLog(impl: RoomToolLogRepository): ToolLogRepository
    @Binds abstract fun draftPrompt(impl: InMemoryDraftPromptRepository): DraftPromptRepository
    @Binds abstract fun phoneApps(impl: AndroidPhoneAppsGateway): PhoneAppsGateway
    @Binds abstract fun contacts(impl: AndroidContactsGateway): ContactsGateway
    @Binds abstract fun deviceControl(impl: AndroidDeviceControlGateway): DeviceControlGateway
    @Binds abstract fun files(impl: AndroidFilesGateway): FilesGateway
    @Binds abstract fun screenAgent(impl: AndroidScreenAgentController): ScreenAgentController
    @Binds abstract fun voiceEngine(impl: HttpVoiceSynthesisEngine): VoiceSynthesisEngine
    @Binds abstract fun speechEngine(impl: uz.assistent.data.voice.CompositeSpeechToTextEngine): SpeechTranscriptionEngine
    @Binds abstract fun speechToTextEngine(impl: uz.assistent.data.voice.CompositeSpeechToTextEngine): uz.assistent.domain.ai.SpeechToTextEngine
    @Binds abstract fun realtimeProvider(impl: WebSocketRealtimeProvider): RealtimeProvider
    @Binds abstract fun realtimeToolExecutor(impl: RealtimeToolExecutorImpl): RealtimeToolExecutor
    @Binds abstract fun traceStore(impl: RoomTraceStore): TraceStore
    @Binds abstract fun mcpClient(impl: HttpMcpClient): McpClient
    @Binds abstract fun pipelineFactory(impl: PipelineFactoryImpl): PipelineFactory
}

@Module
@InstallIn(SingletonComponent::class)
object ProvidesModule {
    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "uzassistent.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()

    @Provides
    fun chatDao(db: AppDatabase): ChatDao = db.chatDao()

    @Provides
    fun spaceDao(db: AppDatabase): SpaceDao = db.spaceDao()

    @Provides
    fun memoryDao(db: AppDatabase): MemoryDao = db.memoryDao()

    @Provides
    fun toolLogDao(db: AppDatabase): ToolLogDao = db.toolLogDao()

    @Provides
    fun userDao(db: AppDatabase): UserDao = db.userDao()

    @Provides
    fun traceDao(db: AppDatabase): TraceDao = db.traceDao()
}
