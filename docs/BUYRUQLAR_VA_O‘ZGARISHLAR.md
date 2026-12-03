# Buyruqlar va o‘zgarishlar

Ushbu hujjat loyihada bajarilgan ishlar, ishga tushirish buyruqlari va bazaga qilingan o‘zgarishlarni o‘z ichiga oladi. VDS da xuddi shu buyruqlarni ishga tushirish uchun ishlatiladi.

> Parollar hujjatga yozilmagan. Bazaga ulanishda `$PGPASSWORD` muhit o‘zgaruvchisidan foydalaning:
> `export PGPASSWORD='<parol>'`

---

## 1. Loyihani ishga tushirish

### Backend (Spring Boot, `dev` profil)

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Backend `http://localhost:8080` da ishlaydi.

Eslatma: agar `8080` port band bo‘lsa, ilova ishga tushmaydi (`Port 8080 was already in use`). Avval band jarayonni toping va to‘xtating:

```bash
ss -tlnp | grep ':8080'
kill <PID>
```

### Frontend (Vite)

```bash
cd frontend
npm install        # birinchi marta yoki yangi paketlar bo‘lsa
npm run dev
```

Frontend odatda `http://localhost:5173/` da ishlaydi. Agar port band bo‘lsa, Vite avtomatik ravishda `5174` ni tanlaydi.

### Jarayonlarni to‘xtatish

```bash
pkill -f "PharmApiApplication"
pkill -f "vite"
```

### Tekshirish

```bash
curl -s -o /dev/null -w "backend:%{http_code}\n" http://localhost:8080/
curl -s -o /dev/null -w "frontend:%{http_code}\n" http://localhost:5173/
```

---

## 2. Bazaga ulanish

Baza nomi: `veltodb` (`velto_db` emas).

```bash
psql -h localhost -U postgres -d veltodb
```

Jadvallar ro‘yxati:

```bash
psql -h localhost -U postgres -d veltodb -c "\dt"
```

Jadvallar egalari: `regions` va `districts` — `postgres`; qolgan jadvallar — `velto`. Buyruqlarni bajaradigan foydalanuvchida tegishli huquqlar bo‘lishi kerak.

---

## 3. Viloyat va tumanlar ma’lumotnomasi

```bash
psql -h localhost -U postgres -d veltodb -c "SELECT id, name FROM regions ORDER BY id;"
psql -h localhost -U postgres -d veltodb -c "SELECT id, region_id, name FROM districts ORDER BY region_id, id;"
```

Viloyatlar:

| id | Nomi |
|----|------|
| 1  | Xorazm viloyati |
| 2  | Qoraqalpog‘iston Respublikasi |

---

## 4. Buyurtmalarning viloyat va tumanini belgilash

### Maqsad

Oxirgi 100 ta buyurtmaning (`id` 2015–2120) `address` maydoniga qarab `region_id` va `district_id` qiymatlari belgilandi.

### Bitta buyurtma uchun shablon

```bash
psql -h localhost -U postgres -d veltodb -c "UPDATE orders SET region_id = <viloyat_id>, district_id = <tuman_id> WHERE id = <order_id>;"
```

### Oxirgi 100 ta buyurtma uchun bajarilgan skript

Quyidagi skript bitta tranzaksiyada bajarilgan (`BEGIN ... COMMIT`). Natija: `UPDATE 100`.

