package com.kursbul.app

import com.kursbul.app.ui.navigation.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class ShellViewModelTest {
    @Test
    fun startsOnTheUserSide() {
        assertEquals(Side.USER, ShellViewModel().side.value)
    }

    @Test
    fun theSideCanBeSwitchedAndSwitchedBack() {
        val vm = ShellViewModel()
        vm.setSide(Side.KURUM)
        assertEquals(Side.KURUM, vm.side.value)
        vm.setSide(Side.USER)
        assertEquals(Side.USER, vm.side.value)
    }
}
