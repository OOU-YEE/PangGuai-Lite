package com.lite.shower

import com.lite.shower.data.QiekjPointsDataSource
import com.lite.shower.data.limitRuleFields
import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.screens.PointsLogic
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field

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

    // ---------- 批次 2：T8 单一来源解析（N2/N5） / N1 诊断脱敏限长 / N4 单行折叠与截断 ----------

    @Test
    fun noDataMissingAndJsonNullAreThreeDistinctStatesAllResolvingTrue() {
        val noData = PointsLogic.resolveIsUserIntegralFields(null)
        assertFalse(noData.dataPresent)
        assertFalse(noData.hasField)
        assertFalse(noData.isNull)
        assertEquals("no-data", noData.rawType)
        assertEquals("", noData.rawValue)
        assertTrue(noData.resolved)

        val emptyObject = PointsLogic.resolveIsUserIntegralFields(emptyMap())
        assertTrue(emptyObject.dataPresent)
        assertFalse(emptyObject.hasField)
        assertFalse(emptyObject.isNull)
        assertEquals("absent", emptyObject.rawType)
        assertEquals("", emptyObject.rawValue)
        assertTrue(emptyObject.resolved)

        val otherKeysOnly = PointsLogic.resolveIsUserIntegralFields(mapOf("integralTotal" to 40, "minUsageCount" to 10))
        assertTrue(otherKeysOnly.dataPresent)
        assertFalse(otherKeysOnly.hasField)
        assertEquals("absent", otherKeysOnly.rawType)
        assertTrue(otherKeysOnly.resolved)

        val jsonNull = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to null))
        assertTrue(jsonNull.dataPresent)
        assertTrue(jsonNull.hasField)
        assertTrue(jsonNull.isNull)
        assertEquals("null", jsonNull.rawType)
        assertEquals("null", jsonNull.rawValue)
        assertTrue(jsonNull.resolved)
    }

    @Test
    fun booleanAndStringValuesFollowLegacyOptBooleanSemantics() {
        val bTrue = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to true))
        assertEquals("Boolean", bTrue.rawType)
        assertEquals("true", bTrue.rawValue)
        assertTrue(bTrue.hasField && !bTrue.isNull && bTrue.resolved)

        val bFalse = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to false))
        assertEquals("Boolean", bFalse.rawType)
        assertEquals("false", bFalse.rawValue)
        assertFalse(bFalse.resolved)

        listOf("true", "TRUE", "TrUe").forEach { s ->
            val r = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to s))
            assertEquals("String", r.rawType)
            assertEquals(s, r.rawValue)
            assertTrue("expected true for $s", r.resolved)
        }
        listOf("false", "FALSE", "False", " true ", "1", "yes", "", "null").forEach { s ->
            val r = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to s))
            assertEquals("String", r.rawType)
            assertEquals(s, r.rawValue)
            assertFalse("expected false for [$s]", r.resolved)
        }
    }

    @Test
    fun numbersNestedContainersAndOtherTypesResolveConservativelyFalse() {
        listOf<Any>(0, 1, 1L, 1.0f, 1.0).forEach { n ->
            val r = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to n))
            assertEquals(n.javaClass.simpleName, r.rawType)
            assertEquals(n.toString(), r.rawValue)
            assertFalse("expected false for number $n", r.resolved)
        }
        val nestedObj = JSONObject().put("userIntegral", true)
        val ro = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to nestedObj))
        assertEquals("JSONObject", ro.rawType)
        assertEquals("JSONObject", ro.rawValue)
        assertFalse(ro.resolved)
        assertFalse(ro.rawValue.contains("userIntegral"))

        val nestedArr = JSONArray().put(true)
        val ra = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to nestedArr))
        assertEquals("JSONArray", ra.rawType)
        assertEquals("JSONArray", ra.rawValue)
        assertFalse(ra.resolved)

        val plainList = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to listOf(true)))
        assertFalse(plainList.resolved)
        assertEquals(plainList.rawType, plainList.rawValue)

        val plainMap = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to mapOf("x" to 1)))
        assertFalse(plainMap.resolved)
        assertEquals(plainMap.rawType, plainMap.rawValue)
        assertFalse(plainMap.rawValue.contains("x"))
    }

    @Test
    fun realServerShapeWithoutIsUserIntegralIgnoredKeysResolveTrue() {
        val fields = mapOf(
            "userIntegral" to false,
            "hzIsUserIntegral" to false,
            "hzMinUsageCount" to 3,
            "integralTotal" to 40,
            "minUsageCount" to 10
        )
        val r = PointsLogic.resolveIsUserIntegralFields(fields)
        assertFalse(r.hasField)
        assertEquals("absent", r.rawType)
        assertTrue(r.resolved)
    }

    @Test
    fun initialDeductModeMapsFromResolvedFieldsForMissingNullExplicitFalseAndExplicitTrue() {
        val missing = PointsLogic.resolveIsUserIntegralFields(mapOf("integralTotal" to 40)).resolved
        assertEquals(
            PointsDeductMode.DEFAULT_OFF,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 40, isUserIntegral = missing)
        )
        val jsonNull = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to null)).resolved
        assertEquals(
            PointsDeductMode.DEFAULT_OFF,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 1059, isUserIntegral = jsonNull)
        )
        val explicitFalse = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to false)).resolved
        assertEquals(
            PointsDeductMode.GATE_ONLY,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 40, isUserIntegral = explicitFalse)
        )
        val explicitTrue = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to true)).resolved
        assertEquals(
            PointsDeductMode.DEFAULT_OFF,
            PointsLogic.initialDeductMode(loggedIn = true, ruleOk = true, integralTotal = 40, isUserIntegral = explicitTrue)
        )
    }

    @Test
    fun limitRuleFieldsSnapshotNormalizesJsonNullAndKeepsStringNullAsString() {
        assertNull(limitRuleFields(null))
        assertEquals(emptyMap<String, Any?>(), limitRuleFields(JSONObject()))

        // put(k, null) 会删除键（org.json 陷阱）：结果与键缺失一致，不能当成 JSON null
        val putNull = JSONObject().put("integralTotal", 40).apply { put("isUserIntegral", null) }
        val putNullSnapshot = limitRuleFields(putNull)!!
        assertFalse(putNullSnapshot.containsKey("isUserIntegral"))
        assertEquals("absent", PointsLogic.resolveIsUserIntegralFields(putNullSnapshot).rawType)

        // JSONObject.NULL 与 JSON 文本 {"isUserIntegral":null} 均为 JSON null → 快照归一为 Kotlin null
        val jsonNullSnapshots = listOf(
            limitRuleFields(JSONObject().put("isUserIntegral", JSONObject.NULL))!!,
            limitRuleFields(JSONObject("{\"isUserIntegral\":null}"))!!
        )
        jsonNullSnapshots.forEach { snap ->
            assertTrue(snap.containsKey("isUserIntegral"))
            assertNull(snap["isUserIntegral"])
            val r = PointsLogic.resolveIsUserIntegralFields(snap)
            assertEquals("null", r.rawType)
            assertEquals("null", r.rawValue)
            assertTrue(r.resolved)
        }
        // 同一 JSON 文本形状下 JSON null 与字符串 "null" 必须区分
        val strNullSnap = limitRuleFields(JSONObject("{\"isUserIntegral\":\"null\"}"))!!
        assertEquals("null", strNullSnap["isUserIntegral"])
        val strNullResolved = PointsLogic.resolveIsUserIntegralFields(strNullSnap)
        assertEquals("String", strNullResolved.rawType)
        assertEquals("null", strNullResolved.rawValue)
        assertFalse(strNullResolved.isNull)
        assertFalse(strNullResolved.resolved)

        // 布尔/字符串/数字/嵌套对象/数组 经快照后走同一纯函数
        assertTrue(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":true}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":false}"))!!).resolved)
        assertTrue(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":\"TRUE\"}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":\" true \"}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":1}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":0}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":1.0}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":{\"nested\":true}}"))!!).resolved)
        assertFalse(PointsLogic.resolveIsUserIntegralFields(limitRuleFields(JSONObject("{\"isUserIntegral\":[true]}"))!!).resolved)

        // dataKeys 不依赖键序（Vaadin android-json 的 JSONObject 为 HashMap 键序）
        val keysSnap = limitRuleFields(JSONObject("{\"token\":\"T\",\"isUserIntegral\":false,\"phone\":\"P\"}"))!!
        assertEquals(setOf("token", "isUserIntegral", "phone"), keysSnap.keys)
    }

    @Test
    fun limitRuleDiagBuilderDerivesFlagFromSingleSnapshot() {
        val noData = PointsLogic.limitRuleDiag("1.152.0", 0, "成功", null)
        assertFalse(noData.dataIsObject)
        assertEquals(emptyList<String>(), noData.dataKeys)
        assertFalse(noData.flagHas)
        assertFalse(noData.flagNull)
        assertEquals("no-data", noData.flagRawType)
        assertEquals("", noData.flagRawValue)
        assertEquals("", noData.integralTotalRaw)
        assertEquals("", noData.minUsageCountRaw)
        assertTrue(noData.resolvedIsUserIntegral)

        val jsonNull = PointsLogic.limitRuleDiag(
            "1.152.0", 0, "成功",
            mapOf("isUserIntegral" to null, "integralTotal" to 40, "minUsageCount" to 10)
        )
        assertTrue(jsonNull.dataIsObject)
        assertEquals(setOf("isUserIntegral", "integralTotal", "minUsageCount"), jsonNull.dataKeys.toSet())
        assertTrue(jsonNull.flagHas)
        assertTrue(jsonNull.flagNull)
        assertEquals("null", jsonNull.flagRawType)
        assertEquals("null", jsonNull.flagRawValue)
        assertEquals("40", jsonNull.integralTotalRaw)
        assertEquals("10", jsonNull.minUsageCountRaw)
        assertTrue(jsonNull.resolvedIsUserIntegral)

        val strNull = PointsLogic.limitRuleDiag("1.152.0", 0, "成功", mapOf("isUserIntegral" to "null"))
        assertTrue(strNull.flagHas)
        assertFalse(strNull.flagNull)
        assertEquals("String", strNull.flagRawType)
        assertEquals("null", strNull.flagRawValue)
        assertFalse(strNull.resolvedIsUserIntegral)

        val absent = PointsLogic.limitRuleDiag("1.152.0", 0, "成功", mapOf("userIntegral" to false, "integralTotal" to 40))
        assertFalse(absent.flagHas)
        assertFalse(absent.flagNull)
        assertEquals("absent", absent.flagRawType)
        assertEquals("", absent.flagRawValue)
        assertTrue(absent.resolvedIsUserIntegral)
    }

    @Test
    fun diagLinesDistinguishJsonNullFromStringNull() {
        val jsonNullLine = PointsLogic.limitRuleDiagLine(
            PointsLogic.limitRuleDiag(
                "1.152.0", 0, "成功",
                mapOf("isUserIntegral" to null, "integralTotal" to 40, "minUsageCount" to 10)
            )
        )
        assertTrue(jsonNullLine.contains("flag.has=true flag.null=true flag.type=null flag.value=null"))
        assertTrue(jsonNullLine.endsWith("resolved=true"))

        val strNullLine = PointsLogic.limitRuleDiagLine(
            PointsLogic.limitRuleDiag(
                "1.152.0", 0, "成功",
                mapOf("isUserIntegral" to "null", "integralTotal" to 40, "minUsageCount" to 10)
            )
        )
        assertTrue(strNullLine.contains("flag.has=true flag.null=false flag.type=String flag.value=null"))
        assertTrue(strNullLine.endsWith("resolved=false"))
    }

    @Test
    fun singleLineFoldsOnlyLineBreakAndTabRunsWithoutTrimmingSpaces() {
        assertEquals("a b", PointsLogic.singleLine("a\r\nb"))
        assertEquals("a b", PointsLogic.singleLine("a\nb"))
        assertEquals("a b", PointsLogic.singleLine("a\rb"))
        assertEquals("a b", PointsLogic.singleLine("a\tb"))
        assertEquals("a   b", PointsLogic.singleLine("a\r\n\r\n\t \t\nb"))
        assertEquals("a  b", PointsLogic.singleLine("a  b"))
        assertEquals(" a ", PointsLogic.singleLine(" a "))
        assertEquals("", PointsLogic.singleLine(""))
    }

    @Test
    fun diagRawValueTruncatesAtLimitWithEllipsisForStrings() {
        val max = PointsLogic.DIAG_RAW_VALUE_MAX_LEN
        val under = "y".repeat(max - 1)
        assertEquals(under, PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to under)).rawValue)
        val exactly = "x".repeat(max)
        assertEquals(exactly, PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to exactly)).rawValue)
        val over = "z".repeat(max + 1)
        val rOver = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to over))
        assertEquals(max, rOver.rawValue.length)
        assertEquals("z".repeat(max - 1) + "…", rOver.rawValue)

        // 含换行/tab 的超长原始值先折叠再截断：单行且有界
        val foldedLong = "ab\r\n\t".repeat(max)
        val rFolded = PointsLogic.resolveIsUserIntegralFields(mapOf("isUserIntegral" to foldedLong))
        assertEquals(max, rFolded.rawValue.length)
        assertTrue(rFolded.rawValue.endsWith("…"))
        assertFalse(rFolded.rawValue.contains("\n"))
        assertFalse(rFolded.rawValue.contains("\r"))
        assertFalse(rFolded.rawValue.contains("\t"))
        assertTrue(rFolded.rawValue.startsWith("ab ab ab"))
    }

    @Test
    fun integralTotalAndMinUsageCountRawUseSameTypeFallbackAndLimit() {
        val max = PointsLogic.DIAG_RAW_VALUE_MAX_LEN
        val nested = JSONObject().put("secret", "NESTED_SENTINEL")
        val longStr = "L".repeat(max + 10)
        val d = PointsLogic.limitRuleDiag(
            "1.152.0", 0, "成功",
            mapOf("isUserIntegral" to true, "integralTotal" to nested, "minUsageCount" to longStr)
        )
        assertEquals("JSONObject", d.integralTotalRaw)
        assertEquals(max, d.minUsageCountRaw.length)
        assertTrue(d.minUsageCountRaw.endsWith("…"))
        val line = PointsLogic.limitRuleDiagLine(d)
        assertFalse(line.contains("NESTED_SENTINEL"))
        assertTrue(line.contains("integralTotal=JSONObject"))

        // 短数字/短字符串保持原样；JSON null 与缺失仍为 ""
        val shortD = PointsLogic.limitRuleDiag(
            "1.152.0", 0, "成功",
            mapOf("integralTotal" to 40, "minUsageCount" to "10")
        )
        assertEquals("40", shortD.integralTotalRaw)
        assertEquals("10", shortD.minUsageCountRaw)
        val nullD = PointsLogic.limitRuleDiag(
            "1.152.0", 0, "成功",
            mapOf("integralTotal" to null, "minUsageCount" to JSONObject().put("a", 1))
        )
        assertEquals("", nullD.integralTotalRaw)
        assertEquals("JSONObject", nullD.minUsageCountRaw)
    }

    @Test
    fun longMsgIsTruncatedToBoundInBothDiagnosticLinesAndStaysSingleLine() {
        val max = PointsLogic.DIAG_MSG_MAX_LEN
        val exactly = "m".repeat(max)
        val base = PointsLogic.LimitRuleDiag(
            versionName = "1.152.0",
            code = 0,
            msg = exactly,
            dataIsObject = false,
            dataKeys = emptyList(),
            flagHas = false,
            flagNull = false,
            flagRawType = "no-data",
            flagRawValue = "",
            integralTotalRaw = "",
            minUsageCountRaw = "",
            resolvedIsUserIntegral = true
        )
        val exactLine = PointsLogic.limitRuleDiagLine(base)
        assertTrue(exactLine.contains("msg=$exactly "))
        assertFalse(exactLine.contains("…"))

        val overLong = "a".repeat(30) + "\r\n\t" + "b".repeat(max + 30)
        val overLine = PointsLogic.limitRuleDiagLine(base.copy(msg = overLong))
        val msgPart = overLine.substringAfter("msg=").substringBefore(" dataObj=")
        assertEquals(max, msgPart.length)
        assertTrue(msgPart.endsWith("…"))
        assertTrue(msgPart.startsWith("a".repeat(30) + " b"))
        assertFalse(msgPart.contains("\n") || msgPart.contains("\r") || msgPart.contains("\t"))
        assertFalse(overLine.contains("\n") || overLine.contains("\r") || overLine.contains("\t"))

        val risk = PointsLogic.riskDiagLine(
            PointsLogic.RiskDiag(code = 0, msg = overLong, dataRawType = "Boolean", dataRawValue = "false", parsedOk = true, parsedValue = false)
        )
        val riskMsg = risk.substringAfter("msg=").substringBefore(" data.type=")
        assertEquals(max, riskMsg.length)
        assertTrue(riskMsg.endsWith("…"))
        assertFalse(risk.contains("\n") || risk.contains("\r") || risk.contains("\t"))

        val riskLongValue = PointsLogic.riskDiagLine(
            PointsLogic.RiskDiag(code = 0, msg = "ok", dataRawType = "String", dataRawValue = "V".repeat(300), parsedOk = false, parsedValue = null)
        )
        val valuePart = riskLongValue.substringAfter("data.value=").substringBefore(" parsed.ok=")
        assertEquals(PointsLogic.DIAG_RAW_VALUE_MAX_LEN, valuePart.length)
        assertTrue(valuePart.endsWith("…"))
    }

    @Test
    fun diagnosticLineNeverLeaksSensitiveValuesButKeepsWholeTopLevelKeyNames() {
        val fields = mapOf(
            "isUserIntegral" to true,
            "token" to "TOK_SENTINEL_9f3a",
            "sn" to "SN_SENTINEL_7c21",
            "phone" to "PHONE_SENTINEL_55aa",
            "note\nkey\tx" to "NEWLINE_SENTINEL_11"
        )
        val line = PointsLogic.limitRuleDiagLine(PointsLogic.limitRuleDiag("1.152.0", 0, "成功", fields))
        assertFalse(line.contains("TOK_SENTINEL_9f3a"))
        assertFalse(line.contains("SN_SENTINEL_7c21"))
        assertFalse(line.contains("PHONE_SENTINEL_55aa"))
        assertFalse(line.contains("NEWLINE_SENTINEL_11"))
        assertTrue(line.contains("dataKeys=["))
        assertTrue(line.contains("token"))
        assertTrue(line.contains("sn"))
        assertTrue(line.contains("phone"))
        assertTrue(line.contains("note key x"))
        assertFalse(line.contains("\n") || line.contains("\r") || line.contains("\t"))
    }

    @Test
    fun qiekjLimitRuleOverStubbedHttpParsesIsUserIntegralFromSingleSource() = runTest {
        val ds = QiekjPointsDataSource({ "TOK_UNIT" })
        val client = ds.sharedClientForTest()
        val interceptorField: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val originalInterceptors = interceptorField.get(client.httpClient)
        val bodies = ArrayDeque<String>()
        val stubInterceptor = Interceptor { chain ->
            val req = chain.request()
            val body = bodies.removeFirstOrNull() ?: "{\"code\":500,\"msg\":\"unexpected\"}"
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        try {
            interceptorField.set(client.httpClient, listOf(stubInterceptor))

            // 键缺失（真实服务端形状含 userIntegral=false 也不得生效）→ true，且 optInt 语义保持
            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"userIntegral\":false,\"hzIsUserIntegral\":false,\"integralTotal\":40,\"minUsageCount\":10}}")
            val missing = ds.limitRule("TOK_UNIT")
            assertTrue(missing.ok)
            assertEquals(true, missing.value!!.isUserIntegral)
            assertEquals(40, missing.value!!.integralTotal)
            assertEquals(10, missing.value!!.minUsageCount)

            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"isUserIntegral\":false,\"integralTotal\":40,\"minUsageCount\":10}}")
            assertEquals(false, ds.limitRule("TOK_UNIT").value!!.isUserIntegral)

            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"isUserIntegral\":null,\"integralTotal\":40,\"minUsageCount\":10}}")
            assertEquals(true, ds.limitRule("TOK_UNIT").value!!.isUserIntegral)

            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"isUserIntegral\":\"TRUE\",\"integralTotal\":40,\"minUsageCount\":10}}")
            assertEquals(true, ds.limitRule("TOK_UNIT").value!!.isUserIntegral)

            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"isUserIntegral\":{\"nested\":true},\"integralTotal\":40,\"minUsageCount\":10}}")
            assertEquals(false, ds.limitRule("TOK_UNIT").value!!.isUserIntegral)

            bodies.add("{\"code\":0,\"msg\":\"ok\",\"data\":{\"isUserIntegral\":\"true\",\"integralTotal\":40,\"minUsageCount\":10}}")
            assertEquals(true, ds.limitRule("TOK_UNIT").value!!.isUserIntegral)

            // data 为空 / code 非 0 保持既有文案
            bodies.add("{\"code\":0,\"msg\":\"ok\"}")
            val noData = ds.limitRule("TOK_UNIT")
            assertFalse(noData.ok)
            assertEquals("抵扣规则数据为空", noData.msg)
            bodies.add("{\"code\":1001,\"msg\":\"规则服务异常\"}")
            val bad = ds.limitRule("TOK_UNIT")
            assertFalse(bad.ok)
            assertEquals("规则服务异常", bad.msg)
        } finally {
            interceptorField.set(client.httpClient, originalInterceptors)
        }
    }
}
