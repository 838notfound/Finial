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

    @Test
    fun `getStatus parses extended v1_1 metadata and alarm ringtoneTitle`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "app": "Plinth",
                  "appVersion": "1.1.0",
                  "apiVersion": 1,
                  "serverPort": 8420,
                  "deviceTimeMillis": 1765560123456,
                  "timezone": "Asia/Kolkata",
                  "use24Hour": true,
                  "accentColor": "amber",
                  "defaultSnoozeMinutes": 10,
                  "defaultVolumeRamp": true,
                  "authRequired": false,
                  "allFilesGranted": true,
                  "soundsFolder": "/storage/emulated/0/Plinth/Sounds",
                  "nextAlarm": null,
                  "media": null
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "alarms": [
                    {
                      "id": 7,
                      "hour": 6,
                      "minute": 30,
                      "days": ["MON"],
                      "daysMask": 1,
                      "daysSummary": "Mon",
                      "label": "Coffee",
                      "ringtoneUri": "file:///storage/emulated/0/Plinth/Sounds/chime.mp3",
                      "ringtoneTitle": "Chime",
                      "enabled": true,
                      "vibrate": true,
                      "snoozeMinutes": 9,
                      "volumeRamp": true,
                      "nextTriggerMillis": 1765610400000
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val statusRes = client.getStatus(endpoint, pin = null)
        assertTrue(statusRes is PlinthResult.Success)
        val status = (statusRes as PlinthResult.Success).data
        assertEquals("1.1.0", status.appVersion)
        assertEquals("amber", status.accentColor)
        assertTrue(status.allFilesGranted)
        assertEquals("/storage/emulated/0/Plinth/Sounds", status.soundsFolder)

        val alarmsRes = client.getAlarms(endpoint, pin = null)
        assertTrue(alarmsRes is PlinthResult.Success)
        val alarm = (alarmsRes as PlinthResult.Success).data.single()
        assertEquals("file:///storage/emulated/0/Plinth/Sounds/chime.mp3", alarm.ringtoneUri)
        assertEquals("Chime", alarm.ringtoneTitle)
        assertEquals("Chime", alarm.ringtoneDescription)
    }

    @Test
    fun `updateAlarm differentiates omitted ringtoneUri, explicit null reset, and silent empty string`() = runTest {
        val alarmBody = """
            {"id":5,"hour":8,"minute":0,"days":[],"daysMask":0,"daysSummary":"Once","label":"Work","ringtoneUri":null,"ringtoneTitle":"Default alarm sound","enabled":true,"vibrate":true,"snoozeMinutes":9,"volumeRamp":false,"nextTriggerMillis":null}
        """.trimIndent()
        repeat(4) {
            server.enqueue(MockResponse().setResponseCode(200).setBody(alarmBody))
        }

        client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 5,
            request = PlinthUpdateAlarmRequest(hour = 8, includeRingtoneUri = false)
        )
        val reqOmitted = server.takeRequest().body.readUtf8()
        assertFalse(reqOmitted.contains("ringtoneUri"))

        client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 5,
            request = PlinthUpdateAlarmRequest(ringtoneUri = null, includeRingtoneUri = true)
        )
        val reqNull = server.takeRequest().body.readUtf8()
        assertTrue(reqNull.contains(""""ringtoneUri":null"""))

        client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 5,
            request = PlinthUpdateAlarmRequest(ringtoneUri = "", includeRingtoneUri = true)
        )
        val reqSilent = server.takeRequest().body.readUtf8()
        assertTrue(reqSilent.contains(""""ringtoneUri":"""))

        client.createAlarm(
            endpoint = endpoint,
            pin = null,
            request = PlinthCreateAlarmRequest(
                hour = 7,
                minute = 15,
                ringtoneUri = "file:///storage/emulated/0/Plinth/Sounds/gong.ogg",
                includeRingtoneUri = true
            )
        )
        val reqCreate = server.takeRequest().body.readUtf8()
        assertTrue(reqCreate.contains(""""ringtoneUri":"file:///storage/emulated/0/Plinth/Sounds/gong.ogg""""))
    }

    @Test
    fun `settings endpoints parse all categories, serialize pin updates carefully, and validate ranges`() = runTest {
        val settingsJson = """
            {
              "clock": {
                "use24Hour": true,
                "showSeconds": true,
                "accentColor": "amber",
                "clockFont": "space_grotesk",
                "applyFontToDate": true,
                "burnInShift": false,
                "deskBrightness": 72
              },
              "calendar": {
                "lookahead": "month_end",
                "syncBirthdays": false,
                "syncTasks": true,
                "includeUndatedTasks": false,
                "weekStartMonday": false,
                "syncIntervalMinutes": 180,
                "hiddenCalendarIds": ["holidays@group.v.calendar.google.com"]
              },
              "ambient": {
                "enabled": true,
                "startMinutes": 1320,
                "endMinutes": 420,
                "startTime": "22:00",
                "endTime": "07:00",
                "daysMask": 31,
                "days": ["MON", "TUE", "WED", "THU", "FRI"],
                "wakeSeconds": 12,
                "wakeBrightness": 20,
                "nonRootBehavior": "display_sleep"
              },
              "lightBlackout": {
                "enabled": true,
                "turnOffLux": 4,
                "turnOnLux": 18,
                "debounceSeconds": 5,
                "sensorAvailable": true
              },
              "root": {
                "enabled": true,
                "sysfsPathOverride": "/sys/class/backlight/panel0/brightness",
                "detectedSysfsPath": "/sys/class/backlight/panel0/brightness",
                "maxBrightness": 4095
              },
              "alarms": {
                "defaultSnoozeMinutes": 15,
                "autoDismissMinutes": 5,
                "defaultVolumeRamp": false
              },
              "webServer": {
                "enabled": true,
                "preferredPort": 8420,
                "activePort": 8420,
                "pinSet": true
              },
              "storage": {
                "allFilesGranted": true,
                "soundsFolder": "/storage/emulated/0/Plinth/Sounds"
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"rootAvailable":true,"detectedSysfsPath":"/sys/class/backlight/panel0/brightness","maxBrightness":4095,"currentBrightness":512,"sysfsPathOverride":""}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"detail":"Backlight cycled ok","detectedSysfsPath":"/sys/class/backlight/panel0/brightness","maxBrightness":4095}"""
            )
        )

        val getRes = client.getSettings(endpoint, pin = "1234")
        assertTrue(getRes is PlinthResult.Success)
        val settings = (getRes as PlinthResult.Success).data
        assertTrue(settings.clock.use24Hour)
        assertEquals("amber", settings.clock.accentColor)
        assertEquals("space_grotesk", settings.clock.clockFont)
        assertTrue(settings.clock.applyFontToDate)
        assertEquals(72, settings.clock.deskBrightness)
        assertEquals("month_end", settings.calendar.lookahead)
        assertEquals(180, settings.calendar.syncIntervalMinutes)
        assertEquals(31, settings.ambient.daysMask)
        assertTrue(settings.lightBlackout.enabled)
        assertEquals(4, settings.lightBlackout.turnOffLux)
        assertEquals(18, settings.lightBlackout.turnOnLux)
        assertEquals(5, settings.lightBlackout.debounceSeconds)
        assertTrue(settings.lightBlackout.sensorAvailable)
        assertEquals(4095, settings.root.maxBrightness)
        assertEquals(15, settings.alarms.defaultSnoozeMinutes)
        assertEquals(5, settings.alarms.autoDismissMinutes)
        assertTrue(settings.webServer.pinSet)
        assertTrue(settings.storage.allFilesGranted)
        assertEquals("/api/v1/settings", server.takeRequest().path)

        client.patchSettings(
            endpoint = endpoint,
            pin = "1234",
            request = PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(clockFont = "roboto_mono", applyFontToDate = true),
                lightBlackout = PlinthPatchLightBlackoutSettings(
                    enabled = true,
                    turnOffLux = 6,
                    turnOnLux = 20,
                    debounceSeconds = 4
                ),
                alarms = PlinthPatchAlarmDefaultsSettings(autoDismissMinutes = 0),
                webServer = PlinthPatchWebServerSettings(preferredPort = 9000, includePin = false)
            )
        )
        val patchNoPin = server.takeRequest()
        assertEquals("PATCH", patchNoPin.method)
        val patchNoPinBody = patchNoPin.body.readUtf8()
        assertTrue(patchNoPinBody.contains(""""clockFont":"roboto_mono""""))
        assertTrue(patchNoPinBody.contains(""""applyFontToDate":true"""))
        assertTrue(patchNoPinBody.contains(""""turnOffLux":6"""))
        assertTrue(patchNoPinBody.contains(""""turnOnLux":20"""))
        assertTrue(patchNoPinBody.contains(""""debounceSeconds":4"""))
        assertTrue(patchNoPinBody.contains(""""autoDismissMinutes":0"""))
        assertTrue(patchNoPinBody.contains(""""preferredPort":9000"""))
        assertFalse(patchNoPinBody.contains(""""pin""""))

        client.patchSettings(
            endpoint = endpoint,
            pin = "1234",
            request = PlinthPatchSettingsRequest(
                webServer = PlinthPatchWebServerSettings(pin = "", includePin = true)
            )
        )
        val patchClearPinBody = server.takeRequest().body.readUtf8()
        assertTrue(patchClearPinBody.contains(""""pin":"""))

        val probeRes = client.probeRoot(endpoint, pin = "1234")
        assertTrue(probeRes is PlinthResult.Success)
        assertEquals(4095, (probeRes as PlinthResult.Success).data.maxBrightness)
        assertEquals("/api/v1/settings/root/probe", server.takeRequest().path)

        val testRes = client.testRootBacklight(endpoint, pin = "1234")
        assertTrue(testRes is PlinthResult.Success)
        assertTrue((testRes as PlinthResult.Success).data.success)
        assertEquals("/api/v1/settings/root/test", server.takeRequest().path)

        val invalidAccent = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(clock = PlinthPatchClockSettings(accentColor = "neon_pink"))
        )
        assertTrue(invalidAccent is PlinthResult.ApiError)

        val invalidClockFont = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(clock = PlinthPatchClockSettings(clockFont = "comic_sans"))
        )
        assertTrue(invalidClockFont is PlinthResult.ApiError)

        val invalidLightOff = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(lightBlackout = PlinthPatchLightBlackoutSettings(turnOffLux = 2001))
        )
        assertTrue(invalidLightOff is PlinthResult.ApiError)

        val invalidLightOn = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(lightBlackout = PlinthPatchLightBlackoutSettings(turnOnLux = 5001))
        )
        assertTrue(invalidLightOn is PlinthResult.ApiError)

        val invalidLightHysteresis = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(
                lightBlackout = PlinthPatchLightBlackoutSettings(turnOffLux = 20, turnOnLux = 10)
            )
        )
        assertTrue(invalidLightHysteresis is PlinthResult.ApiError)

        val invalidLightDebounce = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(lightBlackout = PlinthPatchLightBlackoutSettings(debounceSeconds = 0))
        )
        assertTrue(invalidLightDebounce is PlinthResult.ApiError)

        val invalidSnooze = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(alarms = PlinthPatchAlarmDefaultsSettings(defaultSnoozeMinutes = 7))
        )
        assertTrue(invalidSnooze is PlinthResult.ApiError)

        val invalidAutoDismiss = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(alarms = PlinthPatchAlarmDefaultsSettings(autoDismissMinutes = 3))
        )
        assertTrue(invalidAutoDismiss is PlinthResult.ApiError)

        val invalidPort = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(webServer = PlinthPatchWebServerSettings(preferredPort = 80))
        )
        assertTrue(invalidPort is PlinthResult.ApiError)
    }

    @Test
    fun `ambient light endpoint parses live reading and dark state`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "sensorAvailable": true,
                  "sensorName": "TCS3720 Light",
                  "maxRange": 65535.0,
                  "lux": 3.2,
                  "description": "Near dark",
                  "timestampMillis": 1734592000000,
                  "ageMillis": 120,
                  "lightBlackoutEnabled": true,
                  "turnOffLux": 5,
                  "turnOnLux": 15,
                  "debounceSeconds": 3,
                  "isDark": true
                }
                """.trimIndent()
            )
        )
        val res = client.getAmbientLight(endpoint, pin = "1234")
        assertTrue(res is PlinthResult.Success)
        val reading = (res as PlinthResult.Success).data
        assertTrue(reading.sensorAvailable)
        assertEquals("TCS3720 Light", reading.sensorName)
        assertEquals(65535.0, reading.maxRange, 0.01)
        assertEquals(3.2, reading.lux ?: -1.0, 0.01)
        assertEquals("Near dark", reading.description)
        assertEquals(120L, reading.ageMillis)
        assertTrue(reading.lightBlackoutEnabled)
        assertEquals(5, reading.turnOffLux)
        assertEquals(15, reading.turnOnLux)
        assertEquals(3, reading.debounceSeconds)
        assertTrue(reading.isDark)
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/ambient/light", req.path)
        assertEquals("1234", req.getHeader("X-Plinth-Pin"))
    }

    @Test
    fun `sounds endpoints list tones, upload raw binary audio with size guard, and delete uploads`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "allFilesGranted": true,
                  "soundsFolder": "/storage/emulated/0/Plinth/Sounds",
                  "systemDefaults": [{"uri": null, "title": "Default alarm sound", "category": "default", "sizeBytes": 0}],
                  "systemTones": [{"uri": "content://media/internal/audio/media/42", "title": "Argon", "category": "system", "sizeBytes": 0}],
                  "uploadedFiles": [{"uri": "file:///storage/emulated/0/Plinth/Sounds/Morning%20Chime.mp3", "title": "Morning Chime", "category": "uploaded", "sizeBytes": 4, "relativePath": "Morning Chime.mp3"}],
                  "storageFiles": []
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"uri":"file:///storage/emulated/0/Plinth/Sounds/Morning%20Chime.mp3","title":"Morning Chime","category":"uploaded","sizeBytes":4,"relativePath":"Morning Chime.mp3"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"deletedFilename":"Morning Chime.mp3","uri":"file:///storage/emulated/0/Plinth/Sounds/Morning%20Chime.mp3"}"""
            )
        )

        val listRes = client.getSounds(endpoint, pin = null)
        assertTrue(listRes is PlinthResult.Success)
        val list = (listRes as PlinthResult.Success).data
        assertEquals(1, list.systemDefaults.size)
        assertEquals("Argon", list.systemTones.single().title)
        assertTrue(list.uploadedFiles.single().isDeletableCustomUpload)
        assertEquals("/api/v1/sounds", server.takeRequest().path)

        val payload = byteArrayOf(0x49, 0x44, 0x33, 0x03)
        val uploadRes = client.uploadSound(
            endpoint = endpoint,
            pin = "1234",
            filename = "Morning Chime.mp3",
            audioBytes = payload,
            mimeType = "audio/mpeg"
        )
        assertTrue(uploadRes is PlinthResult.Success)
        assertEquals("Morning Chime", (uploadRes as PlinthResult.Success).data.title)
        val uploadReq = server.takeRequest()
        assertEquals("POST", uploadReq.method)
        assertEquals("/api/v1/sounds?filename=Morning%20Chime.mp3", uploadReq.path)
        assertEquals("Morning Chime.mp3", uploadReq.getHeader("X-Filename"))
        assertEquals(4, uploadReq.bodySize)

        val badExt = client.uploadSound(endpoint, null, "virus.exe", payload)
        assertTrue(badExt is PlinthResult.ApiError)
        assertEquals("upload_error", (badExt as PlinthResult.ApiError).errorCode)

        val oversized = client.uploadSound(endpoint, null, "huge.mp3", ByteArray(15 * 1024 * 1024 + 1))
        assertTrue(oversized is PlinthResult.ApiError)
        assertEquals(413, (oversized as PlinthResult.ApiError).httpCode)

        val deleteRes = client.deleteSound(
            endpoint = endpoint,
            pin = "1234",
            uriOrFilename = "file:///storage/emulated/0/Plinth/Sounds/Morning%20Chime.mp3",
            isUri = true
        )
        assertTrue(deleteRes is PlinthResult.Success)
        assertEquals("Morning Chime.mp3", (deleteRes as PlinthResult.Success).data)
        val delReq = server.takeRequest()
        assertEquals("DELETE", delReq.method)
        assertTrue(delReq.path!!.startsWith("/api/v1/sounds?uri="))
    }

    @Test
    fun `calendar endpoints handle status, oauth setup, pkce auth, sync, and visibility`() = runTest {
        val statusJson = """
            {
              "oauthConfigured": true,
              "oauthClientIdPreview": "123456...apps.googleusercontent.com",
              "signedIn": true,
              "accountEmail": "alex@example.com",
              "lastSyncMillis": 1765560900000,
              "lastSyncStatus": "ok",
              "itemCount": 14,
              "calendars": [
                {"id": "primary", "summary": "Personal", "colorHex": "#039BE5", "isPrimary": true, "visible": true},
                {"id": "work", "summary": "Work", "colorHex": "#33B679", "isPrimary": false, "visible": false}
              ],
              "hiddenCalendarIds": ["work"]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(statusJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(statusJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"sessionId":"sess_1","authUrl":"https://accounts.google.com/o/oauth2/v2/auth?client_id=abc","redirectUri":"http://127.0.0.1:51234"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"accountEmail":"alex@example.com","syncResult":{"success":true,"itemCount":14,"calendarCount":1},"status":$statusJson}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"result":{"success":true,"itemCount":16,"calendarCount":2,"warningMessage":null},"status":$statusJson}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(statusJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"oauthConfigured":true,"signedIn":false,"calendars":[],"hiddenCalendarIds":[]}"""
            )
        )

        val calStatusRes = client.getCalendarStatus(endpoint, pin = "1234")
        assertTrue(calStatusRes is PlinthResult.Success)
        val calStatus = (calStatusRes as PlinthResult.Success).data
        assertEquals("alex@example.com", calStatus.accountEmail)
        assertEquals(2, calStatus.calendars.size)
        assertEquals("/api/v1/calendar/status", server.takeRequest().path)

        val oauthRes = client.saveCalendarOAuth(
            endpoint, "1234",
            PlinthCalendarOAuthRequest(credentialsJson = """{"installed":{"client_id":"abc"}}""")
        )
        assertTrue(oauthRes is PlinthResult.Success)
        assertEquals("/api/v1/calendar/oauth", server.takeRequest().path)

        val startRes = client.startCalendarAuth(endpoint, "1234")
        assertTrue(startRes is PlinthResult.Success)
        assertEquals("sess_1", (startRes as PlinthResult.Success).data.sessionId)
        assertEquals("/api/v1/calendar/auth/start", server.takeRequest().path)

        val completeRes = client.completeCalendarAuth(
            endpoint = endpoint,
            pin = "1234",
            sessionId = "sess_1",
            redirectInput = "http://127.0.0.1:51234/?code=4/0A&state=xyz",
            autoSync = true
        )
        assertTrue(completeRes is PlinthResult.Success)
        assertEquals(14, (completeRes as PlinthResult.Success).data.syncResult?.itemCount)
        assertEquals("/api/v1/calendar/auth/complete", server.takeRequest().path)

        val syncRes = client.syncCalendarNow(endpoint, "1234")
        assertTrue(syncRes is PlinthResult.Success)
        assertEquals(16, (syncRes as PlinthResult.Success).data.result.itemCount)
        assertEquals("/api/v1/calendar/sync", server.takeRequest().path)

        val visRes = client.updateVisibleCalendars(
            endpoint, "1234",
            PlinthCalendarVisibleRequest(visibleCalendarIds = listOf("primary", "work"), syncNow = true)
        )
        assertTrue(visRes is PlinthResult.Success)
        val visReq = server.takeRequest()
        assertEquals("PUT", visReq.method)
        assertEquals("/api/v1/calendar/visible", visReq.path)

        val disconnectRes = client.disconnectCalendar(endpoint, "1234")
        assertTrue(disconnectRes is PlinthResult.Success)
        assertFalse((disconnectRes as PlinthResult.Success).data.signedIn)
        assertEquals("/api/v1/calendar/auth/disconnect", server.takeRequest().path)
    }

    @Test
    fun `config export and import endpoints handle plconf flags, merge mode, and validation`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"format":"plinth-config","formatVersion":1}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"settingsRestored":true,"alarmsImported":3,"alarmMode":"merge","calendarOAuthRestored":true,"calendarSessionRestored":true,"calendarsRestored":2,"accountEmail":"user@example.com","warnings":["Root disabled on non-root device"]}"""
            )
        )

        val exportRes = client.exportConfigRaw(
            endpoint = endpoint,
            pin = "1234",
            includeSettings = true,
            includeAlarms = true,
            includeCalendarSession = false,
            download = true
        )
        assertTrue(exportRes is PlinthResult.Success)
        val exportReq = server.takeRequest()
        assertEquals("GET", exportReq.method)
        assertEquals(
            "/api/v1/config?includeSettings=1&includeAlarms=1&includeCalendarSession=0&download=1",
            exportReq.path
        )

        val importRes = client.importConfig(
            endpoint = endpoint,
            pin = "1234",
            rawJson = """{"format":"plinth-config","formatVersion":1}""",
            mode = "merge",
            syncCalendar = false
        )
        assertTrue(importRes is PlinthResult.Success)
        val summary = (importRes as PlinthResult.Success).data
        assertTrue(summary.settingsRestored)
        assertEquals(3, summary.alarmsImported)
        assertEquals("merge", summary.alarmMode)
        assertEquals(1, summary.warnings.size)
        val importReq = server.takeRequest()
        assertEquals("POST", importReq.method)
        assertEquals("/api/v1/config?mode=merge&syncCalendar=0", importReq.path)

        val badMode = client.importConfig(endpoint, null, "{}", mode = "overwrite")
        assertTrue(badMode is PlinthResult.ApiError)
        val badJson = client.importConfig(endpoint, null, "not-json")
        assertTrue(badJson is PlinthResult.ApiError)
    }

    @Test
    fun `timer, pomodoro, settings, sessions, and page switching endpoints parse and validate`() = runTest {
        val snapJson = """
            {
              "mode": "pomodoro",
              "status": "running",
              "label": "Study",
              "totalDurationMillis": 1500000,
              "remainingMillis": 900000,
              "remainingFormatted": "15:00",
              "progress": 0.4,
              "activeScheduleId": "sched_1",
              "activeSegmentIndex": 0,
              "activeSegment": {"id": "s1", "phase": "focus", "durationMinutes": 25, "label": "Focus"},
              "activeTree": [{"id": "s1", "phase": "focus", "durationMinutes": 25, "label": "Focus"}],
              "activeFormula": "25-(5)-25",
              "savedPomodoroTree": [{"id": "s1", "phase": "focus", "durationMinutes": 25, "label": "Focus"}],
              "savedPomodoroTotalMinutes": 55,
              "savedFormula": "25-(5)-25",
              "settings": {
                "timerSoundUri": "builtin:timer_chime",
                "pomodoroTransitionSoundUri": "builtin:pomodoro_transition",
                "pomodoroCompleteSoundUri": "builtin:pomodoro_complete",
                "timerVolumePercent": 80,
                "pomodoroVolumePercent": 35,
                "autoSwitchOnRemoteStart": true,
                "pauseOnAlarm": false,
                "autoStartPomodoroBreaks": true
              },
              "lastCompletedLabel": "",
              "sessionCount": 2,
              "currentPage": "timer"
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(snapJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"totalMinutes":30,"formula":"25-(5)","segments":[{"id":"f1","phase":"focus","durationMinutes":25,"label":"Focus"},{"id":"b1","phase":"break","durationMinutes":5,"label":"Break"}]}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(snapJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"schemaVersion":2,"count":1,"sessions":[{"id":"rec1","kind":"pomodoro","phase":"focus","label":"Deep work","plannedDurationSeconds":1500,"actualDurationSeconds":900,"elapsedWallSeconds":960,"startedAtMillis":1000,"endedAtMillis":961000,"outcome":"skipped","skipped":true,"skippedAtSeconds":900,"remainingSecondsAtEnd":600,"pauseCount":1,"totalPausedSeconds":60,"pauses":[{"pausedAtMillis":301000,"resumedAtMillis":361000,"durationSeconds":60}]}]}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"page":"timer","wake":true}"""))

        val getRes = client.getTimer(endpoint, "1234")
        assertTrue(getRes is PlinthResult.Success)
        val snap = (getRes as PlinthResult.Success).data
        assertEquals("pomodoro", snap.mode)
        assertEquals("running", snap.status)
        assertEquals("25-(5)-25", snap.activeFormula)
        assertEquals(2, snap.sessionCount)
        assertEquals("/api/v1/timer", server.takeRequest().path)

        val planRes = client.planPomodoro(endpoint, "1234", 30)
        assertTrue(planRes is PlinthResult.Success)
        assertEquals("25-(5)", (planRes as PlinthResult.Success).data.formula)
        assertEquals("/api/v1/timer/pomodoro/plan", server.takeRequest().path)

        val startRes = client.startStandardTimer(
            endpoint, "1234",
            PlinthStartStandardTimerRequest(hours = 0, minutes = 10, seconds = 0, label = "Tea")
        )
        assertTrue(startRes is PlinthResult.Success)
        assertEquals("/api/v1/timer/standard/start", server.takeRequest().path)

        val sessRes = client.getTimerSessions(endpoint, "1234")
        assertTrue(sessRes is PlinthResult.Success)
        val sessBody = (sessRes as PlinthResult.Success).data
        assertEquals(2, sessBody.schemaVersion)
        assertEquals(1, sessBody.count)
        val rec = sessBody.sessions.single()
        assertTrue(rec.skipped)
        assertEquals(900, rec.skippedAtSeconds)
        assertEquals(960, rec.elapsedWallSeconds)
        assertEquals(600, rec.remainingSecondsAtEnd)
        assertEquals(1, rec.pauseCount)
        assertEquals(60, rec.totalPausedSeconds)
        assertEquals(1, rec.pauses.size)
        assertEquals("/api/v1/timer/sessions", server.takeRequest().path)

        val pageRes = client.setDisplayPage(endpoint, "1234", "timer", wake = true)
        assertTrue(pageRes is PlinthResult.Success)
        assertEquals("timer", (pageRes as PlinthResult.Success).data)
        assertEquals("/api/v1/ui/page", server.takeRequest().path)

        assertTrue(
            client.startStandardTimer(endpoint, null, PlinthStartStandardTimerRequest(0, 0, 0)) is PlinthResult.ApiError
        )
        assertTrue(client.planPomodoro(endpoint, null, 0) is PlinthResult.ApiError)
        assertTrue(
            client.patchTimerSettings(endpoint, null, PlinthPatchTimerSettingsRequest(timerVolumePercent = 2)) is PlinthResult.ApiError
        )
        assertTrue(client.setDisplayPage(endpoint, null, "invalid") is PlinthResult.ApiError)
    }

    @Test
    fun `alarm skippedDates and skippedSummary parse, update, clear, and validate`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "id": 4,
                  "hour": 7,
                  "minute": 30,
                  "enabled": true,
                  "daysMask": 31,
                  "days": ["MON","TUE","WED","THU","FRI"],
                  "daysSummary": "Weekdays",
                  "label": "Work",
                  "ringtoneUri": null,
                  "vibrate": true,
                  "snoozeMinutes": 9,
                  "volumeRamp": true,
                  "skippedDates": ["2026-12-26", "2026-12-25", "2026-12-25"],
                  "skippedSummary": "Dec 25\u2013Dec 26",
                  "nextTriggerMillis": 1766887200000
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "id": 4,
                  "hour": 7,
                  "minute": 30,
                  "enabled": true,
                  "daysMask": 31,
                  "days": ["MON","TUE","WED","THU","FRI"],
                  "daysSummary": "Weekdays",
                  "label": "Work",
                  "ringtoneUri": null,
                  "vibrate": true,
                  "snoozeMinutes": 9,
                  "volumeRamp": true,
                  "skippedDates": [],
                  "skippedSummary": "",
                  "nextTriggerMillis": 1766714400000
                }
                """.trimIndent()
            )
        )

        val patchRes = client.updateAlarm(
            endpoint = endpoint,
            pin = "1234",
            alarmId = 4,
            request = PlinthUpdateAlarmRequest(skippedDates = listOf("2026-12-26", "2026-12-25"))
        )
        assertTrue(patchRes is PlinthResult.Success)
        val alarm = (patchRes as PlinthResult.Success).data
        assertEquals(listOf("2026-12-25", "2026-12-26"), alarm.skippedDates)
        assertEquals("Dec 25\u2013Dec 26", alarm.skippedSummary)
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.method)
        assertEquals("""{"skippedDates":["2026-12-25","2026-12-26"]}""", patchReq.body.readUtf8())

        val clearRes = client.updateAlarm(
            endpoint = endpoint,
            pin = "1234",
            alarmId = 4,
            request = PlinthUpdateAlarmRequest(skippedDates = emptyList())
        )
        assertTrue(clearRes is PlinthResult.Success)
        assertTrue((clearRes as PlinthResult.Success).data.skippedDates.isEmpty())
        assertEquals("", clearRes.data.skippedSummary)
        val clearReq = server.takeRequest()
        assertEquals("""{"skippedDates":[]}""", clearReq.body.readUtf8())

        val invalidDate = client.updateAlarm(
            endpoint = endpoint,
            pin = null,
            alarmId = 4,
            request = PlinthUpdateAlarmRequest(skippedDates = listOf("25-12-2026"))
        )
        assertTrue(invalidDate is PlinthResult.ApiError)
        assertEquals("validation_error", (invalidDate as PlinthResult.ApiError).errorCode)

        val tooMany = (1..366).map { offset ->
            java.time.LocalDate.of(2026, 1, 1).plusDays(offset.toLong()).toString()
        }
        val overflowRes = client.createAlarm(
            endpoint = endpoint,
            pin = null,
            request = PlinthCreateAlarmRequest(hour = 7, minute = 0, skippedDates = tooMany)
        )
        assertTrue(overflowRes is PlinthResult.ApiError)
        assertEquals("validation_error", (overflowRes as PlinthResult.ApiError).errorCode)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `timer snapshot parses isRinging and reset dismisses completed ringing timer`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"mode":"standard","status":"completed","isRinging":true,"label":"Tea","totalDurationMillis":300000,"remainingMillis":0,"remainingFormatted":"00:00","progress":1.0,"lastCompletedLabel":"Tea","currentPage":"timer"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"mode":"standard","status":"idle","isRinging":false,"label":"","totalDurationMillis":0,"remainingMillis":0,"remainingFormatted":"00:00","progress":0.0,"lastCompletedLabel":"Tea","currentPage":"timer"}"""
            )
        )

        val ringingRes = client.getTimer(endpoint, "1234")
        assertTrue(ringingRes is PlinthResult.Success)
        val ringing = (ringingRes as PlinthResult.Success).data
        assertEquals("completed", ringing.status)
        assertTrue(ringing.isRinging)
        assertEquals("/api/v1/timer", server.takeRequest().path)

        val dismissRes = client.resetTimer(endpoint, "1234")
        assertTrue(dismissRes is PlinthResult.Success)
        val dismissed = (dismissRes as PlinthResult.Success).data
        assertEquals("idle", dismissed.status)
        assertFalse(dismissed.isRinging)
        val resetReq = server.takeRequest()
        assertEquals("POST", resetReq.method)
        assertEquals("/api/v1/timer/reset", resetReq.path)
    }

    @Test
    fun `settings parses variable fontAxes and supportedFontAxes and validates patches`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "clock": {
                    "use24Hour": false,
                    "showSeconds": false,
                    "accentColor": "teal",
                    "clockFont": "google_sans_flex",
                    "applyFontToDate": true,
                    "fontAxes": {
                      "google_sans_flex": { "wght": 450, "wdth": 110, "ROND": 60, "slnt": -2.5 },
                      "montserrat": { "wght": 700, "ital": 1 }
                    },
                    "supportedFontAxes": {
                      "google_sans_flex": [
                        { "tag": "wght", "label": "Weight", "min": 1, "max": 1000, "default": 300, "step": 5, "isToggle": false },
                        { "tag": "slnt", "label": "Slant", "min": -10, "max": 0, "default": 0, "step": 0.5, "isToggle": false }
                      ],
                      "montserrat": [
                        { "tag": "wght", "label": "Weight", "min": 100, "max": 900, "default": 300, "step": 10, "isToggle": false },
                        { "tag": "ital", "label": "Italic", "min": 0, "max": 1, "default": 0, "step": 1, "isToggle": true }
                      ]
                    },
                    "burnInShift": true,
                    "deskBrightness": 50
                  }
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "clock": {
                    "clockFont": "montserrat",
                    "fontAxes": { "montserrat": { "wght": 600, "ital": 1 } }
                  }
                }
                """.trimIndent()
            )
        )

        val getRes = client.getSettings(endpoint, "1234")
        assertTrue(getRes is PlinthResult.Success)
        val clock = (getRes as PlinthResult.Success).data.clock
        assertEquals("google_sans_flex", clock.clockFont)
        assertEquals(450f, clock.fontAxes["google_sans_flex"]?.get("wght"))
        assertEquals(-2.5f, clock.fontAxes["google_sans_flex"]?.get("slnt"))
        assertEquals(2, clock.axesFor("google_sans_flex").size)
        assertEquals(1, server.takeRequest().let { if (it.path == "/api/v1/settings") 1 else 0 })

        val patchRes = client.patchSettings(
            endpoint = endpoint,
            pin = "1234",
            request = PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(
                    clockFont = "montserrat",
                    fontAxes = mapOf("montserrat" to mapOf("wght" to 600f, "ital" to 1f))
                )
            )
        )
        assertTrue(patchRes is PlinthResult.Success)
        val patchBody = server.takeRequest().body.readUtf8()
        assertTrue(patchBody.contains("\"clockFont\":\"montserrat\""))
        assertTrue(patchBody.contains("\"fontAxes\""))

        // Reject unsupported static font in fontAxes
        val staticFontErr = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(fontAxes = mapOf("rubik" to mapOf("wght" to 400f)))
            )
        )
        assertTrue(staticFontErr is PlinthResult.ApiError)

        // Reject unsupported axis tag
        val badAxisErr = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(fontAxes = mapOf("montserrat" to mapOf("wdth" to 100f)))
            )
        )
        assertTrue(badAxisErr is PlinthResult.ApiError)

        // Reject out-of-range value
        val rangeErr = client.patchSettings(
            endpoint, null,
            PlinthPatchClockSettings(fontAxes = mapOf("google_sans_flex" to mapOf("slnt" to -15f))).let {
                PlinthPatchSettingsRequest(clock = it)
            }
        )
        assertTrue(rangeErr is PlinthResult.ApiError)

        // Reject non-finite value
        val nanErr = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(fontAxes = mapOf("default" to mapOf("wght" to Float.NaN)))
            )
        )
        assertTrue(nanErr is PlinthResult.ApiError)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `settings parses and validates v2_0_1 display and calendar idle timeout fields`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "clock": {
                    "autoBrightness": true,
                    "deskBrightness": 60,
                    "mediaPrioritizePage": false,
                    "roundedCorners": true,
                    "cornerRadiusDp": 8
                  },
                  "calendar": {
                    "idleTimeoutEnabled": true,
                    "idleTimeoutSeconds": 30
                  }
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "clock": {
                    "autoBrightness": false,
                    "mediaPrioritizePage": true,
                    "roundedCorners": false,
                    "cornerRadiusDp": 4
                  },
                  "calendar": {
                    "idleTimeoutEnabled": false,
                    "idleTimeoutSeconds": 45
                  }
                }
                """.trimIndent()
            )
        )

        val getRes = client.getSettings(endpoint, "1234")
        assertTrue(getRes is PlinthResult.Success)
        val ds = (getRes as PlinthResult.Success).data
        assertTrue(ds.clock.autoBrightness)
        assertFalse(ds.clock.mediaPrioritizePage)
        assertTrue(ds.clock.roundedCorners)
        assertEquals(8, ds.clock.cornerRadiusDp)
        assertTrue(ds.calendar.idleTimeoutEnabled)
        assertEquals(30, ds.calendar.idleTimeoutSeconds)
        assertEquals("/api/v1/settings", server.takeRequest().path)

        val patchRes = client.patchSettings(
            endpoint = endpoint,
            pin = "1234",
            request = PlinthPatchSettingsRequest(
                clock = PlinthPatchClockSettings(
                    autoBrightness = false,
                    mediaPrioritizePage = true,
                    roundedCorners = false,
                    cornerRadiusDp = 4
                ),
                calendar = PlinthPatchCalendarSettings(
                    idleTimeoutEnabled = false,
                    idleTimeoutSeconds = 45
                )
            )
        )
        assertTrue(patchRes is PlinthResult.Success)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"autoBrightness\":false"))
        assertTrue(body.contains("\"mediaPrioritizePage\":true"))
        assertTrue(body.contains("\"roundedCorners\":false"))
        assertTrue(body.contains("\"cornerRadiusDp\":4"))
        assertTrue(body.contains("\"idleTimeoutEnabled\":false"))
        assertTrue(body.contains("\"idleTimeoutSeconds\":45"))

        val badRadius = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(clock = PlinthPatchClockSettings(cornerRadiusDp = 15))
        )
        assertTrue(badRadius is PlinthResult.ApiError)

        val badTimeout = client.patchSettings(
            endpoint, null,
            PlinthPatchSettingsRequest(calendar = PlinthPatchCalendarSettings(idleTimeoutSeconds = 3))
        )
        assertTrue(badTimeout is PlinthResult.ApiError)
        assertEquals(2, server.requestCount)
    }
}
