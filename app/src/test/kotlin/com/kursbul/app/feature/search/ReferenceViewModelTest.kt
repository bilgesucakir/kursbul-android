package com.kursbul.app.feature.search

import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Branch
import com.kursbul.core.api.City
import com.kursbul.core.api.District
import com.kursbul.core.api.Neighborhood
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.model.CourseType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeReference : ReferenceCatalog {
    var failCities = false
    var cityReads = 0

    override suspend fun cities(): List<City> {
        cityReads++
        if (failCities) throw ApiError(503, "SERVER_BUSY")
        return listOf(City(34, "İstanbul", 34), City(6, "Ankara", 6))
    }

    override suspend fun districts(cityId: Int): List<District> = listOf(District(1, "Çankaya"))

    override suspend fun neighborhoods(districtId: Int): List<Neighborhood> = listOf(Neighborhood(3, "Moda"))

    override suspend fun branches(type: CourseType): List<Branch> = listOf(Branch(id = 7, type = type, nameTr = "Yüzme"))
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReferenceViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun citiesLoadOnceAndAreKept() {
        val fake = FakeReference()
        val vm = ReferenceViewModel(fake)
        vm.loadCities()
        vm.loadCities()
        assertEquals(1, fake.cityReads)
        assertTrue(vm.state.value.cities is Listed.Ready)
    }

    @Test
    fun aFailedListIsAskedForAgain() {
        val fake = FakeReference().apply { failCities = true }
        val vm = ReferenceViewModel(fake)
        vm.loadCities()
        assertEquals(Listed.Failed, vm.state.value.cities)
        fake.failCities = false
        vm.loadCities()
        assertTrue(vm.state.value.cities is Listed.Ready)
        assertEquals(2, fake.cityReads)
    }

    @Test
    fun districtsAndBranchesAreKeptPerKey() {
        val vm = ReferenceViewModel(FakeReference())
        vm.loadDistricts(6)
        vm.loadBranches(CourseType.SPORTS)
        assertEquals("Çankaya", (vm.state.value.districts[6] as Listed.Ready).items.single().name)
        vm.loadNeighborhoods(1)
        assertEquals("Moda", (vm.state.value.neighborhoods[1] as Listed.Ready).items.single().name)
        assertEquals(7, (vm.state.value.branches[CourseType.SPORTS] as Listed.Ready).items.single().id)
    }
}
