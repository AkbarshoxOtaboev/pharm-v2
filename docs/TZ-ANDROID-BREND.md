# Dorigoo — Android ilova uchun brend va UI TZ

> **Versiya:** 1.0  
> **Sana:** 2026-12-23  
> **Kimga:** Android dasturchi  
> **Manba:** veb-tizim (`frontend`) dagi joriy brend. Bu hujjatdagi qiymatlar veb bilan bir xil bo‘lishi shart.

---

## 1. Maqsad

Android ilovaning ko‘rinishi vebdagi Dorigoo brendiga mos bo‘lsin: nom, logo, ranglar, shrift, yorug‘ va qorong‘i rejim, login ekrani.

Bu hujjat **faqat UI/brend** ni belgilaydi. Ekranlar ro‘yxati, API va biznes logika alohida TZ da bo‘ladi.

**Qamrov:** ilova ikonkasi, splash, login, umumiy ranglar, tugma, maydon, yuqori panel, xato va status ranglari, tillar.

**Qamrovga kirmaydi:** Cloudflare Turnstile. U domen tayyor bo‘lgach qo‘shiladi. Hozir login ekranida captcha joyi qoldirilmaydi.

---

## 2. Brend

| Parametr | Qiymat |
|---|---|
| Nom | `Dorigoo` |
| Yozilishi | Uchala tilda ham lotincha, o‘zgartirilmaydi: `Dorigoo` |
| Kirill | `Доригоо` ishlatilmaydi |
| Tagline (uz) | Buyurtmalar va yetkazib berish tizimi |
| Tagline (uz-Cyrl) | Буюртмалар ва етказиб бериш тизими |
| Tagline (ru) | Система заказов и доставки |
| Ma’nosi | Dori ombordan mijozga yetkaziladi |

Eski nom `PHARM` va `P` harfi hech qayerda qolmasin: ilova nomi, ikonka, splash, login, bildirishnoma sarlavhasi.

### 2.1. Logo belgisi

Belgi — yumaloq burchakli ko‘k kvadrat ichida g‘ildirakli dori kapsulasi. Chap yarmi oq, o‘ng yarmi och ko‘k. Pastda ikkita oq g‘ildirak.

Manba SVG (`viewBox="0 0 40 40"`):

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40" fill="none">
  <rect width="40" height="40" rx="12" fill="#465FFF"/>
  <path d="M19.2 10v11.5H13a5.75 5.75 0 0 1 0-11.5z" fill="#FFFFFF"/>
  <path d="M20.8 10v11.5H27a5.75 5.75 0 0 0 0-11.5z" fill="#C2D6FF"/>
  <circle cx="13.6" cy="27.6" r="3.3" stroke="#FFFFFF" stroke-width="2.6" fill="none"/>
  <circle cx="26.4" cy="27.6" r="3.3" stroke="#FFFFFF" stroke-width="2.6" fill="none"/>
</svg>
```

Talablar:

- Androidda `VectorDrawable` qilinadi. PNG faqat Play Store ikonkasi uchun.
- Belgi cho‘zilmaydi, aylanmaydi, rangi o‘zgartirilmaydi.
- Yorug‘ va qorong‘i rejimda belgi bir xil: fon `#465FFF`, kapsula oq va `#C2D6FF`, g‘ildiraklar oq.
- `P`, qizil xoch, yashil dorixona xochi ishlatilmaydi.

### 2.2. Nom yozuvi

Nom ikki rangda yoziladi:

| Qism | Yorug‘ rejim | Qorong‘i rejim |
|---|---|---|
| `Dorig` | `#1D2939` | oq, 90% (`#FFFFFF` alpha 0.9) |
| `oo` | `#465FFF` | `#7592FF` |

Shrift: Outfit, qalin (`Bold` / 700). Boshqa joyda nom to‘liq bitta rangda yozilishi mumkin (masalan, bildirishnoma), lekin login va yuqori panelda ikki rangli yozuv ishlatiladi.

### 2.3. Belgi + nom

Gorizontal: belgi, 8–10 dp bo‘shliq, keyin nom. Belgi o‘lchami:

