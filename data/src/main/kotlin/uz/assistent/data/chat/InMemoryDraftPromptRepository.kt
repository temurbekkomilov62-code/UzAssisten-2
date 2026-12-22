package uz.assistent.data.chat

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.PendingDraft
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.Focus

@Singleton
class InMemoryDraftPromptRepository @Inject constructor() : DraftPromptRepository {
    private val pending = AtomicReference(PendingDraft())

    override fun setPending(attachments: List<Attachment>, focus: Focus, spaceId: Long?) {
        pending.set(PendingDraft(attachments = attachments, focus = focus, spaceId = spaceId))
    }

    override fun consumePending(): PendingDraft = pending.getAndSet(PendingDraft())
}
