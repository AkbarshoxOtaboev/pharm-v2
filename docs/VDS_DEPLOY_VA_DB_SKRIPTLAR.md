# VDS Deploy (Docker) va Database

Loyiha VDS da Docker Compose orqali ishlaydi. Tashqariga `8080` port ochiladi. PostgreSQL, Redis va yuklangan fayllar alohida volume’larda saqlanadi.

Hozir kirish VDS IP orqali: `http://VDS_IP:8080`. Domen keyin ulanadi.

> Parollar hujjatga yozilmagan. Ularni faqat serverdagi `.env` faylida saqlang.

Quyidagi buyruqlar Ubuntu VDS uchun. `VDS_IP` ni o‘z server IP manzilingizga almashtiring.

---

## 1. Docker o‘rnatish

VDS ga SSH bilan kiring:

```bash
ssh ubuntu@VDS_IP
```

Docker Engine va Compose plugin:

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl git openssl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
```

Guruh o‘zgarishi kuchga kirishi uchun SSH dan chiqib, qayta kiring:

```bash
exit
ssh ubuntu@VDS_IP
```

Tekshirish:

```bash
docker --version
docker compose version
sudo docker run --rm hello-world
```

Firewall bo‘lsa, `8080` portni oching:

```bash
sudo ufw allow OpenSSH
sudo ufw allow 8080/tcp
sudo ufw --force enable
sudo ufw status
```

---

## 2. JWT_SECRET va baza paroli

Kamida 32 belgilik JWT kalit:

```bash
openssl rand -base64 48
```

Baza paroli:

```bash
openssl rand -base64 24
```

Chiqqan qiymatlarni `.env` ga yozing. `POSTGRES_PASSWORD` va `DB_PASSWORD` bir xil bo‘lsin.

---

## 3. Birinchi ishga tushirish

Loyihani gitdan oling:

```bash
cd ~
git clone https://github.com/AkbarshoxOtaboev/pharm-v2.git
cd pharm-v2
cp .env.example .env
nano .env
```

`.env` ichida quyidagilarni o‘zgartiring:

- `POSTGRES_PASSWORD` va `DB_PASSWORD` — 2-qadamdagi baza paroli
- `JWT_SECRET` — 2-qadamdagi JWT kalit
- `HTTP_PORT=8080`
- `CORS_ORIGINS=http://VDS_IP:8080`
- `ADMIN_USERNAME` va `ADMIN_PASSWORD` — birinchi admin

Keyin stackni yig‘ib ishga tushiring:

```bash
docker compose up -d --build
docker compose ps
```

Birinchi build bir necha daqiqa olishi mumkin. Servislar `healthy` bo‘lguncha kuting.

Tekshirish:

```bash
docker compose ps
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:8080/
docker compose exec postgres pg_isready -U pharm -d pharm
docker compose exec redis redis-cli ping
docker compose logs --tail=80 api
```

Brauzerda `http://VDS_IP:8080` ochiladi va `.env` dagi admin bilan kiriladi.

Birinchi startda bo‘sh Postgres volume yaratiladi. Jadvalar `backend/src/main/resources/db/schema.sql` dan, Xorazm va Qoraqalpog‘iston viloyat/tumanlari `backend/src/main/resources/db/locations.sql` dan yuklanadi. Bu skriptlar faqat volume bo‘sh bo‘lganda ishlaydi. Mavjud `velto_db` ishlatilmaydi.

---

## 4. Yangilash

```bash
cd ~/pharm-v2
git pull
docker compose up -d --build
docker compose ps
```

Volume’lar saqlanib qoladi: baza, Redis va yuklangan fayllar o‘chmaydi.

VDS soati `Asia/Tashkent` bo‘lishi kerak:

```bash
timedatectl set-timezone Asia/Tashkent
date
docker compose exec api date
docker compose exec postgres psql -U dorigoo -d dorigoo_db -c "SHOW timezone; SELECT now(), localtimestamp;"
```

Agar eski yozuvlar UTC da saqlangan bo‘lsa, `backend/src/main/resources/db/timezone_tashkent.sql` ni faqat bir marta ishga tushiring.

---

## 5. Log va boshqarish

```bash
docker compose logs -f api
docker compose logs -f nginx
docker compose restart api
docker compose stop
docker compose start
```

