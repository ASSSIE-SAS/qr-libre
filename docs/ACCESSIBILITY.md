# Accessibility

QR Libre is used at the counter, often one-handed and in a hurry. Accessibility is
part of the product contract, not a polish pass: every interactive control must be
reachable, named for TalkBack, and large enough to hit without looking.

## Touch targets

| Control | Minimum size |
| --- | --- |
| Settings, back, clear history, hide balance, delete QR | 48 × 48 dp |
| Settings rows, app rows, device rows | 56 dp tall |
| QR actions and primary buttons | 48–52 dp tall |
| Bottom navigation items | 56 × 48 dp |

Icon buttons keep a 48dp box even when the icon is 20–24dp, so the touch area is
never the size of the glyph.

## TalkBack

- **Icon-only controls are named.** The gear, back arrow, trash (clear history),
  eye (hide balance), and QR delete button each set a `contentDescription` from a
  string resource. Nothing is announced as "unlabeled button".
- **Decorative icons are silent.** Icons inside labeled buttons, chevrons, app
  icons next to their label, and the QR illustration use `contentDescription = null`,
  so TalkBack reads the label once instead of repeating it.
- **Toggles are a single target.** In Settings, the whole row is the switch
  (`Modifier.toggleable` with `Role.Switch`); the `Switch` itself is visual only
  (`onCheckedChange = null`). TalkBack announces one item with its checked state,
  not a row plus a second switch. The Apps screen follows the same rule.
- **List rows announce their action.** History rows add an `onClickLabel`
  ("Abrir el aviso completo") and expose app, time, and preview as one row.
- **The hero reads as one sentence.** The day total sets a single
  `clearAndSetSemantics` summary (status, amount, payment count, apps) instead of
  letting TalkBack read each fragment.

## Contrast

`ContrastTest` pins the real light palette to WCAG 2.1 normal-text contrast
(≥ 4.5:1) with the same math the platform uses. The pinned pairs:

- `Text` and `Muted` on `Page`, `Card`, and `Elevated`.
- `OnLime` on `Lime` (primary button and badge).
- `OnLime` on `LimeSoft` (QR empty-state illustration).
- `DangerText` and `Green` on every surface.
- `CodeText` on every surface.
- `HeroInk` on `HeroSurface`.
- `onError` on `error`, and `onErrorContainer` on `errorContainer`.

Changing a color in `Theme.kt` without updating these pairs fails
`./gradlew testDebugUnitTest`.

## Color is never the only signal

Credits, debits, and marketing notices differ by label and icon, not just by
tint. The selected tab carries a lime wash *and* a distinct icon; an error is
worded, not only red.

## Text scaling and layout

Type uses `sp` through `MaterialTheme.typography`, so the system font scale
applies. Screen bodies scroll vertically, and long labels ellipsize instead of
overflowing. Strings ship in Spanish, English, and Chinese.

## Manual check

1. Enable TalkBack and walk Inicio → QR → Historial → Ajustes.
2. Confirm each icon-only control announces a name and each toggle announces its
   state exactly once.
3. Set the system font scale to 200% and confirm no action is clipped.
4. Run `./gradlew testDebugUnitTest` (includes `ContrastTest`).
