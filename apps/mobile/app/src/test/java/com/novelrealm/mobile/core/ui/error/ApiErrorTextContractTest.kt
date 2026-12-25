package com.novelrealm.mobile.core.ui.error

import com.novelrealm.mobile.core.designsystem.text.UiText
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

private val adminCodes = setOf(
    "ADMIN_ONLY",
    "ADMIN_PROTECTED",
    "CASE_NOT_OPEN",
    "MOVE_NOT_ALLOWED",
    "MESSAGE_NOT_SHOWN",
    "ACTION_NOT_UNDOABLE",
    "IMPORT_QUEUE_FULL",
    "IMPORT_QUEUED",
    "FULL_SYNC_STARTED",
    "WORK_MERGE_SAME_WORK",
    "WORK_ABSORBED",
    "WORK_MERGE_TWO_SOURCES",
)

class ApiErrorTextContractTest {
    private val contract = Json.parseToJsonElement(File("../../api/openapi.json").readText()).jsonObject
    private val memberCodes = contract.getValue("components").jsonObject.getValue("schemas").jsonObject
        .getValue("ErrorResponse").jsonObject.getValue("properties").jsonObject.getValue("code").jsonObject
        .getValue("x-error-codes").jsonObject - adminCodes

    @Test
    fun everyMemberCodeHasWordingInBothLanguages() {
        assertEquals(memberCodes.keys, apiErrors.keys)

        val keys = memberCodes.keys.map { "error_api_" + it.lowercase() }.toSet()
        assertEquals(keys, resourceNames("values"))
        assertEquals(keys, resourceNames("values-fr"))
    }

    @Test
    fun everyMessageTakesItsArgumentsInContractOrder() {
        memberCodes.forEach { (code, entry) ->
            val names = entry.jsonObject.getValue("args").jsonArray.map { it.jsonPrimitive.content }
            val pairs = names.mapIndexed { index, name -> name to (index + 1).toString() }
            val text = requireNotNull(apiErrors.getValue(code)(pairs.reversed().toMap())) { code }
            val args = when (text) {
                is UiText.Resource -> text.args
                is UiText.Plural -> text.args
                is UiText.Raw -> error(code)
            }

            assertEquals(code, pairs.map { it.second }, args.map(Any::toString))
        }
    }

    private fun resourceNames(folder: String): Set<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
        val children = document.documentElement.childNodes

        return (0 until children.length).mapNotNull { index ->
            children.item(index).attributes?.getNamedItem("name")?.nodeValue?.takeIf { it.startsWith("error_api_") }
        }.toSet()
    }
}
