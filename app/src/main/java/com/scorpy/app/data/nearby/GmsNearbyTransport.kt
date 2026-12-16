package com.scorpy.app.data.nearby

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google Play services implementation of [NearbyTransport].
 *
 * Advertising and discovery both use [Strategy.P2P_CLUSTER], so every phone can be seen and
 * can start a connection at the same time. Traffic is encrypted by Nearby Connections and an
 * authentication token is surfaced on both phones before either side accepts.
 */
@Singleton
class GmsNearbyTransport @Inject constructor(
    @ApplicationContext context: Context,
) : NearbyTransport {

    private val client: ConnectionsClient = Nearby.getConnectionsClient(context)

    private val advertisingOptions: AdvertisingOptions =
        AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()

    private val discoveryOptions: DiscoveryOptions =
        DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()

    private val connectionOptions: ConnectionOptions = ConnectionOptions.Builder().build()

    override var listener: NearbyTransportListener? = null

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        @Suppress("DEPRECATION")
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            val token = connectionInfo.authenticationDigits
                .takeIf { it.isNotBlank() }
                ?: connectionInfo.authenticationToken.orEmpty()
            listener?.onConnectionInitiated(
                endpointId = endpointId,
                endpointName = connectionInfo.endpointName.orEmpty(),
                authenticationToken = token,
                isIncoming = connectionInfo.isIncomingConnection,
            )
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            val status = resolution.status
            listener?.onConnectionResult(
                endpointId = endpointId,
                isSuccess = status.isSuccess,
                statusCode = status.statusCode,
            )
        }

        override fun onDisconnected(endpointId: String) {
            listener?.onDisconnected(endpointId)
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            listener?.onEndpointFound(endpointId, info.endpointName.orEmpty())
        }

        override fun onEndpointLost(endpointId: String) {
            listener?.onEndpointLost(endpointId)
        }
    }

    // Stage 3 handles text payloads. File and stream payloads will be used by Stage 4 voice calls.
    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            listener?.onPayloadReceived(endpointId, bytes)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    override fun startAdvertising(
        localName: String,
        serviceId: String,
        onResult: (success: Boolean, statusCode: Int) -> Unit,
    ) {
        client.startAdvertising(localName, serviceId, lifecycleCallback, advertisingOptions)
            .observe(onResult)
    }

    override fun startDiscovery(
        serviceId: String,
        onResult: (success: Boolean, statusCode: Int) -> Unit,
    ) {
        client.startDiscovery(serviceId, endpointDiscoveryCallback, discoveryOptions)
            .observe(onResult)
    }

    override fun stopAdvertising() {
        client.stopAdvertising()
    }

    override fun stopDiscovery() {
        client.stopDiscovery()
    }

    override fun requestConnection(
        localName: String,
        endpointId: String,
        onResult: (success: Boolean, statusCode: Int) -> Unit,
    ) {
        client.requestConnection(localName, endpointId, lifecycleCallback, connectionOptions)
            .observe(onResult)
    }

    override fun acceptConnection(
        endpointId: String,
        onResult: (success: Boolean, statusCode: Int) -> Unit,
    ) {
        client.acceptConnection(endpointId, payloadCallback).observe(onResult)
    }

    override fun rejectConnection(endpointId: String) {
        client.rejectConnection(endpointId).addOnFailureListener { /* The request may already be gone. */ }
    }

    override fun disconnect(endpointId: String) {
        client.disconnectFromEndpoint(endpointId)
    }

    override fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (success: Boolean) -> Unit) {
        client.sendPayload(endpointId, Payload.fromBytes(bytes))
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
            .addOnCanceledListener { onResult(false) }
    }

    private fun Task<Void>.observe(onResult: (success: Boolean, statusCode: Int) -> Unit) {
        addOnSuccessListener { onResult(true, CommonStatusCodes.SUCCESS) }
        addOnFailureListener { error ->
            onResult(false, (error as? ApiException)?.statusCode ?: CommonStatusCodes.INTERNAL_ERROR)
        }
        addOnCanceledListener { onResult(false, CommonStatusCodes.CANCELED) }
    }
}
