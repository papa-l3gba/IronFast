package com.ludwig.pushup.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.ui.theme.C
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A box that shows a date and opens a calendar picker when tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(day: String, onPick: (String) -> Unit, modifier: Modifier = Modifier, size: TextUnit = 18.sp, max: String? = null) {
    var open by remember { mutableStateOf(false) }
    val d = Day.parse(day) ?: Day.today()
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(C.InputBg).border(1.dp, C.Line, RoundedCornerShape(12.dp)).press({ open = true })
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) { Text(Fmt.pattern(d, "MMM d, yyyy"), color = C.Txt, fontSize = size) }
    if (open) {
        val maxMs = max?.let { Day.parse(it) }?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
        val st = rememberDatePickerState(
            initialSelectedDateMillis = d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = maxMs == null || utcTimeMillis <= maxMs
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { onPick(Day.key(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
        ) { DatePicker(st) }
    }
}

/** A box that shows a time and opens a clock picker when tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(h: Int, m: Int, onPick: (Int, Int) -> Unit, modifier: Modifier = Modifier, size: TextUnit = 18.sp) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(C.InputBg).border(1.dp, C.Line, RoundedCornerShape(12.dp)).press({ open = true })
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) { Text(Fmt.time(Day.millis(LocalDate.now().atTime(h, m))), color = C.Txt, fontSize = size) }
    if (open) {
        val st = rememberTimePickerState(h, m)
        Dialog({ open = false }) {
            androidx.compose.foundation.layout.Column(
                Modifier.clip(RoundedCornerShape(28.dp)).background(androidx.compose.ui.graphics.Color(0xFF1C1E22)).padding(20.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                TimePicker(st)
                androidx.compose.foundation.layout.Row {
                    TextButton({ open = false }) { Text("Cancel") }
                    TextButton({ onPick(st.hour, st.minute); open = false }) { Text("OK") }
                }
            }
        }
    }
}
