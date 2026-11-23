package com.ludwig.pushup;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shown by Health Connect when you tap "privacy policy" for this app. */
public class PrivacyActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        t.setPadding(pad, pad, pad, pad);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setText("Pump It Up and your health data\n\n"
                + "Pump It Up reads your steps, walking distance, walks, body weight and heart rate from Health Connect only to show them inside the app "
                + "(today's steps, the Walking section, heart rate, and your body weight chart).\n\n"
                + "It writes your finished workouts (push-ups, bench press, dumbbell and your own exercises) to Health Connect "
                + "so they also appear in Samsung Health, and the glasses of water you log.\n\n"
                + "The step counter permission is used to show your steps live while the app is open.\n\n"
                + "Nothing is sold or shared with anyone. The data stays on your phone, plus your own Google Drive if you turned on Drive sync.\n\n"
                + "You can turn any of this off at any time in Settings > Health Connect > App permissions > Pump It Up.");
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Color.BLACK);
        s.addView(t);
        setContentView(s);
    }
}
