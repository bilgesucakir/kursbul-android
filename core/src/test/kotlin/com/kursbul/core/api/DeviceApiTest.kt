package com.kursbul.core.api

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Push devices (API doc 35). */
class DeviceApiTest {
    private lateinit var server: MockWebServer
    private lateinit var devices: DeviceApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        devices = DeviceApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun registerSendsTheInstallationIdAsAnAndroidDeviceAndKeepsTheId() = runBlocking<Unit> {
        server.enqueue(
            MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""{"id":"d1","platform":"ANDROID","lastSeenAt":"2026-12-23T10:00:00Z","createdAt":"2026-12-23T10:00:00Z"}""").build(),
        )
        val d = devices.register("a1", "fid_ABC-123")
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/accounts/a1/devices", request.url.encodedPath)
        val body = request.body!!.utf8()
        assertTrue(body.contains("\"platform\":\"ANDROID\""))
        assertTrue(body.contains("\"token\":\"fid_ABC-123\""))
        assertEquals("d1", d.id)
    }

    @Test
    fun removeDeletesTheDeviceOfTheAccount() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(204).build())
        devices.remove("a1", "d1")
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/accounts/a1/devices/d1", request.url.encodedPath)
    }
}
