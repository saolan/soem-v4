/*==============================================================================
  V18 - DOCUMENTO: UNA SOLA PANTALLA PARA EL DOCUMENTO Y SU ESPECIALIZACION
  ------------------------------------------------------------------------------
  DOCUMENTO es el supertipo de DOCU_CAJA, DOCU_EGRE, DOCU_INGR, DOCU_MOVI_EGRE,
  DOCU_MOVI_INGR y DOCU_TRAN (PK = FK, especializaciones exclusivas). El
  backend los gestiona con un solo recurso (/api/v1/documentos) y herencia JPA
  JOINED: el tipo es la tabla hija que tiene la fila, por eso un documento no
  puede estar en dos especializaciones.

  1. Comprobaciones previas: la migracion se detiene con un mensaje claro si
     algun documento esta en mas de una especializacion, si hay descripciones
     repetidas (sin distinguir mayusculas) o si hay valores fuera de las
     listas nuevas. Corregirlos es una decision sobre los datos, no de la
     migracion. Los documentos sin especializacion solo se informan (NOTICE):
     se listan y consultan, pero no se pueden modificar hasta asignarles una.
  2. DOCUME_ELEC pasa de VARCHAR(16) a VARCHAR(32) para admitir
     'ComprobanteRetencion' y 'LiquidacionCompra'.
  3. CHECK de las listas fijas (las mismas que valida DocumentoDominios y los
     DTO): factor, docume_elec, tipo_rete y tipo de movimiento.
  4. Descripcion unica sin distinguir mayusculas (activos o no).
  5. Menu: las 6 paginas por especializacion (2650-2900) se eliminan junto con
     sus asignaciones a roles; queda la pagina 2600 '/configuracion/documentos'
     bajo el grupo 2550 'Tipo Documento'.
  6. Modulo del documento desde PARAMETRO: los parametros 6350-6355
     ('Parametro-Modulos') nombran cada especializacion y DOCUMENTO.MODULO_ID
     los referencia. Es el discriminador de la herencia JPA (lo escribe
     Hibernate al insertar) y se completa con la especializacion existente:

         6350 CAJA               -> DOCU_CAJA
         6351 CONTABILIDAD       -> DOCU_TRAN
         6352 EGRESO VENTAS      -> DOCU_EGRE
         6353 INGRESO COMPRAS    -> DOCU_INGR
         6354 CUENTAS POR COBRAR -> DOCU_MOVI_EGRE
         6355 CUENTAS POR PAGAR  -> DOCU_MOVI_INGR

     La correspondencia es fija (cada id es una tabla y una subclase Java); de
     PARAMETRO salen la descripcion que ve el usuario y si el modulo admite
     documentos nuevos (estado). Queda NULL solo en documentos heredados sin
     especializacion. El trigger trg_documento_modulo de cada tabla hija lo
     completa si otro sistema inserta en dos pasos y rechaza registrar un
     documento en una segunda especializacion.

  Consultas para ubicar datos que detienen la migracion:

      -- en mas de una especializacion
      SELECT documento_id, count(*) FROM (
          SELECT documento_id FROM docu_caja      UNION ALL
          SELECT documento_id FROM docu_egre      UNION ALL
          SELECT documento_id FROM docu_ingr      UNION ALL
          SELECT documento_id FROM docu_movi_egre UNION ALL
          SELECT documento_id FROM docu_movi_ingr UNION ALL
          SELECT documento_id FROM docu_tran) e
       GROUP BY documento_id HAVING count(*) > 1;

      -- descripciones repetidas
      SELECT lower(descri), count(*) FROM documento GROUP BY 1 HAVING count(*) > 1;
==============================================================================*/

DO $chk$
DECLARE
  multiples       BIGINT;
  repetidas       BIGINT;
  fuera_de_lista  BIGINT;
  sin_tipo        BIGINT;
