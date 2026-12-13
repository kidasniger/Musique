package com.example

import org.junit.Ignore
import org.junit.Test

/**
 * Robolectric framework jar download is unavailable in offline build containers;
 * core logic tests run via ExampleUnitTest on the JVM.
 */
@Ignore("Offline sandbox cannot fetch Robolectric android-all artifact")
class ExampleRobolectricTest {
    @Test
    fun placeholder() = Unit
}
