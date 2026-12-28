package com.lite.shower

import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.screens.PointsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PointsDeductFixLogicTest {

    @Test
    fun missingFieldResolvesToTrue() {
        assertTrue(PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = true, presentValue = false))
    }

    @Test
    fun nullFieldResolvesToTrue() {
        assertTrue(PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = true, presentValue = false))
    }

    @Test
    fun explicitTrueStaysTrue() {
        assertTrue(PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = false, presentValue = true))
    }

    @Test
    fun explicitFalseStaysFalse() {
        assertFalse(PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = false, presentValue = false))
    }

    @Test
    fun loggedInRuleOkPositiveTotalAndMissingFieldYieldsDefaultOff() {
        val resolved = PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = true, presentValue = false)
        assertEquals(
            PointsDeductMode.DEFAULT_OFF,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 40, isUserIntegral = resolved)
        )
    }

    @Test
    fun loggedInRuleOkPositiveTotalAndNullFieldYieldsDefaultOff() {
        val resolved = PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = true, presentValue = false)
        assertEquals(
            PointsDeductMode.DEFAULT_OFF,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 1059, isUserIntegral = resolved)
        )
    }

    @Test
    fun loggedInRuleOkPositiveTotalAndExplicitFalseStillYieldsGateOnly() {
        val resolved = PointsLogic.resolveIsUserIntegral(fieldMissingOrNull = false, presentValue = false)
        assertEquals(
            PointsDeductMode.GATE_ONLY,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 40, isUserIntegral = resolved)
        )
    }

    @Test
    fun diagLineForMissingFieldOnlyContainsWhitelistedFields() {
        val line = PointsLogic.limitRuleDiagLine(
            PointsLogic.LimitRuleDiag(
                versionName = "1.152.0",
                code = 0,
                msg = "成功",
                dataIsObject = true,
                dataKeys = listOf("integralTotal", "minUsageCount"),
                flagHas = false,
                flagNull = false,
                flagRawType = "absent",
                flagRawValue = "",
                integralTotalRaw = "40",
                minUsageCountRaw = "10",
                resolvedIsUserIntegral = true
            )
        )
        assertEquals(
            "limitRule version=1.152.0 code=0 msg=成功 dataObj=true dataKeys=[integralTotal,minUsageCount] " +
                "flag.has=false flag.null=false flag.type=absent flag.value= integralTotal=40 minUsageCount=10 resolved=true",
            line
        )
        assertFalse(line.contains("token"))
        assertFalse(line.contains("sn="))
        assertFalse(line.contains("phone"))
    }

    @Test
    fun diagLineForNullFieldOnlyContainsWhitelistedFields() {
        val line = PointsLogic.limitRuleDiagLine(
            PointsLogic.LimitRuleDiag(
                versionName = "1.152.0",
                code = 0,
                msg = "成功",
                dataIsObject = true,
                dataKeys = listOf("isUserIntegral", "integralTotal", "minUsageCount"),
                flagHas = true,
                flagNull = true,
                flagRawType = "null",
                flagRawValue = "null",
                integralTotalRaw = "40",
                minUsageCountRaw = "10",
                resolvedIsUserIntegral = true
            )
        )
        assertEquals(
            "limitRule version=1.152.0 code=0 msg=成功 dataObj=true dataKeys=[isUserIntegral,integralTotal,minUsageCount] " +
                "flag.has=true flag.null=true flag.type=null flag.value=null integralTotal=40 minUsageCount=10 resolved=true",
            line
        )
        assertFalse(line.contains("token"))
        assertFalse(line.contains("sn="))
        assertFalse(line.contains("phone"))
    }

    @Test
    fun diagLineForExplicitFalseOnlyContainsWhitelistedFields() {
        val line = PointsLogic.limitRuleDiagLine(
            PointsLogic.LimitRuleDiag(
                versionName = "1.152.0",
                code = 0,
                msg = "成功",
                dataIsObject = true,
                dataKeys = listOf("integralTotal", "isUserIntegral", "minUsageCount"),
                flagHas = true,
                flagNull = false,
                flagRawType = "Boolean",
                flagRawValue = "false",
                integralTotalRaw = "40",
                minUsageCountRaw = "10",
                resolvedIsUserIntegral = false
            )
        )
        assertEquals(
            "limitRule version=1.152.0 code=0 msg=成功 dataObj=true dataKeys=[integralTotal,isUserIntegral,minUsageCount] " +
                "flag.has=true flag.null=false flag.type=Boolean flag.value=false integralTotal=40 minUsageCount=10 resolved=false",
            line
        )
        assertFalse(line.contains("token"))
        assertFalse(line.contains("sn="))
        assertFalse(line.contains("phone"))
    }

    @Test
    fun riskDiagLineContainsParsedOutcomeOnly() {
        val line = PointsLogic.riskDiagLine(
            PointsLogic.RiskDiag(
                code = 0,
                msg = "成功",
                dataRawType = "Boolean",
                dataRawValue = "false",
                parsedOk = true,
                parsedValue = false
            )
        )
        assertEquals(
            "risk code=0 msg=成功 data.type=Boolean data.value=false parsed.ok=true parsed.value=false",
            line
        )
    }
}
