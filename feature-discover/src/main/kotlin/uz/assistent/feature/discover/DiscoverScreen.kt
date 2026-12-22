package uz.assistent.feature.discover

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode

private enum class DiscoverCategory(@StringRes val labelRes: Int) {
    ALL(CoreR.string.cat_all),
    AGENT(CoreR.string.cat_agent),
    CREATIVE(CoreR.string.cat_creative),
    CODE(CoreR.string.cat_code),
    RESEARCH(CoreR.string.cat_research),
    TEXT(CoreR.string.cat_text),
    FINANCE(CoreR.string.cat_finance),
    EDU(CoreR.string.cat_edu),
}

private data class DiscoverTemplate(
    val id: String,
    val category: DiscoverCategory,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    @StringRes val promptRes: Int,
    val mode: SearchMode,
    val focus: Focus,
    val icon: ImageVector,
)

private val Templates = listOf(
    DiscoverTemplate(
        id = "file_creator",
        category = DiscoverCategory.AGENT,
        titleRes = CoreR.string.tpl_file_title,
        descRes = CoreR.string.tpl_file_desc,
        promptRes = CoreR.string.tpl_file_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.AutoMirrored.Filled.NoteAdd,
    ),
    DiscoverTemplate(
        id = "image_gen",
        category = DiscoverCategory.CREATIVE,
        titleRes = CoreR.string.tpl_img_title,
        descRes = CoreR.string.tpl_img_desc,
        promptRes = CoreR.string.tpl_img_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.Default.AutoAwesome,
    ),
    DiscoverTemplate(
        id = "reminder_planner",
        category = DiscoverCategory.AGENT,
        titleRes = CoreR.string.tpl_rem_title,
        descRes = CoreR.string.tpl_rem_desc,
        promptRes = CoreR.string.tpl_rem_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.Default.NotificationsActive,
    ),
    DiscoverTemplate(
        id = "code_arch",
        category = DiscoverCategory.CODE,
        titleRes = CoreR.string.tpl_code_title,
        descRes = CoreR.string.tpl_code_desc,
        promptRes = CoreR.string.tpl_code_prompt,
        mode = SearchMode.PRO,
        focus = Focus.ALL,
        icon = Icons.Default.Code,
    ),
    DiscoverTemplate(
        id = "deep_research",
        category = DiscoverCategory.RESEARCH,
        titleRes = CoreR.string.tpl_deep_title,
        descRes = CoreR.string.tpl_deep_desc,
        promptRes = CoreR.string.tpl_deep_prompt,
        mode = SearchMode.DEEP,
        focus = Focus.ACADEMIC,
        icon = Icons.Default.Public,
    ),
    DiscoverTemplate(
        id = "web_reader",
        category = DiscoverCategory.RESEARCH,
        titleRes = CoreR.string.tpl_url_title,
        descRes = CoreR.string.tpl_url_desc,
        promptRes = CoreR.string.tpl_url_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.Default.Language,
    ),
    DiscoverTemplate(
        id = "phone_agent",
        category = DiscoverCategory.AGENT,
        titleRes = CoreR.string.tpl_phone_title,
        descRes = CoreR.string.tpl_phone_desc,
        promptRes = CoreR.string.tpl_phone_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.Default.Alarm,
    ),
    DiscoverTemplate(
        id = "translator",
        category = DiscoverCategory.TEXT,
        titleRes = CoreR.string.tpl_trans_title,
        descRes = CoreR.string.tpl_trans_desc,
        promptRes = CoreR.string.tpl_trans_prompt,
        mode = SearchMode.QUICK,
        focus = Focus.ALL,
        icon = Icons.Default.Translate,
    ),
    DiscoverTemplate(
        id = "finance",
        category = DiscoverCategory.FINANCE,
        titleRes = CoreR.string.tpl_fin_title,
        descRes = CoreR.string.tpl_fin_desc,
        promptRes = CoreR.string.tpl_fin_prompt,
        mode = SearchMode.PRO,
        focus = Focus.FINANCE,
        icon = Icons.Default.Analytics,
    ),
    DiscoverTemplate(
        id = "study",
        category = DiscoverCategory.EDU,
        titleRes = CoreR.string.tpl_study_title,
        descRes = CoreR.string.tpl_study_desc,
        promptRes = CoreR.string.tpl_study_prompt,
        mode = SearchMode.PRO,
        focus = Focus.ACADEMIC,
        icon = Icons.Default.School,
    ),
)

@Composable
fun DiscoverScreen(
    modifier: Modifier = Modifier,
    onOpenMenu: () -> Unit = {},
    onRunWorkflow: (query: String, mode: SearchMode, focus: Focus) -> Unit = { _, _, _ -> },
) {
    var selectedCategory by rememberSaveable { mutableStateOf(DiscoverCategory.ALL) }
    val filtered = if (selectedCategory == DiscoverCategory.ALL) {
        Templates
    } else {
        Templates.filter { it.category == selectedCategory }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
        ) {
            Column(Modifier.padding(start = 10.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenMenu) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = stringResource(CoreR.string.home_open_menu),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        stringResource(CoreR.string.nav_discover),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    stringResource(CoreR.string.discover_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                )
            }

            // Perplexity-style crisp pill filters (Black active, white bordered inactive)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiscoverCategory.entries.forEach { cat ->
                    val selected = selectedCategory == cat
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable { selectedCategory = cat },
                    ) {
                        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(cat.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 220.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "spotlight_banner", span = { GridItemSpan(maxLineSpan) }) {
                    val spotlightItem = Templates.first()
                    val spotlightPrompt = stringResource(spotlightItem.promptRes)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onRunWorkflow(spotlightPrompt, spotlightItem.mode, spotlightItem.focus)
                            },
                    ) {
                        Column(
                            Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    stringResource(CoreR.string.hero_badge).uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                stringResource(CoreR.string.discover_spotlight_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(CoreR.string.discover_spotlight_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    stringResource(CoreR.string.discover_try_prompt),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }

                items(filtered, key = { it.id }) { item ->
                    val promptText = stringResource(item.promptRes)
                    val categoryLabel = stringResource(item.category.labelRes)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 162.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .testTag("discover_card_${item.id}")
                            .clickable { onRunWorkflow(promptText, item.mode, item.focus) },
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            item.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Text(
                                    categoryLabel.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                stringResource(item.titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(item.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
