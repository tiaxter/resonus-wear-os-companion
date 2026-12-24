package com.juananzzz.resonus.wear.sync

import android.content.Context
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/** The way to the phone for the remote control. The `e2e` build puts a made-up phone at the other end. */
interface PhoneLink {
    fun addListener(listener: MessageClient.OnMessageReceivedListener)
    fun removeListener(listener: MessageClient.OnMessageReceivedListener)

    /** Sends a [PhoneCommand]. False when no phone is connected. */
    suspend fun send(command: ByteArray): Boolean
}

class WearablePhoneLink(context: Context) : PhoneLink {
    private val messages = Wearable.getMessageClient(context.applicationContext)
    private val nodes = Wearable.getNodeClient(context.applicationContext)

    override fun addListener(listener: MessageClient.OnMessageReceivedListener) {
        messages.addListener(listener)
    }

    override fun removeListener(listener: MessageClient.OnMessageReceivedListener) {
        messages.removeListener(listener)
    }

    override suspend fun send(command: ByteArray): Boolean {
        val phones = nodes.connectedNodes.await()
        phones.forEach { messages.sendMessage(it.id, SyncProtocol.PATH_COMMAND, command).await() }
        return phones.isNotEmpty()
    }
}
