# Dorigoo — Inventarizatsiya TZ

> Sana: 2026-12-23  
> Qamrov: ombor va kuryer sumkasidagi mahsulot qoldig‘ini sanash.

## 1. Maqsad

Tizimdagi qoldiq bilan jismoniy qoldiqni solishtirish. Farq faqat admin tasdiqlagandan keyin yoziladi.

## 2. Qoidalar

- Bir vaqtda bitta ochiq sessiya.
- Turi: `WAREHOUSE`, `COURIER`, `FULL`.
- Holat: `COUNTING` → `REVIEW` → `APPROVED` yoki `CANCELLED`.
- Sessiya ochilganda snapshot olinadi.
- `COUNTING` da tizim qoldig‘i yashirin (blind count).
- Kuryer sumkasi: erkin + ochiq buyurtmadagi (NEW, CONFIRMED, PROCESSING, SHIPPED, PENDING).
- Farqli qator qayta sanaladi. Yakuniy farq bo‘lsa sabab majburiy.
- Snapshotdan keyin qoldiq o‘zgargan bo‘lsa tasdiqlash to‘xtaydi.
- Kuryer tuzatishi faqat erkin qoldiqni o‘zgartiradi va buyurtmadagidan pastga tushmaydi.
- Ochiq sessiya tegishli ombor/kuryer amallarini to‘xtatadi.

## 3. API

Admin (`ADMIN`):

- `GET/POST /api/v1/inventory`
- `GET /api/v1/inventory/{id}`
- `PUT /api/v1/inventory/{id}/counts`
- `POST /api/v1/inventory/{id}/submit`
- `PUT /api/v1/inventory/{id}/recount`
- `POST /api/v1/inventory/{id}/approve`
- `POST /api/v1/inventory/{id}/cancel`

Kuryer (`COURIER`):

- `GET /api/v1/courier/inventory`
- `PUT /api/v1/courier/inventory/counts`
- `POST /api/v1/courier/inventory/submit`

## 4. Interfeys

- Admin: `/admin/inventory` — sessiyalar, ochish, sanash, qayta sanash, tasdiqlash, Excel.
- Android: Ombor tabida ochiq sessiya bo‘lsa kuryer o‘z sumkasini sanaydi.
