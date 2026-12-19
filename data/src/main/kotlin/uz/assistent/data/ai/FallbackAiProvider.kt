package uz.assistent.data.ai

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.tools.ActiveProviderTracker

/**
 * Asosiy AI provayder xato bersa (tarmoq, limit 429, kalit xatosi),
 * zaxira (fallback) modellar zanjiri bo'yicha avtomatik davom etadi.
 */
class FallbackAiProvider(
    private val providers: List<AiProvider>,
    private val providerNames: List<String> = emptyList(),
    private val onProviderActive: (name: String, isFallback: Boolean) -> Unit = { name, isFallback ->
        if (name.isNotBlank()) ActiveProviderTracker.setActive(name, isFallback)
    },
) : AiProvider {

    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        var lastError: Exception? = null
        for ((index, provider) in providers.withIndex()) {
            val name = providerNames.getOrNull(index).orEmpty()
            var emitted = false
            try {
                provider.stream(messages).collect { token ->
                    if (!emitted) {
                        emitted = true
                        onProviderActive(name, index > 0)
                    }
                    emit(token)
                }
                if (!emitted) {
                    onProviderActive(name, index > 0)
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
        for ((index, provider) in providers.withIndex()) {
            val name = providerNames.getOrNull(index).orEmpty()
            try {
                val result = provider.complete(messages)
                onProviderActive(name, index > 0)
                return result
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
