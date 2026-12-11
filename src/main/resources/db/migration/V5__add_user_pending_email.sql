-- E-posta değişikliği yeni adres doğrulanana kadar burada bekler; giriş eski (doğrulanmış) adresle sürer.
-- Yeni adres yanlış yazılırsa hesap kilitlenmez, kullanıcı adresi tekrar düzeltebilir.
ALTER TABLE users ADD COLUMN pending_email character varying(255);
