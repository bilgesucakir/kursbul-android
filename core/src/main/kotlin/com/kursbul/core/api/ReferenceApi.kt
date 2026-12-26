package com.kursbul.core.api

import com.kursbul.core.model.CourseType
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
public data class City(val id: Int, val name: String = "", val plateCode: Int = 0)

/** The middle of a district (`lat`, `lon`), when the API has one; the map starts there. */
@Serializable
public data class Centroid(val lat: Double, val lon: Double)

@Serializable
public data class District(val id: Int, val name: String = "", val centroid: Centroid? = null)

@Serializable
public data class Neighborhood(val id: Int, val name: String = "")

@Serializable
public data class SubBranch(val id: Int, val nameTr: String = "", val nameEn: String = "")

@Serializable
public data class Branch(
    val id: Int,
    val categoryId: Int = 0,
    val type: CourseType = CourseType.UNKNOWN,
    override val nameTr: String = "",
    override val nameEn: String = "",
    val featured: Boolean = false,
    val subBranches: List<SubBranch> = emptyList(),
) : com.kursbul.core.account.Named

/** A heading the branches of one type are listed under ("Takım sporları"). */
@Serializable
public data class BranchCategory(
    val id: Int,
    override val nameTr: String = "",
    override val nameEn: String = "",
    val sortOrder: Int = 0,
) : com.kursbul.core.account.Named

/** The public reference lists (API doc 14): cities, districts and branches. A fake replaces it in tests. */
public interface ReferenceCatalog {
    /** The 81 cities in Turkish alphabetical order. */
    public suspend fun cities(): List<City>

    public suspend fun districts(cityId: Int): List<District>

    public suspend fun neighborhoods(districtId: Int): List<Neighborhood>

    /** The branches of one course type, with their sub-branches. */
    public suspend fun branches(type: CourseType): List<Branch>

    /** The headings of that type's branches, in their order. */
    public suspend fun branchCategories(type: CourseType): List<BranchCategory> = emptyList()
}

/** `GET /reference/...`: public, no token. The lists only change with a deploy, so each is kept after the first good read. */
public class ReferenceApi(private val api: ApiClient) : ReferenceCatalog {
    private val cache = HashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T {
        synchronized(cache) { cache[key] }?.let { return it as T }
        val value = load()
        synchronized(cache) { cache[key] = value }
        return value
    }

    override suspend fun cities(): List<City> = cached("cities") {
        val all: List<City> = api.get(listOf("reference", "cities"), authenticated = false)
        val tr = java.text.Collator.getInstance(Locale.forLanguageTag("tr-TR"))
        all.sortedWith { a, b -> tr.compare(a.name, b.name) }
    }

    override suspend fun districts(cityId: Int): List<District> = cached("d$cityId") {
        api.get<List<District>>(listOf("reference", "cities", cityId.toString(), "districts"), authenticated = false)
    }

    override suspend fun neighborhoods(districtId: Int): List<Neighborhood> = cached("n$districtId") {
        api.get<List<Neighborhood>>(listOf("reference", "districts", districtId.toString(), "neighborhoods"), authenticated = false)
    }

    override suspend fun branches(type: CourseType): List<Branch> = cached("b${type.name}") {
        api.get<List<Branch>>(listOf("reference", "branches"), listOf("type" to type.name), authenticated = false)
    }

    override suspend fun branchCategories(type: CourseType): List<BranchCategory> = cached("bc${type.name}") {
        api.get<List<BranchCategory>>(listOf("reference", "branch-categories"), listOf("type" to type.name), authenticated = false).sortedBy { it.sortOrder }
    }
}
