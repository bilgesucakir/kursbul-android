package com.kursbul.core.panel

import com.kursbul.core.api.ProviderDetail
import com.kursbul.core.model.ProviderType
import com.kursbul.core.model.WorkingDay
import com.kursbul.core.model.WorkingHours
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URI

/**
 * Working hours of a kurum (web `workingHours.ts`): seven days with one range each and the holiday flag. The picker offers
 * Hafta içi, Hafta sonu, Her gün and Özel seçim; the API only knows the seven days, so the mode is read from them.
 */
public object Hours {
    public val DAYS: List<String> = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")

    public enum class Mode(internal val covered: List<Int>) {
        WEEKDAYS(listOf(0, 1, 2, 3, 4)), WEEKEND(listOf(5, 6)), EVERY_DAY(listOf(0, 1, 2, 3, 4, 5, 6)), CUSTOM(emptyList())
    }

    public data class Range(val opensAt: String = "09:00", val closesAt: String = "18:00")
    public data class Day(val open: Boolean, val opensAt: String, val closesAt: String)

    public data class Form(
        /** False until the kurum has hours or adds them: then nothing is sent and the API keeps what it has. */
        val enabled: Boolean = false,
        val mode: Mode = Mode.WEEKDAYS,
        val range: Range = Range(),
        val days: List<Day> = daysOf(Mode.WEEKDAYS, Range()),
        val publicHolidaysClosed: Boolean = true,
    )

    private val TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    public fun isTime(v: String): Boolean = TIME.matches(v)
    private fun hhmm(v: String?): String = (v ?: "").take(5)

    internal fun daysOf(mode: Mode, r: Range): List<Day> = DAYS.indices.map { Day(it in mode.covered, r.opensAt, r.closesAt) }

    public fun fromApi(wh: WorkingHours?): Form {
        if (wh == null) return Form()
        val by = DAYS.map { n -> wh.days.firstOrNull { it.day == n } }
        val open = by.map { d -> d != null && d.open && isTime(hhmm(d.opensAt)) && isTime(hhmm(d.closesAt)) }
        fun rangeOf(i: Int) = Range(hhmm(by[i]?.opensAt), hhmm(by[i]?.closesAt))
        val firstOpen = open.indexOf(true)
        var mode = Mode.CUSTOM
        var range = if (firstOpen >= 0) rangeOf(firstOpen) else Range()
        for (m in listOf(Mode.WEEKDAYS, Mode.WEEKEND, Mode.EVERY_DAY)) {
            if (!open.indices.all { open[it] == (it in m.covered) }) continue
            val head = rangeOf(m.covered.first())
            if (m.covered.all { rangeOf(it) == head }) { mode = m; range = head; break }
        }
        val days = DAYS.indices.map { i -> if (open[i]) Day(true, rangeOf(i).opensAt, rangeOf(i).closesAt) else Day(false, range.opensAt, range.closesAt) }
        return Form(true, mode, range, days, wh.publicHolidaysClosed)
    }

    /** "Çalışma saatlerini ekle": Hafta içi 09:00–18:00. */
    public fun start(f: Form): Form = f.copy(enabled = true, mode = Mode.WEEKDAYS, range = Range(), days = daysOf(Mode.WEEKDAYS, Range()))

    public fun changeMode(f: Form, next: Mode): Form = when {
        f.mode == next -> f
        f.mode != Mode.CUSTOM && next == Mode.CUSTOM -> f.copy(mode = next, days = daysOf(f.mode, f.range))
        f.mode == Mode.CUSTOM -> f.copy(mode = next, range = f.days.firstOrNull { it.open }?.let { Range(it.opensAt, it.closesAt) } ?: Range())
        else -> f.copy(mode = next)
    }

    public fun days(f: Form): List<WorkingDay> {
        val rows = if (f.mode == Mode.CUSTOM) f.days else daysOf(f.mode, f.range)
        return DAYS.mapIndexed { i, n -> rows[i].let { if (it.open) WorkingDay(n, true, it.opensAt, it.closesAt) else WorkingDay(n, false, null, null) } }
    }

    public enum class Problem { TIMES_REQUIRED, ORDER }

    private fun check(opens: String, closes: String): Problem? = when {
        !isTime(opens) || !isTime(closes) -> Problem.TIMES_REQUIRED
        closes <= opens -> Problem.ORDER
        else -> null
    }

