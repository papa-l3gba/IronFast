package com.ludwig.pushup

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shown by Health Connect when you tap "privacy policy" for this app. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent {
            Text(
                TEXT, color = Color.White, fontSize = 16.sp,
                modifier = Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(24.dp),
            )
        }
    }

    companion object {
        const val TEXT = "IronFast and your health data\n\n" +
            "IronFast reads your steps, walking distance, walks, body weight and heart rate from Health Connect only to show them inside the app " +
            "(today's steps, the Walking section, heart rate, and your body weight chart).\n\n" +
            "It writes your finished workouts (push-ups, bench press, dumbbell and your own exercises) to Health Connect " +
            "so they also appear in Samsung Health, and the glasses of water you log.\n\n" +
            "The step counter permission is used to show your steps live while the app is open.\n\n" +
            "Nothing is sold or shared with anyone. The data stays on your phone, plus your own Google Drive if you turned on Drive sync.\n\n" +
            "You can turn any of this off at any time in Settings > Health Connect > App permissions > IronFast."
    }
}
