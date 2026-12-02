/*==============================================================================
  V13 - CONFIGURACION: UNICIDADES QUE LA APLICACION YA VALIDA
  ------------------------------------------------------------------------------
  V1 solo propone estas restricciones en el bloque comentado "PUNTO 2", sin
  aplicarlas. Los Service del modulo configuracion ya las validan, pero una
  validacion de aplicacion no impide que dos altas simultaneas la pasen a la
  vez. Estos indices la garantizan tambien en la base:

  - BODEGA.DESCRI y CERT_EMIS.DESCRI: unicas sin distinguir mayusculas, igual
    que la validacion lower(descri) = ? de BodegaRepositorio y
    CertEmisRepositorio, que ademas usa estos mismos indices.
  - SUCU_BODE (SUCURSAL_ID, BODEGA_ID): una bodega no se asigna dos veces a la
    misma sucursal (ReemplazoPorDiferencia ya lo rechaza en la aplicacion).

  SUCURSAL.RUC puede repetirse: varios establecimientos de una misma empresa
  comparten RUC. Se elimina UQ_SUCURSAL_RUC si alguna base heredada la tiene.

  Si ya existen duplicados la migracion se detiene con un mensaje claro:
  decidir que registro renombrar o quitar es una decision sobre los datos, no
  de la migracion. Para ubicarlos:

      SELECT lower(descri), count(*) FROM bodega GROUP BY 1 HAVING count(*) > 1;
      SELECT lower(descri), count(*) FROM cert_emis GROUP BY 1 HAVING count(*) > 1;
      SELECT sucursal_id, bodega_id, count(*) FROM sucu_bode
       GROUP BY 1, 2 HAVING count(*) > 1;

  Flyway ejecuta la migracion dentro de una transaccion, asi que no es posible
  CREATE INDEX CONCURRENTLY; son tablas de configuracion con pocas filas y el
  bloqueo dura milisegundos.
==============================================================================*/

DO $chk$
DECLARE
  bodegas_duplicadas BIGINT;
  certificados_duplicados BIGINT;
  asignaciones_duplicadas BIGINT;
BEGIN
  SELECT count(*) INTO bodegas_duplicadas
    FROM (SELECT 1 FROM bodega GROUP BY lower(descri) HAVING count(*) > 1) d;

  SELECT count(*) INTO certificados_duplicados
    FROM (SELECT 1 FROM cert_emis GROUP BY lower(descri) HAVING count(*) > 1) d;

  SELECT count(*) INTO asignaciones_duplicadas
    FROM (SELECT 1 FROM sucu_bode GROUP BY sucursal_id, bodega_id HAVING count(*) > 1) d;

  IF bodegas_duplicadas > 0 OR certificados_duplicados > 0 OR asignaciones_duplicadas > 0 THEN
    RAISE EXCEPTION 'Hay % descripciones de bodega, % de certificado emisor y % asignaciones sucursal-bodega repetidas; depurarlas antes de aplicar V13',
      bodegas_duplicadas, certificados_duplicados, asignaciones_duplicadas;
  END IF;
END $chk$;

CREATE UNIQUE INDEX uq_bodega_descri_sin_mayusculas ON bodega (lower(descri));

CREATE UNIQUE INDEX uq_cert_emis_descri_sin_mayusculas ON cert_emis (lower(descri));

ALTER TABLE sucu_bode ADD CONSTRAINT uq_sucu_bode_sucursal_bodega UNIQUE (sucursal_id, bodega_id);

ALTER TABLE sucursal DROP CONSTRAINT IF EXISTS uq_sucursal_ruc;

comment on index UQ_BODEGA_DESCRI_SIN_MAYUSCULAS is
'Descripcion de bodega unica sin distinguir mayusculas. Resuelve la validacion lower(descri) = ? de BodegaRepositorio.';

comment on index UQ_CERT_EMIS_DESCRI_SIN_MAYUSCULAS is
'Descripcion de certificado emisor unica sin distinguir mayusculas. Resuelve la validacion lower(descri) = ? de CertEmisRepositorio.';
