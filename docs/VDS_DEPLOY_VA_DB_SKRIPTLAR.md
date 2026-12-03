# VDS Deploy (systemd) va Database skriptlar

Ushbu qo‘llanma loyihani keyinchalik yangilash (JAR yig‘ish, VDS ga yuklash, `systemd` orqali qayta ishga tushirish) va baza skriptlarini ishga tushirish buyruqlarini o‘z ichiga oladi.

> Parollar hujjatga yozilmagan. Bazaga ulanishda `PGPASSWORD` muhit o‘zgaruvchisidan foydalaning:
> `export PGPASSWORD='<parol>'`

---

## 1. Loyihani yig‘ish (lokal kompyuterda)

Frontend va backend bitta JAR paketga yig‘iladi (`backend/pom.xml` avtomatik ravishda `frontend/dist` ni `static` ichiga nusxalaydi):

```powershell
cd frontend
npm run build

cd ..\backend
mvn clean package -DskipTests
```

Tayyor fayl: `backend\target\pharm-api-0.0.1-SNAPSHOT.jar`

---

## 2. JAR paketni VDS ga yuklash (`/opt/pharm`)

To‘g‘ridan-to‘g‘ri yuklash:
```powershell
scp backend\target\pharm-api-0.0.1-SNAPSHOT.jar ubuntu@46.8.114.212:/opt/pharm/pharm-api.jar
```

Agar `Permission denied` chiqsa, `/tmp` orqali ko‘chiring:
```powershell
scp backend\target\pharm-api-0.0.1-SNAPSHOT.jar ubuntu@46.8.114.212:/tmp/pharm-api.jar
```
So‘ng VDS da:
```bash
sudo mv /tmp/pharm-api.jar /opt/pharm/pharm-api.jar
sudo chown ubuntu:ubuntu /opt/pharm/pharm-api.jar
```

---

## 3. `systemd` xizmati (`/etc/systemd/system/pharm-api.service`)

`/opt/pharm/.env` fayli mavjud bo‘lishi kerak (`application-prod.yml` uni avtomatik o‘qiydi).

Service faylini yaratish yoki yangilash:
```bash
sudo tee /etc/systemd/system/pharm-api.service > /dev/null <<'EOF'
[Unit]
Description=Pharm API (Spring Boot)
After=network.target postgresql.service redis-server.service

[Service]
User=ubuntu
WorkingDirectory=/opt/pharm
ExecStart=/usr/bin/java -Xms256m -Xmx1024m -jar /opt/pharm/pharm-api.jar --spring.profiles.active=prod
SuccessExitStatus=143
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
EOF
```

### Keyinchalik yangilash (update) va boshqarish buyruqlari

Yangi JAR yuklangandan so‘ng VDS da:
```bash
sudo systemctl daemon-reload
sudo systemctl enable pharm-api
sudo systemctl restart pharm-api
sudo systemctl status pharm-api
```

Loglarni real vaqtda kuzatish:
```bash
journalctl -u pharm-api -f
```

Xizmatni to‘xtatish:
```bash
sudo systemctl stop pharm-api
```

---

## 4. Database skriptlar (`velto_db`)

### 4.1. Baza strukturasini yangilash (`update.sql`)

Idempotent skript (qayta ishga tushirish xavfsiz): `_users.avatar`, `regions`, `districts`, `orders.region_id`, `orders.district_id` hamda Xorazm va Qoraqalpog‘iston tumanlarini qo‘shadi.

```bash
psql -U postgres -d velto_db -v ON_ERROR_STOP=1 -f backend/src/main/resources/db/update.sql
```

### 4.2. Oxirgi 300 ta buyurtmaga `region_id` va `district_id` yozish

`address` ustunidan kelib chiqib oxirgi 300 ta buyurtmaning viloyat va tumanini avtomatik to‘ldiradi:

