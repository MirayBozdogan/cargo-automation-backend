-- Aynı posta kutusuyla yalnız harf farkı olan ikinci bir hesap açılamasın: adresler küçük harfle saklanır.
-- Mevcut kayıtlarda yalnız harf farkı olan iki hesap varsa bu dosya users_email_key ile durur ve hiçbir şey değişmez;
-- hangi hesabın kalacağına elle karar verilmelidir.
UPDATE users SET email = lower(trim(email) COLLATE "C") WHERE email <> lower(trim(email) COLLATE "C");
UPDATE users SET pending_email = lower(trim(pending_email) COLLATE "C") WHERE pending_email <> lower(trim(pending_email) COLLATE "C");

ALTER TABLE users
    ADD CONSTRAINT users_email_lowercase CHECK (email = lower(email COLLATE "C")),
    ADD CONSTRAINT users_pending_email_lowercase CHECK (pending_email = lower(pending_email COLLATE "C"));
