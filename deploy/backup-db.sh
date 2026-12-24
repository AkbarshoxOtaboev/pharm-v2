#!/usr/bin/env bash
# Faqat PostgreSQL bazasidan backup oladi va Telegram botga yuboradi.
set -euo pipefail

export TZ=Asia/Tashkent

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="${APP_DIR:-$(cd "$SCRIPT_DIR/.." && pwd)}"
BACKUP_ENV="${BACKUP_ENV:-$APP_DIR/backup.env}"
LOCK_FILE="${LOCK_FILE:-/var/lock/dorigoo-backup.lock}"
TELEGRAM_MAX_BYTES=$((49 * 1024 * 1024))

log() {
  printf '%s %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*"
}

die() {
  log "XATO: $*"
  notify_text "Dorigoo backup xato: $*"
  exit 1
}

load_env_file() {
  local file="$1"
  [[ -f "$file" ]] || return 0
  set -a
  # shellcheck disable=SC1090
  source "$file"
  set +a
}

telegram_ready() {
  [[ -n "${TELEGRAM_BOT_TOKEN:-}" && -n "${TELEGRAM_CHAT_ID:-}" ]]
}

notify_text() {
  local text="$1"
  telegram_ready || return 0
  curl -fsS --max-time 30 \
    -X POST "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/sendMessage" \
    --data-urlencode "chat_id=${TELEGRAM_CHAT_ID}" \
    --data-urlencode "text=${text}" >/dev/null || true
}

telegram_ok() {
  local response="$1"
  printf '%s' "$response" | grep -q '"ok":true'
}

show_chat_id() {
  load_env_file "$BACKUP_ENV"
  [[ -n "${TELEGRAM_BOT_TOKEN:-}" ]] || {
    echo "Avval backup.env ichiga TELEGRAM_BOT_TOKEN yozing."
    exit 1
  }

  echo "1. Botga Telegramdan istalgan xabar yuboring."
  echo "2. Keyin shu buyruqni qayta ishga tushiring."
  echo

  local response
  response="$(curl -fsS --max-time 30 "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/getUpdates")"

  if command -v python3 >/dev/null; then
    CHAT_JSON="$response" python3 - <<'PY'
import json, os, sys
data = json.loads(os.environ["CHAT_JSON"])
if not data.get("ok"):
    print("Telegram javobi xato:", data)
    sys.exit(1)
rows = []
for item in data.get("result", []):
    msg = item.get("message") or item.get("channel_post") or {}
    chat = msg.get("chat") or {}
    chat_id = chat.get("id")
    if chat_id is None:
        continue
    name = chat.get("title") or " ".join(filter(None, [chat.get("first_name"), chat.get("last_name")])) or chat.get("username") or ""
    rows.append((chat_id, chat.get("type", ""), name))
if not rows:
    print("Chat id topilmadi. Avval botga xabar yuboring, keyin qayta urinib ko'ring.")
    sys.exit(1)
seen = set()
print("Topilgan chat id lar:")
for chat_id, chat_type, name in rows:
    if chat_id in seen:
        continue
    seen.add(chat_id)
    print(f"TELEGRAM_CHAT_ID={chat_id}  ({chat_type} {name})".rstrip())
PY
  else
    echo "$response"
    echo
    echo "Javobdagi \"chat\":{\"id\": 123456789} qiymatini TELEGRAM_CHAT_ID ga yozing."
  fi
}

if [[ "${1:-}" == "chat-id" ]]; then
  show_chat_id
  exit 0
fi

mkdir -p "$(dirname "$LOCK_FILE")"
exec 9>"$LOCK_FILE"
if ! flock -n 9; then
  die "oldingi backup hali tugamagan"
fi

load_env_file "$APP_DIR/.env"
load_env_file "$BACKUP_ENV"

APP_DIR="${APP_DIR:-/opt/pharm-v2}"
BACKUP_DIR="${BACKUP_DIR:-/root/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
POSTGRES_USER="${POSTGRES_USER:-dorigoo}"
POSTGRES_DB="${POSTGRES_DB:-dorigoo_db}"

[[ -d "$APP_DIR" ]] || die "loyiha papkasi topilmadi: $APP_DIR"
command -v docker >/dev/null || die "docker topilmadi"
command -v curl >/dev/null || die "curl topilmadi"

mkdir -p "$BACKUP_DIR"
cd "$APP_DIR"

STAMP="$(TZ=Asia/Tashkent date +%d%m%Y%H%M)"
FILE="dorigoo${STAMP}.backup"
PATH_FILE="$BACKUP_DIR/$FILE"
TMP_FILE="$PATH_FILE.tmp"

log "Baza backup boshlandi: $FILE"
if ! docker compose exec -T postgres pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc >"$TMP_FILE"; then
  rm -f "$TMP_FILE"
  die "pg_dump muvaffaqiyatsiz"
fi

if [[ ! -s "$TMP_FILE" ]]; then
  rm -f "$TMP_FILE"
  die "backup fayli bo'sh"
fi

mv "$TMP_FILE" "$PATH_FILE"
SIZE_BYTES="$(wc -c <"$PATH_FILE" | tr -d ' ')"
SIZE_HUMAN="$(du -h "$PATH_FILE" | awk '{print $1}')"
log "Backup saqlandi: $PATH_FILE ($SIZE_HUMAN)"

if telegram_ready; then
  if (( SIZE_BYTES > TELEGRAM_MAX_BYTES )); then
    notify_text "Dorigoo backup diskda saqlandi, lekin Telegram 50 MB dan katta faylni olmaydi: $FILE ($SIZE_HUMAN)"
    log "Telegramga yuborilmadi: fayl 50 MB dan katta"
  else
    CAPTION="Dorigoo baza backup
Fayl: $FILE
Hajm: $SIZE_HUMAN
Vaqt: $(date '+%d.%m.%Y %H:%M') Asia/Tashkent"
    RESPONSE="$(curl -fsS --max-time 180 \
      -F "chat_id=${TELEGRAM_CHAT_ID}" \
      -F "document=@${PATH_FILE}" \
      -F "caption=${CAPTION}" \
      "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/sendDocument" || true)"
    if telegram_ok "$RESPONSE"; then
      log "Telegramga yuborildi: $FILE"
    else
      notify_text "Dorigoo backup diskda saqlandi, lekin Telegramga yuborilmadi: $FILE"
      die "Telegramga yuborilmadi"
    fi
  fi
else
  log "Telegram sozlanmagan, faqat diskka yozildi"
fi

if [[ "$KEEP_DAYS" =~ ^[0-9]+$ ]] && (( KEEP_DAYS > 0 )); then
  find "$BACKUP_DIR" -maxdepth 1 -type f -name 'dorigoo*.backup' -mtime +"$KEEP_DAYS" -delete
fi

log "Backup tugadi"
