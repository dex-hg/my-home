ALTER TABLE lotes_fotos
    DROP CONSTRAINT lotes_fotos_retirar_check,
    ADD CONSTRAINT lotes_fotos_retirar_check CHECK (cardinality(retirar) <= 10);
