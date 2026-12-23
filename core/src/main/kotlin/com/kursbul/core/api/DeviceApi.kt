package com.kursbul.core.api

import com.kursbul.core.model.Device
import com.kursbul.core.model.DeviceRequest

/** The phones that get push notifications (API doc 35). Self only. */
public interface Devices {
    /** Registers (or refreshes) this phone's FCM token; idempotent, answers the same id for the same token. */
    public suspend fun register(accountId: String, token: String): Device

    /** Stops push to this phone (at sign-out); 404 `DEVICE_NOT_FOUND` when it is already gone. */
    public suspend fun remove(accountId: String, deviceId: String)
}

public class DeviceApi(private val api: ApiClient) : Devices {
    override suspend fun register(accountId: String, token: String): Device =
        api.post(listOf("accounts", accountId, "devices"), DeviceRequest("ANDROID", token))

    override suspend fun remove(accountId: String, deviceId: String): Unit = api.delete(listOf("accounts", accountId, "devices", deviceId))
}
