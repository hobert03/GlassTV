# GlassTV

> **Liquid Glass 風格 Android TV 多平台影音客戶端（v3.0）**  
> 專為 RayNeo Pocket TV 2（`armeabi-v7a`）及 S905 系列等低功耗 Android TV 電視盒深度優化。

[![Platform](https://img.shields.io/badge/Platform-Android%20TV-3DDC84?logo=android&logoColor=white)](https://github.com/hobert03/GlassTV)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20for%20TV-4285F4)](https://github.com/hobert03/GlassTV)
[![Player](https://img.shields.io/badge/Player-Media3%20ExoPlayer-FF6F00)](https://github.com/hobert03/GlassTV)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

> **AI Content Notice / Gemini AI 內容標示**  
> This project and its documentation contain **Gemini AI-generated content**, including contributions from **Google Antigravity**, **Gemini Tasks**, and **Gemini Chat**.  
> 本專案程式碼與文件包含 **Gemini AI** 生成及輔助開發內容，當中包括 **Google Antigravity**、**Gemini Tasks** 及 **Gemini Chat**。

---

## ✨ 核心特性（v3.0）

### 1. 「4 選 N」按需隔離架構與統一 Provider Registry
- **自由啟用 4 大平台**：設定頁支援 **B 站、YouTube、抖音、紅果短劇** 任意「4 選 N」組合，多平台啟用時冷啟動呈現 Liquid Glass 平台選擇頁，單平台時直達首頁。
- **嚴格按需隔離**：統一由 `OmniProviderRegistry` 與 `OmniPlatformProvider` 介面分派各平台引擎；`trimMemory()` 僅轉發至已初始化的 Provider，未進入 YouTube 絕不載入 Go Core（`libmydouyin_core.so`）或 WebView。
- **原生輕量直連**：
  - **B 站**：完整保留原生杜比視界（Dolby Vision）、杜比全景聲（Dolby Atmos）、單 Pass SDR→HDR、白名單 2x 動態補幀、2.0→5.1/7.1 音訊升混、HDMI 直通與彈幕播片鏈路。
  - **抖音**：純 Kotlin `MyDvProvider` 原生驅動（零 Go Core／零 WebView），內建輕量區域網網頁匯入 Cookie 登入。
  - **紅果短劇**：`GuoDuoProvider`＋原生 `liblvguo_core.so` 驅動，支援追劇、100 集分段選集與觀看進度同步。
  - **YouTube**：精簡為 YouTube 專用 Go Core（`tvcore_go/`），v3.0 升級 `tcp4` IPv4 優先撥號、頭像與縮圖由 Kotlin `OkHttpClient` 直連 CDN、完整 `lockupViewModel` 解析，以及雲端 `FEhistory` 與本地／Shorts 雙向觀看紀錄即時同步。

### 2. 雙軌播放器分流與 9:16 沉浸版面
- **軌道 A（16:9 橫屏）**：B 站、YouTube 16:9 影片與紅果橫屏劇集共用橫屏播放器，保留清晰度切換、倍速、字幕（含雙語／AI 字幕）、外站評論與分段選集。
- **軌道 B（9:16 豎屏）**：抖音與 YouTube Shorts 採用無白邊滿版 9:16 沉浸畫布、左右貼邊對稱懸浮膠囊、左下角文字安全避讓導覽欄與貼底進度條，支援上下鍵連刷、評論抽屜與推薦佇列。

### 3. 低功耗電視盒效能與遙控紅線（Pocket TV 2 / S905 優化）
- **零 GPU 即時模糊**：播片期間與平台選擇頁禁用 `RenderEffect` / `Modifier.blur`，僅以低清靜態封面疊加漸層實現氛圍光。
- **單一 ExoPlayer 實例複用**：禁止雙解碼器預熱，切條／切集即時釋放舊 Session 並沖刷觀看進度。
- **輕量流暢模式**：預設隨低記憶體裝置啟用（可於設定頁切換），減少焦點移動重繪。
- **WebView 按需懶啟動**：僅進入 YouTube 時啟動，低記憶體壓力自動釋放；B 站、抖音與紅果零 WebView。
- **D-Pad 防誤觸**：350ms 切條冷卻、抽屜時間戳防誤關、長短按互斥與關閉覆蓋層後自動焦點還原。

---

## 📦 下載與安裝

請前往 [Releases](https://github.com/hobert03/GlassTV/releases) 頁面下載對應架構的瘦身安裝包（已啟用 R8 混淆與 ABI 分包）：

| 檔案名稱 | 適用裝置 |
| :--- | :--- |
| `GlassTV-v3.0-armeabi-v7a-release.apk` | 32 位元 Android TV / 電視盒（主力實測裝置：**RayNeo Pocket TV 2** 等） |
| `GlassTV-v3.0-arm64-v8a-release.apk` | 64 位元 Android TV / 電視盒（S905X4 / S905X5M 等） |
| `GlassTV-v3.0-universal-release.apk` | 雙架構通用安裝包（不確定裝置架構時選用） |

---

## 🛠️ 技術棧
- **語言與介面**：Kotlin、Jetpack Compose for TV
- **媒體播放**：AndroidX Media3（ExoPlayer）＋ Jellyfin Media3 FFmpeg Decoder
- **外站核心**：YouTube 專用精簡 Go Core（JNI `libmydouyin_core.so`）＋ 原生紅果核心（JNI `liblvguo_core.so`）＋ 純 Kotlin 抖音 Provider

---

## 💬 社群與交流

歡迎加入 GlassTV 官方 Telegram 頻道與交流群組，獲取最新發版通知、測試版資訊或回報實機問題：

- **📢 更新公告頻道**：[加入 Telegram 頻道](https://t.me/hobert03_biliglass)（推送正式版發佈通知、更新日誌與重要公告）
- **👥 用戶交流群組**：[加入 Telegram 群組](https://t.me/+mem5_UuP05oyNDM9)（實機體驗討論、Bug 回報、裝置適配反饋與搶先測試）

> 回報 Bug 時建議附上 **裝置型號**（如 RayNeo Pocket TV 2 / S905X5M 等）、**GlassTV 版本號** 及簡要復現步驟或截圖，方便更快定位修復。

---

## 📄 授權條款
本專案採用 [GPL-3.0](LICENSE) 授權條款開源，僅供個人學習與技術交流使用。

---

## 📜 第三方開源聲明
本專案使用的第三方開源元件與授權條款詳見 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