```sql
BEGIN;

UPDATE orders AS o
SET region_id = v.region_id,
    district_id = v.district_id
FROM (VALUES
    (2120, 1, 12),   -- янгиарик тумани -> Yangiariq tumani
    (2119, 1, 6),    -- ургенч шахри -> Urganch shahri
    (2118, 2, 14),   -- nukus shaxar -> Nukus shahri
    (2116, 1, 10),   -- Xiva tumani -> Xiva tumani
    (2114, 1, 10),   -- XIVA TUMANI -> Xiva tumani
    (2113, 2, 19),   -- Qoraqalpogiston buston shahri -> Ellikqal‘a tumani
    (2112, 1, 6),    -- xorazm viloyati urganch shahar -> Urganch shahri
    (2111, 2, 19),   -- ELLIK QALA TUMAN -> Ellikqal‘a tumani
    (2110, 2, 19),   -- эликала тумани -> Ellikqal‘a tumani
    (2109, 2, 25),   -- QONGIROT TUMAN -> Qo‘ng‘irot tumani
    (2108, 2, 29),   -- turt kul tumani -> To‘rtko‘l tumani
    (2107, 2, 14),   -- nukus shaxar -> Nukus shahri
    (2106, 2, 18),   -- CHIMBOY TUMANI -> Chimboy tumani
    (2105, 2, 14),   -- nukus shaxri -> Nukus shahri
    (2104, 2, 20),   -- СИГЕЛА ТУМАНИ (Kegeyli) -> Kegeyli tumani
    (2103, 2, 16),   -- Беруний шахар -> Beruniy tumani
    (2102, 2, 16),   -- BERUNIY TUMANI -> Beruniy tumani
    (2101, 2, 19),   -- 50 QALA TUMANI BO'STON SHAXAR -> Ellikqal‘a tumani
    (2100, 2, 16),   -- Беруний тумани -> Beruniy tumani
    (2099, 2, 16),   -- коракалпогистон беруний -> Beruniy tumani
    (2098, 2, 19),   -- эликала тумани -> Ellikqal‘a tumani
    (2097, 2, 15),   -- AMU DARYO RAYONI -> Amudaryo tumani
    (2096, 2, 30),   -- hojeli tumani -> Xo‘jayli tumani
    (2095, 2, 16),   -- Беруний тум -> Beruniy tumani
    (2094, 2, 29),   -- To'rtko'l tumani -> To‘rtko‘l tumani
    (2093, 2, 19),   -- ELLIK QALA TUMANI -> Ellikqal‘a tumani
    (2092, 2, 14),   -- NUKUS SHAHRI -> Nukus shahri
    (2091, 2, 29),   -- turtkol tumani -> To‘rtko‘l tumani
    (2090, 2, 18),   -- shumboy tumani, tagjap apj -> Chimboy tumani
    (2089, 2, 16),   -- beruniy tumani -> Beruniy tumani
    (2088, 2, 27),   -- taxiyatosh tumani -> Taxiatosh tumani
    (2087, 2, 14),   -- nukus shaxri -> Nukus shahri
    (2086, 2, 29),   -- tortkul tumanii -> To‘rtko‘l tumani
    (2085, 2, 20),   -- kirigili tumani -> Kegeyli tumani
    (2084, 2, 14),   -- NUKUS SHAXAR -> Nukus shahri
    (2083, 2, 27),   -- taxya tosh tumani -> Taxiatosh tumani
    (2082, 2, 25),   -- qungirot shaxar -> Qo‘ng‘irot tumani
    (2081, 2, 26),   -- shumonoy tumani -> Shumanay tumani
    (2080, 2, 25),   -- qongiirot rayon -> Qo‘ng‘irot tumani
    (2079, 2, NULL::bigint), -- qoraqalpoq (tuman ko'rsatilmagan)
    (2078, 2, 14),   -- nukus waxar -> Nukus shahri
    (2077, 2, 29),   -- 4 KOL TUMANI -> To‘rtko‘l tumani
    (2076, 1, 9),    -- XIVA SHAHRI -> Xiva shahri
    (2075, 1, 11),   -- Xonka tuman -> Xonqa tumani
    (2074, 1, 7),    -- urganch tumani -> Urganch tumani
    (2073, 1, 6),    -- urganch shahar -> Urganch shahri
    (2072, 1, 10),   -- Xiva tumani -> Xiva tumani
    (2071, 1, 7),    -- urganch tumani -> Urganch tumani
    (2070, 1, 1),    -- богот тумани -> Bog‘ot tumani
    (2069, 1, 5),    -- tuproq qal'a tumani -> Tuproqqal‘a tumani
    (2068, 1, 2),    -- Гурлан тумани -> Gurlan tumani
    (2067, 1, 2),    -- ГУРЛАН ТУМАНИ -> Gurlan tumani
    (2066, 1, 7),    -- URGANCH TUMAN -> Urganch tumani
    (2065, 1, 2),    -- GURLAN TUMANI -> Gurlan tumani
    (2064, 1, 1),    -- BOGOT TUMANI -> Bog‘ot tumani
    (2063, 1, 1),    -- BOG'OT TUMANI -> Bog‘ot tumani
    (2062, 1, 13),   -- Yangibozor tumani -> Yangibozor tumani
    (2061, 1, 2),    -- гулланг тумани -> Gurlan tumani
    (2060, 1, 6),    -- Ургенч Шахар -> Urganch shahri
    (2059, 1, 9),    -- Xiva shaxar -> Xiva shahri
    (2058, 1, 6),    -- urganch shaxar -> Urganch shahri
    (2057, 1, 5),    -- Tuproqqalʼa tumani -> Tuproqqal‘a tumani
    (2056, 1, 6),    -- urganch shaxar -> Urganch shahri
    (2055, 1, 8),    -- xazorasp tumani -> Xazorasp tumani
    (2054, 1, 9),    -- XIVA SHAXRI -> Xiva shahri
    (2053, 1, 2),    -- Gurlan tumani -> Gurlan tumani
    (2052, 1, 10),   -- xiva tumani -> Xiva tumani
    (2051, 1, 3),    -- kushkupir tumani -> Qo‘shko‘pir tumani
    (2050, 1, 9),    -- xiva shaxri -> Xiva shahri
    (2049, 1, 8),    -- xazarasip tumani -> Xazorasp tumani
    (2048, 1, 4),    -- shovut tumani -> Shovot tumani
    (2047, 2, 25),   -- QONGIROT TUMAN -> Qo‘ng‘irot tumani
    (2046, 1, 6),    -- URGANCH SHAHRI -> Urganch shahri
    (2044, 2, 26),   -- shumanoy tumani -> Shumanay tumani
    (2043, 2, 19),   -- elikqala tumani -> Ellikqal‘a tumani
    (2042, 1, 5),    -- sarimoy-Tuptoqqala -> Tuproqqal‘a tumani
    (2041, 1, 9),    -- xiva shaxri -> Xiva shahri
    (2040, 1, 6),    -- urganch shaxar -> Urganch shahri
    (2039, 2, 29),   -- turtkul tumani -> To‘rtko‘l tumani
    (2038, 1, 4),    -- Shovot tumani -> Shovot tumani
    (2037, 1, 3),    -- qo'shcho'pi tumani -> Qo‘shko‘pir tumani
    (2036, 1, 8),    -- XAZARAST TUMANI -> Xazorasp tumani
    (2034, 2, 29),   -- TURTKUL SHAXRI -> To‘rtko‘l tumani
    (2032, 2, 14),   -- Nukus shahar -> Nukus shahri
    (2031, 2, 14),   -- nukis shaxar -> Nukus shahri
    (2030, 1, 5),    -- tuproq qala tumani -> Tuproqqal‘a tumani
    (2029, 1, 3),    -- qoshkupir tumani -> Qo‘shko‘pir tumani
    (2028, 2, 30),   -- Xo'jayli tumani -> Xo‘jayli tumani
    (2027, 1, 6),    -- URGACH DEXQON BORORIGA -> Urganch shahri
    (2026, 1, 13),   -- Yangibozor tumani -> Yangibozor tumani
    (2025, 1, 1),    -- богот туман -> Bog‘ot tumani
    (2024, 2, 30),   -- xojela rayoni -> Xo‘jayli tumani
    (2023, 2, 14),   -- NUKUS SHAX -> Nukus shahri
    (2022, 2, 14),   -- nukus shaxar -> Nukus shahri
    (2021, 1, 12),   -- Yangi ariq tumani -> Yangiariq tumani
    (2020, 1, 2),    -- гулланг тумани -> Gurlan tumani
    (2019, 1, 8),    -- Xazorasp tumani -> Xazorasp tumani
    (2018, 2, 19),   -- 50QALA TUMANI -> Ellikqal‘a tumani
    (2017, 1, 11),   -- ханка тумани -> Xonqa tumani
    (2015, 1, 8)     -- xazorasp tumani -> Xazorasp tumani
) AS v(id, region_id, district_id)
WHERE o.id = v.id;

COMMIT;

-- Tekshirish
SELECT r.name AS region, d.name AS district, count(*) AS orders_count
FROM (
    SELECT region_id, district_id
    FROM orders
    ORDER BY id DESC
    LIMIT 100
) o
LEFT JOIN regions r ON r.id = o.region_id
LEFT JOIN districts d ON d.id = o.district_id
GROUP BY r.name, d.name
ORDER BY r.name, orders_count DESC;
```

