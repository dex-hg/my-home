LOCK TABLE usuarios IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM usuarios WHERE password IS NOT NULL) THEN
        RAISE EXCEPTION 'Quedan credenciales heredadas en usuarios. Revisar el saneamiento de V2 antes de continuar.';
    END IF;
END $$;

ALTER TABLE usuarios DROP COLUMN password;
