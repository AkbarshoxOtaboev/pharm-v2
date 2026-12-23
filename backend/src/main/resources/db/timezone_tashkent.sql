-- UTC da yozilgan timestamp qiymatlarini Asia/Tashkent (UTC+5) ga o'tkazadi.
-- Faqat BIR MARTA ishga tushiring. Qayta ishga tushirish vaqtni yana 5 soat siljitadi.
-- Lokal velto_db da ishlatmang: u yerda vaqt allaqachon UTC+5.

BEGIN;

DO $$
BEGIN
    EXECUTE format('ALTER DATABASE %I SET timezone TO %L', current_database(), 'Asia/Tashkent');
END $$;

UPDATE cash_registers SET
    created_at = created_at + interval '5 hours',
    date_time = date_time + interval '5 hours',
    update_at = update_at + interval '5 hours';

UPDATE courier_stock_histories SET
    created_at = created_at + interval '5 hours';

UPDATE courier_stocks SET
    created_at = created_at + interval '5 hours',
    update_at = update_at + interval '5 hours';

UPDATE order_delivered_info SET
    created_at = created_at + interval '5 hours',
    updated_at = updated_at + interval '5 hours';

UPDATE orders SET
    created_at = created_at + interval '5 hours',
    updated_at = updated_at + interval '5 hours';

UPDATE sale_logs SET
    created_at = created_at + interval '5 hours',
    updated_at = updated_at + interval '5 hours';

UPDATE store SET
    created_at = created_at + interval '5 hours',
    updated_at = updated_at + interval '5 hours';

UPDATE store_histories SET
    created_at = created_at + interval '5 hours',
    updated_at = updated_at + interval '5 hours';

DO $$
BEGIN
    IF to_regclass('public.inventory_sessions') IS NOT NULL THEN
        UPDATE inventory_sessions SET
            created_at = created_at + interval '5 hours',
            snapshot_at = snapshot_at + interval '5 hours',
            submitted_at = submitted_at + interval '5 hours',
            approved_at = approved_at + interval '5 hours',
            cancelled_at = cancelled_at + interval '5 hours';
    END IF;
    IF to_regclass('public.inventory_lines') IS NOT NULL THEN
        UPDATE inventory_lines SET
            counted_at = counted_at + interval '5 hours';
    END IF;
END $$;

COMMIT;
