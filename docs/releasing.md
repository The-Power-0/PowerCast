# PowerCast releases

PowerCast uses SemVer and a monotonically increasing Android versionCode.
Official builds use a persistent dedicated PowerCast signing certificate,
and the release workflow checks its SHA-256 fingerprint.

1. Run the JVM tests and wait for a successful Android build.
2. Complete the Fire TV smoke tests in [TESTING.md](TESTING.md), or explicitly
   disclose any pending hardware validation in prerelease notes.
3. Update app/build.gradle.kts versionName and versionCode, CHANGELOG.md,
   RELEASE_NOTES.md, README.md and the corresponding Fastlane changelog.
4. Ensure the repository's encrypted Actions secret PC_RELEASE_SIGNING is
   configured with a JSON object containing base64 keystore, password, alias
   and (if different) key_password. Never commit or expose signing material.
5. Dispatch **Publish signed PowerCast release** from main with the exact
   versionName, or push a matching v-prefixed tag.
6. Confirm the signed APK, SHA256SUMS and prerelease flag on GitHub Releases.

The workflow refuses to replace an existing release or move an existing tag.
Debug APKs are not official releases and may require uninstalling before installing an official release. Keep a secure private backup of the release key.
