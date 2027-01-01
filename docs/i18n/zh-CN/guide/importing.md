# 从 Cocoon 和 ES-DE 导入

换用 Tandem，不该让你丢掉在别处攒下的标题、简介、收藏和游玩时长。Tandem 会读取 ES-DE 生成、Cocoon 导出的 `gamelist.xml` 文件，把它们合并进自己的游戏库。

## 什么时候导入

导入会自动跑一次，之后你想什么时候跑都行：

- **自动导入一次：** Tandem 第一次扫描你的游戏时。
- **随时手动导入：** 用 **设置 › Tandem › 我的数据 › 导入游戏资料**。在 ES-DE 里刮削了更多游戏，或者新做了一份 Cocoon 备份之后，再跑一次就好。

导入从不改动它读取的文件，你原来的前端照样能用。

## Tandem 去哪里找

对每个平台，Tandem 都会检查下面这些位置，找到的文件全都用上：

| 来源 | 位置 |
| --- | --- |
| 游戏旁边的 gamelist | `ROMs/<system folder>/gamelist.xml` |
| ES-DE | 内部存储或 SD 卡里的 `ES-DE/gamelists/<system>/gamelist.xml` |
| Cocoon | 最新的 `ROMs/backups/cocoon_backup_*` 文件夹里的 `categories/metadata/<system>/gamelist.xml` |

`<system>` 是 [`platforms.json`](platforms.md) 里该平台的 `id`，或它的某个 `art` 名称，所以对 3DS 来说，`n3ds` 和 `3ds` 都行。

> [!TIP]
> 要从 Cocoon 导入，请先在 Cocoon 里做一份备份，并确认它保存在 `ROMs/backups/` 下。

## ES-DE 的图片留在原处

ES-DE 刮削的图片、视频和说明书，Tandem 直接从 ES-DE 自己的文件夹里读取。什么都不复制，也从不在那里写入、改名或删除任何东西。

- **位置：** 内部存储或 SD 卡根目录下的 `ES-DE/downloaded_media`，或 ES-DE 里 **Game media directory** 指定的文件夹。
- **之后在 ES-DE 里新刮削的内容**，下次扫描后就会出现，不用再导入。
- **你自己的优先：** 先用你在 Tandem 里选的图片，再用游戏文件夹和 `ROMs/downloaded_media` 里的，最后用 ES-DE 的。

不想全部使用？游戏库设置里的 **ES-DE 和 Cocoon** 可以分别关闭每个应用的图片、视频和游戏信息。关闭后不再读取和显示；不会删除任何东西，重新打开后全部恢复。收藏和游戏时间始终保留。

## 会搬过来什么

每个 `<game>` 条目都按 **文件名** 和你游戏库里的游戏匹配，所以文件得和另一个前端用的是同一批。标题、简介、类型、收藏、游玩记录和图片都会搬过来。

<details>
<summary>gamelist 的哪个字段填进 Tandem 的哪个字段</summary>

| Tandem 字段 | 读取自 |
| --- | --- |
| 标题 | Cocoon 自己的标题，或 `name` |
| 简介 | `desc` |
| 类型 | `genre`，按 `;`、`,` 和 `/` 拆开 |
| 开发商、发行商 | `developer`、`publisher` |
| 年份 | `releasedate` 的前四位数字 |
| 玩家人数、评分 | `players`、`rating` |
| 收藏、隐藏 | `favorite`、`hidden` |
| 游玩次数、上次游玩 | `playcount`、`lastplayed` |
| 游玩时长 | Cocoon 的游玩时长 |
| 封面 | Cocoon 本地的封面，或 `image`，或 `thumbnail` |
| 主视觉图 | Cocoon 本地的主视觉图，或 `fanart` |
| 标志 | Cocoon 本地的标志，或 `marquee` |
| 截图 | Cocoon 的游戏画面或标题画面截图，或 `screenshot` |

图片路径可以是相对 gamelist 的路径（`./media/…`）、以 `~/` 开头、绝对路径，也可以是指向内部存储的 content 链接。只有文件真的存在，Tandem 才会保留这个路径。

</details>

## 两边都有值时听谁的

Tandem 从不覆盖它已有的东西：

- **文字和图片**（标题、简介、类型等等）：Tandem 有值就保留自己的；导入只负责填空。
- **收藏和隐藏**：第一次导入时，只要任意一边标了收藏，这款游戏就是收藏；之后的导入会保留你在 Tandem 里设的收藏状态。隐藏则每次导入都按同一个规则：gamelist 可以把游戏隐藏起来，但绝不会取消隐藏。
- **游玩次数、游玩时长和上次游玩**：取较大的那个值，这样两边的记录既不会重复计算，也不会丢失。

## 从 Cocoon 带来的主题

你在 Cocoon 里的风格也能一起带过来。

你在 Cocoon 里下载的主题包（在 `ROMs/themes` 里）会自动出现在 **设置 › 装扮成你的 › 发现 › 主题包** 里，连同它们的壁纸、平台图标、主视觉图和标志。你也可以从文件夹或 `.zip` 导入主题包。Tandem 会从主题包里读取什么，请看 [主题](themes.md)，以及 [格式示例](../../../example-cocoon-theme.json)。

**设置 › Tandem › 我的数据 › 导入 Cocoon 配置** 则更进一步：它会从你最新的 Cocoon 备份里，把主页网格的排列、文件夹、主题包和外观设置都搬过来。**撤销 Cocoon 导入** 会把一切恢复原样。

## 反过来也一样

想离开也同样容易。Tandem 自己的数据是普通的 JSON：**设置 › Tandem › 我的数据 › 备份** 会把它写进 `ROMs/tandem/backup/` 里一个带日期的文件夹，任何工具都能读。详见 [备份与恢复](library.md#back-up-and-restore)。
