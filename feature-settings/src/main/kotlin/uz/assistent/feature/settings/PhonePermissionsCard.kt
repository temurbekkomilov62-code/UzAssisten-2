package uz.assistent.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import uz.assistent.core.R as CoreR

@Composable
internal fun PhonePermissionsCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun check(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    var contactsGranted by remember { mutableStateOf(check(Manifest.permission.READ_CONTACTS)) }
    var smsGranted by remember { mutableStateOf(check(Manifest.permission.SEND_SMS)) }
    var callGranted by remember { mutableStateOf(check(Manifest.permission.CALL_PHONE)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                contactsGranted = check(Manifest.permission.READ_CONTACTS)
                smsGranted = check(Manifest.permission.SEND_SMS)
                callGranted = check(Manifest.permission.CALL_PHONE)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        contactsGranted = granted
        if (!granted) {
            Toast.makeText(
                context,
                context.getString(CoreR.string.phone_perm_contacts_denied_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        smsGranted = granted
        if (!granted) {
            Toast.makeText(
                context,
                context.getString(CoreR.string.phone_perm_sms_denied_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        callGranted = granted
        if (!granted) {
            Toast.makeText(
                context,
                context.getString(CoreR.string.phone_perm_call_denied_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(CoreR.string.phone_perm_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(CoreR.string.phone_perm_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            PermissionRequestRow(
                icon = Icons.Default.Contacts,
                label = stringResource(CoreR.string.phone_perm_contacts),
                granted = contactsGranted,
                tag = "perm_request_contacts",
                onRequest = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PermissionRequestRow(
                icon = Icons.Default.Sms,
                label = stringResource(CoreR.string.phone_perm_sms),
                granted = smsGranted,
                tag = "perm_request_sms",
                onRequest = { smsLauncher.launch(Manifest.permission.SEND_SMS) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PermissionRequestRow(
                icon = Icons.Default.Call,
                label = stringResource(CoreR.string.phone_perm_call),
                granted = callGranted,
                tag = "perm_request_call",
                onRequest = { callLauncher.launch(Manifest.permission.CALL_PHONE) },
            )
        }
    }
}

@Composable
private fun PermissionRequestRow(
    icon: ImageVector,
    label: String,
    granted: Boolean,
    tag: String,
    onRequest: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Text(
                stringResource(if (granted) CoreR.string.phone_perm_granted else CoreR.string.phone_perm_denied),
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (granted) {
            Icon(
                Icons.Default.Check,
                contentDescription = stringResource(CoreR.string.phone_perm_granted),
                tint = MaterialTheme.colorScheme.primary,
            )
        } else {
            OutlinedButton(
                onClick = onRequest,
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(tag),
            ) {
                Text(stringResource(CoreR.string.phone_perm_request))
            }
        }
    }
}