Ishga tushirish: yuqoridagi SQL blokini alohida `.sql` fayl sifatida saqlab, quyidagicha bajaring:

```bash
psql -h localhost -U postgres -d veltodb -v ON_ERROR_STOP=1 -f orders_region_district.sql
```

Noaniq yozuvlar (qo‘lda tekshirish tavsiya etiladi):
- `id 2104` (`СИГЕЛА ТУМАНИ`) — Kegeyli deb belgilangan.
- `id 2085` (`kirigili tumani`) — Kegeyli deb belgilangan.
- `id 2090` (`shumboy tumani`) — Chimboy deb belgilangan.
- `id 2079` (`qoraqalpoq`) — faqat viloyat belgilangan, tuman `NULL`.

---

## 5. Excel eksport o‘zgarishi (kod)

Fayllar:
- `backend/src/main/java/uz/uwon/pharm/order/export/OrderExcelWorkbookBuilder.java`
- `backend/src/main/java/uz/uwon/pharm/order/export/OrderExportRow.java`
- `backend/src/main/java/uz/uwon/pharm/order/export/OrderExportService.java`

O‘zgarish:
- **Excel yuklash** eksportidan `Мутахассис ID` ustuni olib tashlandi.
- `Мутахассис` ustuni `AD`, `Заказ` ustuni `AE` ga siljitildi.
- `ИТОГ:` qatori, ustun kengliklari va `printArea` (`0..30`) shunga moslashtirildi.
- Ishlatilmaydigan `specialistId` maydoni `OrderExportRow` dan olib tashlandi.

Backendni VDS da yangilash:

```bash
git pull
cd backend
mvn clean package -DskipTests
java -jar target/pharm-api-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

---

## 6. Tarjima o‘zgarishi (frontend)

`common.category` kaliti qo‘shildi:

| Fayl | Qiymat |
|------|--------|
| `frontend/src/i18n/locales/uz.json` | `"category": "Kategoriya"` |
| `frontend/src/i18n/locales/uz-Cyrl.json` | `"category": "Категория"` |
| `frontend/src/i18n/locales/ru.json` | `"category": "Категория"` |

Frontendni VDS da yangilash:

```bash
git pull
cd frontend
npm install
npm run build
```

---

## 7. Bajarilmagan ishlar

- Yangi table qo‘shilmagan. Faqat `orders` jadvalidagi `region_id` va `district_id` yangilangan.