BEGIN
  SELECT count(*) INTO multiples
    FROM (SELECT documento_id FROM (
              SELECT documento_id FROM docu_caja      UNION ALL
              SELECT documento_id FROM docu_egre      UNION ALL
              SELECT documento_id FROM docu_ingr      UNION ALL
              SELECT documento_id FROM docu_movi_egre UNION ALL
              SELECT documento_id FROM docu_movi_ingr UNION ALL
              SELECT documento_id FROM docu_tran) e
           GROUP BY documento_id HAVING count(*) > 1) m;
  IF multiples > 0 THEN
    RAISE EXCEPTION '% documentos estan en mas de una especializacion; dejar cada uno en una sola antes de aplicar V18',
      multiples;
  END IF;

  SELECT count(*) INTO repetidas
    FROM (SELECT 1 FROM documento GROUP BY lower(descri) HAVING count(*) > 1) d;
  IF repetidas > 0 THEN
    RAISE EXCEPTION 'DOCUMENTO tiene % descripciones repetidas sin distinguir mayusculas; depurarlas antes de aplicar V18',
      repetidas;
  END IF;

  SELECT (SELECT count(*) FROM documento WHERE factor NOT IN (-1, 0, 1))
       + (SELECT count(*) FROM docu_egre WHERE docume_elec NOT IN
              ('Ninguno', 'Factura', 'NotaCredito', 'NotaDebito', 'ComprobanteRetencion', 'GuiaRemision', 'LiquidacionCompra'))
       + (SELECT count(*) FROM docu_ingr WHERE docume_elec NOT IN
              ('Ninguno', 'Factura', 'NotaCredito', 'NotaDebito', 'ComprobanteRetencion', 'GuiaRemision', 'LiquidacionCompra'))
       + (SELECT count(*) FROM docu_ingr WHERE tipo_rete NOT IN ('Ninguna', 'Fisica', 'Electronica'))
       + (SELECT count(*) FROM docu_movi_egre WHERE tipo NOT IN ('PAGO-COBRO', 'ANTICIPO', 'DEPOSITO'))
       + (SELECT count(*) FROM docu_movi_ingr WHERE tipo NOT IN ('PAGO-COBRO', 'ANTICIPO', 'DEPOSITO'))
    INTO fuera_de_lista;
  IF fuera_de_lista > 0 THEN
    RAISE EXCEPTION '% filas de documentos tienen factor, docume_elec, tipo_rete o tipo fuera de las listas permitidas; corregirlas antes de aplicar V18',
      fuera_de_lista;
  END IF;

  SELECT count(*) INTO sin_tipo
    FROM documento d
   WHERE NOT EXISTS (SELECT 1 FROM docu_caja      x WHERE x.documento_id = d.documento_id)
     AND NOT EXISTS (SELECT 1 FROM docu_egre      x WHERE x.documento_id = d.documento_id)
     AND NOT EXISTS (SELECT 1 FROM docu_ingr      x WHERE x.documento_id = d.documento_id)
     AND NOT EXISTS (SELECT 1 FROM docu_movi_egre x WHERE x.documento_id = d.documento_id)
     AND NOT EXISTS (SELECT 1 FROM docu_movi_ingr x WHERE x.documento_id = d.documento_id)
     AND NOT EXISTS (SELECT 1 FROM docu_tran      x WHERE x.documento_id = d.documento_id);
  IF sin_tipo > 0 THEN
    RAISE NOTICE '% documentos no tienen especializacion: se listan pero no se pueden modificar hasta asignarles una',
      sin_tipo;
  END IF;
END $chk$;

-- 2. Tipo de comprobante electronico con nombres completos
ALTER TABLE docu_egre ALTER COLUMN docume_elec TYPE VARCHAR(32);
ALTER TABLE docu_ingr ALTER COLUMN docume_elec TYPE VARCHAR(32);

-- 3. Listas fijas
ALTER TABLE documento ADD CONSTRAINT chk_documento_factor CHECK (factor IN (-1, 0, 1));

ALTER TABLE docu_egre ADD CONSTRAINT chk_docu_egre_docume_elec CHECK (docume_elec IN
    ('Ninguno', 'Factura', 'NotaCredito', 'NotaDebito', 'ComprobanteRetencion', 'GuiaRemision', 'LiquidacionCompra'));

ALTER TABLE docu_ingr ADD CONSTRAINT chk_docu_ingr_docume_elec CHECK (docume_elec IN
    ('Ninguno', 'Factura', 'NotaCredito', 'NotaDebito', 'ComprobanteRetencion', 'GuiaRemision', 'LiquidacionCompra'));

ALTER TABLE docu_ingr ADD CONSTRAINT chk_docu_ingr_tipo_rete CHECK (tipo_rete IN ('Ninguna', 'Fisica', 'Electronica'));

ALTER TABLE docu_movi_egre ADD CONSTRAINT chk_docu_movi_egre_tipo CHECK (tipo IN ('PAGO-COBRO', 'ANTICIPO', 'DEPOSITO'));

ALTER TABLE docu_movi_ingr ADD CONSTRAINT chk_docu_movi_ingr_tipo CHECK (tipo IN ('PAGO-COBRO', 'ANTICIPO', 'DEPOSITO'));

-- 4. Descripcion unica
CREATE UNIQUE INDEX uq_documento_descri ON documento (lower(descri));

