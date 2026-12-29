package com.kursbul.core.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class EquipmentRulesTest {
    @Test fun quantities() {
        assertEquals(DuesRules.Result.Ok(1200), EquipmentRules.quantity("1.200"))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.REQUIRED), EquipmentRules.quantity(" "))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.INVALID), EquipmentRules.quantity("2,5"))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.TOO_SMALL), EquipmentRules.quantity("0"))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.TOO_SMALL), EquipmentRules.quantity("-5", min = 0))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.TOO_LARGE), EquipmentRules.quantity("1000001"))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.TOO_LARGE), EquipmentRules.quantity("100000000000"))
        assertEquals(DuesRules.Result.Bad(EquipmentRules.QuantityProblem.INVALID), EquipmentRules.quantity("2.5"))
        assertEquals(DuesRules.Result.Ok(0), EquipmentRules.quantity("0", min = 0))
    }

    @Test fun deltas() {
        assertEquals(-3, EquipmentRules.delta("LOST", 3, 10))
        assertEquals(2, EquipmentRules.delta("COUNT_CORRECTION", 12, 10))
    }
}
