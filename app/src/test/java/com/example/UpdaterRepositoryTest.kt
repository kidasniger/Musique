package com.example

import com.example.updater.GitHubReleaseAssetDto
import com.example.updater.GitHubReleaseDto
import com.example.updater.UpdateReleaseSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdaterRepositoryTest {

    @Test
    fun parseBuildNumber_handlesStrictBuildPrefixOnly() {
        assertEquals(12, UpdateReleaseSelector.parseBuildNumber("build-12"))
        assertEquals(1, UpdateReleaseSelector.parseBuildNumber(" build-1 "))
        assertNull(UpdateReleaseSelector.parseBuildNumber("v1.0.12"))
        assertNull(UpdateReleaseSelector.parseBuildNumber("build-abc"))
        assertNull(UpdateReleaseSelector.parseBuildNumber("build-"))
    }

    @Test
    fun selectLatestApkRelease_ordersNumericallySoBuild10BeatsBuild9() {
        val releases = listOf(
            GitHubReleaseDto(
                tagName = "build-9",
                draft = false,
                prerelease = false,
                assets = listOf(
                    GitHubReleaseAssetDto(
                        name = "MusicPro.apk",
                        browserDownloadUrl = "https://example.invalid/build-9/MusicPro.apk",
                        size = 10_000_000L
                    )
                )
            ),
            GitHubReleaseDto(
                tagName = "build-10",
                draft = false,
                prerelease = true,
                assets = listOf(
                    GitHubReleaseAssetDto(
                        name = "MusicPro.apk",
                        browserDownloadUrl = "https://example.invalid/build-10/MusicPro.apk",
                        size = 10_500_000L
                    )
                )
            ),
            GitHubReleaseDto(
                tagName = "build-2",
                draft = false,
                prerelease = false,
                assets = listOf(
                    GitHubReleaseAssetDto(
                        name = "MusicPro.apk",
                        browserDownloadUrl = "https://example.invalid/build-2/MusicPro.apk",
                        size = 9_500_000L
                    )
                )
            )
        )

        val selected = UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode = 9)
        assertNotNull(selected)
        assertEquals(10, selected?.buildNumber)
        assertEquals("https://example.invalid/build-10/MusicPro.apk", selected?.apkDownloadUrl)
    }

    @Test
    fun selectLatestApkRelease_ignoresDraftsAndNonBuildTags() {
        val releases = listOf(
            GitHubReleaseDto(
                tagName = "build-99",
                draft = true,
                assets = listOf(
                    GitHubReleaseAssetDto("MusicPro.apk", "https://example.invalid/draft.apk", 100L)
                )
            ),
            GitHubReleaseDto(
                tagName = "v9.9.9",
                draft = false,
                assets = listOf(
                    GitHubReleaseAssetDto("MusicPro.apk", "https://example.invalid/v999.apk", 100L)
                )
            ),
            GitHubReleaseDto(
                tagName = "build-5",
                draft = false,
                assets = listOf(
                    GitHubReleaseAssetDto("MusicPro.apk", "https://example.invalid/build-5/MusicPro.apk", 100L)
                )
            )
        )

        val selected = UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode = 1)
        assertNotNull(selected)
        assertEquals(5, selected?.buildNumber)
    }

    @Test
    fun selectLatestApkRelease_returnsNullWhenCurrentVersionIsEqualOrNewer() {
        val releases = listOf(
            GitHubReleaseDto(
                tagName = "build-5",
                draft = false,
                assets = listOf(
                    GitHubReleaseAssetDto("MusicPro.apk", "https://example.invalid/build-5/MusicPro.apk", 100L)
                )
            )
        )

        assertNull(UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode = 5))
        assertNull(UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode = 6))
    }

    @Test
    fun selectLatestApkRelease_returnsNullWhenNoApkAssetPresent() {
        val releases = listOf(
            GitHubReleaseDto(
                tagName = "build-12",
                draft = false,
                assets = listOf(
                    GitHubReleaseAssetDto("checksums.txt", "https://example.invalid/checksums.txt", 120L),
                    GitHubReleaseAssetDto("MusicPro.apk", "", 100L)
                )
            )
        )

        assertNull(UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode = 1))
    }
}
