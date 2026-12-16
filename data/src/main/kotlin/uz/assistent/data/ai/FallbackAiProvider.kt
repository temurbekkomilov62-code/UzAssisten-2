package uz.assistent.data.ai

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.model.ChatMessage

/**
 * Asosiy AI provayder xato bersa (tarmoq, limit 429, kalit xatosi),
 * zaxira (fallback) modellar zanjiri bo'yicha avtomatik davom etadi.
 */
class FallbackAiProvider(
    private val providers: List<AiProvider>,
) : AiProvider {

    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        var lastError: Exception? = null
        for (provider in providers) {
            var emitted = false
            try {
                provider.stream(messages).collect { token ->
                    emitted = true
                    emit(token)
                }
                return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (emitted) throw e
                lastError = e
            } catch (e: IOException) {
                if (emitted) throw e
                lastError = e
            }
        }
        throw (lastError ?: IllegalStateException("No available AI providers"))
    }

    override suspend fun complete(messages: List<ChatMessage>): String {
        var lastError: Exception? = null
        for (provider in providers) {
            try {
                return provider.complete(messages)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                lastError = e
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw (lastError ?: IllegalStateException("No available AI providers"))
    }
}