    /** "range" for a shortcut mode, "day.N" for a row of Özel seçim. Nothing while the picker is off. */
    public fun validate(f: Form): Map<String, Problem> {
        if (!f.enabled) return emptyMap()
        return if (f.mode == Mode.CUSTOM) {
            f.days.mapIndexedNotNull { i, d -> if (!d.open) null else check(d.opensAt, d.closesAt)?.let { "day.$i" to it } }.toMap()
        } else {
            listOfNotNull(check(f.range.opensAt, f.range.closesAt)?.let { "range" to it }).toMap()
        }
    }
}

/** The kurum form of Bilgiler (web `providerForm.ts`). The update is a FULL REPLACE, so every field goes back, as it was if not shown. */
public object ProviderForms {
    public val SOCIAL_KEYS: List<String> = listOf("instagram", "facebook", "x", "youtube", "tiktok", "linkedin", "other")
    public val SHOWN_SOCIAL: List<String> = SOCIAL_KEYS - "other"
    public val TYPES: List<ProviderType> = listOf(ProviderType.CLUB, ProviderType.SCHOOL, ProviderType.MUNICIPALITY, ProviderType.INDIVIDUAL)
    public val APPROACHES: List<String> = listOf("INCLUSIVE", "DISABILITY_SPECIFIC", "BOTH")
    public val DISABILITY_TYPES: List<String> = listOf("PHYSICAL", "VISUAL", "HEARING", "INTELLECTUAL", "AUTISM_SPECTRUM", "OTHER")

    public object Limits {
        public const val NAME: Int = 150
        public const val DESCRIPTION: Int = 5000
        public const val PHONE: Int = 30
        public const val EMAIL: Int = 254
        public const val URL: Int = 300
        public const val HOURS_TEXT: Int = 300
        public const val ACTIVITIES: Int = 2000
        public const val STAFF_EXPERIENCE: Int = 2000
        public const val DISABILITY_NOTES: Int = 2000
        public const val DISABILITY_OTHER: Int = 200
        public const val KEY_PEOPLE: Int = 20
        public const val KEY_PERSON_NAME: Int = 150
        public const val KEY_PERSON_TITLE: Int = 100
        public const val MAX_AGE: Int = 120
        public const val MAX_ATHLETES: Int = 1_000_000
    }

    public fun allowsKeyPeople(t: ProviderType): Boolean = t == ProviderType.CLUB || t == ProviderType.SCHOOL

    public data class Person(val name: String = "", val title: String = "", val phone: String = "", val email: String = "")

    public data class Form(
        val providerType: ProviderType = ProviderType.CLUB,
        val name: String = "",
        val description: String = "",
        val phone: String = "",
        val email: String = "",
        val website: String = "",
        val social: Map<String, String> = SOCIAL_KEYS.associateWith { "" },
        val hours: Hours.Form = Hours.Form(),
        val hoursText: String = "",
        val ageMin: String = "",
        val ageMax: String = "",
        val activities: String = "",
        val athletes: String = "",
        /** null = not answered. */
        val works: Boolean? = null,
        val approach: String = "",
        val disabilityTypes: List<String> = emptyList(),
        val disabilityOther: String = "",
        val staffExperience: String = "",
        val disabilityNotes: String = "",
        val keyPeople: List<Person> = emptyList(),
        val monthlySummaryEmail: Boolean = true,
    )

    public fun fromProvider(p: ProviderDetail): Form = Form(
        providerType = p.providerType.takeIf { it != ProviderType.UNKNOWN } ?: ProviderType.CLUB,
        name = p.name,
        description = p.description.orEmpty(),
        phone = p.phone.orEmpty(),
        email = p.email.orEmpty(),
        website = p.website.orEmpty(),
        social = SOCIAL_KEYS.associateWith { p.socialLinks[it].orEmpty() },
        hours = Hours.fromApi(p.workingHours),
        hoursText = p.workingHoursText.orEmpty(),
        ageMin = p.ageMin?.toString().orEmpty(),
        ageMax = p.ageMax?.toString().orEmpty(),
        activities = p.activitiesText.orEmpty(),
        athletes = p.activeAthleteCount?.toString().orEmpty(),
        works = p.worksWithDisabilities,
        approach = p.disabilityApproach.orEmpty(),
        disabilityTypes = p.disabilityTypes,
        disabilityOther = p.disabilityOtherText.orEmpty(),
        staffExperience = p.staffExperienceText.orEmpty(),
        disabilityNotes = p.disabilityNotes.orEmpty(),
        keyPeople = p.keyPeople.map { Person(it.name, it.title.orEmpty(), it.phone.orEmpty(), it.email.orEmpty()) },
        monthlySummaryEmail = p.monthlySummaryEmail,
    )

    private fun orNull(v: String): JsonPrimitive = v.trim().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull
    private fun intOrNull(v: String): JsonPrimitive = v.trim().toIntOrNull()?.let { JsonPrimitive(it) } ?: JsonNull

