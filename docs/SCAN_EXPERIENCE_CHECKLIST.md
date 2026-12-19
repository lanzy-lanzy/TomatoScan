# Scan experience checks on an Android device

- Capture a portrait and landscape image. Tap the leaf to meter focus and exposure, then check that the framed leaf and its edges are retained in the preview. Open the gallery, select a large image, and verify the review and analysis screens remain responsive.
- Reject camera permission and try an unreadable gallery URI. The app should recover without producing a prediction. Back out while a photo is preparing and verify that the abandoned photo is not analyzed.
- Test a fresh offline scan, a saved/cached result, and an uncertain or failed scan. A fresh score is labeled on-device model confidence; a cached result without a local score should not show 0%. Confidence should not be shown as disease severity or measured accuracy.
- If Gemini and the local model disagree, check the warning and absence of treatment advice in the live result view. Test the existing history separately; this branch does not change its confidence storage.
- With an installed Android offline voice, play and stop the summary. Compare the healthy, uncertain, and possible-match scripts. Check the no-offline-voice state. The installed Android voice determines pronunciation and how much variation is audible.
- The bundled model is unchanged. Use known phone photos and run the full Android build before distributing an APK.