```sql
WITH target AS (
    SELECT id, lower(COALESCE(address, '')) AS addr
    FROM orders
    ORDER BY id DESC
    LIMIT 300
),
mapped AS (
    SELECT
        id,
        CASE
            -- Qoraqalpog'iston Respublikasi (region_id = 2)
            WHEN addr ~ '(xojayli|xo''jayli|xo‘jayli|xujayili|hojeli|xojela|хўжайли|хужайли)' THEN 30
            WHEN addr ~ '(taxiatosh|taxiyatosh|taxya tosh|takatash|тахиатош)' THEN 27
            WHEN addr ~ '(taxtako''pir|taxtako‘pir|taxtakopir|тахтакўпир)' THEN 28
            WHEN addr ~ '(bozatov|bo''zatov|bo‘zatov|бўзатов|бузатов)' THEN 17
            WHEN addr ~ '(amudaryo|amu daryo|амударё|mangit|мангит)' THEN 15
            WHEN addr ~ '(beruniy|беруний)' AND addr !~ '(al beruniy|ал беруний)' THEN 16
            WHEN addr ~ '(chimboy|chinboy|shumboy|чимбой)' AND addr !~ 'chimboy guzar' THEN 18
            WHEN addr ~ '(ellik|elik|эллик|эликала|50\s*qala|buston|bo''ston|bo‘ston|boston)' THEN 19
            WHEN addr ~ '(kegeyli|kegeli|kirigili|сигела|кегейли)' THEN 20
            WHEN addr ~ '(moynoq|mo''ynoq|mo‘ynoq|мўйноқ|муйнок)' THEN 21
            WHEN addr ~ '(qanliko''l|qanliko‘l|qonlikul|qanlikul|қанликўл)' THEN 23
            WHEN addr ~ '(qorao''zak|qorao‘zak|qora o''zak|қораўзак)' THEN 24
            WHEN addr ~ '(qo''ng''irot|qo‘ng‘irot|qo`ng`irot|qongirot|qongiirot|qungirot|кунгирот|кунгирпот|қўнғирот)' THEN 25
            WHEN addr ~ '(shumanay|shumanoy|shumonoy|shimonoy|sho''manay|sumalay|шуманай)' THEN 26
            WHEN addr ~ '(to''rtko''l|to‘rtko‘l|to''rt ko''l|turtkul|turt kul|turtkol|tortkul|tortkol|turkul|4\s*kol|тўрткўл|турткул)' THEN 29
            WHEN addr ~ '(nukus|nukis|nuks|нукус|нукис).*(mikr|shax|shah|waxar|шах)' OR addr ~ '(nukus|nukis|nuks|нукус|нукис)\s*(sh|ш)' THEN 14
            WHEN addr ~ '(nukus|нукус)\s*(tuman|rayon|туман)' THEN 22

            -- Xorazm viloyati (region_id = 1)
            WHEN addr ~ '(bog''ot|bog‘ot|bogot|bogod|богот|боғот)' THEN 1
            WHEN addr ~ '(gurlan|gullang|гурлан|гулланг)' THEN 2
            WHEN addr ~ '(qo''shko''pir|qo‘shko‘pir|qosh kopir|qosh kopr|qoshko''prik|qoshkupir|kushkupir|qo''shcho''pi|кушкупир|кошкопи|қўшкўпир)' THEN 3
            WHEN addr ~ '(shovot|shovut|shavot|шовот|савот)' THEN 4
            WHEN addr ~ '(tuproqqal|tuproq qal|tupoq qol|tuptoqqal|тупроққал)' THEN 5
            WHEN addr ~ '(xazorasp|xazorasip|xazarasip|xazarast|hozarasp|хазораст|хазорасп)' THEN 8
            WHEN addr ~ '(xonqa|xonka|xanqa|hanka|honqa|хонка|ханка|хонқа)' THEN 11
            WHEN addr ~ '(yangiariq|yangi ariq|янгиарик|янгиариқ)' THEN 12
            WHEN addr ~ '(yangibozor|yangi bozor|янгибозор)' THEN 13
            WHEN addr ~ '(xiva|xiyva|hiva|хива)\s*(tuman|rayon|туман)' THEN 10
            WHEN addr ~ '(xiva|xiyva|hiva|хива)' THEN 9
            WHEN addr ~ '(urganch|urgench|урганч|ургенч)\s*(tuman|rayon|туман)' THEN 7
            WHEN addr ~ '(urganch|urgench|urgach|урганч|ургенч)' THEN 6
            ELSE NULL
        END AS district_id
    FROM target
)
UPDATE orders o
SET
    district_id = m.district_id,
    region_id = COALESCE(
        (SELECT d.region_id FROM districts d WHERE d.id = m.district_id),
        CASE
            WHEN lower(COALESCE(o.address, '')) ~ '(qoraqalpoq|qoraqalpog|qoraqolpog|қорақалпоғ|коракалпог|qalqop|qalpog)' THEN 2
            WHEN lower(COALESCE(o.address, '')) ~ '(xorazm|xorazim|xarazim|horazim|хоразм|хоразим|ҳоразм)' THEN 1
            ELSE o.region_id
        END
    )
FROM mapped m
WHERE o.id = m.id;
```
