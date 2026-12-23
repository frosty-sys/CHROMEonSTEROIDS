package com.frostysys

import com.frostysys.ui.tv.RnaAdbAiAssistant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RnaAdbAiAssistantPolicyTest {

    @Test
    fun allowsStrictReadOnlyCommands() {
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("getprop ro.product.model"))
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("cat /proc/meminfo"))
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("cat /proc/cpuinfo"))
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("dumpsys battery"))
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("dumpsys window displays"))
        assertTrue(RnaAdbAiAssistant.isSafeReadOnlyCommand("dumpsys thermalservice"))
    }

    @Test
    fun blocksSensitiveOrTraversalOrShellMetaCommands() {
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("cat /proc/self/environ"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("cat /proc/../etc/passwd"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("dumpsys clipboard"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("dumpsys notification"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("logcat -d"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("settings get secure android_id"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("getprop ro.product.model; rm -rf /"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("getprop ro.product.model\u0000id"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("pm uninstall com.example.app"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand("rm -rf /sdcard/Download"))
        assertFalse(RnaAdbAiAssistant.isSafeReadOnlyCommand(""))
    }
}
