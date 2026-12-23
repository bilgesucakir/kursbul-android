package com.kursbul.app.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.kursbul.app.R

/**
 * The notification channels the API names in each push (`android.notification.channel_id`, API doc 35), so the person can mute
 * one kind (say Yeni kurslar) and keep the rest. Made at every start: creating an existing channel only updates its name.
 */
object PushChannels {
    const val APPLICATIONS = "applications"
    const val MESSAGES = "messages"
    const val COURSE_SPACE = "course_space"
    const val DUES = "dues"
    const val COURSES = "courses"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        fun channel(id: String, name: Int, text: Int, importance: Int) =
            NotificationChannel(id, context.getString(name), importance).apply { description = context.getString(text) }
        manager.createNotificationChannels(
            listOf(
                channel(APPLICATIONS, R.string.push_channel_applications, R.string.push_channel_applications_text, NotificationManager.IMPORTANCE_HIGH),
                channel(MESSAGES, R.string.push_channel_messages, R.string.push_channel_messages_text, NotificationManager.IMPORTANCE_HIGH),
                channel(COURSE_SPACE, R.string.push_channel_course_space, R.string.push_channel_course_space_text, NotificationManager.IMPORTANCE_DEFAULT),
                channel(DUES, R.string.push_channel_dues, R.string.push_channel_dues_text, NotificationManager.IMPORTANCE_DEFAULT),
                channel(COURSES, R.string.push_channel_courses, R.string.push_channel_courses_text, NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    fun known(id: String?): String = if (id in setOf(APPLICATIONS, MESSAGES, COURSE_SPACE, DUES, COURSES)) id!! else APPLICATIONS
}
