package com.nibras.app

import android.app.Notification
import android.content.Context
import android.graphics.BitmapFactory

internal fun Notification.Builder.withNibrasIcon(context: Context): Notification.Builder {
    setSmallIcon(R.drawable.ic_nibras_notification)
    val icon = BitmapFactory.decodeResource(context.resources, R.drawable.nibras_notification_icon)
    if (icon != null) setLargeIcon(icon)
    return this
}
