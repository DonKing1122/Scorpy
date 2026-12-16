package com.scorpy.app.data.nearby

/**
 * Thin transport boundary around the Google Play services Nearby Connections client.
 * Keeping callbacks and result codes as plain values lets the connection state machine
 * be unit-tested without Android or Play services.
 */
interface NearbyTransport {
    var listener: NearbyTransportListener?

    fun startAdvertising(localName: String, serviceId: String, onResult: (success: Boolean, statusCode: Int) -> Unit)
    fun startDiscovery(serviceId: String, onResult: (success: Boolean, statusCode: Int) -> Unit)
    fun stopAdvertising()
    fun stopDiscovery()

    fun requestConnection(localName: String, endpointId: String, onResult: (success: Boolean, statusCode: Int) -> Unit)
    fun acceptConnection(endpointId: String, onResult: (success: Boolean, statusCode: Int) -> Unit)
    fun rejectConnection(endpointId: String)
    fun disconnect(endpointId: String)

    fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (success: Boolean) -> Unit)
}

interface NearbyTransportListener {
    fun onEndpointFound(endpointId: String, endpointName: String)
    fun onEndpointLost(endpointId: String)
    fun onConnectionInitiated(
        endpointId: String,
        endpointName: String,
        authenticationToken: String,
        isIncoming: Boolean,
    )
    fun onConnectionResult(endpointId: String, isSuccess: Boolean, statusCode: Int)
    fun onDisconnected(endpointId: String)
    fun onPayloadReceived(endpointId: String, bytes: ByteArray)
}
