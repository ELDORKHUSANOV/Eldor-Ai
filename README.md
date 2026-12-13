# ELDOR AI — shaxsiy Android yordamchi

ELDOR AI — Google Gemini sun'iy intellektiga asoslangan, to'liq o'zbek tilida ishlaydigan Android yordamchi. G'oyasi JARVIS'dan olingan. Ilova Kotlin, Jetpack Compose va Material 3 asosida, MVVM va toza arxitektura bilan yozilgan.

- **Paket nomi:** `uz.eldor.ai`
- **Minimal Android:** 8.0 (API 26) · **Maqsadli:** Android 15 (API 35)
- **Til:** interfeys to'liq o'zbekcha (lotin yozuvi); yordamchi o'zbek, rus va ingliz tillarini tushunadi

---

## ⚠️ APK holati — avval shuni o'qing

Bu loyiha bulutli ishchi muhitda yozildi. U muhitda **Android SDK yo'q edi**, Google Maven (`maven.google.com`, `dl.google.com`), Maven Central va Gradle serverlari esa tarmoq siyosati bilan bloklangan edi. Shuning uchun:

- APK u yerda **yig'ilmagan**. `release/` papkasi hozircha bo'sh, soxta APK qo'yilmagan.
- Kod Kotlin kompilyatorida **tekshirilmagan**. Faqat qo'lda ko'rib chiqildi va avtomatik skriptlar bilan importlar hamda matn havolalari tekshirildi.
- Birinchi yig'ishda kichik kompilyatsiya xatolari chiqishi mumkin. Odatda ular bir necha daqiqada tuzatiladi. Xato matnini menga yuborsangiz, tuzatib beraman.

APK'ni quyidagi uch usulning biri bilan yig'ing.

---

## 1. APK yig'ish

### A usul — Android Studio (eng oson)

1. Android Studio'ni oching → **File → Open** → `ELDOR-AI` papkasini tanlang.
2. Gradle sinxronizatsiyasi tugashini kuting (birinchi marta 5–15 daqiqa, internet kerak).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
4. Tayyor fayl: `app/build/outputs/apk/debug/app-debug.apk`.

### B usul — buyruqlar qatori

**Windows** (Android Studio o'rnatilgan bo'lsa):

```bat
cd ELDOR-AI
build-apk.bat
```

