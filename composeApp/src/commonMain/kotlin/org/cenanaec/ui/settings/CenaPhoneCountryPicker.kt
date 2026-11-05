package org.cenanaec.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.theme.CenaTheme

/**
 * Expands the offline dialing list under the phone field, with the current region highlighted.
 * @param selected Selected region, used to position the initial scroll and mark its row.
 * @param onSelect Receives the selected geographic region, including regions sharing a code.
 */
@Composable
internal fun CenaPhoneCountryPicker(selected: CenaDialingRegion, onSelect: (CenaDialingRegion) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val filter = query.trim()
    val regions = remember(filter) {
        val dialingPrefix = "+${filter.removePrefix("+")}"
        cenaDialingRegions.filter {
            it.name.contains(filter, ignoreCase = true) ||
                it.callingCode.startsWith(dialingPrefix)
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = CenaTheme.shapes.r5, shadowElevation = 4.dp,
        color = CenaTheme.colors.screen) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CenaTextField(query, { query = it }, "Search countries or codes", minHeight = 38.dp)
            key(filter) {
                val start = if (filter.isEmpty()) (regions.indexOf(selected) - 2).coerceAtLeast(0) else 0
                val scroll = rememberLazyListState(initialFirstVisibleItemIndex = start)
                LazyColumn(Modifier.heightIn(max = 192.dp).selectableGroup(), state = scroll) {
                    if (regions.isEmpty()) {
                        item { Text("No matching countries", Modifier.padding(vertical = 12.dp)) }
                    }
                    items(regions, key = CenaDialingRegion::id) { region ->
                        val active = region.id == selected.id
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .background(if (active) Color(0xFFE0ECFA) else Color.Transparent)
                                .selectable(selected = active, role = Role.RadioButton) { onSelect(region) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenaCountryFlag(region)
                            Text(region.callingCode, style = CenaTheme.typography.semiBold15)
                            Text(region.name, Modifier.weight(1f), style = CenaTheme.typography.regular14)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders a standard Unicode flag with the device emoji font. The adjacent control names the country.
 * @param region Geographic region whose flag sequence to display.
 */
@Composable
internal fun CenaCountryFlag(region: CenaDialingRegion) {
    Text(region.flag, Modifier.clearAndSetSemantics { }, fontFamily = FontFamily.Default, fontSize = 19.sp)
}

/** Displays a North American area code and local separators while keeping editable data as digits. */
internal object CenaNorthAmericanPhoneFormat : VisualTransformation {
    /**
     * Formats a national number once three digits are present and maps cursor positions to digits.
     * @param text Underlying national digits without a dialing prefix.
     * @return Display text and a bidirectional mapping for cursor, deletion and selection.
     */
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length < 3) return TransformedText(text, OffsetMapping.Identity)
        val offsets = IntArray(text.length + 1)
        val display = buildString {
            append('(')
            offsets[0] = length
            text.forEachIndexed { index, digit ->
                if (index == 3) append(' ')
                if (index == 6) append('-')
                append(digit)
                if (index == 2) append(')')
                offsets[index + 1] = length
            }
        }
        val mapping = object : OffsetMapping {
            /**
             * Maps an editable digit boundary to the corresponding formatted cursor position.
             * @param offset Boundary in the underlying digits.
             * @return Boundary in the formatted phone number.
             */
            override fun originalToTransformed(offset: Int): Int = offsets[offset]

            /**
             * Maps a displayed cursor position back to the number of digits preceding it.
             * @param offset Boundary in the formatted phone number.
             * @return Boundary in the underlying digits.
             */
            override fun transformedToOriginal(offset: Int): Int =
                (0 until offset).count { display[it].isDigit() }
        }
        return TransformedText(AnnotatedString(display), mapping)
    }
}