| Joy | Belgi |
|---|---|
| Login yuqori chap | 40 dp |
| Ilova yuqori paneli | 36 dp |
| Splash | 72–88 dp, ostida nom |

Yig‘ilgan yoki tor joyda faqat belgi qoladi, nom yashiriladi.

---

## 3. Ilova ikonkasi va splash

### 3.1. Adaptive icon

| Qatlam | Qiymat |
|---|---|
| Background | `#465FFF` |
| Foreground | Oq + `#C2D6FF` kapsula va oq g‘ildiraklar, kvadrat fonisiz |
| Safe zone | Belgi 108 dp maydonning markaziy 66 dp ichida |
| Monochrome (Android 13+) | Faqat kapsula va g‘ildiraklar silueti, tizim rangida |

Eski kvadrat ikonkada burchak radiusi belgidagi kabi: 40 birlikda `rx=12`, ya’ni taxminan 30%.

### 3.2. Play Store

- 512×512 PNG, fon `#465FFF`, markazda belgi.
- Qisqa tavsifda nom `Dorigoo`, tagline yuqoridagi jadvaldan.

### 3.3. Splash

- Fon: yorug‘ rejimda `#FFFFFF`, qorong‘ida `#101828`.
- Markazda belgi, ostida `Dorigoo`.
- Android 12+ SplashScreen API: tizim ikonkasi adaptive icon foreground bo‘lsin, fon rangi `#465FFF` emas, ekran foni bilan bir xil.
- Splash 1 soniyadan uzoq ushlab turilmaydi.

---

## 4. Ranglar

Ranglar vebdagi tokenlar bilan bir xil. Material dinamik rang (Material You) **o‘chiriladi**: foydalanuvchi fon rasmi brend rangini almashtirmasin.

### 4.1. Brend

| Token | HEX | Ishlatilishi |
|---|---|---|
| brand-25 | `#F2F7FF` | Juda och fon |
| brand-50 | `#ECF3FF` | Tanlangan qator foni (yorug‘) |
| brand-100 | `#DDE9FF` | Och aksent |
| brand-200 | `#C2D6FF` | Kapsulaning o‘ng yarmi, hero matni |
| brand-300 | `#9CB9FF` | Fokus chegarasi, hero ikonkalar |
| brand-400 | `#7592FF` | Qorong‘i rejimdagi `oo` va faol menyu |
| brand-500 | `#465FFF` | Asosiy rang: tugma, belgi, faol holat |
| brand-600 | `#3641F5` | Asosiy tugma bosilganda |
| brand-700 | `#2A31D8` | — |
| brand-800 | `#252DAE` | — |
| brand-900 | `#262E89` | — |
| brand-950 | `#161950` | To‘q brend fon, hero pastki qismi |

### 4.2. Kulrang

| Token | HEX |
|---|---|
| gray-25 | `#FCFCFD` |
| gray-50 | `#F9FAFB` |
| gray-100 | `#F2F4F7` |
| gray-200 | `#E4E7EC` |
| gray-300 | `#D0D5DD` |
| gray-400 | `#98A2B3` |
| gray-500 | `#667085` |
| gray-600 | `#475467` |
| gray-700 | `#344054` |
| gray-800 | `#1D2939` |
| gray-900 | `#101828` |
| gray-950 | `#0C111D` |
| gray-dark | `#1A2231` |

### 4.3. Holat ranglari

| Holat | Asosiy | Fon (yorug‘) | Chegara (yorug‘) |
|---|---|---|---|
| Muvaffaqiyat | `#12B76A` / bosilganda `#039855` | `#ECFDF3` | `#D1FADF` |
| Xato | `#F04438` / bosilganda `#D92D20` | `#FEF3F2` | `#FEE4E2` |
| Ogohlantirish | `#F79009` / `#DC6803` | `#FFFAEB` | `#FEF0C7` |

Qorong‘i rejimda xato foni `#F04438` ning 10% shaffofligi, chegara 20%.

### 4.4. Ekran ranglari

