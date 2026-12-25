package blbl.cat3399.omni

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OmniProviderRegistryTest {
    @Test
    fun trimMemory_doesNotLazilyInstantiateProvidersOrLoadGoCore() {
        OmniProviderRegistry.trimMemory(80)
        assertFalse(OmniProviderRegistry.isInitialized("hongguo"))
        assertFalse(OmniProviderRegistry.isInitialized("douyin"))
        assertFalse(OmniProviderRegistry.isInitialized("youtube"))
        assertFalse(OmniCoreManager.isLoaded())
    }

    @Test
    fun normalizeMode_trimsAndLowercases() {
        assertEquals("youtube", OmniProviderRegistry.normalizeMode("  YouTube "))
        assertEquals("hongguo", OmniProviderRegistry.normalizeMode("HONGGUO"))
        assertEquals("douyin", OmniProviderRegistry.normalizeMode("DouYin"))
    }
}
