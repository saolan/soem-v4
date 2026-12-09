/*==============================================================================
  V15 - PARAMETRO: PAR (CODIGO, DESCRI) UNICO SIN DISTINGUIR MAYUSCULAS
  ------------------------------------------------------------------------------
  PARAMETRO agrupa valores de seleccion por CODIGO (p. ej. un mismo codigo con
  "Masculino" y "Femenino"), asi que ni CODIGO ni DESCRI son unicos por
  separado. Lo que no puede repetirse es la misma descripcion dentro del mismo
  codigo: ParametroServicio lo valida sin distinguir mayusculas y guarda ambos
  valores sin espacios en los extremos. Este indice unico de expresion
  garantiza la regla tambien en la base (dos altas simultaneas o un INSERT
  directo), igual que V11/V12 en SUCURSAL y PRECIO.

  Ademas es el indice que usa la validacion: ParametroRepositorio busca con
  lower(codigo) = ? AND lower(descri) = ?.

  Si ya existen duplicados la migracion se detiene con un mensaje claro:
  decidir que parametro renombrar o quitar es una decision sobre los datos, no
  de la migracion. Para ubicarlos:

      SELECT lower(codigo), lower(descri), count(*) FROM parametro
       GROUP BY 1, 2 HAVING count(*) > 1;

  Flyway ejecuta la migracion dentro de una transaccion, asi que no es posible
  CREATE INDEX CONCURRENTLY; PARAMETRO tiene pocas filas y el bloqueo dura
  milisegundos.
==============================================================================*/

DO $chk$
DECLARE
  pares_duplicados BIGINT;
BEGIN
  SELECT count(*) INTO pares_duplicados
    FROM (SELECT 1 FROM parametro GROUP BY lower(codigo), lower(descri) HAVING count(*) > 1) d;

  IF pares_duplicados > 0 THEN
    RAISE EXCEPTION 'PARAMETRO tiene % pares codigo-descripcion repetidos sin distinguir mayusculas; depurarlos antes de aplicar V15',
      pares_duplicados;
  END IF;
END $chk$;

CREATE UNIQUE INDEX uq_parametro_codigo_descri_sin_mayusculas ON parametro (lower(codigo), lower(descri));

comment on index UQ_PARAMETRO_CODIGO_DESCRI_SIN_MAYUSCULAS is
'Descripcion de parametro unica dentro de su codigo, sin distinguir mayusculas. Resuelve la validacion lower(codigo) = ? AND lower(descri) = ? de ParametroRepositorio.';