comment on index UQ_DOCUMENTO_DESCRI is
'Descripcion de DOCUMENTO unica sin distinguir mayusculas, activos o no. Resuelve la validacion de DocumentoRepositorio.buscarPorDescri.';

-- 5. Menu: una sola pagina de documentos
DELETE FROM rol_menu WHERE menu_id IN (2650, 2700, 2750, 2800, 2850, 2900);
DELETE FROM menu     WHERE menu_id IN (2650, 2700, 2750, 2800, 2850, 2900);

-- 6. Modulo del documento
-- Los parametros tambien estan en la semilla (db/insert-inicial.sql): en una
-- instalacion nueva la semilla se ejecuta despues y no debe chocar.
INSERT INTO parametro (parametro_id, codigo, descri, estado) VALUES
    (6350, 'Parametro-Modulos', 'CAJA', true),
    (6351, 'Parametro-Modulos', 'CONTABILIDAD', true),
    (6352, 'Parametro-Modulos', 'EGRESO VENTAS', true),
    (6353, 'Parametro-Modulos', 'INGRESO COMPRAS', true),
    (6354, 'Parametro-Modulos', 'CUENTAS POR COBRAR', true),
    (6355, 'Parametro-Modulos', 'CUENTAS POR PAGAR', true)
ON CONFLICT (parametro_id) DO NOTHING;

ALTER TABLE documento ADD COLUMN modulo_id INT4 NULL;

UPDATE documento d SET modulo_id = e.modulo_id
  FROM (SELECT documento_id, 6350 AS modulo_id FROM docu_caja      UNION ALL
        SELECT documento_id, 6351              FROM docu_tran      UNION ALL
        SELECT documento_id, 6352              FROM docu_egre      UNION ALL
        SELECT documento_id, 6353              FROM docu_ingr      UNION ALL
        SELECT documento_id, 6354              FROM docu_movi_egre UNION ALL
        SELECT documento_id, 6355              FROM docu_movi_ingr) e
 WHERE e.documento_id = d.documento_id;

ALTER TABLE documento ADD CONSTRAINT fk_documento_parametro_modulo FOREIGN KEY (modulo_id)
    REFERENCES parametro (parametro_id) ON DELETE RESTRICT ON UPDATE RESTRICT;

ALTER TABLE documento ADD CONSTRAINT chk_documento_modulo_id CHECK (modulo_id BETWEEN 6350 AND 6355);

CREATE INDEX ix_documento_modulo_id ON documento (modulo_id);

comment on column DOCUMENTO.MODULO_ID is
'Modulo del documento (PARAMETRO 6350-6355, codigo Parametro-Modulos). Discriminador de la herencia JPA: corresponde a la especializacion que tiene la fila. NULL solo en documentos heredados sin especializacion.';

CREATE OR REPLACE FUNCTION trg_documento_modulo() RETURNS trigger
LANGUAGE plpgsql AS $fn$
DECLARE
  modulo_tabla  INT4 := TG_ARGV[0]::INT4;
  modulo_actual INT4;
BEGIN
  SELECT modulo_id INTO modulo_actual
    FROM documento
   WHERE documento_id = NEW.documento_id
     FOR UPDATE;

  IF modulo_actual IS NULL THEN
    UPDATE documento SET modulo_id = modulo_tabla WHERE documento_id = NEW.documento_id;
  ELSIF modulo_actual <> modulo_tabla THEN
    RAISE EXCEPTION 'El documento % pertenece al modulo % y no puede registrarse en %',
      NEW.documento_id, modulo_actual, TG_TABLE_NAME;
  END IF;
  RETURN NEW;
END $fn$;

comment on function trg_documento_modulo() is
'Mantiene DOCUMENTO.MODULO_ID coherente con la especializacion: lo completa si llega vacio (insercion en dos pasos del sistema anterior) y rechaza una segunda especializacion. El argumento es el modulo de la tabla hija.';

CREATE TRIGGER trg_docu_caja_modulo      AFTER INSERT ON docu_caja      FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6350');
CREATE TRIGGER trg_docu_tran_modulo      AFTER INSERT ON docu_tran      FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6351');
CREATE TRIGGER trg_docu_egre_modulo      AFTER INSERT ON docu_egre      FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6352');
CREATE TRIGGER trg_docu_ingr_modulo      AFTER INSERT ON docu_ingr      FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6353');
CREATE TRIGGER trg_docu_movi_egre_modulo AFTER INSERT ON docu_movi_egre FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6354');
CREATE TRIGGER trg_docu_movi_ingr_modulo AFTER INSERT ON docu_movi_ingr FOR EACH ROW EXECUTE FUNCTION trg_documento_modulo('6355');
