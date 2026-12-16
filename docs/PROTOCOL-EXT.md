# Unified ClientDevBridge protocol extensions

These additions use protocol **1** and preserve the existing method names and result fields in
[PROTOCOL.md](PROTOCOL.md).

## Connection and process identity

The `hello` notification adds `session`, `pid`, `gameDir` and `capabilities`. The capabilities are
`input.native`, `input.modifiers`, `input.chord`, `capture.afterFrame`, `guard.window`, `identity` and
`extensions`. Check these before using the additions on a protocol 1 connection.

`bridge.identity` accepts optional `hashes` (boolean, default false). It returns
`{session, pid, gameDir, java, locale, loader, mcVersion, ready, mods}`. The session comes from
`clientdevbridge.session` and is null when unset. `ready` uses the same readiness check as
`status.loaded`. Java reports the JVM version, and locale reports its default language tag.
`mods` is keyed by mod ID. Each entry contains `version` and `path`, with a null path when the
loader has no standalone origin. With `hashes: true`, a readable regular file under the real
game directory's `mods/` directory also includes its lowercase `sha256`.

Set `clientdevbridge.enabled=true` to open the loopback bridge. All existing
`clientdevbridge.*` settings and the session accept values from the UTF-8 Java properties file
`<gameDir>/clientdevbridge.properties`. JVM system properties take precedence for each setting.

## Input

Screen input goes through Minecraft's mouse and keyboard callbacks. Positional input keeps
the existing `gui` and `pixel` spaces and uses coordinates in `[0, width)` and `[0, height)`.

| Method | Additional parameters and behavior |
| --- | --- |
| `input.mouseMove` | Updates Minecraft's pointer and processes accumulated movement. |
| `input.mouseClick` | Optional `modifiers` and `requireScreen`. |
| `input.mouseDrag` | Optional `modifiers`. Requires an open screen and active window. Stops if the screen changes, releasing the button. |
| `input.scroll` | Optional `modifiers` and `requireScreen`. |
| `input.key` | Optional `modifiers` and `requireScreen`. Native keyboard dispatch supplies a GLFW scancode. A tap releases the key even if the press callback fails. |
| `input.type` | Dispatches Unicode code points through the native keyboard handler. Stops before the next code point if the screen changes and returns `-32001`. |
| `input.chord` | `{keys: ["LEFT_CONTROL", "A"]}`. Accepts a non-empty array of distinct GLFW keyboard names. Presses in array order and releases in reverse order. Uses `GLFW_KEY_3` for the number row. Stops before the next press if the screen changes and returns `-32001`. |

`modifiers` is an integer mask with default 0. Combine Shift (1), Ctrl (2) and Alt (4) by addition.
Synthetic key state is scoped to the input callback. `requireScreen` defaults to false and can
be set to true to reject input when no screen is open. Click, scroll and bound-key behavior in
the world continue to use the existing paths.

## Windows and screenshots

`status.frame` counts completed render passes. `status.window` reports
`{visible, active, iconified, framebuffer: [width, height]}`. Unavailable mouse coordinates
are reported as -1 when the window is minimized or zero-sized.

`screenshot` captures after a rendered frame and encodes the PNG off the render thread. The
result's `guiScale`, `guiWidth`, `guiHeight`, `pixelWidth` and `pixelHeight` describe the capture
frame. `width` and `height` describe the PNG after any requested crop and scale.
`window.resize` restores an iconified window before resizing.

- `-32602` applies to invalid input parameters, including out-of-bounds coordinates, an invalid
  modifier mask, numeric chord codes and duplicate chord keys.
- `-32001` applies when an operation requires a screen, a drag lacks an active window or loses
  its screen, or a screenshot encounters an iconified window or an unusably small framebuffer.

## Companion handlers

Call `BridgeExtensions.register(dispatcher -> dispatcher.register("companion.method", handler))`
from the companion mod. Registrations are applied on dispatcher construction or immediately
when a dispatcher exists. Prefix companion methods with the companion's identifier.

## Prism acceptance

Run Node.js 22 or newer with a dedicated Prism test instance and a disposable world name.
The suite resets the named world. On Windows it uses the installed `prism-agent-launch.exe`
helper by default.

```sh
node scripts/e2e-prism.mjs -d /path/to/PrismData --offline TestPlayer --profile TestAccount manifest.json
```

Omit the account flags to use Prism's default launch behavior. `--offline` takes a player name
and `--profile` takes a Prism account profile. [Prism launcher source](https://github.com/PrismLauncher/PrismLauncher/blob/develop/launcher/Application.cpp)

The JSON manifest supplies `instance` (Prism instance ID), `gameDir`, `loader`,
`mcVersion`, `port`, `session`, `world`, `output` and `mods`. Each mod entry includes `file`
(the exact jar filename), `sha256` and an optional `id`. Every JAR must match a live mod origin
by path and SHA-256. An `id` restricts the match to that mod. Use a
unique session value for the test and configure the same value in the instance. The manifest
can supply `prism`, `prismDataDir`, `offline` and `profile` as defaults. Supply optional
`itemFixtures` commands for the target version to check a written book containing
`hello 世界` and a shulker box containing three diamonds.

The runner verifies the selected jar set and hashes, a free loopback port, the client session
and process identity, the advertised capabilities, and normal shutdown through the title
screen. It saves the check results, screenshots and shutdown log under `output`.
