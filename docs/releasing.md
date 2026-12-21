# PowerCast releases

PowerCast uses SemVer and a monotonically increasing Android versionCode.
Development CI builds a universal ARMv7/ARM64 debug APK. An official release
is created only when a version matching tag is pushed to the PowerCast repo
and the persistent release signing secret is configured.

1. Run the JVM tests and wait for a successful Android build.
2. Complete the Fire TV smoke tests in [TESTING.md](TESTING.md).
3. Update app/build.gradle.kts versionName and versionCode, CHANGELOG.md,
   and the corresponding Fastlane changelog.
4. Ensure repository secret PC_RELEASE_SIGNING is configured with the
   persistent keystore JSON described in the [README](../README.md#build).
   Do not commit or expose signing material.
5. Tag the verified commit with v followed by its exact versionName.
6. Confirm the signed APK, SHA256SUMS and prerelease flag on GitHub Releases.

The workflow refuses to replace an existing published release. Debug APKs
are not official releases and may require uninstalling before installing an
officially signed APK. Keep the release key privately backed up.
