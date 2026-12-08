package com.ludwig.pushup

import android.app.Application

/** Holds the app's brain ([AppCtl]) for as long as the process lives, so a workout keeps running behind the lock screen. */
class IronApp : Application() {
    companion object {
        /** Created by [MainActivity] once the old app's data has been moved in. */
        @Volatile var ctl: AppCtl? = null
    }
}
