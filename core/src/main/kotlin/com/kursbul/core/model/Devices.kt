package com.kursbul.core.model

import kotlinx.serialization.Serializable

/** Body of `POST /accounts/{accountId}/devices` (API doc 35). */
@Serializable
public data class DeviceRequest(val platform: String, val token: String)

/** The answer: the id is kept on the phone to remove the device at sign-out; the token is not echoed. */
@Serializable
public data class Device(val id: String, val platform: String = "")