| Element | Yorug‘ | Qorong‘i |
|---|---|---|
| Sahifa foni | `#F9FAFB` | `#101828` |
| Login foni | `#FFFFFF` | `#101828` |
| Karta / yuqori panel | `#FFFFFF` | `#1A2231` |
| Asosiy matn | `#1D2939` | oq 90% |
| Ikkinchi darajali matn | `#667085` | `#98A2B3` |
| Joy egallovchi matn | `#98A2B3` | `#667085` |
| Chegara | `#E4E7EC` | `#1D2939` atrofidagi `#1F2937` o‘rniga vebdagidek gray-800 `#1D2939` |
| Maydon chegarasi | `#D0D5DD` | `#344054` |

### 4.5. Buyurtma statuslari

Status yorliqlari shu ranglarda bo‘lsin. Matn tarjimasi 8-bo‘limda.

| Status | Rang |
|---|---|
| NEW | brand-500 `#465FFF` |
| CONFIRMED | brand-700 `#2A31D8` |
| PROCESSING | warning `#F79009` |
| SHIPPED | brand-400 `#7592FF` |
| PENDING | warning `#DC6803` |
| DELIVERED | success `#12B76A` |
| CANCELLED | error `#F04438` |
| DELETED | gray-500 `#667085` |

Yorliq foni asosiy rangning och varianti, matn to‘q varianti. Qorong‘i rejimda fon shaffof, matn och.

---

## 5. Shrift va o‘lchamlar

