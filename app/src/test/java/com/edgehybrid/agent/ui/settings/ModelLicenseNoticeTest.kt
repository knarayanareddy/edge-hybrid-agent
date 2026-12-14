package com.edgehybrid.agent.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelLicenseNoticeTest {

    @Test
    fun `gemma 4 is apache-2`() {
        assertTrue(modelLicenseNotice("Gemma 4 E2B").contains("Apache License 2.0"))
        assertTrue(modelLicenseNotice("gemma4-12b-it-int4").contains("Apache License 2.0"))
    }

    @Test
    fun `gemma 3 family carries the gemma terms of use`() {
        listOf(
            "Gemma 3 1B",
            "gemma3-1b-it-int4.litertlm",
            "Gemma 3n E2B",
            "FunctionGemma 270M",
            "TranslateGemma 4B",
        ).forEach { name ->
            assertTrue(
                "$name should show the Gemma Terms of Use",
                modelLicenseNotice(name).contains("Gemma Terms of Use"),
            )
        }
    }

    @Test
    fun `unknown models do not inherit permissive terms`() {
        val notice = modelLicenseNotice("my-private-finetune.litertlm")
        assertFalse(notice.contains("Apache"))
        assertFalse(notice.contains("Gemma Terms"))
        assertTrue(notice.contains("Review the model's own license"))
    }
}
