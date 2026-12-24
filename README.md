# GlassTV

> **Liquid Glass 風格 Android TV 多平台影音客戶端**  
> 原 **BiliGlass** 正式更名升級專案，專為 RayNeo Pocket TV 2（`armeabi-v7a`）及 S905 系列等低功耗 Android TV 電視盒深度優化。

[![Platform](https://img.shields.io/badge/Platform-Android%20TV-3DDC84?logo=android&logoColor=white)](https://github.com/hobert03/GlassTV)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20for%20TV-4285F4)](https://github.com/hobert03/GlassTV)
[![Player](https://img.shields.io/badge/Player-Media3%20ExoPlayer-FF6F00)](https://github.com/hobert03/GlassTV)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

> **AI Content Notice / Gemini AI 內容標示**  
> This project and its documentation contain **Gemini AI-generated content**, including contributions from **Google Antigravity**, **Gemini Tasks**, and **Gemini Chat**.  
> 本專案程式碼與文件包含 **Gemini AI** 生成及輔助開發內容，當中包括 **Google Antigravity**、**Gemini Tasks** 及 **Gemini Chat**。

---

## ✨ 核心特性

### 1. 「4 選 N」自由平台組合與模組化隔離架構
取代舊版固定的 `BILI_ONLY` / `OMNI_CORE` 二選一模式，支援於首次引導或設定頁隨時自由勾選 **B 站、YouTube、抖音、紅果短劇** 任意 1–4 個平台（僅剩 1 個平台時自動隱藏切換器，舊版設定自動遷移）：
- **B 站（原生）**：完整維持原版 BiliGlass 體驗，支援杜比視界（Dolby Vision）、杜比全景聲（Dolby Atmos）、HDR 與彈幕播片鏈路，零外站依賴。
- **紅果短劇（原生 Provider）**：獨立 `GuoDuoProvider` 搭配雙架構 `liblvguo_core.so`（`CoreBridge`），內建核心熱修復回退機制與備援片源，不再依賴舊 Go Core。
- **抖音（純 Kotlin 直連）**：零額外 `.so` 依賴的 `MyDvProvider`，內建純 Kotlin SM3 與 `a_bogus` 簽名及遊客引導流程，複用共享 `OkHttpClient`。
- **YouTube（按需 Go Core）**：基於 [MyDouyin](https://github.com/margbug01/MyDouyin) 深度瘦身至僅服務 YouTube 的 `libmydouyin_core.so`。**只有啟用並進入 YouTube 時才按需啟動 Go Core 與 WebView**，未啟用 YouTube 時達成零 Go Core 記憶體開銷。

### 2. 雙軌播放器分流與影音增強
- **軌道 A（16:9 橫屏）**：B 站、YouTube 16:9 影片與紅果橫屏劇集復用 BiliGlass 橫屏播放器，外站自動隱藏無效控件並保留清晰度切換、倍速、字幕、外站評論與 100 集分段選集。
- **軌道 B（9:16 豎屏）**：抖音、YouTube Shorts 與紅果豎屏短劇自動切換專屬豎屏沉浸式播放器，支援上下鍵連刷、右側液態玻璃操作膠囊、評論抽屜、推薦佇列及遙控數字鍵直跳集數。
- **Media3 進階管線**：支援單 Pass SDR→HDR（EDID 偵測與數值峰值亮度輸入）、白名單裝置受限 2x 動態補幀、2.0→5.1/7.1 音訊升混與 HDMI 直通。

### 3. 各平台專屬優化
- **YouTube**：對齊 BiliGlass 風格的推薦首頁與作者主頁（Channel Page）、左側邊欄專屬 **Shorts** 直刷分頁；內建單片 `streamingData` 短期快取降低切畫質觸發風控機率、支援 `lockupViewModel` 解析、自動補頁與多語系頂部工具列對應。
- **抖音**：首頁直接進入 9:16 沉浸式免登入遊客刷片流；支援搜尋、作者主頁、評論與區域網 `1111` 端口網頁匯入 Cookie 登入，避開電視端掃碼風控。
- **紅果短劇**：劇院級 Hero Banner、Top 10 榜單與 4:5 海報網格；支援掃碼登入、劇評，並將「追劇」與觀看歷史統一整合至「我的」分頁。

### 4. 低功耗電視盒效能與遙控紅線（Pocket TV 2 / S905 優化）
- **零 GPU 即時模糊**：播片期間與平台選擇頁禁用 `RenderEffect` / `Modifier.blur`，僅以低清靜態封面疊加漸層實現氛圍光。
- **單一 ExoPlayer 實例複用**：禁止雙解碼器預熱，切條／切集即時釋放舊 Session，搭配短影音快起播緩衝參數。
- **輕量流暢模式與記憶體回收**：預設開啟輕量模式（可於設定頁切換），並透過 `onTrimMemory` 連動清理各原生 Provider 快取。
- **按需懶啟動**：WebView 與 `libmydouyin_core.so` 僅於進入 YouTube 時按需啟動；只看 B 站、抖音或紅果時零 Go Core、零 WebView。
- **D-Pad 防誤觸**：350ms 切條冷卻、抽屜時間戳防誤關、長短按互斥與關閉覆蓋層後自動焦點還原。

---

## 📦 下載與安裝

請前往 [Releases](https://github.com/hobert03/GlassTV/releases) 頁面下載對應架構的瘦身安裝包（已啟用 R8 混淆與 ABI 分包）：

| 檔案名稱 | 適用裝置 |
| :--- | :--- |
| `*-armeabi-v7a-release.apk` | 32 位元 Android TV / 電視棒（如 **RayNeo Pocket TV 2** 等，推薦主力版本） |
| `*-arm64-v8a-release.apk` | 64 位元 Android TV / 電視盒（如 **S905X5M** 等） |
| `*-universal-release.apk` | 雙架構通用安裝包（體積較大，不確定裝置架構時選用） |

### 從舊版 BiliGlass 遷移
- 由於專案更名並更換包名為 `blbl.cat3399.glasstv`，安裝 **GlassTV** 後會與舊版 **BiliGlass** 並存。
- 確認 GlassTV 登入與使用正常後，手動卸載舊版 BiliGlass 即可；後續版本更新將直接透過 `hobert03/GlassTV` 推送。

---

## 🛠️ 技術棧
- **語言與介面**：Kotlin、Jetpack Compose for TV
- **媒體播放**：AndroidX Media3（ExoPlayer）
- **平台引擎**：
  - **B 站**：原生 Kotlin API 客戶端
  - **抖音**：純 Kotlin `MyDvProvider`（零 `.so` 依賴）
  - **紅果短劇**：Kotlin `GuoDuoProvider` + JNI `liblvguo_core.so`
  - **YouTube**：極簡化 Go Core（JNI `libmydouyin_core.so`，僅啟用 YouTube 時按需載入）

---

## 📄 授權條款
本專案採用 [GPL-3.0](LICENSE) 授權條款開源，僅供個人學習與技術交流使用。

---

## 📜 第三方開源聲明
本專案使用的第三方函式庫、元件與相關授權條款詳見 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
