package com.voi.app

import com.voi.app.core.model.SkillLevel
import com.voi.app.core.network.VoiApiClient
import com.voi.app.core.storage.InMemoryTokenStore
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class VoiApiClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun refreshesExpiredTokenOn401AndRetriesRequest() = runTest {
        val store = InMemoryTokenStore(accessToken = "expired-jwt", refreshToken = "refresh-1")
        val client = VoiApiClient(
            baseUrl = server.url("/v1").toString(),
            tokenStore = store
        )

        // 1) GET /me returns 401
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":"UNAUTHORIZED","message":"Expired"}}""")
        )
        // 2) POST /auth/refresh rotates pair
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"accessToken":"fresh-jwt","refreshToken":"refresh-2"}""")
        )
        // 3) Retried GET /me succeeds
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"user":{"id":"u1","email":"a@voi.dev","displayName":"Minh","defaultSkillLevel":"TB"}}""")
        )

        val user = client.me()
        assertEquals("u1", user.id)
        assertEquals("Minh", user.displayName)
        assertEquals("fresh-jwt", store.accessToken)
        assertEquals("refresh-2", store.refreshToken)

        val req1 = server.takeRequest()
        assertEquals("Bearer expired-jwt", req1.getHeader("Authorization"))
        val req2 = server.takeRequest()
        assertEquals("/v1/auth/refresh", req2.path)
        val req3 = server.takeRequest()
        assertEquals("Bearer fresh-jwt", req3.getHeader("Authorization"))
    }

    @Test
    fun registerPushDeviceSendsAndroidPlatform() = runTest {
        val store = InMemoryTokenStore(accessToken = "jwt-1", refreshToken = "r-1")
        val client = VoiApiClient(baseUrl = server.url("/v1").toString(), tokenStore = store)

        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"device":{"id":"d1","platform":"ANDROID"}}"""))

        client.registerPushDevice("fcm-android-device-token-1234567890", "1.0.0")
        val req = server.takeRequest()
        val body = req.body.readUtf8()
        assertEquals("/v1/devices", req.path)
        assertTrue(body.contains("\"platform\":\"ANDROID\""))
        assertTrue(body.contains("fcm-android-device-token-1234567890"))
    }

    @Test
    fun communityListingResolvesThreeTierCourtCovers() = runTest {
        val store = InMemoryTokenStore()
        val client = VoiApiClient(baseUrl = server.url("/v1").toString(), tokenStore = store)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "listings": [
                    {
                      "id": "cl_1",
                      "title": "Giao lưu tối T5",
                      "startsAt": "2026-12-25T12:00:00Z",
                      "endsAt": "2026-12-25T14:00:00Z",
                      "timeZone": "Asia/Ho_Chi_Minh",
                      "venue": {
                        "id": "venue-hcm-ky-hoa",
                        "name": "Sân Kỳ Hòa",
                        "imageUrl": "https://cdn.example/ky-hoa.jpg",
                        "locationVerified": false,
                        "status": "VERIFIED"
                      },
                      "skillLevels": ["TBY", "TB_MINUS", "TB"],
                      "feeVnd": 80000,
                      "requestedPlayers": 3,
                      "hostPhone": "0909123456",
                      "imageUrls": [],
                      "source": { "id": "src_1", "name": "Cầu Lông HCM", "platform": "FACEBOOK", "url": "https://facebook.com/groups/1" },
                      "sourceUrl": "https://www.facebook.com/groups/1/posts/99/",
                      "lastVerifiedAt": "2026-12-20T03:00:00Z",
                      "effectiveStatus": "OPEN",
                      "stale": false
                    }
                  ],
                  "nextCursor": null
                }
                """.trimIndent()
            )
        )

        val res = client.listCommunityListings()
        assertEquals(1, res.listings.size)
        val listing = res.listings.first()
        // Tier 1 fallback: venue.imageUrl when listing.imageUrls is empty
        assertEquals(listOf("https://cdn.example/ky-hoa.jpg"), listing.resolvedImageUrls)
        assertEquals(listOf(SkillLevel.TBY, SkillLevel.TB_MINUS, SkillLevel.TB), listing.parsedSkillLevels)
    }

    @Test
    fun buildSessionPatchEncodesExplicitNullWhenDetachingVenue() {
        val patch = VoiApiClient.buildSessionPatchJson(
            title = "Evening Hit",
            startsAt = "2026-12-25T12:00:00Z",
            endsAt = "2026-12-25T14:00:00Z",
            venueName = "Custom Court",
            venueId = null,
            courtCount = 2,
            maxPlayers = 8,
            skillLevels = listOf(SkillLevel.TB),
            costTrackingEnabled = true,
            fixedPriceMode = false,
            feePerPlayerVnd = null,
            feeTotalVnd = 200_000,
            shuttlecockCostVnd = 50_000,
            imageUrls = emptyList()
        )
        assertTrue(patch.toString().contains("\"venueId\":null"))
        assertTrue(patch.toString().contains("\"feePerPlayerVnd\":null"))
    }
}
