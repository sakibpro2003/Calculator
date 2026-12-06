# ByteCalc

Fast, lightweight calculator suite for Android. Yellow on AMOLED black, 120 Hz, no ads, no tracking.
Engineered by Sakib Prodhan (sakibprodhan2003@gmail.com).

## 🚀 Download APK

- 📦 **[Download ByteCalc.apk (2.3 MB)](https://github.com/sakibpro2003/Calculator/raw/main/release/ByteCalc.apk)**
- 🏷️ **[View v1.0.0 Release Tag](https://github.com/sakibpro2003/Calculator/releases/tag/v1.0.0)**

## Build

1. Install **Android Studio Ladybug (2024.2.1) or newer** (needed for Android Gradle Plugin 8.7 / SDK 35).
2. File > Open > choose this `ByteCalc` folder. Let Gradle sync (first sync downloads libraries, needs internet).
   If Android Studio offers to install SDK 35 or update Gradle/AGP, accept.
3. Plug in your phone (USB debugging on) and press Run, or Build > Build APK(s).
   For a small release APK: Build > Generate Signed App Bundle / APK (a debug-signed release build also works:
   `./gradlew assembleRelease`, output in app/build/outputs/apk/release/).

Min Android 10 (API 29). Package: `com.bytecalc.app`.

## Two editions (build variants)

Open **Build > Select Build Variant** in Android Studio and pick:

| Variant | Permissions | Differences |
|---|---|---|
| `fullDebug` / `fullRelease` | Internet (currency rates), display over other apps, foreground service, notifications (floating bubble) | Live currency rates, floating calculator bubble |
| `liteDebug` / `liteRelease` | **None at all** | No floating bubble; currency rates are typed in by you (Currency screen). Installs side by side with Full (`com.bytecalc.app.lite`) |

Command line: `./gradlew assembleFullRelease` or `./gradlew assembleLiteRelease`.

## What is inside

| Area | Features |
|---|---|
| Calculator | Basic + scientific, DEG/RAD/GRAD, exact decimal math (0.1+0.2=0.3), live result preview, fractions (a b/c), RPN mode, undo/redo, smart paste (৳1,25,000 / 1.5k / 3 lakh), swipe display to delete, swipe down for history, swipe keypad sideways for more functions, rearrangeable function keys |
| Programmer | HEX/DEC/OCT/BIN side by side, 8/16/32/64-bit, signed/unsigned (two's complement), AND OR XOR NOT NAND NOR, shifts |
| Notepad | Lines like `rent 12000`, labels ignored, `total`, named values |
| Convert | 13 unit categories (incl. data 1000 vs 1024, BD land/weight units), unit math (`5 km + 300 m`), live currency with offline cache |
| Finance | EMI + schedule, simple/compound interest, discount, VAT, profit/loss, split bill, percentages, lakh/crore grouping |
| Math | Equation solver (linear, quadratic, cubic, 2-3 unknowns), matrices, complex numbers, statistics + regression, graphing (pinch/drag/trace), derivative, integral, sum/product, custom functions and variables |
| Engineering | Subnet calculator, Unix time, colour converter, download time, text/hex/binary, CRC/MD5/SHA, IEEE 754, truth tables + visual Karnaugh map (2-6 variables, coloured groups, don't-cares) with Quine-McCluskey minimiser, physical constants, Ohm's law, resistors |
| Everyday | Date calculator, age, time add, CGPA (UGC scale), 60-second mental-math practice |
| History | Search, filter by mode, pin, notes, swipe-delete with undo, auto-delete (30/90 days), 5000-entry cap |
| Extras | Floating calculator bubble, Quick Settings tile, home-screen widget, haptics, settings, About page |

Permissions (Full edition only): INTERNET (currency rates only), display over other apps + foreground service + notifications (floating bubble only). The Lite edition has none.

## Gestures

- Swipe the keypad (or any screen's title bar) **left / right** to switch to the next / previous mode
- Swipe the keypad **up / down** to show / hide the scientific keys (landscape shows them automatically)
- Swipe the display **left / right** to delete a digit, **down** to open history, **long-press** it to paste
- Long-press **C** to clear history (pinned items are kept)
- Settings > Scientific keys order: hold the ≡ handle and drag keys into the order you like

## Smart paste

Long-press the calculator display, tap 📋, or paste into any number box: `৳1,25,000`, `$ 2,000.50`, `1.5k`, `3 lakh` are cleaned up automatically.

## Using the keyboard-free "Type" box

In the calculator tap the keyboard icon to type anything:
`x = 5`, `f(x) = x^2 + 3x`, `f(4)`, `deriv(x^3, x, 2)`, `integ(sin(x), x, 0, pi)`, `sum(k^2, k, 1, 10)`, `log(8, 2)`, `17 mod 5`.
