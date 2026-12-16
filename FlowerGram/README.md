# FlowerGram Android

An offline Android flower-feed app. The GitHub Actions workflow fetches 150 flower photographs from Wikimedia Commons only when their file metadata declares a reusable CC0, CC BY, CC BY-SA, or public-domain license. It stores attribution and source URLs in flower_credits.json, bundles images into the APK, then builds a debug APK.

Google Images is a discovery/index service, not a blanket license. Every downloaded photo is checked against its source license metadata; Google explains that license details must be reviewed at the hosting site: https://support.google.com/websearch/answer/29508

## Build
GitHub Actions > FlowerGram Android APK > Run workflow. Download the APK from the completed run's Artifacts section.

The APK is unsigned debug output for testing. It is not yet a Play Store release.