| Parametr | Qiymat |
|---|---|
| Shrift | [Outfit](https://fonts.google.com/specimen/Outfit), SIL Open Font License |
| Zaxira | Outfit yuklanmasa, tizim shrifti `sans-serif` |
| Asosiy matn | 16 sp, Regular |
| Kichik matn | 14 sp, qator balandligi 20 sp |
| Juda kichik | 12 sp, qator balandligi 18 sp |
| Sarlavha (login) | 24–28 sp, SemiBold |
| Nom | 20 sp, Bold |
| Tugma matni | 14 sp, Medium |

O‘lchamlar:

| Element | Qiymat |
|---|---|
| Maydon balandligi | 44 dp |
| Asosiy tugma balandligi | 44 dp |
| Maydon va tugma burchagi | 8 dp |
| Xato bloki burchagi | 12 dp |
| Belgi burchagi | belgi o‘lchamining 30% i |
| Ekran cheti | 20 dp, katta ekranda 32 dp |
| Maydonlar orasi | 20 dp |
| Fokus halqasi | `#465FFF` 10–12% shaffoflik |

Soya deyarli yo‘q. Asosiy tugmada faqat juda yengil soya: `0 1 2` , `#101828` 5%.

---

## 6. Komponentlar

### 6.1. Asosiy tugma

- Fon `#465FFF`, matn oq, bosilganda `#3641F5`.
- O‘chirilgan holat: shaffoflik 60%.
- Yuklanayotganda matn o‘rnida yoki yonida oq aylanma indikator.

Boshqa turlar:

| Tur | Ko‘rinish |
|---|---|
| Ikkilamchi | Oq fon, `#E4E7EC` chegara, `#344054` matn |
| Xavfli | `#F04438` fon, oq matn |
| Muvaffaqiyat | `#12B76A` fon, oq matn |
| Oddiy | Fon yo‘q, `#475467` matn |

“Buyurtma yaratish” kabi ijobiy amal yashil (`#12B76A`), asosiy amallar ko‘k.

### 6.2. Matn maydoni

- Yorliq maydon ustida, 14 sp, Medium, `#344054` (qorong‘ida `#D0D5DD`).
- Maydon ichida chapda 18 dp ikonka, rangi `#98A2B3`.
- Login maydonida odam ikonkasi, parolda qulf ikonkasi.
- Parol maydonining o‘ngida ko‘z ikonkasi: bosilsa parol ko‘rinadi.
- Fokusda chegara `#9CB9FF`.
- Xato bo‘lsa chegara `#F04438`, ostida 12 sp qizil matn.

### 6.3. Yuqori panel

- Fon oq / `#1A2231`, pastki chegara.
- Chapda 36 dp belgi va nom.
- O‘ngda foydalanuvchi ismi, til, rejim, chiqish.
- Til tugmalari: `O‘z`, `Ўз`, `RU`. Tanlangani `#465FFF` fon, oq matn. Qolganlari shaffof.

### 6.4. Pastki yoki yon menyu

- Faol band: fon `#ECF3FF`, matn va ikonka `#465FFF`.
- Qorong‘ida fon `#465FFF` 15%, matn `#7592FF`.
- Oddiy band: `#344054`, qorong‘ida `#D0D5DD`.

### 6.5. Xato xabari

Login xatosi forma ustida chiqadi: och qizil fon, qizil chegara, chapda ogohlantirish ikonkasi, 14 sp qizil matn. Toast bilan almashtirilmaydi.

---

## 7. Ekranlar

### 7.1. Login — telefon

Vebning telefon ko‘rinishi asos qilinadi. Katta rasmdagi ikki ustunli maket faqat planshetda.

Yuqoridan pastga:

1. Chapda belgi + `Dorigoo`. O‘ngda til va rejim.
2. O‘rtada forma, kengligi ko‘pi bilan 400 dp.
3. Sarlavha: Kirish.
4. Izoh: Tizimga kirish uchun login va parolingizni kiriting!
5. Login maydoni.
6. Parol maydoni.
7. To‘liq kenglikdagi “Kirish” tugmasi.

Telefonda hero rasm ko‘rsatilmaydi. Forma vertikal markazda turadi.

### 7.2. Login — planshet (kengligi 1024 dp dan katta)

Chap yarmi telefon loginidek. O‘ng yarmida rasmli panel:

- Tashqi bo‘shliq 12 dp, burchak 24 dp.
- Rasm: `login-hero.jpg` (veb loyihadagi `frontend/public/login-hero.jpg`). Rasmda dori javoni, kapsula shaklidagi yetkazish mashinasi va dorixona bor.
- Rasm pastida to‘q ko‘k gradient (`#161950`).
- Sarlavha oq, izoh `#C2D6FF`.
- Pastda to‘rtta bo‘lim: Ombor, Buyurtmalar, Kuryer, Kassa. Ikonka rangi `#9CB9FF`.

Hero matnlari:

| Til | Sarlavha | Izoh |
|---|---|---|
| uz | Ombordan mijozgacha — bitta tizimda | Dori zaxirasi, buyurtmalar, kuryerlar va kassani bir joydan boshqaring. |
| uz-Cyrl | Омбордан мижозгача — битта тизимда | Дори захираси, буюртмалар, курьерлар ва кассани бир жойдан бошқаринг. |
| ru | От склада до клиента — в одной системе | Управляйте запасами лекарств, заказами, курьерами и кассой в одном месте. |

### 7.3. Login xatti-harakati

- Login yuborilishidan oldin boshidagi va oxiridagi bo‘shliqlar olib tashlanadi.
- Bo‘sh maydon bilan so‘rov yuborilmaydi.
- Xato bo‘lsa, parol maydoni tozalanadi, login qoladi.
- Muvaffaqiyatli kirishdan keyin rolga mos bosh ekran ochiladi.
- Klaviatura “Kirish” tugmasi formani yuboradi.
- Parol menejeri login va parolni to‘ldira olishi kerak (`username`, `password`).

### 7.4. Qolgan ekranlar

Har bir ekran 4–6-bo‘limdagi rang, shrift va komponentlardan foydalanadi. Yangi rang, yangi shrift yoki boshqa logo qo‘shilmaydi.

---

## 8. Tillar va matnlar

Ilova uchta tilni qo‘llaydi, veb bilan bir xil:

| Kod | Til |
|---|---|
| `uz` | O‘zbek lotin, standart |
| `uz-Cyrl` | Ўзбек кирилл |
| `ru` | Русский |

Login matnlari:

| Kalit | uz | uz-Cyrl | ru |
|---|---|---|---|
| signIn | Kirish | Кириш | Войти |
| signInSubtitle | Tizimga kirish uchun login va parolingizni kiriting! | Тизимга кириш учун логин ва паролингизни киритинг! | Введите логин и пароль для входа в систему! |
| login | Login | Логин | Логин |
| password | Parol | Парол | Пароль |
| loginPlaceholder | Loginni kiriting | Логинни киритинг | Введите логин |
| passwordPlaceholder | Parolni kiriting | Паролни киритинг | Введите пароль |
| showPassword | Parolni ko‘rsatish | Паролни кўрсатиш | Показать пароль |
| hidePassword | Parolni yashirish | Паролни яшириш | Скрыть пароль |
| loginFailed | Login muvaffaqiyatsiz | Логин муваффақиятсиз | Ошибка входа |
| logout | Chiqish | Чиқиш | Выйти |

Buyurtma statuslari:

| Status | uz | uz-Cyrl | ru |
|---|---|---|---|
| NEW | Yangi | Янги | Новый |
| CONFIRMED | Tasdiqlangan | Тасдиқланган | Подтверждён |
| PROCESSING | Qayta ishlanmoqda | Қайта ишланмоқда | В обработке |
| SHIPPED | Jo‘natilgan | Жўнатилган | Отправлен |
| PENDING | Kutilmoqda | Кутилмоқда | Ожидает |
| DELIVERED | Yetkazilgan | Етказилган | Доставлен |
| CANCELLED | Bekor qilingan | Бекор қилинган | Отменён |
| DELETED | O‘chirilgan | Ўчирилган | Удалён |

Hero paneldagi bo‘limlar:

| uz | uz-Cyrl | ru |
|---|---|---|
| Ombor | Омбор | Склад |
| Buyurtmalar | Буюртмалар | Заказы |
| Kuryer | Курьер | Курьер |
| Kassa | Касса | Касса |

---

## 9. Rejim

- Yorug‘ va qorong‘i rejim bor.
- Birinchi ochilishda tizim rejimiga ergashadi.
- Foydalanuvchi tanlovi saqlanadi va keyingi ochilishda qo‘llanadi.
- Qorong‘i rejimda status bar va navigatsiya paneli foni `#101828` yoki `#1A2231`, ikonkalar och.
- Yorug‘ rejimda status bar foni oq, ikonkalar to‘q.

---

## 10. Topshiriladigan materiallar

Android dasturchiga quyidagilar beriladi:

| Fayl | Joyi |
|---|---|
| Logo SVG | `frontend/public/favicon.svg` |
| Login rasmi | `frontend/public/login-hero.jpg` |
| Ranglar | `frontend/src/style.css` |
| Ushbu TZ | `docs/TZ-ANDROID-BREND.md` |

Dasturchi SVG dan `VectorDrawable` yasaydi. Rasmni qayta chizmaydi.

---

## 11. Qabul mezonlari

Ish tugagan deb hisoblanadi, agar:

1. Ilova nomi, ikonka, splash va login da `Dorigoo` va yangi belgi bor. `PHARM` va `P` yo‘q.
2. Asosiy rang `#465FFF`. Material You rangni almashtirmaydi.
3. Shrift Outfit.
4. Login telefon va planshetda 7-bo‘limga mos.
5. Yorug‘ va qorong‘i rejimda matn o‘qiladi, belgi o‘zgarmaydi.
6. Uchala til ishlaydi, nom hamma tilda `Dorigoo`.
7. Xato, muvaffaqiyat va buyurtma statuslari 4-bo‘lim ranglarida.
8. Veb login sahifasi bilan yonma-yon qo‘yilganda nom, rang va tugma bir xil ko‘rinadi.

---

## 12. Ochiq savollar

- Android ilova qaysi rollar uchun: faqat kuryer, yoki admin ham.
- Ilova alohida API ishlatadimi yoki vebdagi `/api/v1` ni.
- Play Store nomi: `Dorigoo` yoki `Dorigoo Kuryer`.

Bu savollar brendga ta’sir qilmaydi. UI ishini shu TZ bo‘yicha boshlash mumkin.
