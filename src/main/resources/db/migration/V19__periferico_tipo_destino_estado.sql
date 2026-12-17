/*==============================================================================
  V19 - PERIFERICO: TIPO, DESTINO Y ESTADO
  ------------------------------------------------------------------------------
  V1 modela PERIFERICO solo con los datos del puerto serie y de la balanza, sin
  decir que dispositivo es. El agente local necesita saberlo y saber a donde
  enviar la salida:

  - TIPO    : IMPRESORA, CAJA, DISPLAY_SERIE, DISPLAY_MONITOR o BALANZA.
  - DESTINO : nombre de la impresora en Windows o ip:puerto si es de red.
  - ESTADO  : borrado logico, como el resto de catalogos.

  Que campos usa cada tipo lo valida PerifericoServicio (los que no aplican se
  guardan en null); la base solo valida dominios y rangos.

  Filas existentes (bases productivas): TIPO se infiere de los datos
  (DIGITO_PESO -> BALANZA; PUERTO -> DISPLAY_SERIE; si no -> IMPRESORA),
  ESTADO = true y DESTINO queda en null hasta completarlo desde la pantalla.

  Si hay descripciones repetidas o datos fuera de los dominios, la migracion se
  detiene con un mensaje: corregirlos es una decision sobre los datos. Para
  ubicarlos:

      SELECT lower(descri), count(*) FROM periferico GROUP BY 1 HAVING count(*) > 1;
==============================================================================*/

ALTER TABLE periferico ADD COLUMN IF NOT EXISTS tipo    VARCHAR(20);
ALTER TABLE periferico ADD COLUMN IF NOT EXISTS destino VARCHAR(255);
ALTER TABLE periferico ADD COLUMN IF NOT EXISTS estado  BOOL;

UPDATE periferico
   SET tipo = CASE
                WHEN digito_peso IS NOT NULL THEN 'BALANZA'
                WHEN puerto IS NOT NULL THEN 'DISPLAY_SERIE'
                ELSE 'IMPRESORA'
              END
 WHERE tipo IS NULL;

UPDATE periferico SET estado = true WHERE estado IS NULL;

ALTER TABLE periferico ALTER COLUMN tipo   SET NOT NULL;
ALTER TABLE periferico ALTER COLUMN estado SET NOT NULL;

DO $chk$
DECLARE
  descripciones_duplicadas BIGINT;
  filas_invalidas BIGINT;
BEGIN
  SELECT count(*) INTO descripciones_duplicadas
    FROM (SELECT 1 FROM periferico GROUP BY lower(descri) HAVING count(*) > 1) d;

  SELECT count(*) INTO filas_invalidas
    FROM periferico
   WHERE (parida IS NOT NULL AND parida NOT IN ('NINGUNA','PAR','IMPAR','MARCA','ESPACIO'))
      OR (flujo IS NOT NULL AND flujo NOT IN ('NINGUNO','HARDWARE','SOFTWARE'))
      OR (datos IS NOT NULL AND datos NOT BETWEEN 5 AND 8)
      OR (parada IS NOT NULL AND parada NOT BETWEEN 1 AND 2)
      OR (digito_peso IS NOT NULL AND digito_peso NOT BETWEEN 1 AND 12)
      OR (digito_codi IS NOT NULL AND digito_codi NOT BETWEEN 1 AND 12)
      OR (factor_divi IS NOT NULL AND factor_divi <= 0);

  IF descripciones_duplicadas > 0 OR filas_invalidas > 0 THEN
    RAISE EXCEPTION 'Hay % descripciones de periferico repetidas y % perifericos con paridad, flujo o rangos invalidos; depurarlos antes de aplicar V19',
      descripciones_duplicadas, filas_invalidas;
  END IF;
END $chk$;

ALTER TABLE periferico ADD CONSTRAINT chk_periferico_tipo
  CHECK (tipo IN ('IMPRESORA','CAJA','DISPLAY_SERIE','DISPLAY_MONITOR','BALANZA'));
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_parida
  CHECK (parida IN ('NINGUNA','PAR','IMPAR','MARCA','ESPACIO'));
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_flujo
  CHECK (flujo IN ('NINGUNO','HARDWARE','SOFTWARE'));
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_datos
  CHECK (datos BETWEEN 5 AND 8);
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_parada
  CHECK (parada BETWEEN 1 AND 2);
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_digito_peso
  CHECK (digito_peso BETWEEN 1 AND 12);
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_digito_codi
  CHECK (digito_codi BETWEEN 1 AND 12);
ALTER TABLE periferico ADD CONSTRAINT chk_periferico_factor_divi
  CHECK (factor_divi > 0);

CREATE UNIQUE INDEX uq_periferico_descri_sin_mayusculas ON periferico (lower(descri));

comment on column PERIFERICO.TIPO is
'Dispositivo: IMPRESORA, CAJA, DISPLAY_SERIE, DISPLAY_MONITOR o BALANZA. Define que campos usa (PerifericoServicio).';
comment on column PERIFERICO.DESTINO is
'Nombre de la impresora en Windows o ip:puerto si es de red; lo usa el agente local. Obligatorio en IMPRESORA y CAJA.';
comment on column PERIFERICO.ESTADO is
'Activo o inactivo (borrado logico).';
comment on index UQ_PERIFERICO_DESCRI_SIN_MAYUSCULAS is
'Descripcion de periferico unica sin distinguir mayusculas. Resuelve la validacion lower(descri) = ? de PerifericoRepositorio.';
