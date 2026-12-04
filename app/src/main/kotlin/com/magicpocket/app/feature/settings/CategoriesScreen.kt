package com.magicpocket.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.CategoryIcons
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind

private val CATEGORY_ICON_KEYS =
    listOf(
        "restaurant",
        "coffee",
        "commute",
        "home",
        "receipt",
        "shopping",
        "movie",
        "health",
        "school",
        "payments",
        "card_giftcard",
        "add_circle",
        "more",
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedKindName by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE.name) }
    val selectedKind = CategoryKind.valueOf(selectedKindName)
    var showEditorDialog by rememberSaveable { mutableStateOf(false) }
    var editingCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var mergingCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }

    val editingCategory = editingCategoryId?.let { id -> state.categories.find { it.id == id } }
    val deletingCategory = deletingCategoryId?.let { id -> state.categories.find { it.id == id } }
    val mergingCategory = mergingCategoryId?.let { id -> state.categories.find { it.id == id } }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is SettingsEffect.ShowMessage) {
                snackbarHostState.showSnackbar(effect.message.asString(context))
            }
        }
    }

    val filteredCategories =
        remember(state.categories, selectedKind) {
            state.categories.filter { it.kind == selectedKind }
        }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categories_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCategoryId = null
                    showEditorDialog = true
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.categories_add),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = if (selectedKind == CategoryKind.EXPENSE) 0 else 1) {
                Tab(
                    selected = selectedKind == CategoryKind.EXPENSE,
                    onClick = { selectedKindName = CategoryKind.EXPENSE.name },
                    text = { Text(stringResource(R.string.categories_tab_expense)) },
                )
                Tab(
                    selected = selectedKind == CategoryKind.INCOME,
                    onClick = { selectedKindName = CategoryKind.INCOME.name },
                    text = { Text(stringResource(R.string.categories_tab_income)) },
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "sort_by_usage_btn") {
                    OutlinedButton(
                        onClick = { viewModel.onEvent(SettingsEvent.SortCategoriesByUsage) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.categories_sort_by_usage))
                    }
                }

                itemsIndexed(
                    items = filteredCategories,
                    key = { _, cat -> "category_${cat.id}" },
                ) { index, category ->
                    val txCount = state.categoryTransactionCounts[category.id] ?: 0
                    val hasAlternatives = filteredCategories.size > 1
                    CategoryRowCard(
                        category = category,
                        txCount = txCount,
                        canMoveUp = index > 0,
                        canMoveDown = index < filteredCategories.lastIndex,
                        canMergeOrDelete = hasAlternatives,
                        onEdit = {
                            editingCategoryId = category.id
                            showEditorDialog = true
                        },
                        onToggleHidden = {
                            viewModel.onEvent(SettingsEvent.ToggleCategoryHidden(category))
                        },
                        onMoveUp = {
                            viewModel.onEvent(
                                SettingsEvent.MoveCategory(category.id, selectedKind, moveUp = true),
                            )
                        },
                        onMoveDown = {
                            viewModel.onEvent(
                                SettingsEvent.MoveCategory(category.id, selectedKind, moveUp = false),
                            )
                        },
                        onMerge = { mergingCategoryId = category.id },
                        onDelete = { deletingCategoryId = category.id },
                    )
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
    }

    if (showEditorDialog) {
        CategoryEditorDialog(
            editingCategory = editingCategory,
            kind = selectedKind,
            onSave = { name, iconKey, colorIndex ->
                viewModel.onEvent(
                    SettingsEvent.SaveCategory(
                        editingCategory = editingCategory,
                        name = name,
                        iconKey = iconKey,
                        colorIndex = colorIndex,
                        kind = editingCategory?.kind ?: selectedKind,
                    ),
                )
                showEditorDialog = false
                editingCategoryId = null
            },
            onDismiss = {
                showEditorDialog = false
                editingCategoryId = null
            },
        )
    }

    deletingCategory?.let { target ->
        val txCount = state.categoryTransactionCounts[target.id] ?: 0
        val alternatives =
            filteredCategories
                .filter { it.id != target.id }
                .sortedBy { it.isHidden }
        CategoryDeleteOrMergeDialog(
            title = stringResource(R.string.categories_replace_delete_title),
            body =
                if (txCount > 0) {
                    stringResource(R.string.categories_replace_delete_body_format, target.name, txCount)
                } else {
                    stringResource(R.string.categories_delete_confirm_empty_format, target.name)
                },
            requiresReplacement = txCount > 0,
            alternatives = alternatives,
            confirmLabel = stringResource(R.string.categories_action_delete),
            onConfirm = { replacementId ->
                viewModel.onEvent(
                    SettingsEvent.DeleteCategory(
                        targetId = target.id,
                        replacementId = if (txCount > 0) replacementId else null,
                    ),
                )
                deletingCategoryId = null
            },
            onDismiss = { deletingCategoryId = null },
        )
    }

    mergingCategory?.let { source ->
        val alternatives =
            filteredCategories
                .filter { it.id != source.id }
                .sortedBy { it.isHidden }
        CategoryDeleteOrMergeDialog(
            title = stringResource(R.string.categories_merge_title),
            body = stringResource(R.string.categories_merge_body_format, source.name),
            requiresReplacement = true,
            alternatives = alternatives,
            confirmLabel = stringResource(R.string.categories_action_merge),
            onConfirm = { targetId ->
                if (targetId != null) {
                    viewModel.onEvent(
                        SettingsEvent.MergeCategory(
                            sourceId = source.id,
                            targetId = targetId,
                        ),
                    )
                }
                mergingCategoryId = null
            },
            onDismiss = { mergingCategoryId = null },
        )
    }
}

