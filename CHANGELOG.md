# CHANGELOG

## [3.0] - 2026-12-25

### 底層架構重構與瘦身
- **統一引擎介面**：新增 `OmniPlatformProvider`、`YouTubeGoCoreProvider` 與 `OmniProviderRegistry`，將 `OmniCoreClient` 瘦身為薄門面；`onTrimMemory` 改經 Registry 僅轉發已初始化的 Provider，確保非 YouTube 用戶全程零 Go Core 誤喚起。
- **核心檔案模組化**：將 `AerialPages.kt` 拆分為 `AerialHomePage.kt`、`AerialSearchPage.kt`、`AerialMinePage.kt`、`AerialSettingsPage.kt` 與 `AerialPageCommon.kt`，並從 `AerialPlayerActivity.kt` 抽出字幕載入、進度協調與 UI 元件；完整保留 Media3 HDR／2x 補幀／音訊升混管線與 JNI 契約。
- **清理歷史死碼**：移除舊版 `BILI_ONLY` / `OMNI_CORE` 殘留分支、`CoreLockOnboarding` 及無引用舊 Splash Activity，並同步更新 `README.md` 與 `THIRD_PARTY_NOTICES.md`。

### YouTube 穩定性、圖片直連與雙向歷史同步
- **連線加速與防超時**：`tvcore_go` 改採 `tcp4`（IPv4 優先）撥號，放寬 Go Core 與本地 `127.0.0.1` 讀取超時。
- **圖片直連**：`i.ytimg.com` 與 `yt3.ggpht.com` 等縮圖／頭像改由 Kotlin `OkHttpClient` 直連並統一補齊 `https://` 前綴，解除 `image.go` 併發樽頸。
- **新版 `lockupViewModel` 解析**：補齊 `decoratedAvatarViewModel`／`avatarViewModel` 頭像、縮圖陣列、`contentId` 與 `ProgressSec` 續播秒數。
- **雙向觀看紀錄同步**：雲端 `FEhistory` 支援續播秒數合併與「刷新雲端」鍵，開播優先採用最新雲端進度；16:9 與 9:16 Shorts 播放器於暫停、切條、返回退出時即時 flush 回寫。

### 抖音與紅果短劇：載入加速、版面優化與 Bug 修復
- **載入提速**：抖音遊客憑證新增 6 小時本機持久化 TTL、N+1 / N+2 背景預解析與快起播 `LoadControl`；紅果首頁頻道與劇集併發載入、備援切換 `failFastClient`（5s/6s 短超時）並修正下一集預解析。
- **9:16 滿版佈局與 D-Pad 焦點**：移除短影音畫布外層淺色白邊、左右懸浮膠囊鏡像貼邊對稱（`10.dp + 80.dp`）、左下角文字加上 `112.dp` 安全避讓與長字省略；修復抖音評論重試聚焦、紅果 6 欄網格第 0 欄左鍵鎖死、Top 10 上鍵脫鉤、返回焦點跳頂與 `liteMode` 閃爍。
- **播放器修復**：403/410/`SourceException` 自動跳過快取單次重試、快切立即停播消殘音、修復紅果第 1 集 `omniMediaId` 未對齊導致 `STATE_ENDED` 跳錯劇與 9:16／16:9 混播 `ResizeMode` 復位。

## [1.2] - 2026-12-23

### 新增
- **多語言切換**：支援 `繁體中文（香港）`（預設）、`繁體中文（台灣）`、`简体中文`、`English`，於設定頁即時切換並熱同步 Go Core（`POST /api/locale`）與 YouTube 推薦語系。
- **Bilibili & YouTube 字幕引擎**：支援人工 CC、B 站 `[AI]` 字幕、YouTube `[AI]`（ASR）與自動翻譯字幕；採用純 Compose 覆蓋層與二分搜尋渲染，支援小／中／大字號且切換零重緩衝。
- **「綜合」三欄抽屜**：將 16:9 播放器控制列的清晰度、音質／音軌、字幕整合為單一零 GPU 模糊三欄抽屜（`MediaComprehensiveDrawer`），並支援 D-Pad 焦點還原。
- **YouTube 帳號與媒體庫**：側欄接入 Google 圓形頭像與 `YouTube Premium` / `Premium Lite` 標籤；「我的」頁面整合觀看記錄（`FEhistory`）、稍後觀看、喜歡的影片、播放清單、訂閱頻道，並支援電視端觀看進度雲端回報（`POST /api/youtube/watchtime`）。
- **200MB 圖片快取自動清理**：為自建圖片磁碟快取加入 `200 MB` 上限與自動清理機制（`ImageCacheCleaner`），並於設定頁顯示即時快取用量與手動清理入口。
- **Go Core 開源同步**：將精簡三平台 Go Core 原始碼（`tvcore_go/`）併入主倉庫，並補齊 `THIRD_PARTY_NOTICES.md` 上游授權聲明。

### 優化與變更
- **YouTube 16:9 播放器**：移除 16:9 上下鍵切條行為（僅保留於 9:16 豎屏），恢復原生控制列、合集（Playlist）、相關推薦（Watch Next）與多語音軌切換，並隱藏三連、彈幕等 B 站獨有控件。
- **YouTube 首頁去重**：於 Go Core 加入 Session 級 `seenVideoIds` 去重、修正 `continuation` 分頁鏈接並限制相鄰重複頻道出現頻率。

### 效能與輕量化
- **抖音／紅果提速**：新增共用 HTTP/2 連線背景預熱（`POST /api/warmup`）與 9:16 下一條串流 URL 預解析快取（`POST /api/preresolve`），維持單一 ExoPlayer 實例。
- **冷啟動與全站分級**：`BlblApp.onCreate()` 維持零阻塞，非關鍵初始化延後至首幀繪製完成後執行；將 `DeviceProfileEngine` 性能分級（`OmniPerformanceProfile`）全面套用至 `omni/` 外站頁面。
  
## 0.1.24

1. 修复 0.1.22 升级到 0.1.23 后部分设备无法启动的bug
2. 折叠过长简介

## 0.1.23

1. 修复 IjkPlayer 不定时卡死、seek 卡住和进度条回弹等问题
2. 修复视频卡片长按不显示操作按钮
3. 直播播放器增加 UP 主关注卡片
4. 自定义页来源增加搜索
5. 历史页支持显示直播内容
6. 重构搜索页
7. 增加更新日志提示
8. 修复切换主题导致应用退出的问题
9. 修复焦点框被切割的问题
10. 其余零散修改

## 0.1.22

1. 修复 IjkPlayer 播放器 seek 异常的 bug
2. 丰富视频卡片长按行为，稍后再看、详情、UP 主页或不感兴趣
3. 视频列表支持加载更多内容
4. 首页、分类、直播、我的页面自定义显示 tab
5. 评论显示点赞数，看图允许放大
6. 播放器增加更多配置项
7. 修复视频时长识别、头像过大崩溃、页面刷新位置异常等问题
8. 增加经典主题

## 0.1.21

1. 新增自定义页，支持将推荐、分类、动态、直播与“我的”中的内容按需组合到独立入口
2. 支持配置导入/导出
3. 重构播放器设置与交互：支持进度条缩略图、缓冲动画与更多触摸手势；增加更多自定义快捷键功能和弹幕配置
4. 播放器内增加 UP 主卡片和关注按钮、一键三连；历史记录与稍后再看支持显示进度
5. 完善续播、播放下一个与播放模式逻辑，支持播放完成后重新播放
6. 完善风控与弹幕兜底逻辑；修复评论区图片过大、续签 CDN、协程异常、页面恢复等导致的崩溃问题
7. 其余零散修改
