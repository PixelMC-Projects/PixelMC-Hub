<p align="center">
  <img src="docs/logo.png" width="180" alt="PixelMC-Hub">
</p>

<h1 align="center">PixelMC-Hub · Traveler's Handbook</h1>

<p align="center">
  A native glass-style player panel for <strong>Minecraft 1.20.1 (Forge)</strong> — personal journey stats, titles, fortune calendar, modpack changelogs, leaderboards, and in-game AI in one place.
</p>

<p align="center">
  <a href="README.md">简体中文</a> ·
  <strong>English</strong> ·
  <a href="https://github.com/PixelMC-Projects/PixelMC-Hub/issues">Issues</a> ·
  <a href="LICENSE">Apache-2.0</a>
</p>

---

**PixelMC-Hub** brings your multiplayer profile, collectibles, and server news together behind a single hotkey (**`H`**). Built with native Skija rendering for crisp light and dark glass surfaces, it lets players browse their journey, showcase public profiles, and read modpack updates without leaving the game.

Every companion module is **optional** — missing modules degrade gracefully without breaking the panel.

## Features

| Feature | Description |
| --- | --- |
| **Player Profile & Public Cards** | Layered 3D player head, current-world journey stats, equipped title, and featured showcase visible to other players on the server. |
| **Titles & Fortune Calendar** | Integrates with **MemorialTitles** to switch unlocked titles, and with **DailyFortunes** to browse your personal fortune archive by date. |
| **In-Game Changelogs** | Highlights unread updates on login, supports smooth scrolling release notes, likes, and private feedback messages to admins. |
| **Server Leaderboards** | Live rankings for playtime, food collection (optional food-book integration), and fortune draws. |
| **Native Motion & Themes** | Switch between light, dark, and seasonal glass themes with smooth page transitions; includes a title-screen demo preview with sample data. |
| **In-Game AI Slot** | Pairs seamlessly with **WenZhou-Agent** to bring an interactive gameplay assistant directly into the handbook sidebar. |

## Installation & Usage

Install on **both client and server** (Minecraft `1.20.1` · Forge `47.3.33+` · Java 17; native client renderer currently ships for Windows x64).

1. Drop the mod JAR into both client and server `mods/` folders.
2. Press **`H`** in-game to open the Traveler's Handbook and **`Esc`** to step back or close.
3. For full stats, titles, fortunes, changelogs, and leaderboards, pair it on the server with [PixelMC Manager](https://github.com/PixelMC-Projects/pixelmcmanager-forge) and the companion mods you want.

## Further Reading

- [Integration Contract](docs/player-integration-contract.md) · [Design Spec](docs/design-spec.md) · [Visual & Platform Notes](docs/native-visual-parity.md) · [Third-Party Notices](NOTICE.md)
- Building from source: run `gradlew build` inside `minecraft/` (web design reference: `npm ci && npm run dev` in the repository root).

---

<p align="center">
  Created by <a href="https://github.com/PixelMC-Projects">zcpu · PixelMC</a> · Licensed under <a href="LICENSE">Apache-2.0</a>
</p>