@Composable
private fun CategoryRowCard(
    category: Category,
    txCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canMergeOrDelete: Boolean,
    onEdit: () -> Unit,
    onToggleHidden: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit,
) {
    val iconColor = CategoryIcons.colorForIndex(category.colorIndex)
    var menuExpanded by remember { mutableStateOf(false) }

    val editLabel = stringResource(R.string.pocket_action_edit)
    val toggleHiddenLabel =
        if (category.isHidden) {
            stringResource(R.string.categories_action_show)
        } else {
            stringResource(R.string.categories_action_hide)
        }
    val mergeLabel = stringResource(R.string.categories_action_merge)
    val deleteLabel = stringResource(R.string.categories_action_delete)
    val moveUpLabel = stringResource(R.string.cd_category_move_up)
    val moveDownLabel = stringResource(R.string.cd_category_move_down)

    val a11yActions =
        buildList {
            add(
                CustomAccessibilityAction(toggleHiddenLabel) {
                    onToggleHidden()
                    true
                },
            )
            if (canMoveUp) {
                add(
                    CustomAccessibilityAction(moveUpLabel) {
                        onMoveUp()
                        true
                    },
                )
            }
            if (canMoveDown) {
                add(
                    CustomAccessibilityAction(moveDownLabel) {
                        onMoveDown()
                        true
                    },
                )
            }
            if (canMergeOrDelete) {
                add(
                    CustomAccessibilityAction(mergeLabel) {
                        onMerge()
                        true
                    },
                )
                add(
                    CustomAccessibilityAction(deleteLabel) {
                        onDelete()
                        true
                    },
                )
            }
        }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onEdit)
                .semantics { customActions = a11yActions },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .alpha(if (category.isHidden) 0.65f else 1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(CategoryIcons.drawableFor(category.iconKey)),
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        if (category.isHidden) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = stringResource(R.string.categories_hidden_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.categories_txn_count_format, txCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canMoveUp) {
                    IconButton(
                        onClick = onMoveUp,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_up),
                            contentDescription = moveUpLabel,
                        )
                    }
                }
                if (canMoveDown) {
                    IconButton(
                        onClick = onMoveDown,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_down),
                            contentDescription = moveDownLabel,
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.cd_more_actions),
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(editLabel) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(toggleHiddenLabel) },
                            onClick = {
                                menuExpanded = false
                                onToggleHidden()
                            },
                        )
                        if (canMergeOrDelete) {
                            DropdownMenuItem(
                                text = { Text(mergeLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onMerge()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = deleteLabel,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorDialog(
    editingCategory: Category?,
    kind: CategoryKind,
    onSave: (name: String, iconKey: String, colorIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSemanticColors.current.categoryPalette
    var name by rememberSaveable(editingCategory?.id) { mutableStateOf(editingCategory?.name.orEmpty()) }
    var iconKey by rememberSaveable(editingCategory?.id, kind) {
        mutableStateOf(
            editingCategory?.iconKey
                ?: if (kind == CategoryKind.INCOME) "payments" else "restaurant",
        )
    }
    var colorIndex by rememberSaveable(editingCategory?.id) {
        mutableIntStateOf(editingCategory?.colorIndex ?: 0)
    }
    val validName = name.trim().isNotEmpty() && name.trim().length <= 50

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (editingCategory == null) {
                    stringResource(R.string.categories_dialog_add_title)
                } else {
                    stringResource(R.string.categories_dialog_edit_title)
                },
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text(stringResource(R.string.categories_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.categories_icon_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CATEGORY_ICON_KEYS.forEach { key ->
                        val selected = key == iconKey
                        val iconCd = stringResource(R.string.cd_category_icon_option_format, key)
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    ).clickable { iconKey = key }
                                    .semantics {
                                        this.selected = selected
                                        role = Role.RadioButton
                                        contentDescription = iconCd
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(CategoryIcons.drawableFor(key)),
                                contentDescription = null,
                                tint = CategoryIcons.colorForIndex(colorIndex),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.categories_color_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    palette.forEachIndexed { idx, color ->
                        val selected = idx == colorIndex
                        val colorCd = stringResource(R.string.cd_category_color_option_format, idx + 1)
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { colorIndex = idx }
                                    .semantics {
                                        this.selected = selected
                                        role = Role.RadioButton
                                        contentDescription = colorCd
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim(), iconKey, colorIndex) },
                enabled = validName,
            ) {
                Text(stringResource(R.string.pocket_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}

@Composable
private fun CategoryDeleteOrMergeDialog(
    title: String,
    body: String,
    requiresReplacement: Boolean,
    alternatives: List<Category>,
    confirmLabel: String,
    onConfirm: (replacementId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedReplacementId by remember(alternatives) {
        mutableStateOf(alternatives.firstOrNull()?.id)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (requiresReplacement) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                    ) {
                        alternatives.forEach { option ->
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable { selectedReplacementId = option.id },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selectedReplacementId == option.id,
                                    onClick = { selectedReplacementId = option.id },
                                )
                                Text(
                                    if (option.isHidden) {
                                        stringResource(R.string.category_hidden_option_format, option.name)
                                    } else {
                                        option.name
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedReplacementId) },
                enabled = !requiresReplacement || selectedReplacementId != null,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}
