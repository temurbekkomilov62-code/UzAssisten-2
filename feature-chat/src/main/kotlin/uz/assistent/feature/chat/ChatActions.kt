package uz.assistent.feature.chat

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.PhoneAppActionExecutor
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.ToolStep

internal fun fileProviderUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

internal fun openLocalFile(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = fileProviderUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }.onFailure {
        Toast.makeText(context, context.getString(CoreR.string.file_open_error), Toast.LENGTH_SHORT).show()
    }
}

internal fun shareLocalFile(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = fileProviderUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }
}

internal fun saveImageToGallery(context: Context, file: File): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UzAssistent")
        }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)?.use { out ->
        file.inputStream().use { input -> input.copyTo(out) }
    }
    true
}.getOrDefault(false)

internal fun executePhoneAction(context: Context, step: ToolStep) {
    PhoneAppActionExecutor.executeStep(context, step)
}

internal fun SearchMode.labelRes(): Int = when (this) {
    SearchMode.QUICK -> CoreR.string.mode_quick
    SearchMode.PRO -> CoreR.string.mode_pro
    SearchMode.DEEP -> CoreR.string.mode_deep
}

internal fun Focus.labelRes(): Int = when (this) {
    Focus.ALL -> CoreR.string.focus_all
    Focus.ACADEMIC -> CoreR.string.focus_academic
    Focus.NEWS -> CoreR.string.focus_news
    Focus.FINANCE -> CoreR.string.focus_finance
    Focus.VIDEO -> CoreR.string.focus_video
    Focus.SOCIAL -> CoreR.string.focus_social
}
