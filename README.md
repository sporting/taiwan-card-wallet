# 拾券 (ShiQuan) — 台灣商品卡與電子禮券數位票夾

**拾券** 是一款專為台灣消費者打造的 Android 商品卡、電子即享券與物品兌換券管理 App。將散落在簡訊、momo、蝦皮、PayEasy 與相簿截圖裡的商品卡統一收進俐落的數位票夾，支援 7-ELEVEN 雙條碼結帳、多張連續快刷、餘額與份數追蹤，以及附帶雲端防糾紛存證紀錄的親友分享。

> **ShiQuan** is a modern Android digital wallet built with Kotlin and Jetpack Compose for managing Taiwan retail gift cards, e-vouchers (7-ELEVEN, FamilyMart, PX Mart, Carrefour, Starbucks, Edenred, etc.), and item-count redemption vouchers.

---

## 核心功能 (Key Features)

- **實體質感卡片與卡片牆介面**：品牌專屬漸層實體卡片，支援「大卡檢視」與雙欄「卡片牆」切換，快速掌握各卡剩餘金額、份數與到期倒數。
- **7-ELEVEN 雙條碼辨識與顯示**：透過 ML Kit + ZXing 多階段純像素解碼，自動從單張截圖或相機掃描擷取雙條碼，結帳頁純白高對比雙條碼堆疊呈現。
- **多選截圖批次匯入（最多 20 張）**：使用 Android Photo Picker（免相簿權限）一次挑選多張截圖自動解析條碼、金額與品項，於確認清單勾選後批次收納。
- **台灣票券文字／OCR 精準解析**：針對台灣商品卡格式設計 5 層優先序辨識，自動過濾系統時間、電量、電話號碼、條碼數字與滿額折抵小字，準確擷取餘額、面額與有效期限。
- **儲值金額卡 ＆ 物品兌換券雙模式**：除了 `NT$` 儲值商品卡，也原生支援以「顆、杯、支、份」計數的物品兌換券（如茶葉蛋、超商咖啡、霜淇淋），並與總餘額分開統計。
- **多張連續刷卡結帳模式 (`CheckoutCarouselScreen`)**：可左右滑動切換待刷票券、頂部即時顯示目前進度與「✓ 已刷過」狀態、自動調亮螢幕至 100%，並支援一鍵「刷完歸零 → 自動跳下一張」或自訂部分扣抵。
- **親友分享防糾紛存證**：分享或轉贈票券前先寫入雲端不可竄改紀錄（含伺服器時間戳記、當下餘額／數量、接收對象與存證編號），支援一鍵複製存證摘要。
- **Google Play 上架合規**：內建隱私權政策視窗、App 版本資訊與「永久刪除帳號與全部雲端資料」功能，並附帶可部署於 GitHub Pages 的靜態隱私權政策網頁（`docs/privacy-policy.html`）。

---

## 技術架構 (Tech Stack)

| 類別 | 技術與套件 |
| --- | --- |
| 語言與介面 | Kotlin、Jetpack Compose、Material Design 3、Navigation Compose |
| 架構與非同步 | MVVM、`ViewModel` + `StateFlow`、Kotlin Coroutines & Flow |
| 雲端與驗證 | Firebase Authentication（Google Sign-In via Jetpack Credential Manager）、Cloud Firestore（含細粒度安全規則與批次寫入） |
| 條碼與文字辨識 | CameraX、Google ML Kit（Barcode Scanning、Chinese Text Recognition）、ZXing |
| 測試 | JUnit 4（文字與雙條碼單元測試）、Firebase Firestore Emulator（`node --test firestore.test.js`） |

- **Package ID (`applicationId`)**：`com.aistudio.twgiftcard.kxmrpq`
- **Minimum SDK**：API 24 (Android 7.0)
- **Target / Compile SDK**：API 36

---

## 專案結構 (Project Structure)

```text
.
├── app/
│   ├── build.gradle.kts                # App 模組建置與簽章設定
│   ├── google-services.json            # Firebase 設定檔（提供 default_web_client_id，請保留）
│   └── src/
│       ├── main/java/com/example/
│       │   ├── MainActivity.kt         # 進入點、Navigation 路由與多選相片處理
│       │   ├── auth/                   # Google Credential Manager 登入流程
│       │   ├── data/
│       │   │   ├── firestore/          # GiftCardRepository（含查詢上限與批次寫入）
│       │   │   └── model/              # GiftCard、VoucherType、TaiwanBrands、ShareLog
│       │   ├── ui/
│       │   │   ├── screens/            # Wallet、CardDetail、CheckoutCarousel、BatchImportReview、AddEditCard、Scanner、SmsImport、Insights、SignIn
│       │   │   └── theme/              # Material 3 色彩、字型與形狀主題
│       │   ├── util/                   # BarcodeHelper（雙條碼）、VoucherTextParser（金額/物品解析）
│       │   └── viewmodel/              # WalletViewModel
│       └── test/java/com/example/util/ # 雙條碼與票券文字解析單元測試
├── docs/
│   └── privacy-policy.html             # 繁中／英文隱私權政策（可透過 GitHub Pages 發佈）
├── firebase-blueprint.json             # Firestore 資料結構藍圖
├── firestore.rules                     # Cloud Firestore 零信任與防竄改安全規則
└── firestore.test.js                   # Firestore 安全規則模擬器測試
```

---

## 開發、建置與測試 (Build & Test)

### 前置需求
- JDK 17（編譯目標相容 Java 11）
- Android SDK（Compile SDK 36）
- `app/google-services.json`（Google Services Gradle Plugin 會在編譯時產生 `default_web_client_id`，缺檔會導致編譯失敗）

### 建置 Debug APK
```bash
./gradlew :app:assembleDebug
```

### 執行單元測試
```bash
./gradlew :app:testDebugUnitTest
```

### 執行 Firestore 安全規則測試（需安裝 Firebase CLI 與 Node.js）
```bash
firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```

---

## 隱私權政策與費用保護 (Privacy & Firebase Cost Control)

- **隱私權政策**：位於 [`docs/privacy-policy.html`](docs/privacy-policy.html)，可直接啟用 GitHub Pages 作為 Google Play Console 的隱私權政策網址。
- **Firebase 免費額度保護**：程式端已針對 Firestore 監聽加上筆數上限（`limit`）與批次寫入（`WriteBatch`）。若不希望產生任何雲端費用，請於 Firebase Console 維持 **Spark 免費方案**（未綁定信用卡時，達每日免費上限會自動暫停讀寫而不會扣款）。
