package com.novelrealm.mobile.app.navigation.reader

import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel

internal interface ReaderInputs {
    val appearance: NrAppearance
    val sending: Sending
    val attachments: AttachmentPanel
}
