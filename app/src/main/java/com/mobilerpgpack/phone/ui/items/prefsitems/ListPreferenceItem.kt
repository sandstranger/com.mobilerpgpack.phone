package com.mobilerpgpack.phone.ui.items.prefsitems

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LiveData
import com.mobilerpgpack.phone.ui.getOnBackgroundColor
import com.mobilerpgpack.phone.ui.getOnSurfaceColor
import com.mobilerpgpack.phone.ui.getOnSurfaceVariantColor
import com.mobilerpgpack.phone.ui.getRadioButtonsColors
import com.mobilerpgpack.phone.ui.getSurfaceContainerHighColor
import com.mobilerpgpack.phone.utils.getComposableValue

@Composable
fun ListPreferenceItem(title: String,
                       initialValue: String,
                       entries : Collection<String>,
                       onValueChange : ((String) -> Unit)? = null){
    var showValuesDialog by rememberSaveable  { mutableStateOf(false) }
    var activeValue by rememberSaveable (initialValue) { mutableStateOf(initialValue) }
    val entriesToDraw = rememberSaveable (entries) { entries.toList() }
    val onSurfaceVariantColor = getOnSurfaceVariantColor()
    val onSurfaceColor = getOnSurfaceColor()
    val surfaceContainerHighColor = getSurfaceContainerHighColor()
    val onBackgroundColor = getOnBackgroundColor()
    val radioButtonsColors = getRadioButtonsColors()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showValuesDialog = true }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // the title takes the row but what the value needs (at most 160 dp): it no longer wraps into a narrow
        // column beside a short value ("4x4") that was given 60% of the width
        Text(title, Modifier.weight(1f), color = onBackgroundColor)
        Text(activeValue, modifier = Modifier.widthIn(max = 160.dp),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Right, color = onBackgroundColor)
    }

    if (showValuesDialog){
        AlertDialog(
            containerColor = surfaceContainerHighColor,
            textContentColor = onSurfaceVariantColor,
            iconContentColor = onSurfaceVariantColor,
            titleContentColor = onSurfaceColor,
            onDismissRequest = { showValuesDialog = false },
            title = { Text(title) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp))
                {
                    itemsIndexed(entriesToDraw, key = { _, stringValue -> stringValue }) { _, stringValue ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeValue = stringValue
                                    onValueChange?.invoke(stringValue)
                                    showValuesDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(selected = activeValue == stringValue, onClick = null,
                                colors = radioButtonsColors)
                            Text(stringValue, color = onSurfaceVariantColor)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
fun ListPreferenceItem(title: String,
                       initialValue: LiveData<String>,
                       entries : Collection<String>,
                       onValueChange : ((String) -> Unit)? = null){
    val liveDataState = initialValue.getComposableValue()
    ListPreferenceItem(title, liveDataState, entries, onValueChange)
}

@Composable
inline fun <reified T : Enum<T>> ListPreferenceItem(
    title: String,
    initialValue: LiveData<T>? = null,
    crossinline onValueChange: (T) -> Unit = {}) {
    val liveDataState = initialValue?.observeAsState()
    var savedValue by rememberSaveable (liveDataState?.value) {
        mutableStateOf(initialValue?.value?.toString() ?: "") }
    val enumValues = rememberSaveable { enumValues<T>().map { it.toString() }.toList() }
    ListPreferenceItem(title, savedValue, enumValues){
        val newValue = enumValueOf<T>(it)
        savedValue = newValue.toString()
        onValueChange.invoke(newValue)
    }
}

@Composable
inline fun <reified T : Enum<T>> ListPreferenceItem(
    title: String,
    initialValue: T? = null,
    crossinline onValueChange: (T) -> Unit = {}) {
    var selectedValue by remember (initialValue) { mutableStateOf(initialValue) }
    val enumValues = remember { enumValues<T>().map { it.toString() }.toList() }
    ListPreferenceItem(title, selectedValue.toString(),enumValues){
        val newValue = enumValueOf<T>(it)
        selectedValue = newValue
        onValueChange.invoke(newValue)
    }
}