// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/extension/api/
// ExtensionUpdateNotifier.kt.
// Modified for Novel Realm: the channel is created here, and a tap opens a place of the app.
package com.novelrealm.mobile.core.data.extension.updates

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.createShadeChannels
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post

private const val UPDATES_ID = -501

/** The notification of the extensions to update, by their names; a tap opens the extensions in Explorer. */
class ExtensionUpdateNotifier(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    /** Android keeps the name a channel was created with: a change of language creates it again. */
    fun createChannel() = createShadeChannels(context, listOf(ShadeChannel.EXTENSION_UPDATES))

    fun show(names: List<String>) {
        val text = names.joinToString()

        manager.post(context, UPDATES_ID, NotificationCompat.Builder(context, ShadeChannel.EXTENSION_UPDATES.id)
            .setContentTitle(context.resources.getQuantityString(R.plurals.notification_extension_updates_title,
                names.size, names.size))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openAppIntent(context, AlertPlace.Extensions))
            .setAutoCancel(true)
            .build())
    }

    fun dismiss() = manager.cancel(UPDATES_ID)
}
