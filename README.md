# TOMA

The Tom chat prototype, ported from the web page at <https://tomdev920.github.io/tom-chat/>
to a native Android app in Kotlin. No web view, no CDN: the clips, the stills, the Cairo
font and the artwork all ship inside the APK. Only the reply call touches the network.

## Build

```
./gradlew assembleDebug
```

The workflow in `.github/workflows/build.yml` builds the debug APK, installs it on an
emulator at 390x844 dp / 3x, captures every screen, screenshots the live page at the same
viewport, and reports the mean absolute difference per screen in `shots/compare.md`.

## Layout

`app/src/main/java/com/tomdev920/toma`

| file | what |
| --- | --- |
| `Core.kt` | colours, Cairo weights, the page's gradients/shadows as drawables |
| `CharView.kt` | the character: animated clip or still, placed with the page's frame fractions |
| `Screens.kt` | home, chat and no-internet screens, built to the CSS values |
| `MainActivity.kt` | state machine (sleepy / wave / work), Gemini call, thread persistence |

## The character

The three clips are VP9 with alpha. Android's platform decoders drop the alpha plane for
VP9, so they are shipped as animated WebP (ImageDecoder + AnimatedImageDrawable, API 28+),
cropped to the figure's alpha bounding box. Each clip keeps the page's fit values
(centre, height and bottom gap as fractions of its 576x1008 frame), so the figure lands at
the same size and centre as on the page; `CharView` puts the crop back into frame space.
