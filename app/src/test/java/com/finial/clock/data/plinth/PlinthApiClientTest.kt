package com.finial.clock.data.plinth

import com.finial.clock.domain.PlinthEndpoint
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlinthApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: PlinthApiClient
    private lateinit var endpoint: PlinthEndpoint

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = PlinthApiClient(elapsedRealtimeProvider = { 50_000L })
        endpoint = PlinthEndpoint(host = server.hostName, port = server.port, isManual = true)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `getStatus sends HTTP 1_1 Connection close and X-Plinth-Pin and parses nextAlarm`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "app": "Plinth",
                      "apiVersion": 1,
                      "serverPort": 8420,
                      "deviceTimeMillis": 1765560123456,
                      "timezone": "Asia/Kolkata",
                      "use24Hour": false,
                      "defaultSnoozeMinutes": 9,
                      "defaultVolumeRamp": true,
                      "authRequired": true,
                      "nextAlarm": {
                        "id": 3,
                        "triggerMillis": 1765610400000,
                        "isSnooze": false,
                        "label": "Wake up"
                      }
                    }
                    """.trimIndent()
                )
        )

        val result = client.getStatus(endpoint, pin = "1234")
        assertTrue(result is PlinthResult.Success)
        val status = (result as PlinthResult.Success).data
        assertEquals("Plinth", status.app)
        assertEquals("Asia/Kolkata", status.timezone)
        assertFalse(status.use24Hour)
        assertEquals(3, status.nextAlarm?.id)
        assertEquals("Wake up", status.nextAlarm?.label)

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/status", req.path)
        assertEquals("1234", req.getHeader("X-Plinth-Pin"))
        assertEquals("close", req.getHeader("Connection"))
    }

    @Test
    fun `401 pin_required maps to AuthRequired`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":"pin_required","message":"Valid X-Plinth-Pin header required"}""")
        )

        val result = client.getStatus(endpoint, pin = null)
        assertTrue(result is PlinthResult.AuthRequired)
    }

    @Test
    fun `patch alarm omits null fields so ringtoneUri and untouched fields stay preserved`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": 3,
                      "hour": 6,
                      "minute": 45,
                      "enabled": true,
                      "daysMask": 31,
                      "days": ["MON","TUE","WED","THU","FRI"],
                      "daysSummary": "Weekdays",
                      "label": "Wake up",
                      "ringtoneUri": "content://media/internal/audio/media/42",
                      "vibrate": true,
                      "snoozeMinutes": 9,
                      "volumeRamp": true,
                      "nextTriggerMillis": 1765610400000
                    }
                    """.trimIndent()
                )
        )

        val result = client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 3,
            request = PlinthUpdateAlarmRequest(hour = 6, minute = 45)
        )
        assertTrue(result is PlinthResult.Success)
        val updated = (result as PlinthResult.Success).data
        assertEquals("content://media/internal/audio/media/42", updated.ringtoneUri)

        val req = server.takeRequest()
        assertEquals("PATCH", req.method)
        val body = req.body.readUtf8()
        assertEquals("""{"hour":6,"minute":45}""", body)
    }

    @Test
    fun `toggle and delete endpoints conform to specification`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":5,"hour":7,"minute":0,"enabled":false,"daysMask":0,"days":[],"daysSummary":"Once","label":"","ringtoneUri":"","vibrate":true,"snoozeMinutes":9,"volumeRamp":true,"nextTriggerMillis":null}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"deletedId":5}""")
        )

        val toggleRes = client.toggleAlarm(endpoint, null, 5, explicitEnabled = null)
        assertTrue(toggleRes is PlinthResult.Success)
        assertFalse((toggleRes as PlinthResult.Success).data.enabled)
        assertEquals("Silent (on Plinth)", toggleRes.data.ringtoneDescription)
        val toggleReq = server.takeRequest()
        assertEquals("/api/v1/alarms/5/toggle", toggleReq.path)
        assertEquals("{}", toggleReq.body.readUtf8())

        val deleteRes = client.deleteAlarm(endpoint, null, 5)
        assertTrue(deleteRes is PlinthResult.Success)
        assertEquals(5, (deleteRes as PlinthResult.Success).data)
        val deleteReq = server.takeRequest()
        assertEquals("DELETE", deleteReq.method)
        assertEquals("/api/v1/alarms/5", deleteReq.path)
    }

    @Test
    fun `validation checks catch out of range inputs locally before network call`() = runTest {
        val invalidHour = client.createAlarm(endpoint, null, PlinthCreateAlarmRequest(hour = 25, minute = 0))
        assertTrue(invalidHour is PlinthResult.ApiError)
        assertEquals("validation_error", (invalidHour as PlinthResult.ApiError).errorCode)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `parseManualEndpoint handles valid and invalid inputs`() {
        val valid = PlinthApiClient.parseManualEndpoint("http://192.168.1.42:8420/")
        assertEquals("192.168.1.42", valid?.host)
        assertEquals(8420, valid?.port)

        val ipv6 = PlinthApiClient.parseManualEndpoint("[fe80::1]:9000")
        assertEquals("fe80::1", ipv6?.host)
        assertEquals(9000, ipv6?.port)

        assertNull(PlinthApiClient.parseManualEndpoint("192.168.1.42"))
        assertNull(PlinthApiClient.parseManualEndpoint("192.168.1.42:99999"))
        assertNull(PlinthApiClient.parseManualEndpoint(""))
    }

    @Test
    fun `put update and error responses 404 and 405 parse cleanly`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"id":7,"hour":9,"minute":15,"enabled":true,"daysMask":0,"days":[],"daysSummary":"Once","label":"Coffee","ringtoneUri":null,"vibrate":false,"snoozeMinutes":10,"volumeRamp":false,"nextTriggerMillis":1765610400000}"""
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(404)
                .setBody("""{"error":"alarm_not_found","message":"No alarm with id 99"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(405)
                .setBody("""{"error":"method_not_allowed","message":"Method not supported"}""")
        )

        val putRes = client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 7,
            request = PlinthUpdateAlarmRequest(hour = 9, minute = 15, label = "Coffee"),
            usePut = true
        )
        assertTrue(putRes is PlinthResult.Success)
        val putReq = server.takeRequest()
        assertEquals("PUT", putReq.method)

        val notFound = client.getAlarm(endpoint, null, 99)
        assertTrue(notFound is PlinthResult.ApiError)
        assertEquals(404, (notFound as PlinthResult.ApiError).httpCode)
        assertEquals("alarm_not_found", notFound.errorCode)

        val methodNotAllowed = client.getAlarms(endpoint, null)
        assertTrue(methodNotAllowed is PlinthResult.ApiError)
        assertEquals(405, (methodNotAllowed as PlinthResult.ApiError).httpCode)
        assertEquals("method_not_allowed", methodNotAllowed.errorCode)

        val invalidId = client.deleteAlarm(endpoint, null, 0)
        assertTrue(invalidId is PlinthResult.ApiError)
        assertEquals("invalid_id", (invalidId as PlinthResult.ApiError).errorCode)
    }

    @Test
    fun `getStatus parses optional media summary alongside nextAlarm`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "app": "Plinth",
                      "apiVersion": 1,
                      "serverPort": 8420,
                      "deviceTimeMillis": 1765560123456,
                      "timezone": "Asia/Kolkata",
                      "use24Hour": true,
                      "defaultSnoozeMinutes": 9,
                      "defaultVolumeRamp": true,
                      "authRequired": false,
                      "nextAlarm": null,
                      "media": {
                        "active": true,
                        "isPlaying": true,
                        "title": "Nights",
                        "artist": "Frank Ocean"
                      }
                    }
                    """.trimIndent()
                )
        )

        val res = client.getStatus(endpoint, pin = null)
        assertTrue(res is PlinthResult.Success)
        val status = (res as PlinthResult.Success).data
        assertTrue(status.media?.active == true)
        assertTrue(status.media?.isPlaying == true)
        assertEquals("Nights", status.media?.title)
        assertEquals("Frank Ocean", status.media?.artist)
    }

    @Test
    fun `postMedia patchMedia deleteMedia and getMedia with artwork follow Plinth spec`() = runTest {
        val sampleStateJson = """
            {
              "active": true,
              "isPlaying": true,
              "state": "playing",
              "title": "Motion Picture Soundtrack",
              "artist": "Radiohead",
              "album": "Kid A",
              "sourceApp": "Spotify",
              "durationMillis": 240000,
              "positionMillis": 45000,
              "reportedPositionMillis": 45000,
              "playbackSpeed": 1.0,
              "hasArtwork": true,
              "artworkUrl": "/api/v1/media/artwork?rev=2",
              "artworkRevision": 2,
              "artworkBase64": "data:image/jpeg;base64,/9j/4AAQ",
              "updatedAtMillis": 1765560200000
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleStateJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleStateJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleStateJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"active":false,"isPlaying":false,"state":"idle","title":"","artist":"","album":"","sourceApp":"","durationMillis":0,"positionMillis":0,"reportedPositionMillis":0,"playbackSpeed":1.0,"hasArtwork":false,"artworkUrl":null,"artworkRevision":0}"""
            )
        )

        // Post without artworkBase64 omits field so existing server artwork stays intact
        val postRes = client.postMedia(
            endpoint = endpoint,
            pin = "4242",
            request = PlinthPostMediaRequest(
                active = true,
                isPlaying = true,
                state = "playing",
                title = "Motion Picture Soundtrack",
                artist = "Radiohead",
                album = "Kid A",
                sourceApp = "Spotify",
                durationMillis = 240_000L,
                positionMillis = 45_000L
            )
        )
        assertTrue(postRes is PlinthResult.Success)
        val postReq = server.takeRequest()
        assertEquals("POST", postReq.method)
        assertEquals("/api/v1/media", postReq.path)
        assertEquals("4242", postReq.getHeader("X-Plinth-Pin"))
        assertFalse(postReq.body.readUtf8().contains("artworkBase64"))

        // Patch sends lightweight state update only
        val patchRes = client.patchMedia(
            endpoint = endpoint,
            pin = null,
            request = PlinthPatchMediaRequest(
                isPlaying = false,
                state = "paused",
                positionMillis = 60_000L
            )
        )
        assertTrue(patchRes is PlinthResult.Success)
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.method)
        assertEquals("""{"isPlaying":false,"state":"paused","positionMillis":60000}""", patchReq.body.readUtf8())

        // Get with artwork query param
        val getArtRes = client.getMedia(endpoint, pin = null, includeArtwork = true)
        assertTrue(getArtRes is PlinthResult.Success)
        val getArtData = (getArtRes as PlinthResult.Success).data
        assertEquals("data:image/jpeg;base64,/9j/4AAQ", getArtData.artworkBase64)
        assertEquals(50_000L, getArtData.syncedAtElapsedRealtimeMillis)
        val getArtReq = server.takeRequest()
        assertEquals("/api/v1/media?includeArtwork=1", getArtReq.path)

        // Delete clears active media
        val delRes = client.deleteMedia(endpoint, pin = null)
        assertTrue(delRes is PlinthResult.Success)
        assertFalse((delRes as PlinthResult.Success).data.active)
        val delReq = server.takeRequest()
        assertEquals("DELETE", delReq.method)
        assertEquals("/api/v1/media", delReq.path)
    }

    @Test
    fun `postMedia rejects oversized artwork locally before making request`() = runTest {
        val oversizedBase64 = "A".repeat(530 * 1024) // > 384 KB binary decoded size
        val res = client.postMedia(
            endpoint = endpoint,
            pin = null,
            request = PlinthPostMediaRequest(
                title = "Big Cover",
                artworkBase64 = oversizedBase64
            )
        )
        assertTrue(res is PlinthResult.ApiError)
        assertEquals("validation_error", (res as PlinthResult.ApiError).errorCode)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `pollMediaCommands and postMediaCommand handle sequence cursor and seek validation`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "latestSeq": 6,
                  "commands": [
                    {"seq": 5, "action": "pause", "createdAtMillis": 1765560300000},
                    {"seq": 6, "action": "seek", "positionMillis": 92000, "createdAtMillis": 1765560302000}
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "media": {
                    "active": true,
                    "isPlaying": true,
                    "state": "playing",
                    "title": "Nights",
                    "artist": "Frank Ocean",
                    "album": "Blonde",
                    "sourceApp": "Spotify",
                    "durationMillis": 307000,
                    "positionMillis": 92000,
                    "reportedPositionMillis": 92000,
                    "playbackSpeed": 1.0,
                    "hasArtwork": false,
                    "artworkUrl": null,
                    "artworkRevision": 1
                  }
                }
                """.trimIndent()
            )
        )

        val pollRes = client.pollMediaCommands(endpoint, pin = null, afterSeq = 4L, waitMs = 25_000L)
        assertTrue(pollRes is PlinthResult.Success)
        val pollData = (pollRes as PlinthResult.Success).data
        assertEquals(6L, pollData.latestSeq)
        assertEquals(2, pollData.commands.size)
        assertEquals("seek", pollData.commands[1].action)
        assertEquals(92_000L, pollData.commands[1].positionMillis)
        val pollReq = server.takeRequest()
        assertEquals("/api/v1/media/commands?afterSeq=4&waitMs=25000", pollReq.path)

        val cmdRes = client.postMediaCommand(endpoint, pin = "1234", action = "seek", positionMillis = 92_000L)
        assertTrue(cmdRes is PlinthResult.Success)
        assertEquals(92_000L, (cmdRes as PlinthResult.Success).data?.positionMillis)
        val cmdReq = server.takeRequest()
        assertEquals("/api/v1/media/command", cmdReq.path)
        assertEquals("""{"action":"seek","positionMillis":92000}""", cmdReq.body.readUtf8())

        val badAction = client.postMediaCommand(endpoint, pin = null, action = "stop")
        assertTrue(badAction is PlinthResult.ApiError)
        assertEquals("validation_error", (badAction as PlinthResult.ApiError).errorCode)

        val missingSeekPos = client.postMediaCommand(endpoint, pin = null, action = "seek", positionMillis = null)
        assertTrue(missingSeekPos is PlinthResult.ApiError)
        assertEquals("validation_error", (missingSeekPos as PlinthResult.ApiError).errorCode)
    }
}
