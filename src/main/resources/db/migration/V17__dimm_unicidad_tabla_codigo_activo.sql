/*==============================================================================
  V17 - DIMM: CODIGO UNICO DENTRO DE SU TABLA ENTRE LOS REGISTROS ACTIVOS
  ------------------------------------------------------------------------------
  V1 propone UNIQUE (tabla_refe, codigo) en el bloque comentado "PUNTO 2",
  pero los datos iniciales ya repiten un codigo: Tabla4 tiene dos '52'
  (N/C y N/D a instituciones del Estado), ambos inactivos. Por eso la regla
  aplica solo a los registros activos: un codigo no se repite dentro de su
  tabla de referencia entre los activos, sin distinguir mayusculas.
  DimmServicio la valida al crear, modificar y activar; este indice unico
  parcial la garantiza tambien en la base y es el que usa la validacion
  (DimmRepositorio busca con lower(tabla_refe) = ? AND lower(codigo) = ?
  AND estado).

  DIMM_ID es manual (lo envia el usuario, respetando los rangos por tabla):
  esta migracion no toca la secuencia IDENTITY.

  Si ya existen duplicados activos la migracion se detiene con un mensaje
  claro: decidir cual desactivar o renombrar es una decision sobre los datos,
  no de la migracion. Para ubicarlos:

      SELECT lower(tabla_refe), lower(codigo), count(*) FROM dimm
       WHERE estado GROUP BY 1, 2 HAVING count(*) > 1;

  Flyway ejecuta la migracion dentro de una transaccion, asi que no es posible
  CREATE INDEX CONCURRENTLY; DIMM tiene pocas filas y el bloqueo dura
  milisegundos.
==============================================================================*/

DO $chk$
DECLARE
  codigos_duplicados BIGINT;
BEGIN
  SELECT count(*) INTO codigos_duplicados
    FROM (SELECT 1 FROM dimm WHERE estado
           GROUP BY lower(tabla_refe), lower(codigo) HAVING count(*) > 1) d;

  IF codigos_duplicados > 0 THEN
    RAISE EXCEPTION 'DIMM tiene % codigos activos repetidos dentro de su tabla sin distinguir mayusculas; depurarlos antes de aplicar V17',
      codigos_duplicados;
  END IF;
END $chk$;

CREATE UNIQUE INDEX uq_dimm_tabla_codigo_activo ON dimm (lower(tabla_refe), lower(codigo)) WHERE estado;

comment on index UQ_DIMM_TABLA_CODIGO_ACTIVO is
'Codigo de DIMM unico dentro de su tabla de referencia entre los registros activos, sin distinguir mayusculas. Resuelve la validacion de DimmRepositorio.buscarActivoPorTablaYCodigo.';