**Linux / macOS:**

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./build-apk.sh
```

Yoki qo'lda:

```bash
./gradlew testDebugUnitTest      # unit testlar
./gradlew assembleDebug copyApks # APK → release/ELDOR-AI-debug.apk
```

Talablar: JDK 17 yoki undan yangisi (Android Studio ichidagi JBR ham bo'ladi), Android SDK Platform 35, Build-Tools 35.

### C usul — GitHub Actions (kompyuterda SDK bo'lmasa)

1. Loyihani GitHub repozitoriyga yuklang.
2. **Actions** bo'limida "ELDOR AI — APK yig'ish" workflow'i avtomatik ishga tushadi.
3. Tugagach, **Artifacts** ichidan `ELDOR-AI-debug-apk`ni yuklab oling.

### Release APK (imzolangan)

```bash
keytool -genkey -v -keystore eldor-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias eldor
cp keystore.properties.example keystore.properties   # parollarni to'ldiring
./gradlew assembleRelease copyApks                    # → release/ELDOR-AI-release.apk
```

`keystore.properties` va `.jks` fayllari Git'ga qo'shilmaydi.

---

## 2. Telefonga o'rnatish

1. `ELDOR-AI-debug.apk` faylini telefonga o'tkazing (USB, Telegram "Saqlangan xabarlar", Google Drive va h.k.).
2. Faylni oching. Android **"Noma'lum manbalardan o'rnatish"** ruxsatini so'raydi — fayl ochilgan ilova uchun ruxsat bering.
3. **O'rnatish** tugmasini bosing.

USB orqali: `adb install -r release/ELDOR-AI-debug.apk`

---

## 3. Gemini API kalitini sozlash

1. https://aistudio.google.com/app/apikey sahifasini oching (Google hisobi bilan kiring).
2. **Create API key** tugmasini bosing va kalitni nusxalang (odatda `AIza...` bilan boshlanadi).
3. ELDOR AI → **Menyu → Gemini sozlamalari**.
4. Kalitni **"Gemini API kaliti"** maydoniga qo'ying → **Kalitni saqlash**.
5. **Ulanishni tekshirish** tugmasini bosing. "Ulanish muvaffaqiyatli." chiqsa, tayyor. Mavjud modellar ro'yxati avtomatik yangilanadi.

| Xabar | Ma'nosi |
|---|---|
| API kaliti noto'g'ri. | Kalit xato yoki o'chirilgan |
| So'rovlar limiti tugagan. | Bepul kvota tugagan — keyinroq urinib ko'ring |
| Internet bilan bog'lanishda xatolik. | Tarmoq yo'q |
| Tanlangan model topilmadi... | Boshqa modelni tanlang |

**Xavfsizlik:** kalit faqat qurilmada, Android Keystore (AES-256/GCM) bilan shifrlangan holda saqlanadi. U kodda yo'q, log'ga yozilmaydi va zaxira nusxaga tushmaydi. Ilovani boshqalarga tarqatsangiz, **Gemini sozlamalari → Xavfsiz proksi-server** maydoniga o'z serveringiz manzilini kiriting. Server kalitni o'zi qo'shadi va APK ichida hech qanday kalit bo'lmaydi.

> Kalitsiz ham ishlaydigan oflayn buyruqlar: budilnik qo'yish/o'chirish, ilova ochish, chiroq, batareya holati.

---

## 4. Imkoniyatlar

| Bo'lim | Nima qiladi |
|---|---|
| Bosh sahifa | Holatga bog'liq animatsiyali AI orb (kutish, tinglash, fikrlash, javob, buyruq, xato), ovoz to'lqini, mikrofon, matn kiritish, tezkor amallar, so'nggi suhbatlar |
| AI bilan suhbat | Oqimli javoblar, markdown va kod bloklari, nusxalash, ovoz chiqarib o'qish, to'xtatish, qayta urinish, rasm/PDF/matn biriktirish, kamera |
| Ovozli yordamchi | To'liq ekranli JARVIS rejimi, uzluksiz suhbat, nutqni bo'lish |
| Vazifalar | Bugungi/kelgusi/muddatsiz/bajarilgan, takrorlash, bildirishnoma, tizim kalendariga qo'shish |
| Eslatmalar | Eslatmalar, budilniklar (qulflangan ekranda ham), tug'ilgan kunlar va muhim sanalar |
| Suhbatlar tarixi | Ko'rish, davom ettirish, o'chirish, tozalash |
| Shaxsiy xotira | Afzalliklar, qaydlar, kundalik tartib; tahrirlash; ko'p ishlatiladigan buyruqlar |
| Sozlamalar | Gemini, ovoz, ruxsatlar, mavzu, maxfiylik, barcha ma'lumotlarni o'chirish |

### Ovozli buyruqlar namunalari

- "Eldor, ertaga soat 6:30 ga budilnik qo'y" · "Budilnikni o'chir"
- "Telegramni och" · "Kamerani och" · "Sozlamalarni och"
- "Onamga qo'ng'iroq qil" · "Ali'ga 'kechikaman' deb xabar yoz"
- "Ertaga soat 9 da uchrashuv borligini eslat" · "Bugungi rejalarimni ko'rsat"
- "Toshkentda ob-havo qanday?" · "100 dollar necha so'm?" · "(15*4)^2 ni hisobla"
- "Chiroqni yoq" · "Ovozni 50 foizga qo'y" · "Bluetooth qurilmalarim"
- "Bildirishnomalarimni o'qib ber" · "Choyni shakarsiz ichishimni eslab qol"

### Buyruqlar qanday bajariladi

```
Ovoz / matn → Gemini (funksiya chaqiruvi) → Nomni tekshirish → Parametrlarni tekshirish
→ Ruxsatni tekshirish → (kerak bo'lsa) foydalanuvchi tasdig'i → Native Android API
→ Haqiqiy natija → Gemini javobi → O'zbekcha nutq
```

Gemini faqat oldindan belgilangan 32 ta funksiyani so'ray oladi. Ixtiyoriy kod hech qachon bajarilmaydi. Har bir modul (`AlarmCommand`, `ReminderCommand`, `AppLaunchCommand`, `CallCommand`, `SmsCommand`, `CalendarCommand`, `BluetoothCommand`, `SettingsCommand`, `CameraCommand`, `LocationCommand`, `InfoCommand`, `MemoryCommand`, `NotificationCommand`) sxema, tekshiruv, ruxsat va xatolarni qayta ishlashga ega. Ilova budilnikni o'rnatgandan keyin uning tizimda haqiqatan rejalashtirilganini tekshiradi. Soxta "bajarildi" xabari chiqmaydi.

---

## 5. Android cheklovlari (halol ro'yxat)

| Funksiya | Qanday amalga oshirilgan | Sababi |
|---|---|---|
| Qo'ng'iroq | Raqam terilgan telefon ilovasi ochiladi, qo'ng'iroqni siz boshlaysiz | Xavfsizlik; `CALL_PHONE` ruxsati keraksiz |
| SMS | Avval ilovada tasdiq, keyin matn yozilgan xabarlar ilovasi ochiladi, yuborishni siz bosasiz | Xavfsizlik; `SEND_SMS` ruxsati keraksiz |
| Wi-Fi / Bluetooth / parvoz rejimi | Tegishli sozlamalar oynasi ochiladi | Android 10+ oddiy ilovalarga yoqib-o'chirishni taqiqlaydi |
| Bluetooth qurilmaga ulanish | Holat va juftlangan qurilmalar ko'rsatiladi; ulanish sozlamalar orqali | Ulanish API'lari tizim ilovalari uchun |
| Fonda ilova ochish | Ilova fonda bo'lsa, bosish uchun bildirishnoma yuboriladi | Android 10+ fon cheklovlari |
| Uyg'otish so'zi | Doimiy bildirishnomali fon xizmati Android SpeechRecognizer bilan qisqa sikllarda tinglaydi (imkon bo'lsa oflayn) | Porcupine kabi oflayn dvigatellar alohida litsenziya kaliti va model talab qiladi |
| O'zbekcha nutq sintezi | Qurilmada o'zbek TTS bo'lmasa tizim ovozi ishlatiladi; bu holat "Ovoz sozlamalari"da ko'rsatiladi | Ko'p qurilmalarda o'zbek TTS o'rnatilmagan |
| Joylashuvga asoslangan eslatmalar | Hozircha yo'q; joriy joylashuv va navigatsiya ishlaydi | Fonda joylashuvni kuzatish ortiqcha ruxsat va batareya talab qiladi |

Uyg'otish so'zi Xiaomi, Huawei, Samsung kabi qurilmalarda ishonchli ishlashi uchun **Ovoz sozlamalari → Batareya optimallashtirish** bo'limida ilovani istisnoga qo'shing va "Avtoishga tushirish" ruxsatini bering.

---

## 6. Ruxsatlar

Har bir ruxsat faqat kerak bo'lganda so'raladi. **Menyu → Telefon ruxsatlari** ekranida holatini ko'rish va boshqarish mumkin.

| Ruxsat | Nima uchun |
|---|---|
| Mikrofon | Ovozli buyruqlar, uyg'otish so'zi, ovozli qayd |
| Bildirishnomalar | Budilnik, eslatma, fon xizmati |
| Budilnik va eslatmalar | Aniq vaqtda ishga tushirish |
| Kontaktlar (o'qish) | "Onamga qo'ng'iroq qil" |
| Kalendar (o'qish) | Bugungi rejalar |
| Joylashuv | Faqat so'ralganda: joriy manzil, ob-havo |
| Bluetooth | Juftlangan qurilmalar ro'yxati |
| Bildirishnomalarni o'qish | Faqat siz yoqsangiz; ma'lumotlar faqat xotirada turadi |

Kamera ruxsati so'ralmaydi, chunki rasm tizim kamera ilovasi orqali olinadi.

---

## 7. Arxitektura

```
app/src/main/java/uz/eldor/ai/
├── core/
│   ├── ai/            AssistantEngine (markaziy oqim), PromptBuilder, LocalIntentParser (oflayn buyruqlar)
│   ├── common/        Uz (barcha o'zbekcha matnlar), TimeUtils, TextMatch, Calculator
│   ├── database/      Room: entity'lar, DAO'lar, EldorDatabase
│   ├── designsystem/  Mavzu, AiOrb, VoiceWaveform, o'zbek naqshli fon, komponentlar, Markdown
│   ├── network/gemini GeminiClient (REST + SSE oqim + funksiya chaqiruvi), modellar
│   ├── security/      SecureCredentialStore (Android Keystore)
│   └── voice/         SpeechRecognizerManager, TtsManager, VoiceNoteRecorder
├── data/
│   ├── local/         SettingsRepository (DataStore)
│   ├── remote/        WeatherService (Open-Meteo), CurrencyService (Markaziy bank)
│   └── repositories/  Conversation/Task/Alarm/Memory repozitoriylari
├── domain/models/     AssistantState, TaskType, RepeatRule, AppSettings va h.k.
├── features/          home, chat, assistant (ovoz), tasks, reminders, history, memory, gemini, settings, permissions
├── services/
│   ├── commands/      CommandManager + 13 ta buyruq moduli
│   ├── alarms/        AlarmScheduler, receiver'lar, AlarmRingActivity
│   ├── wakeword/      WakeWordService (foreground, microphone)
│   ├── notifications/ NotificationHelper, NotificationListener
│   └── work/          WorkManager: ertalabki reja, qayta rejalashtirish
├── navigation/        EldorNavHost
└── di/                Hilt modullari
```

Texnologiyalar: Kotlin 2.0, Jetpack Compose (BOM 2024.12), Material 3, Hilt, Room, DataStore, WorkManager, OkHttp, kotlinx.serialization, Coroutines/StateFlow.

### Tashqi xizmatlar

- **Google Gemini API.** Sun'iy intellekt, rasm, PDF va audio tahlili hamda internetdan qidiruv (Google Search vositasi).
- **Open-Meteo.** Ob-havo; kalit talab qilinmaydi.
- **cbu.uz.** O'zbekiston Markaziy bankining rasmiy valyuta kurslari; kalit talab qilinmaydi.

---

## 8. Testlar

```bash
./gradlew testDebugUnitTest
```

Unit testlar quyidagilarni qamraydi: kalkulyator, vaqt hisoblari (budilnik, takrorlash), oflayn buyruq tahlilchisi, noaniq nom moslashtirish, uyg'otish so'zi, ha/yo'q javobini tahlil qilish, markdown tozalash, TTS bo'laklash, valyuta kodlari va telefon raqamini aniqlash.

---

## 9. Muammolarni hal qilish

| Muammo | Yechim |
|---|---|
| `SDK location not found` | `local.properties` faylida `sdk.dir=...` ni ko'rsating yoki loyihani Android Studio'da oching |
| `Unsupported class file major version` | JDK 17 yoki 21 ishlating (Android Studio JBR) |
| Ovozni tanib olmayapti | Google ilovasini yangilang; **Ovoz sozlamalari**da tilni tekshiring; o'zbek tili uchun internet kerak bo'lishi mumkin |
| Budilnik kechikadi | **Telefon ruxsatlari → Budilnik va eslatmalar** ruxsatini yoqing |
| Uyg'otish so'zi to'xtab qoladi | Batareya optimallashtirishdan chiqaring, "Avtoishga tushirish"ni yoqing |
