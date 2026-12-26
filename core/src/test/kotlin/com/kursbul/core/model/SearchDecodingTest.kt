package com.kursbul.core.model

import com.kursbul.core.api.KursbulJson
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.time.LocalDate

// Fixtures are made-up and follow the shape of the API source (CourseCardResponse, PublicCourseResponse, PublicProviderResponse).
class SearchDecodingTest {
    private val cardJson = """
        {"id":"11111111-1111-1111-1111-111111111111","name":"Başlangıç Yüzme","type":"SPORTS","lessonFormat":"GROUP",
         "provider":{"id":"22222222-2222-2222-2222-222222222222","name":"Örnek Spor Kulübü","type":"CLUB"},
         "branch":{"id":3,"slug":"yuzme","nameTr":"Yüzme","nameEn":"Swimming"},"customBranchName":null,"subBranches":[],
         "locationMode":"VENUE","online":false,"cityName":"İstanbul","districtName":"Kadıköy","neighborhoodName":null,
         "exactVenue":null,"distanceKm":null,"ageMin":8,"ageMax":12,"gradeMin":null,"gradeMax":null,"allGradeLevels":false,
         "gender":"ALL","schedule":[{"dayOfWeek":2,"startTime":"17:30:00","endTime":"19:00:00"},{"dayOfWeek":4,"startTime":"17:30:00","endTime":"19:00:00"}],
         "sessionsPerWeek":2,"hoursPerWeek":3.00,"free":false,"priceAmount":1800.00,"currency":"TRY","billingPeriod":"MONTHLY",
         "monthlyPrice":1800.00,"hasActiveDiscount":true,"discountType":"PERCENT","discountValue":10,"discountedPriceAmount":1620.00,
         "discountEndsAt":"2027-01-31","periodType":"ALL_YEAR","startDate":null,"endDate":null,"capacity":12,"acceptingApplications":true,
         "level":"BEGINNER","badges":{"tryoutRequired":false,"freeTrial":true,"para":false,"inclusive":false,"disabilityApproach":"STANDARD",
         "wheelchairAccessible":false,"healthWarning":false},"publishedAt":"2026-12-01T10:15:30Z","thumbnailUrl":null}
    """.trimIndent()

    @Test
    fun searchPageDecodesTheCards() {
        val page = KursbulJson.decodeFromString<Page<CourseCard>>(
            """{"items":[$cardJson],"page":0,"size":20,"totalElements":41,"totalPages":3}""",
        )
        assertEquals(3, page.totalPages)
        assertEquals(41L, page.totalElements)
        assertTrue(page.hasMore)
        val card = page.items.single()
        assertEquals("Başlangıç Yüzme", card.name)
        assertEquals(CourseType.SPORTS, card.type)
        assertEquals(LessonFormat.GROUP, card.lessonFormat)
        assertEquals("Örnek Spor Kulübü", card.provider.name)
        assertEquals(ProviderType.CLUB, card.provider.type)
        assertEquals("Yüzme", card.branch?.nameTr)
        assertEquals(LocationMode.VENUE, card.locationMode)
        assertEquals("Kadıköy", card.districtName)
        assertEquals(8, card.ageMin)
        assertEquals(CourseGender.ALL, card.gender)
        assertEquals(listOf(2, 4), card.schedule.map { it.dayOfWeek })
        assertEquals("17:30:00", card.schedule.first().startTime)
        assertEquals(1800.0, card.priceAmount)
        assertEquals(BillingPeriod.MONTHLY, card.billingPeriod)
        assertTrue(card.hasActiveDiscount)
        assertEquals(DiscountType.PERCENT, card.discountType)
        assertEquals(1620.0, card.discountedPriceAmount)
        assertEquals(LocalDate.of(2027, 1, 31), card.discountEndsAt)
        assertEquals(CourseLevel.BEGINNER, card.level)
        assertTrue(card.badges.freeTrial)
        assertTrue(card.acceptingApplications)
        assertNull(card.thumbnailUrl)
    }

    @Test
    fun lastPageHasNoMore() {
        val page = KursbulJson.decodeFromString<Page<CourseCard>>("""{"items":[],"page":2,"size":20,"totalElements":41,"totalPages":3}""")
        assertFalse(page.hasMore)
    }

    @Test
    fun unknownEnumValuesBecomeUnknownAndMissingFieldsTakeDefaults() {
        val card = KursbulJson.decodeFromString<CourseCard>(
            """{"id":"c1","name":"X","type":"DANCE","lessonFormat":"TRIO","locationMode":"MOON","billingPeriod":"WEEKLY",
               "provider":{"id":"p1","name":"Y","type":"GUILD"},"newField":{"a":1}}""",
        )
        assertEquals(CourseType.UNKNOWN, card.type)
        assertEquals(LessonFormat.UNKNOWN, card.lessonFormat)
        assertEquals(LocationMode.UNKNOWN, card.locationMode)
        assertEquals(BillingPeriod.UNKNOWN, card.billingPeriod)
        assertEquals(ProviderType.UNKNOWN, card.provider.type)
        assertTrue(card.schedule.isEmpty())
        assertFalse(card.free)
    }

