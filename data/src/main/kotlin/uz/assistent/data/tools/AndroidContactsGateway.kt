package uz.assistent.data.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.ContactMatch
import uz.assistent.domain.ai.ContactSearchResult
import uz.assistent.domain.ai.ContactsGateway

@Singleton
class AndroidContactsGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : ContactsGateway {

    override fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override suspend fun searchByName(query: String): ContactSearchResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext ContactSearchResult.Found(emptyList())
        if (!hasReadPermission()) return@withContext ContactSearchResult.PermissionDenied

        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("%$clean%")
            val seen = mutableSetOf<String>()
            val matches = mutableListOf<ContactMatch>()

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < MAX_RESULTS) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (name.isBlank() || number.isBlank()) continue
                    val dedupKey = "${name.lowercase()}|${number.filter { it.isDigit() }}"
                    if (seen.add(dedupKey)) {
                        matches.add(ContactMatch(name = name, phoneNumber = number))
                    }
                }
            }
            ContactSearchResult.Found(matches)
        } catch (_: SecurityException) {
            ContactSearchResult.PermissionDenied
        } catch (e: Exception) {
            ContactSearchResult.Error(e.message ?: "Noma'lum xato")
        }
    }

    private companion object {
        const val MAX_RESULTS = 15
    }
}
