package com.frostysys

import com.frostysys.util.RnaWebSecurityPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RnaWebSecurityPolicyTest {

    @Test
    fun allowsHttpAndHttpsAndPrivateLanDashboards() {
        assertTrue(RnaWebSecurityPolicy.isAllowedWebNavigation("https://github.com/frosty-sys/rnatv"))
        assertTrue(RnaWebSecurityPolicy.isAllowedWebNavigation("http://192.168.1.50:8123/lovelace"))
        assertTrue(RnaWebSecurityPolicy.isAllowedWebNavigation("http://10.0.0.5:3000"))
        assertTrue(RnaWebSecurityPolicy.isAllowedWebNavigation("https://frosty-sys.github.io/rnatv/"))
    }

    @Test
    fun blocksDangerousSchemes() {
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation(""))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("file:///etc/passwd"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("FILE:///data/user/0/com.frostysys.rnatv/shared_prefs/x.xml"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("content://com.frostysys.rnatv.fileprovider/rna_updates/a.apk"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("javascript:alert(1)"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("data:text/html,<script>alert(1)</script>"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("vbscript:msgbox(1)"))
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation("blob:https://example.com/1234"))
    }

    @Test
    fun virtualOriginBlockedUnlessExplicitlyAllowed() {
        val virtualUrl = "https://appassets.rnatv.local/bundles/demo/index.html"
        assertFalse(RnaWebSecurityPolicy.isAllowedWebNavigation(virtualUrl, allowVirtualOrigin = false))
        assertTrue(RnaWebSecurityPolicy.isAllowedWebNavigation(virtualUrl, allowVirtualOrigin = true))
    }
}