    /** The PUT body, nulls written out. Staff never send `monthlySummaryEmail` (403 OWNER_ONLY; left out keeps it). */
    public fun request(f: Form, version: Int, role: String?): JsonObject = buildJsonObject {
        put("version", version)
        put("providerType", f.providerType.name)
        put("name", f.name.trim())
        put("description", orNull(f.description))
        put("phone", orNull(f.phone))
        put("email", f.email.trim().lowercase().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull)
        put("website", orNull(f.website))
        putJsonObject("socialLinks") { for (k in SOCIAL_KEYS) f.social[k]?.trim()?.takeIf { it.isNotEmpty() }?.let { put(k, it) } }
        put("workingHoursText", orNull(f.hoursText))
        put("ageMin", intOrNull(f.ageMin))
        put("ageMax", intOrNull(f.ageMax))
        put("activitiesText", orNull(f.activities))
        put("activeAthleteCount", intOrNull(f.athletes))
        put("worksWithDisabilities", f.works?.let { JsonPrimitive(it) } ?: JsonNull)
        // details without "yes" are refused (DISABILITY_INFO_INCONSISTENT): only for "yes"
        val yes = f.works == true
        put("disabilityApproach", if (yes && f.approach.isNotEmpty()) JsonPrimitive(f.approach) else JsonNull)
        put("disabilityTypes", JsonArray(if (yes) f.disabilityTypes.map { JsonPrimitive(it) } else emptyList()))
        put("disabilityOtherText", if (yes && "OTHER" in f.disabilityTypes) orNull(f.disabilityOther) else JsonNull)
        put("staffExperienceText", orNull(f.staffExperience))
        put("disabilityNotes", orNull(f.disabilityNotes))
        putJsonArray("keyPeople") {
            if (allowsKeyPeople(f.providerType)) for (k in f.keyPeople) add(
                buildJsonObject {
                    put("name", k.name.trim())
                    put("title", orNull(k.title))
                    put("phone", orNull(k.phone))
                    put("email", k.email.trim().lowercase().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull)
                },
            )
        }
        if (f.hours.enabled) putJsonObject("workingHours") {
            putJsonArray("days") {
                for (d in Hours.days(f.hours)) add(
                    buildJsonObject {
                        put("day", d.day)
                        put("open", d.open)
                        put("opensAt", d.opensAt?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("closesAt", d.closesAt?.let { JsonPrimitive(it) } ?: JsonNull)
                    },
                )
            }
            put("publicHolidaysClosed", f.hours.publicHolidaysClosed)
        }
        if (role == "OWNER") put("monthlySummaryEmail", f.monthlySummaryEmail)
    }

    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    /** http(s) with a host, no spaces, no user:pass@, ASCII only (API 400 INVALID_URL). */
    public fun isValidUrl(value: String): Boolean {
        val v = value.trim()
        if (v.isEmpty() || v.length > Limits.URL || v.any { it.isWhitespace() || it.code !in 0x21..0x7e }) return false
        val u = runCatching { URI(v) }.getOrNull() ?: return false
        return (u.scheme == "http" || u.scheme == "https") && !u.host.isNullOrEmpty() && u.userInfo == null
    }

    private fun tooLong(v: String, max: Int): FormProblem? = if (v.length > max) FormProblem(FormProblem.Code.MAX_LENGTH, max) else null
    private fun whole(v: String, min: Int, max: Int): FormProblem? {
        val s = v.trim()
        if (s.isEmpty()) return null
        val n = if (s.all { it.isDigit() }) s.toIntOrNull() else null
        return if (n == null || n < min || n > max) FormProblem(FormProblem.Code.WHOLE_NUMBER, min, max) else null
    }

    /** Field key to problem; empty means the form can be sent. Keys: name, phone, email, website, social.k, hours.range, hours.day.N, ageMin, … */
    public fun validate(f: Form): Map<String, FormProblem> {
        val e = LinkedHashMap<String, FormProblem>()
        fun set(k: String, p: FormProblem?) { if (p != null) e[k] = p }
        set("name", if (f.name.isBlank()) FormProblem(FormProblem.Code.REQUIRED) else tooLong(f.name.trim(), Limits.NAME))
        val phone = f.phone.trim()
        val email = f.email.trim()
        if (phone.isEmpty() && email.isEmpty()) { e["phone"] = FormProblem(FormProblem.Code.CONTACT_REQUIRED); e["email"] = FormProblem(FormProblem.Code.CONTACT_REQUIRED) }
        if (e["phone"] == null) set("phone", tooLong(phone, Limits.PHONE))
        if (email.isNotEmpty() && (email.length > Limits.EMAIL || !EMAIL.matches(email))) e["email"] = FormProblem(FormProblem.Code.EMAIL_INVALID)
        if (f.website.isNotBlank() && !isValidUrl(f.website)) e["website"] = FormProblem(FormProblem.Code.URL_INVALID)
        for (k in SOCIAL_KEYS) if (!f.social[k].isNullOrBlank() && !isValidUrl(f.social[k]!!)) e["social.$k"] = FormProblem(FormProblem.Code.URL_INVALID)
        set("description", tooLong(f.description, Limits.DESCRIPTION))
        set("hoursText", tooLong(f.hoursText, Limits.HOURS_TEXT))
        for ((k, p) in Hours.validate(f.hours)) e["hours.$k"] = FormProblem(if (p == Hours.Problem.ORDER) FormProblem.Code.HOURS_ORDER else FormProblem.Code.HOURS_TIMES)
        set("activities", tooLong(f.activities, Limits.ACTIVITIES))
        set("staffExperience", tooLong(f.staffExperience, Limits.STAFF_EXPERIENCE))
        set("disabilityNotes", tooLong(f.disabilityNotes, Limits.DISABILITY_NOTES))
        set("ageMin", whole(f.ageMin, 0, Limits.MAX_AGE))
        set("ageMax", whole(f.ageMax, 0, Limits.MAX_AGE))
        if ("ageMin" !in e && "ageMax" !in e && f.ageMin.isNotBlank() && f.ageMax.isNotBlank() && f.ageMin.trim().toInt() > f.ageMax.trim().toInt()) e["ageMax"] = FormProblem(FormProblem.Code.AGE_RANGE)
        set("athletes", whole(f.athletes, 0, Limits.MAX_ATHLETES))
        if (f.works == true) {
            if (f.approach.isEmpty()) e["approach"] = FormProblem(FormProblem.Code.APPROACH_REQUIRED)
            if (f.disabilityTypes.isEmpty()) e["disabilityTypes"] = FormProblem(FormProblem.Code.DISABILITY_TYPES_REQUIRED)
            if ("OTHER" in f.disabilityTypes) set("disabilityOther", if (f.disabilityOther.isBlank()) FormProblem(FormProblem.Code.DISABILITY_OTHER_REQUIRED) else tooLong(f.disabilityOther.trim(), Limits.DISABILITY_OTHER))
        }
        if (allowsKeyPeople(f.providerType)) {
            if (f.keyPeople.size > Limits.KEY_PEOPLE) e["keyPeople"] = FormProblem(FormProblem.Code.KEY_PEOPLE_MAX, Limits.KEY_PEOPLE)
            f.keyPeople.forEachIndexed { i, k ->
                set("keyPeople.$i.name", if (k.name.isBlank()) FormProblem(FormProblem.Code.REQUIRED) else tooLong(k.name.trim(), Limits.KEY_PERSON_NAME))
                set("keyPeople.$i.title", tooLong(k.title.trim(), Limits.KEY_PERSON_TITLE))
                set("keyPeople.$i.phone", tooLong(k.phone.trim(), Limits.PHONE))
                val m = k.email.trim()
                if (m.isNotEmpty() && (m.length > Limits.EMAIL || !EMAIL.matches(m))) e["keyPeople.$i.email"] = FormProblem(FormProblem.Code.EMAIL_INVALID)
            }
        }
        return e
    }

    /** The create page asks only for the type, the name and the contact: only their problems count (web `validateNewProvider`). */
    public fun validateNew(f: Form): Map<String, FormProblem> = validate(f).filterKeys { it in setOf("name", "phone", "email") }

    /** The POST body: no version, and no monthly summary choice (the API's default stays). */
    public fun createRequest(f: Form): JsonObject = JsonObject(request(f, 0, null) - "version")

    /** The field an API error code belongs to (web `fieldForProviderErrorCode`). */
    public fun fieldForCode(code: String?): String? = when (code) {
        "CONTACT_REQUIRED", "INVALID_PHONE" -> "phone"
        "INVALID_URL" -> "website"
        "INVALID_AGE_RANGE" -> "ageMax"
        "WORKING_HOURS_INVALID" -> "hours.range"
        "DISABILITY_APPROACH_REQUIRED" -> "approach"
        "DISABILITY_TYPES_REQUIRED" -> "disabilityTypes"
        "DISABILITY_OTHER_TEXT_REQUIRED" -> "disabilityOther"
        "KEY_PEOPLE_NOT_ALLOWED" -> "keyPeople"
        else -> null
    }
}
