/*==============================================================================
  V16 - FORM_PAGO: PAR (MODULO, DESCRI) UNICO SIN DISTINGUIR MAYUSCULAS
  ------------------------------------------------------------------------------
  La descripcion de una forma de pago se repite entre modulos ("Contado" en
  Compras y en Cajas-Ventas), asi que no es unica por si sola. Lo que no puede
  repetirse es la misma descripcion dentro del mismo modulo: FormPagoServicio
  lo valida sin distinguir mayusculas y guarda ambos valores sin espacios en
  los extremos. Este indice unico de expresion garantiza la regla tambien en
  la base (dos altas simultaneas o un INSERT directo), igual que V15 en
  PARAMETRO.

  Ademas es el indice que usa la validacion: FormPagoRepositorio busca con
  lower(modulo) = ? AND lower(descri) = ?.

  Si ya existen duplicados la migracion se detiene con un mensaje claro:
  decidir que forma de pago renombrar o quitar es una decision sobre los
  datos, no de la migracion. Para ubicarlos:

      SELECT lower(modulo), lower(descri), count(*) FROM form_pago
       GROUP BY 1, 2 HAVING count(*) > 1;

  Flyway ejecuta la migracion dentro de una transaccion, asi que no es posible
  CREATE INDEX CONCURRENTLY; FORM_PAGO tiene pocas filas y el bloqueo dura
  milisegundos.
==============================================================================*/

DO $chk$
DECLARE
  pares_duplicados BIGINT;
BEGIN
  SELECT count(*) INTO pares_duplicados
    FROM (SELECT 1 FROM form_pago GROUP BY lower(modulo), lower(descri) HAVING count(*) > 1) d;

  IF pares_duplicados > 0 THEN
    RAISE EXCEPTION 'FORM_PAGO tiene % pares modulo-descripcion repetidos sin distinguir mayusculas; depurarlos antes de aplicar V16',
      pares_duplicados;
  END IF;
END $chk$;

CREATE UNIQUE INDEX uq_form_pago_modulo_descri_sin_mayusculas ON form_pago (lower(modulo), lower(descri));

comment on index UQ_FORM_PAGO_MODULO_DESCRI_SIN_MAYUSCULAS is
'Descripcion de forma de pago unica dentro de su modulo, sin distinguir mayusculas. Resuelve la validacion lower(modulo) = ? AND lower(descri) = ? de FormPagoRepositorio.';
