<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# FreshWorld

資源ワールドを決めた時刻に作り直し、準備ができたらプレイヤーを入れる（Minecraft プラグイン、Paper / Purpur）

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/FreshWorld/ci.yml?branch=main&label=build)](https://github.com/AxAce67/FreshWorld/actions/workflows/ci.yml) [![release](https://img.shields.io/github/v/release/AxAce67/FreshWorld?include_prereleases&label=release)](https://github.com/AxAce67/FreshWorld/releases) [![license](https://img.shields.io/github/license/AxAce67/FreshWorld)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%E2%80%9326.3-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

[English](README.md) | **日本語**

</div>

ダウンロード: [CraftShelf](https://shelf.aki.sh/p/freshworld) · [GitHub Releases](https://github.com/AxAce67/FreshWorld/releases)

拠点のあるワールドとは別に、採掘や素材集めに使うワールドを作れます。決めた時刻になると、FreshWorld が資源ワールドを削除し、新しい地形で作り直します。サーバーの再起動は要りません。

<img src=".github/images/world.jpg" width="100%" alt="新しい資源ワールド">

## できること

- 作り直す時期を、毎週、何日ごと、何時間ごと、毎月から選べます。次の回だけ飛ばすことも、今すぐ作り直すこともできます
- 作り直す前に、チャットで予告します。時刻になると、中にいる人を元の場所へ戻してから消します
- 地形をすべて生成し終えるまで、プレイヤーを入れません。[Chunky](https://modrinth.com/plugin/chunky) があれば Chunky で、なければサーバーだけで生成します
- 次のワールドを、作り直しの前に裏で作っておけます。時刻になると入れ替えるので、待ち時間が短くなります（初期設定はオフ）
- ワールドの端に境界を置きます。[ChunkyBorder](https://modrinth.com/plugin/chunkyborder) があれば、そちらを使います
- Discord に、予告、作り直しの開始、生成の進み具合、公開を知らせます
- 作り直しの前、ワールドができたとき、公開したときに、好きなコマンドを実行できます
- ゲームルール、難易度、ワールドごとの Paper の設定は、次のワールドに引き継ぎます
- 途中でサーバーが落ちても、次の起動で続きから進みます

## はじめ方

1. jar を `plugins/` に入れてサーバーを起動します。まだ何も作りません。
2. `plugins/FreshWorld/config.yml` で広さと時期を決め、`/freshworld reload` で反映します。
3. `/freshworld create resource` でワールドを作ります。生成が終わると公開され、`/resource` で行けます。

生成にかかる時間は、広さとサーバーの性能で変わります。初めは小さくして試してください。

### 資源専用のサーバーで使う

`entry.mode` を `join` にすると、サーバーに入った人は、すぐ資源ワールドへ移動します。準備中は、`while-preparing` で選びます。

- `wait`: メインのワールドで待ってもらいます。進み具合が画面の上に出て、終わると自動で移動します
- `kick`: サーバーに入れません。理由と進み具合を表示します

<img src=".github/images/ja/wait.jpg" width="100%" alt="メインのワールドで待っているところ。上に進み具合が出ます">

サーバーを最初に作ったときのワールド（`world`）は、待つための場所として残ります。作り直しません。

### 作り直しを 1 回だけ見送る

たとえば、イベントの途中で `resource` の作り直し時刻を迎える場合は、管理者が `/freshworld skip resource` を実行します。`/freshworld` で次の予定を確認できます。

### 採掘に出る前に

普段のワールドで `/freshworld` を開き、行き先と次の作り直し時刻を確認します。通常の設定では `/resource` で出発し、もう一度打つと元の場所に戻れます。作り直し後も使う道具や鉱石は、出発したワールドのチェストに保管してください。

![生成待ちの表示、新しい地形、次回の予定](docs/images/trip-ja.gif)

### 森だった資源ワールドが荒野に変わるまで

作り直しが始まると、森にいたプレイヤーは拠点の村へ戻ります。管理者が `/freshworld` で生成の進み具合を確認し、公開後に `/resource` で入り直すと、今度は荒野が広がっていました。

撮影用の `resource` だけを手動で作り直し、待ち時間を短く編集しました。前の地形と建物は消えます。予定を確認するだけなら `/freshworld` を使ってください。

<details>
<summary>実演を見る　森だった資源ワールドが荒野に変わるまで</summary>

![森から拠点の村へ戻り、生成が終わってから新しい地形に入る](docs/images/reset-ja.gif)

</details>

## コマンドと権限

| コマンド | 権限 | 内容 |
|---|---|---|
| `/resource [名前]` | `freshworld.use` | 資源ワールドへ行く。中で打つと、元の場所へ戻る |
| `/freshworld` | `freshworld.admin` | ワールドの状態と、次の作り直し |
| `/freshworld create <名前>` | `freshworld.admin` | 初めてワールドを作る |
| `/freshworld reset <名前>` | `freshworld.admin` | 今すぐ消して作り直す（確認あり） |
| `/freshworld skip <名前>` | `freshworld.admin` | 次の作り直しを飛ばす |
| `/freshworld open <名前>` | `freshworld.admin` | 生成の途中でも入れるようにする |
| `/freshworld discord` | `freshworld.admin` | Discord にテストを送る |
| `/freshworld reload` | `freshworld.admin` | 設定とメッセージを再読み込み |

<img src=".github/images/ja/status.jpg" width="100%" alt="/freshworld の画面。公開中のワールドと生成中のワールド">

`freshworld.use` は全員、他は OP が持っています。`freshworld.bypass`（OP）があると、準備中でも入れて、待ち時間もありません。

## 設定

初期設定ではオーバーワールドが半径 2,000 ブロック、ネザーとエンドが半径 1,000 ブロックです。Mac 1 台で、誰も遊んでいない状態で Chunky を使わずに生成したところ、約 31 分かかり、約 900 MB を使いました。

`plugins/FreshWorld/config.yml` にあります。ファイルの中に英語の説明も付いています。

| 項目 | 初期設定 | 内容 |
|---|---|---|
| `language` | `auto` | メッセージの言語。`auto` はプレイヤーのゲームの言語 |
| `update-check` | `true` | 新しい版が出たことを、管理者とコンソールに知らせる |
| `time-zone` | なし | 時刻の基準。例: `Asia/Tokyo`。空ならサーバーの時刻 |
| `worlds.<名前>.name` | なし | プレイヤーに見せる名前 |
| `worlds.<名前>.schedule` | `every monday 04:00` | 作り直す時期（下で説明） |
| `worlds.<名前>.dimensions` | 3 つとも | `normal`、`nether`、`the_end` のうち、作るもの |
| `worlds.<名前>.radius` | `2000` | 中心から端までのブロック数。ネザーは `nether-radius`、エンドは `end-radius` |
| `worlds.<名前>.pregenerate` | `true` | 公開する前に、地形をすべて生成する |
| `worlds.<名前>.prepare-ahead` | なし | 次のワールドを、作り直しのどれくらい前から作るか。例: `6h`、`1d`（下で説明） |
| `worlds.<名前>.border` | `true` | 端に境界を置く |
| `worlds.<名前>.seeds` | なし | 使うシード値。書いた順に使う。空なら毎回違う |
| `entry.mode` | `command` | `/resource` で行く（`command`）か、入った人全員を移す（`join`）か |
| `entry.while-preparing` | `wait` | `join` のとき、準備中に待ってもらう（`wait`）か、入れない（`kick`）か |
| `entry.place` | `random` | 着く場所。範囲の中のどこか（`random`）か、決まった場所（`spawn`）か |
| `entry.wait` | `3` | `/resource` で移動するまでの秒数 |
| `pregenerate-with`、`border-with` | `auto` | `chunky`、`server`、自動（`auto`）のどれを使うか |
| `warnings` | `[1d, 1h, 10m, 1m]` | 作り直しの何分前に予告するか |
| `discord.webhook` | なし | Discord の Webhook の URL。知っている人は誰でも送れるので、他の人に見せないでください |
| `discord.language` | `en` | Discord に送る言語。`ja` で日本語 |
| `discord.mention` | なし | 予告と公開のときに呼ぶ相手。例: `@everyone`、`<@&ロールID>` |
| `discord.progress` | `true` | 生成の進み具合を、投稿を書き換えて知らせる |
| `commands.closing` | なし | 作り直しの始めに実行するコマンド |
| `commands.created` | なし | ワールドができたとき（生成の前）に実行するコマンド |
| `commands.ready` | なし | 公開したときに実行するコマンド |

更新後の初回起動では既存の予約を維持し、現在のタイムゾーンを記録します。その後タイムゾーンを変更すると、スキップした週を含めて現地の予定日時を維持します。時間間隔で指定した予約は変更しません。再読込後は次回予定を確認してください。

### 作り直す時期の書き方

| 書き方 | 意味 |
|---|---|
| `every monday 04:00` | 毎週月曜の 4 時 |
| `every 30 days 04:00` | 30 日ごとの 4 時。`every 2 weeks 04:00` とも書ける |
| `every 12 hours` | 12 時間ごと |
| `monthly 1 04:00` | 毎月 1 日の 4 時 |
| `never` | 自動では作り直さない |

サーバーが止まっている間に時刻を過ぎたときは、次に起動したときに作り直します。

### 次のワールドを先に作る

`prepare-ahead: 6h` にすると、作り直しの 6 時間前から、次のワールドを別の名前（`resource_next` など）で作り始めます。その間も、今のワールドで遊べます。時刻になると、今のワールドを消して、作っておいたワールドと入れ替えます。

- 作り直しまでの間、ワールドの容量が約 2 倍になります
- 遊んでいる人がいる間も生成するので、サーバーの負荷が増えます。Chunky を使わないときは、人がいる間はゆっくり進めます
- 時刻までに終わらなかった分は、入れ替えたあと、公開の前に生成します

### 空き容量

作る前に、生成に必要な容量の目安と、ディスクの空きを比べます。足りないときは、今のワールドを消さずに、管理者と Discord に知らせます。

### コマンドの中で使える文字

`{world}`、`{nether}`、`{end}` はワールドの名前、`{set}` は設定の名前、`{season}` は何回目か、`{seed}` はシード値に変わります。

```yaml
commands:
  ready:
    - "say {world} is open"
```

メッセージを変えるには、`plugins/FreshWorld/lang/messages_ja.properties` を作り、変えたいものだけを書きます。

### スコアボードなどに出す

[PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) があると、他のプラグインで次の文字を使えます。

| 文字 | 内容 |
|---|---|
| `%freshworld_left%` | 次の作り直しまでの時間。例: `2 日 3 時間` |
| `%freshworld_seconds%` | 同じ時間の秒数。予定がなければ `-1` |
| `%freshworld_next%` | 次の作り直しの日時 |
| `%freshworld_state%` | 公開中、準備中、まだありません |
| `%freshworld_percent%` | 生成の進み具合。公開中は `100` |
| `%freshworld_season%` | 何回目のワールドか |
| `%freshworld_name%` | プレイヤーに見せる名前 |

設定の一番上のワールドが対象です。他のワールドは、`%freshworld_left_mining%` のように後ろに名前を付けます。

## 他のワールドを消さない仕組み

- 消すのは、FreshWorld が作ったときに `freshworld.txt` という印を入れたフォルダだけです。同じ名前のワールドがすでにあると、何もせずに知らせます。
- `/freshworld create` を打つまで、何も作りません。
- 作り直すと、そのワールドに置いた物は、チェストの中身も含めてすべて消え、元に戻せません。持ち物とエンダーチェストは残ります。

コードを変えるたびに、本物のサーバーとボットで、作成、作り直し、ポータル、途中での強制終了などを試しています。

## 動作環境

- Paper 1.21.1〜26.3、または Purpur などの派生版。Spigot と Folia では動きません
- Java 21 以降
- メッセージは日本語と英語。プレイヤーのゲームの言語に合わせます
- サーバーのバージョンや人数などの統計を、匿名で [bStats](https://bstats.org) に送ります。止めるには `plugins/bStats/config.yml` で `enabled: false` にします
- 新しい版があるかを、1 日 2 回 [CraftShelf](https://shelf.aki.sh) に問い合わせます。送るのは、このプラグインと Minecraft のバージョンだけです。止めるには `config.yml` で `update-check: false` にします

## ビルド

```bash
./gradlew build                     # build/libs に jar を作成し、単体テストを実行
./gradlew runServer                 # テスト用サーバー
scripts/e2e-test.sh 1.21.1 1.21.11  # 実サーバーとボットでテスト（Node.js が必要）
```

`CHUNKY_JAR=/path/to/Chunky.jar` と `CHUNKYBORDER_JAR`、`PAPI_JAR` を指定すると、それぞれとの連携もテストします。

## ライセンス

[MIT](LICENSE)
