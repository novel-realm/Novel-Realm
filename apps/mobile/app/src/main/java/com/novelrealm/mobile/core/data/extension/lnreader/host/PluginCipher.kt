package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val TAG_BITS = 128

/** AES in Galois/Counter Mode for `@libs/aes`, whose tag of 16 octets ends the encrypted ones. */
@OptIn(ExperimentalUnsignedTypes::class)
internal fun QuickJs.bindCipher() {
    function("__aesGcm") { (encrypts, key, nonce, aad, octets) ->
        val mode = if (encrypts == true) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(mode, SecretKeySpec(key.octets(), "AES"), GCMParameterSpec(TAG_BITS, nonce.octets()))
        cipher.updateAAD(aad.octets())
        cipher.doFinal(octets.octets()).asUByteArray()
    }
}
