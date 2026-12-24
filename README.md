# Tom's Wall Viewer

Opens a Tom's Peripherals monitor wall full screen, so you can use it like a normal window with your mouse and keyboard.

Sneak and right-click the wall with an empty hand. Close it with Escape.

## What it does

- Shows the whole wall full screen, live
- Clicks arrive as normal monitor touches, so existing programs just work
- The mouse wheel, typing and mouse movement are sent to the computer as extra events
- `/tmicons` exports the icon of every item in your pack in a compact format for monitor programs

## Requirements

| | |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1 or newer 21.1.x |
| Tom's Peripherals | 1.3 or newer (needs CC: Tweaked) |
| Where | **server and client** |

Players without it can still join and use the wall as before. They just can't open it full screen.

## Events

A click sends Tom's own `tm_monitor_touch`. These are new:

| Event | When |
|---|---|
| `tm_monitor_mouse_scroll` | the wheel turns |
| `tm_monitor_mouse_move` | the mouse moves over the wall, at most every 80 ms |
| `tm_monitor_mouse_leave` | the mouse leaves the wall or the view closes |
| `tm_monitor_key`, `tm_monitor_key_up`, `tm_monitor_char` | you type |

[WallInputPayload.java](src/main/java/io/github/lakelandcleckner/tmwallview/WallInputPayload.java) shows exactly what is sent.

## Item icons

`/tmicons` is a client command. It writes 16x16 icons to the folder `tm_icons` in your game folder. Copy that folder to a computer's folder as `icons` to use it with the [cc-control-apps](https://github.com/LakelandCleckner/cc-control-apps). The files are small but there are many, so raise `computer_space_limit` in CC: Tweaked's server config.

The icons are pictures from the mods you play with. Keep them for your own use and don't share the exported folder.

## Building

You need Java 21 and an internet connection.

```
./gradlew build
```

On Windows use `gradlew.bat build`. The jar ends up in `build/libs/tm_wallview-1.2.0.jar`.

## Credits

Made by [LakelandCleckner](https://github.com/LakelandCleckner).

This add-on stands on the work of:

- [Tom's Peripherals](https://modrinth.com/mod/toms-peripherals) by tom5454
- [CC: Tweaked](https://modrinth.com/mod/cc-tweaked) by SquidDev and contributors, based on ComputerCraft by dan200
- [NeoForge](https://neoforged.net) by the NeoForged team

All of them belong to their authors. None of their code or files is included here, and this project is not affiliated with or endorsed by them.

## License

[MIT](LICENSE)
