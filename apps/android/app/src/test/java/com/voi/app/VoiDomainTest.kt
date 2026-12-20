package com.voi.app

import com.voi.app.core.i18n.AppLanguage
import com.voi.app.core.i18n.VoiStrings
import com.voi.app.core.model.*
import org.junit.Assert.*
import org.junit.Test

class VoiDomainTest {

    @Test
    fun skillNormalizationAndRangeFormattingMatchesSharedContract() {
        val vi = VoiStrings(AppLanguage.VIETNAMESE)
        val en = VoiStrings(AppLanguage.ENGLISH)

        assertEquals(9, SkillLevel.allOrdered.size)
        assertEquals(
            listOf(SkillLevel.TBY, SkillLevel.TB_MINUS, SkillLevel.TB),
            SkillLevel.normalize(listOf(SkillLevel.TB, SkillLevel.TBY, SkillLevel.TB_MINUS, SkillLevel.TB))
        )
        assertEquals(listOf(SkillLevel.OPEN), SkillLevel.normalize(listOf(SkillLevel.OPEN, SkillLevel.TB)))
        assertEquals("Mọi trình độ", vi.formatSkillLevels(listOf(SkillLevel.OPEN)))
        assertEquals("Open", en.formatSkillLevels(listOf(SkillLevel.OPEN)))
        assertEquals("TBY – TB", vi.formatSkillLevels(listOf(SkillLevel.TBY, SkillLevel.TB_MINUS, SkillLevel.TB)))
        assertEquals("TB+ – TBK", vi.formatSkillLevels(listOf(SkillLevel.TB_PLUS, SkillLevel.TBK)))
        assertEquals("Yếu · TB · Khá", vi.formatSkillLevels(listOf(SkillLevel.YEU, SkillLevel.TB, SkillLevel.KHA)))

        // Legacy wire values map cleanly
        assertEquals(SkillLevel.YEU, SkillLevel.fromWire("BEGINNER"))
        assertEquals(SkillLevel.TB, SkillLevel.fromWire("INTERMEDIATE"))
        assertEquals(SkillLevel.KHA, SkillLevel.fromWire("ADVANCED"))
        assertEquals(SkillLevel.OPEN, SkillLevel.fromWire("UNKNOWN_VALUE"))
    }

    @Test
    fun courtCoverFnv1aFallbackIsDeterministicAndInRange() {
        assertEquals(1, CourtCoverResolver.fallbackIndex(null))
        assertEquals(1, CourtCoverResolver.fallbackIndex("   "))

        val seeds = listOf("venue-hcm-ky-hoa", "venue-hn-cau-giay", "Sân Kỳ Hòa", "cl_123")
        for (seed in seeds) {
            val first = CourtCoverResolver.fallbackIndex(seed)
            val second = CourtCoverResolver.fallbackIndex(seed)
            assertEquals(first, second)
            assertTrue("Index $first out of 1..4", first in 1..4)
        }
    }

    @Test
    fun vndAndPhoneAndUrlValidatorsEnforceSafety() {
        assertEquals("Thương lượng", VoiFormatters.formatVnd(null, isVietnamese = true))
        assertEquals("Negotiable", VoiFormatters.formatVnd(null, isVietnamese = false))
        assertEquals("Miễn phí", VoiFormatters.formatVnd(0, isVietnamese = true))
        assertEquals("Free", VoiFormatters.formatVnd(0, isVietnamese = false))
        assertTrue(VoiFormatters.formatVnd(75_000, isVietnamese = true).contains("75"))

        assertEquals("0901234567", VoiFormatters.normalizePhoneForCall("0901 234-567"))
        assertEquals("https://zalo.me/0901234567", VoiFormatters.zaloUrlForPhone("+84 901.234.567"))
        assertNull(VoiFormatters.normalizePhoneForCall("not-a-phone"))

        assertEquals(
            "https://www.facebook.com/groups/123/posts/456/",
            VoiFormatters.safeFacebookUrl("https://www.facebook.com/groups/123/posts/456/")
        )
        assertNull(VoiFormatters.safeFacebookUrl("http://www.facebook.com/groups/123/posts/456/"))
        assertNull(VoiFormatters.safeFacebookUrl("https://evil.example.com/groups/123"))
        assertNull(VoiFormatters.safeFacebookUrl("https://user@facebook.com/groups/123"))
        assertNull(VoiFormatters.safeFacebookUrl("https://facebook.com:8443/groups/123"))
    }

    @Test
    fun deepLinkParserHandlesCustomAndHttpsLinks() {
        assertEquals(VoiDeepLink.CreateSession, VoiDeepLink.parse("voi://create"))
        assertEquals(
            VoiDeepLink.CreateSession,
            VoiDeepLink.parse("https://web-production-6ad62.up.railway.app/create")
        )
        assertEquals(
            VoiDeepLink.JoinSession("tok_abc"),
            VoiDeepLink.parse("voi://join/session/tok_abc")
        )
        assertEquals(
            VoiDeepLink.JoinGroup("grp_xyz"),
            VoiDeepLink.parse("https://web-production-6ad62.up.railway.app/join/group/grp_xyz")
        )
        assertEquals(
            VoiDeepLink.JoinSession("legacy_123"),
            VoiDeepLink.parse("voi://invites/legacy_123")
        )
        assertEquals("tok_abc", VoiDeepLink.extractInviteToken("voi://join/session/tok_abc"))
        assertEquals("raw_token_99", VoiDeepLink.extractInviteToken("  raw_token_99 "))
    }

    @Test
    fun sessionVerifiedCoordinatesRespectStrictVerificationPolicy() {
        val unverifiedVenue = VenueDto(
            id = "v1",
            name = "San A",
            latitude = 10.77,
            longitude = 106.69,
            locationVerified = false,
            status = "UNVERIFIED"
        )
        val sessionUnverified = SessionDto(
            id = "s1",
            groupId = "g1",
            startsAt = "2026-12-25T12:00:00Z",
            endsAt = "2026-12-25T14:00:00Z",
            venueName = "San A",
            venue = unverifiedVenue,
            venueLat = 10.77,
            venueLng = 106.69
        )
        assertNull(sessionUnverified.verifiedLatLng)

        val verifiedVenue = unverifiedVenue.copy(locationVerified = true, status = "VERIFIED")
        val sessionVerified = sessionUnverified.copy(venue = verifiedVenue)
        assertEquals(10.77 to 106.69, sessionVerified.verifiedLatLng)
    }
}