Butun stackni volume’lar bilan o‘chirish (ma’lumot ketadi):

```bash
docker compose down -v
```

---

## 6. Domen keyin

1. Domen DNS yozuvini VDS IP ga yo‘naltiring.
2. `.env` da `CORS_ORIGINS` ni yangilang, masalan: `http://VDS_IP:8080,https://domen.uz`
3. `deploy/nginx.conf` dagi `server_name _;` ni domen nomiga almashtiring.
4. `docker compose up -d`

TLS (HTTPS) alohida qadam: nginx oldiga sertifikat qo‘yiladi. Hozirgi stack HTTP va IP uchun tayyor.

---

## 7. Volume’lar

| Volume | Nima saqlanadi |
|--------|----------------|
| `pgdata` | PostgreSQL |
| `redisdata` | Redis (JWT blacklist) |
| `uploads` | Mahsulot va avatar fayllari |

Tashqariga `8080` ochiladi. 5432 va 6379 tashqariga ochilmaydi. Ular faqat Docker tarmog‘ida.

---

## 8. Backup

Qo‘lda faqat bazadan backup:

```bash
cd /opt/pharm-v2
mkdir -p ~/backups
STAMP=$(TZ=Asia/Tashkent date +%d%m%Y%H%M)
FILE="dorigoo${STAMP}.backup"
docker compose exec -T postgres pg_dump -U dorigoo -d dorigoo_db -Fc > ~/backups/"$FILE"
ls -lh ~/backups/"$FILE"
```

O‘z kompyuteringizga olish, yangi terminalda:

```bash
mkdir -p ~/Downloads/dorigoo-backups
scp root@VDS_IP:~/backups/dorigoo231220262229.backup ~/Downloads/dorigoo-backups/
```

Avtomatik backup faqat bazadan olinadi va Telegramga yuboriladi. Skript: `deploy/backup-db.sh`. Token `backup.env` da saqlanadi, gitga kirmaydi.

Chat id olish:

1. Telegramda `@BotFather` ga `/newbot` yuboring va tokenni oling.
2. Yangi botni oching va unga istalgan xabar yozing. Bot sizga birinchi bo‘lib yoza olmaydi.
3. VDS da tokenni yozing va chat id ni oling:

```bash
cd /opt/pharm-v2
cp deploy/backup.env.example backup.env
nano backup.env
chmod +x deploy/backup-db.sh
./deploy/backup-db.sh chat-id
```

`chat-id` chiqargan `TELEGRAM_CHAT_ID=...` qiymatini `backup.env` ga yozing. Tokenni ham shu faylga yozing.

Bir marta sinab ko‘ring:

```bash
./deploy/backup-db.sh
ls -lh /root/backups
```

Timer har 6 soatda ishlaydi: 00:00, 06:00, 12:00, 18:00 Asia/Tashkent.

```bash
cp /opt/pharm-v2/deploy/dorigoo-backup.service /etc/systemd/system/
cp /opt/pharm-v2/deploy/dorigoo-backup.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now dorigoo-backup.timer
systemctl list-timers dorigoo-backup.timer
```

Boshqa interval kerak bo‘lsa, `/etc/systemd/system/dorigoo-backup.timer` ichidagi `OnCalendar` ni o‘zgartiring, keyin:

```bash
systemctl daemon-reload
systemctl restart dorigoo-backup.timer
```

Log:

```bash
journalctl -u dorigoo-backup.service -n 50 --no-pager
```

Skript oxirgi 14 kunlik `dorigoo*.backup` fayllarni diskda saqlaydi. Telegram bot 50 MB dan katta faylni olmaydi; unda backup diskda qoladi va bot xabar yuboradi.

---

## 9. Qo‘lda baza skriptlari

Yangi Docker bazasi uchun `schema.sql` va `locations.sql` avtomatik ishlaydi. Mavjud volume ichidagi bazani qo‘lda tekshirish:

```bash
docker compose exec postgres psql -U pharm -d pharm -c "\dt"
docker compose exec postgres psql -U pharm -d pharm -c "SELECT id, name FROM regions ORDER BY id;"
```

`update.sql` eski host bazasini yangilash uchun qolgan. Yangi Docker volume’da kerak emas, chunki `include_in_excel` allaqachon `schema.sql` da.
