<p align="center">
  <img src="docs/logo.png" width="180" alt="PixelMC-Hub">
</p>

<h1 align="center">PixelMC-Hub · 旅人手册</h1>

<p align="center">
  面向 <strong>Minecraft 1.20.1（Forge）</strong> 的原生玻璃风玩家个人面板——旅程记录、称号收藏、每日签历、更新日志、全服排行与 AI 助手一站聚合。
</p>

<p align="center">
  <strong>简体中文</strong> ·
  <a href="README.en.md">English</a> ·
  <a href="https://github.com/PixelMC-Projects/PixelMC-Hub/issues">反馈问题</a> ·
  <a href="LICENSE">Apache-2.0</a>
</p>

---

**PixelMC-Hub（旅人手册）** 是一本按 `H` 即可随时翻开的联机服个人手册。它用原生 Skija 渲染出丝滑的浅/深色玻璃界面，把原本分散在聊天指令、网页和记事本里的信息整合到一处，让每位玩家在游戏内就能回顾自己的冒险足迹、展示个人名片、翻看服务器动态。

所有联动模组均为**可选扩展**——哪怕服务器只装了其中一部分，其余功能也会优雅显示状态，互不拖累。

## 核心特性

| 特性 | 说明 |
| --- | --- |
| **个人主页与公开名片** | 展示立体玩家头像、当前存档旅程统计、佩戴称号与个人精选展示；支持互看在线或同服玩家的公开名片。 |
| **称号与每日签历收藏** | 联动 **MemorialTitles** 自由切换已获得的纪念称号；联动 **DailyFortunes** 按日历翻阅收藏的签笺并挑选展示，抽签与存签仍保留在游戏内实景互动中。 |
| **整合包更新日志** | 登录自动提醒未读更新，游戏内连续滚动阅读图文更新日志，支持点赞与向服主留言反馈。 |
| **全服趣味排行榜** | 实时查看在线时长、美食收藏（可选适配食物书）与每日抽签三项排行，随时看清服里谁是吃货或欧皇。 |
| **原生动效与主题切换** | 浅色 / 深色毛玻璃主题与季节限定界面随心切换，内置平滑翻页动效与按键导航；标题画面也提供「本地预览」可直接体验界面。 |
| **可扩展 AI 助手入口** | 安装 **WenZhou-Agent（问舟 AI）** 后，在手册左侧直接呼出游戏内玩法助手，无需切出游戏查攻略。 |

## 安装与使用

客户端与服务端均需安装（Minecraft `1.20.1` · Forge `47.3.33+` · Java 17；客户端原生渲染库当前支持 Windows x64）。

1. 将模组放入客户端与服务端的 `mods/` 目录。
2. 进入世界后按 **`H`** 打开旅人手册，按 **`Esc`** 逐层返回或关闭；偏好设置按服务器自动隔离保存。
3. 如需启用完整统计、称号、签历、更新日志或排行榜，在服务端搭配安装 [PixelMC Manager](https://github.com/PixelMC-Projects/pixelmcmanager-forge) 及对应生态模组即可。

## 进阶文档

- [接入契约与数据接口](docs/player-integration-contract.md) · [设计规范](docs/design-spec.md) · [视觉与平台边界](docs/native-visual-parity.md) · [开源致谢](NOTICE.md)
- 本地构建：在 `minecraft/` 下运行 `gradlew build`（网页参考预览在根目录执行 `npm ci && npm run dev`）。

---

<p align="center">
  原作者：<a href="https://github.com/PixelMC-Projects">zcpu · PixelMC</a> · 基于 <a href="LICENSE">Apache-2.0</a> 协议开源
</p>
