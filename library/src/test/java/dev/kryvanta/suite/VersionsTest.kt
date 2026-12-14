package dev.kryvanta.suite

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun numericPartsCompareAsNumbers() = assertTrue(Versions.isNewer("0.1.10", "0.1.9"))
    @Test fun leadingVIsIgnored() = assertFalse(Versions.isNewer("v0.3.18", "0.3.18"))
    @Test fun leadingUppercaseVIsIgnored() = assertTrue(Versions.isNewer("V0.3.19", "v0.3.18"))
    @Test fun shorterButHigherIsNewer() = assertTrue(Versions.isNewer("0.4", "0.3.99"))
    @Test fun suffixAfterDigitsIsIgnored() = assertTrue(Versions.isNewer("1.0.0-beta", "0.9"))
    @Test fun stableIsNewerThanPrerelease() = assertTrue(Versions.isNewer("1.0.0", "1.0.0-beta"))
    @Test fun prereleaseIsNotNewerThanStable() = assertFalse(Versions.isNewer("1.0.0-beta", "1.0.0"))
    @Test fun missingPartsCountAsZero() = assertFalse(Versions.isNewer("0.2", "0.2.0"))
}