    @Test
    fun publicCourseReadsTheCardFieldsFlatAtTheTopLevel() {
        // Java @JsonUnwrapped: the card fields and the page's own fields sit side by side, there is no "card" key.
        val flat = cardJson.removeSuffix("}") + """
            ,"providerContact":{"phone":"0212 000 00 00","email":"info@example.com"},"description":"Haftada iki gün havuzda ders.",
            "adaptationsText":null,"companionAllowed":true,"disabilityTypes":["PHYSICAL","VISUAL"],"disabilityOtherText":null,
            "healthWarnings":"Kalp rahatsızlığı olanlara uygun değildir.","healthReportRequired":true,
            "equipmentNeeded":true,"equipmentProvided":false,"equipmentBuy":true,"equipmentRent":null,"equipmentDescription":"Bone ve gözlük",
            "equipmentCostNote":null,"hasOtherFees":true,"otherFees":["Kayıt ücreti"],"priceNotes":"Kardeş indirimi vardır.",
            "instructorCount":2,"instructorNames":"Ayşe, Mehmet","venueAccessibility":{"STEP_FREE_ACCESS":true,"ACCESSIBLE_TOILET":false,"FUTURE_THING":true},
            "otherAccessibilityText":null,"transitStops":[],"photos":[],"venuePhotos":[]}
        """.trimIndent()
        val course = KursbulJson.decodeFromString<PublicCourse>(flat)
        assertEquals("Başlangıç Yüzme", course.card.name)
        assertEquals(1800.0, course.card.priceAmount)
        assertEquals("info@example.com", course.details.providerContact?.email)
        assertEquals("Haftada iki gün havuzda ders.", course.details.description)
        assertEquals(true, course.details.companionAllowed)
        assertEquals(listOf(DisabilityType.PHYSICAL, DisabilityType.VISUAL), course.details.disabilityTypes)
        assertTrue(course.details.healthReportRequired)
        assertTrue(course.details.equipmentNeeded)
        assertEquals(false, course.details.equipmentProvided)
        assertNull(course.details.equipmentRent)
        assertEquals(listOf("Kayıt ücreti"), course.details.otherFees)
        assertEquals(2, course.details.instructorCount)
        assertEquals(true, course.details.venueAccessibility[AccessibilityFeature.STEP_FREE_ACCESS])
        assertEquals(false, course.details.venueAccessibility[AccessibilityFeature.ACCESSIBLE_TOILET])
        assertEquals(true, course.details.venueAccessibility[AccessibilityFeature.UNKNOWN])
    }

    @Test
    fun publicProviderWithItsCourses() {
        val provider = KursbulJson.decodeFromString<PublicProvider>(
            """
            {"id":"22222222-2222-2222-2222-222222222222","name":"Örnek Spor Kulübü","providerType":"CLUB","description":"Mahallenin kulübü.",
             "contact":{"phone":"0212 000 00 00","email":"kulup@example.com"},"website":"https://kulup.example.com","socialLinks":{"instagram":"kulup"},
             "workingHours":{"days":[{"day":"MONDAY","open":true,"opensAt":"09:00","closesAt":"18:00"},{"day":"TUESDAY","open":false,"opensAt":null,"closesAt":null}],
             "publicHolidaysClosed":true},"workingHoursText":"Cumartesi randevuyla.","ageMin":6,"ageMax":18,"activitiesText":"Yüzme, voleybol",
             "activeAthleteCount":120,"worksWithDisabilities":true,"disabilityApproach":"BOTH","disabilityTypes":["HEARING"],
             "staffExperienceText":null,"disabilityNotes":null,"disabilityOtherText":null,"logo":null,
             "venues":[{"place":{"cityId":34,"cityName":"İstanbul","districtId":1,"districtName":"Kadıköy","neighborhoodName":null},
             "exact":{"label":"Ana salon","addressLine":"Örnek Sk. No 1","latitude":40.99,"longitude":29.03},"primary":true,"accessibility":{},"transitStops":[],"photos":[]}],
             "serviceAreas":[{"cityId":34,"cityName":"İstanbul","districtId":null,"districtName":null,"neighborhoodName":null}],
             "publishedCourseCount":1,"courses":[$cardJson]}
            """.trimIndent(),
        )
        assertEquals("Örnek Spor Kulübü", provider.name)
        assertEquals(ProviderType.CLUB, provider.providerType)
        assertEquals("kulup@example.com", provider.contact?.email)
        assertEquals("https://kulup.example.com", provider.website)
        assertEquals(2, provider.workingHours?.days?.size)
        assertEquals("09:00", provider.workingHours?.days?.first()?.opensAt)
        assertFalse(provider.workingHours?.days?.get(1)?.open ?: true)
        assertTrue(provider.workingHours?.publicHolidaysClosed ?: false)
        assertEquals(ProviderDisabilityApproach.BOTH, provider.disabilityApproach)
        assertEquals("Ana salon", provider.venues.single().exact?.label)
        assertTrue(provider.venues.single().primary)
        assertEquals("Kadıköy", provider.venues.single().place?.districtName)
        assertEquals("İstanbul", provider.serviceAreas.single().cityName)
        assertEquals(1L, provider.publishedCourseCount)
        assertEquals("Başlangıç Yüzme", provider.courses.single().name)
    }

    @Test
    fun providerWithoutWorkingHoursAndNoCourses() {
        val provider = KursbulJson.decodeFromString<PublicProvider>(
            """{"id":"p1","name":"Bireysel Eğitmen","providerType":"INDIVIDUAL","workingHours":null,"socialLinks":null,"venues":[],"serviceAreas":[],"publishedCourseCount":0,"courses":[]}""",
        )
        assertNull(provider.workingHours)
        assertNull(provider.socialLinks)
        assertTrue(provider.courses.isEmpty())
        assertNull(provider.contact)
    }
}
