# EE2BE-GUI

Minecraft: Education Edition から Minecraft: Bedrock Edition サーバーへ接続するための Windows デスクトップ GUI アプリです。

## 主な機能

- **管理者権限不要**: ポータブル実行（設定・キャッシュは `%LOCALAPPDATA%\EE2BE-GUI` に保存）
- **スマホアプリ風のコンパクト UI**: フレームレス角丸ウィンドウ・モノクロ基調（ライト / ダーク切替対応）
- **サーバーリスト管理**: サーバーの追加・編集・削除・ワンタップ切替（オンライン / オフライン両対応）
- **SOCKS5 プロキシ対応**:
  - **SOCKS5 経由**: Microsoft / Xbox Live 認証・PlayFab・Xbox RPC シグナリング (WebSocket)
  - **直接接続**: 実際の統合版サーバー接続 (RakNet UDP)・WebRTC ICE
- **ワンクリック接続**: Connection ID コピー、Xbox Live デバイスコードログイン、リアルタイムログ表示

## 使い方（リリース版）

1. [Releases](../../releases) から `EE2BE-GUI-v1.0.0-windows-x64.zip` をダウンロードして解凍します。
2. `EE2BE\EE2BE.exe` をダブルクリックして起動します（Java の事前インストール不要）。
3. 右上の **Xbox ログイン** から Microsoft アカウントでログインします（オフラインサーバーの場合は不要）。
4. 必要に応じて **プロキシ** タブで SOCKS5 を設定し、**サーバー** タブで接続先を選択します。
5. **ホーム** の電源ボタンを押し、表示された **Connection ID** をコピーして Minecraft: Education Edition（`Play → Join World → ...`）から参加します。

## ソースからビルド（JDK 25）

```powershell
.\gradlew.bat shadowJar
```
