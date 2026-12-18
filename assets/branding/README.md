# QR Libre identity

Approved on 2026-12-07. Keep the rounded geometry, proportions, and colors:
lime `#C8FF00` and black `#000000`.

`logo.png` preserves the approved wordmark typography as pixels, without
depending on locally installed fonts. Do not typeset a replacement.
`icon.svg` is the corresponding text-free icon for web and design use.

Both Android editions share `android/app/src/main/res/drawable/ic_launcher_foreground.xml`
and its monochrome counterpart. Android controls the outer launcher mask and
the tint when the user enables themed icons; the ordinary icon uses the
approved lime and black. App labels use the launcher's font, not the wordmark.

This asset update does not change the app version or publish an APK release.

`by-asssie.svg` is the editable source of the `by ASSSIE` lockup. Android
uses `res/drawable-xxhdpi/splash_branding_by_asssie.png` for the system
splash and `res/drawable-xxhdpi/by_asssie_mono.png` (tinted with the theme
text colour) for the onboarding and settings footer.
