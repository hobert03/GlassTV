# GlassTV

> **Liquid Glass 風格 Android TV 多平台影音客戶端**  
> 原 **BiliGlass** 正式更名升級專案，專為 RayNeo Pocket TV 2 及 S905 系列等低功耗 Android TV 電視盒深度優化。

[![Platform](https://img.shields.io/badge/Platform-Android%20TV-3DDC84?logo=android&logoColor=white)](https://github.com/hobert03/GlassTV)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20for%20TV-4285F4)](https://github.com/hobert03/GlassTV)
[![Player](https://img.shields.io/badge/Player-Media3%20ExoPlayer-FF6F00)](https://github.com/hobert03/GlassTV)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

> **AI Content Notice / Gemini AI 內容標示**  
> This project and its documentation contain **Gemini AI-generated content**, including contributions from **Google Antigravity**, **Gemini Tasks**, and **Gemini Chat** 
> 本專案程式碼與文件包含 **Gemini AI** 生成及輔助開發內容，當中包括 **Google Antigravity**、**Gemini Tasks** 及 **Gemini Chat**。

---

## ✨ 核心特性

### 1. 雙核隔離架構（`BILI_ONLY` / `OMNI_CORE`）
- **純淨 B 站模式（`BILI_ONLY`）**：完整保留原版 BiliGlass 體驗，零外站 `.so` 載入、零 WebView、跳過平台選擇頁並隱藏所有外站介面；完整維持 B 站原生杜比視界（Dolby Vision）、杜比全景聲（Dolby Atmos）、HDR 與彈幕播片鏈路。
- **多平台模式（`OMNI_CORE`）**：基於 [MyDouyin](https://github.com/margbug01/MyDouyin) 修改及移植而成的輕量化三平台 Go Core，按需支援 **B 站、YouTube、抖音、紅果短劇**。每次冷啟動呈現 Liquid Glass 風格平台選擇頁；進入 B 站時依然零啟動外站核心。
- **外站核心**：基於 [MyDouyin](https://github.com/margbug01/MyDouyin) 修改及移植的精簡 Go Core（JNI `libmydouyin_core.so`，僅於 `OMNI_CORE` 外站模式載入）
### 2. 雙軌播放器分流
- **軌道 A（16:9 橫屏）**：B 站、YouTube 16:9 影片與紅果橫屏劇集復用 BiliGlass 橫屏播放器，外站自動隱藏無效控件並保留清晰度切換、倍速、字幕、外站評論與 100 集分段選集。
- **軌道 B（9:16 豎屏）**：抖音、YouTube Shorts 與紅果豎屏短劇自動切換專屬豎屏沉浸式播放器，支援上下鍵連刷、右側液態玻璃旁觀態膠囊、評論抽屜、推薦佇列及遙控數字鍵直跳集數。

### 3. 各平台專屬優化
- **YouTube**：對齊 BiliGlass 風格的推薦首頁與作者主頁（Channel Page）、左側邊欄專屬 **Shorts** 直刷分頁、清晰度無縫續播與外站獨立搜尋。
- **抖音**：首頁直接進入 9:16 沉浸式刷片流；內建極輕量區域網 `1111` 端口網頁匯入 Cookie 登入，避開電視端掃碼風控。
- **紅果短劇**：劇院級 Hero Banner、Top 10 榜單與 4:5 海報網格；「追劇」與觀看歷史統一整合至「我的」分頁。

### 4. 低功耗電視盒效能與遙控紅線（Pocket TV 2 / S905 優化）
- **零 GPU 即時模糊**：播片期間與平台選擇頁禁用 `RenderEffect` / `Modifier.blur`，僅以低清靜態封面疊加漸層實現氛圍光。
- **單一 ExoPlayer 實例複用**：禁止雙解碼器預熱，切條／切集即時釋放舊 Session，搭配短影音快起播緩衝參數。
- **輕量流暢模式**：預設開啟（可於設定頁切換），減少焦點移動時的排版重繪。
- **WebView 按需懶啟動**：僅進入 YouTube 時啟動，低記憶體壓力自動釋放；抖音與紅果零 WebView。
- **D-Pad 防誤觸**：350ms 切條冷卻、抽屜時間戳防誤關、長短按互斥與關閉覆蓋層後自動焦點還原。

---

## 📦 下載與安裝

請前往 [Releases](https://github.com/hobert03/GlassTV/releases) 頁面下載對應架構的瘦身安裝包（已啟用 R8 混淆與 ABI 分包）：

| 檔案名稱 | 適用裝置 |
| :--- | :--- |
| `*-arm64-v8a-release.apk` | 大多數新款 64 位元 Android TV / 電視盒（如 RayNeo Pocket TV 2、S905X5M 等） |
| `*-armeabi-v7a-release.apk` | 舊款 32 位元 Android TV / 電視盒 |

### 從舊版 BiliGlass 遷移
- 由於專案更名並更換包名為 `blbl.cat3399.glasstv`，安裝 **GlassTV** 後會與舊版 **BiliGlass** 並存。
- 確認 GlassTV 登入與使用正常後，手動卸載舊版 BiliGlass 即可；後續版本更新將直接透過 `hobert03/GlassTV` 推送。

---

## 🛠️ 技術棧
- **語言與介面**：Kotlin、Jetpack Compose for TV
- **媒體播放**：AndroidX Media3（ExoPlayer）
- **外站核心**：精簡 Go Core（JNI `libmydouyin_core.so`，僅於 `OMNI_CORE` 外站模式載入）

---

## 📄 授權條款
本專案採用 [GPL-3.0](LICENSE) 授權條款開源，僅供個人學習與技術交流使用。

---

<<<<<<< HEAD
## 📄 第三方開源聲明
本專案使用之第三方函式庫、元件與相關授權條款詳見 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。

---
=======
## 📜 第三方開源聲明
本專案使用的第三方開源元件與授權條款詳見 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
>>>>>>> d4c196f (feat: GlassTV v2.0 — native GuoDuo/MyDV providers, YouTube fixes, slim Go Core, 4-choose-N platforms)
